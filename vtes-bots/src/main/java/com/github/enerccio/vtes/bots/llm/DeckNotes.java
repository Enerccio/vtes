package com.github.enerccio.vtes.bots.llm;

import com.github.enerccio.vtes.bots.LlmAgent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * What a model wrote about a deck, kept between games in a folder: its study of the deck ({@code <deck>.plan.md}) and the
 * lessons of the games it played with it ({@code <deck>.lessons.md}). Both are plain text that a person may edit, and both
 * stand in the model's prompt when it plays the deck.
 */
public final class DeckNotes {

    /** Asks a model one thing and returns its text: {@code (system prompt, message)}. */
    @FunctionalInterface
    public interface Writer {
        String write(String system, String message);
    }

    private static final int MAX_LESSONS = 12;
    private static final int MAX_LINE = 300;

    private final Path folder;

    public DeckNotes(Path folder) {
        this.folder = folder;
    }

    /** The deck's name as a file name. */
    private Path file(String deck, String kind) {
        return folder.resolve(deck.replaceFirst("\\.txt$", "").replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + "." + kind + ".md");
    }

    /** The study, or null when there is none. */
    public String plan(String deck) {
        return read(file(deck, "plan"));
    }

    /** The lessons so far, or null when there are none. */
    public String lessons(String deck) {
        return read(file(deck, "lessons"));
    }

    /**
     * What a player of the deck gets in its prompt: the study, else the plan {@code written} has for the deck's name, then the
     * lessons. Null when there is nothing.
     */
    public String text(String deck, Function<String, String> written) {
        String plan = plan(deck);
        if (plan == null) {
            plan = written.apply(deck);
        }
        String lessons = lessons(deck);
        if (lessons == null) {
            return plan;
        }
        return (plan == null ? "" : plan.strip() + "\n\n") + "LESSONS FROM YOUR EARLIER GAMES WITH THIS DECK\n" + lessons;
    }

    /** Has the model work out its strategy for the deck ({@link DeckStudy}), and keeps it as the study. */
    public DeckStudy.Result study(CardRegistry registry, Deck deck, DeckStudy.Given given, BiFunction<String, Toolbox, LlmClient> clients,
                                  Consumer<String> progress) {
        DeckStudy.Result r = DeckStudy.write(registry, deck, given, clients, progress);
        keep(deck.name(), r.strategy());
        return r;
    }

    /** Keeps a strategy as the deck's study, in place of the one there is; a blank one removes it. */
    public void keep(String deck, String strategy) {
        set(file(deck, "plan"), strategy);
    }

    /** Keeps the lessons as a person edited them; blank for none. */
    public void keepLessons(String deck, String lessons) {
        set(file(deck, "lessons"), lessons);
    }

    /**
     * What a deck list says about the deck, from its description (a VDB text export): the author's comments, without the
     * tournament's date, place and players. Null when it says nothing.
     */
    public static String comments(List<String> deckList) {
        StringBuilder b = new StringBuilder();
        boolean in = false;
        for (String line : deckList) {
            if (line.startsWith("Crypt (") || line.startsWith("Crypt:")) {
                break;
            }
            String l = line.strip();
            if (l.startsWith("Description:")) {
                in = true;
                l = l.substring("Description:".length()).strip();
            }
            if (in && !l.matches("(Date|Players|Event|Location):.*|\\[?\\d{4}-\\d{2}-\\d{2}]?")) {
                b.append(l.replaceFirst("^Comments:\\s*", "")).append('\n');
            }
        }
        String text = b.toString().strip();
        return text.isEmpty() ? null : text;
    }

    private static void set(Path p, String text) {
        if (text != null && !text.isBlank()) {
            write(p, text.strip());
            return;
        }
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new LlmClient.LlmException("the notes could not be removed: " + e.getMessage(), false, e);
        }
    }

    /** Has the model draw its lessons from a game it played, and keeps the new list; returns it. */
    public String learn(CardRegistry registry, Deck deck, String game, Writer model) {
        String before = lessons(deck.name());
        String text = model.write(LlmAgent.system(registry, deck, plan(deck.name())) + "\n\n" + resource("lessons-prompt.md"),
                "LESSONS SO FAR\n" + (before == null ? "(none)" : before) + "\n\n" + game);
        List<String> lines = text.lines().map(String::strip).filter(l -> l.startsWith("- "))
                .map(l -> l.length() > MAX_LINE ? l.substring(0, MAX_LINE) : l).limit(MAX_LESSONS).toList();
        if (lines.isEmpty()) {
            return before; // nothing usable: the list stays as it was
        }
        String after = String.join("\n", lines);
        write(file(deck.name(), "lessons"), after);
        return after;
    }

    /**
     * A finished game as {@link #learn} tells it to the model.
     *
     * @param decisions the model's decisions with its reasons, in order
     * @param log       the game's public log, of which the end is told
     */
    public static String game(String deck, String result, List<String> notes, List<String> decisions, List<String> log) {
        return "RESULT (you played " + deck + ")\n" + result.strip() + "\n\nYOUR NOTES\n" + String.join("\n", notes)
                + "\n\nYOUR DECISIONS\n" + String.join("\n", last(decisions, 400)) + "\n\nTHE END OF THE LOG\n" + String.join("\n", last(log, 150));
    }

    private static List<String> last(List<String> l, int n) {
        return l.subList(Math.max(0, l.size() - n), l.size());
    }

    private static String read(Path p) {
        try {
            return Files.exists(p) ? Files.readString(p).strip() : null;
        } catch (IOException e) {
            return null; // a game goes on without them
        }
    }

    private static synchronized void write(Path p, String text) {
        try {
            Files.createDirectories(p.getParent());
            Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
            Files.writeString(tmp, text + "\n");
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new LlmClient.LlmException("the notes could not be written: " + e.getMessage(), false, e);
        }
    }

    static String resource(String name) {
        try (InputStream in = DeckNotes.class.getResourceAsStream("/llm/" + name)) {
            if (in == null) {
                throw new IllegalStateException("llm/" + name + " is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("llm/" + name + " can't be read", e);
        }
    }
}
