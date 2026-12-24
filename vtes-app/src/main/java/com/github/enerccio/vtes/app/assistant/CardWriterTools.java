package com.github.enerccio.vtes.app.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.vtes.app.cards.CardTries;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Word;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.bots.llm.DeckTools;
import com.github.enerccio.vtes.bots.llm.PlayerTools;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.github.enerccio.vtes.bots.llm.PlayerTools.opt;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.req;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.tool;

/**
 * The tools of the model that writes a card's script ({@link CardWriter}): it looks up words of the language and official cards, compiles a draft and
 * has it used at the test table, and hands one over. None of them writes anything: what is handed over is shown to the designer, who takes it or not.
 */
final class CardWriterTools implements Toolbox {

    private static final Logger log = LoggerFactory.getLogger(CardWriterTools.class);

    /** What the work does with what comes of the tools. */
    interface Host {
        boolean stopped();

        /** Ends the work of a model that calls tools without end. */
        void giveUp();

        /** Told in words what is being done. */
        void step(String what);

        void handOver(Handed handed);
    }

    /**
     * A script the model is done with; it compiles.
     *
     * @param summary what it does, for the designer
     * @param missing what of the card the language can't express
     * @param report  what the test table made of it, null when there was no time for that
     */
    record Handed(String script, String summary, List<String> missing, List<Diagnostic> warnings, CardCheck.Report report) {
    }

    /** The calls for one request, and those after them before the work is given up. */
    static final int MOST = 24;
    private static final int STUBBORN = 4;
    /** How long the test table may work for one request. */
    private static final long TABLE_MILLIS = 60_000;
    /** After this only the handing over is left. */
    private static final long MILLIS = 10 * 60_000;
    private static final int ASKED = 6;
    private static final int WORDS = 10;
    private static final int CARDS = 8;
    /** Of the cards found, how many are shown with their rules at once. */
    private static final int WHOLE = 3;
    private static final int READ = 5;
    private static final int MOST_RULES = 2_500;
    private static final int MOST_TEXT = 14_000;
    private static final int MESSAGES = 12;
    private static final int SCRIPT = 20_000;

    static final List<PlayerTools.Tool> TOOLS = List.of(
            tool("find_cards", "Official cards as examples: those whose text is most like a text, or whose script uses a word of the language. Gives their texts, and the rules of the first three.",
                    opt("text", "string", "A sentence as it would stand on a card: \"Unlock a ready vampire you control\". One sentence finds more than a whole text"),
                    opt("word", "string", "A word of the language that the script has to use: \"put_on\""),
                    opt("type", "string", "Only cards of this type: action, action modifier, reaction, combat, political action, equipment, ally, retainer, master, event, vampire")),
            tool("read_cards", "The whole scripts of official cards.", req("names", "strings", "Up to " + READ + " names, as find_cards writes them")),
            tool("find_words", "Words of the language: how each is written, what it means, and cards that use it. Knows effects, modifiers, values, properties, times (for when and on), tags and names.",
                    req("queries", "strings", "Up to " + ASKED + ", each a word (\"burn_pool\") or a few plain ones (\"skip unlock\")")),
            tool("try_script", "Compiles a script. When it has no errors, a test table uses it in every way it can and tells what changed.", req("script", "string", "The whole script, from \"card\" to the last brace")),
            tool("hand_over", "Gives the finished script to the person and ends your work. It has to compile. They see it as a change to their script, and take it or not.",
                    req("script", "string", "The whole script"),
                    req("summary", "string", "One to three sentences for the person, in their language: what you wrote or changed"),
                    opt("missing", "strings", "Each part of the text that the script does NOT do, or does differently, with the reason. Not what the test table merely didn't see: the person sees its result. Leave it out when there is nothing")));

    private final Host host;
    private final ScriptHelp help;
    private final CardTries tries;
    private final CardRegistry registry;
    private final int number;
    private final String name;
    private final Boolean crypt;
    private final Set<Integer> hidden;
    private final long began = System.nanoTime();

    private int calls;
    private long table = TABLE_MILLIS;
    private boolean handedIn;
    private final Map<String, CardCheck.Report> tested = new HashMap<>();

    /**
     * @param number the card's, which every script gets, with its name
     * @param crypt  whether it has to stay a crypt card or a library card, null when that is open
     * @param hidden official cards that are not to be found
     */
    CardWriterTools(Host host, ScriptHelp help, CardTries tries, CardRegistry official, int number, String name, Boolean crypt, Set<Integer> hidden) {
        this.host = host;
        this.help = help;
        this.tries = tries;
        this.registry = official;
        this.number = number;
        this.name = name;
        this.crypt = crypt;
        this.hidden = hidden;
    }

    @Override
    public List<PlayerTools.Tool> tools() {
        return TOOLS;
    }

    @Override
    public synchronized boolean answered() {
        return handedIn;
    }

    @Override
    public boolean takeFresh() {
        return false; // the client is not to wait for a next question
    }

    @Override
    public boolean words() {
        return true; // why it can't be written, or an answer to a question
    }

    @Override
    public int rounds() {
        return MOST + STUBBORN;
    }

    @Override
    public synchronized String call(String tool, JsonNode in) {
        if (host.stopped()) {
            return "The person has stopped you. End your message now.";
        }
        if (handedIn) {
            return "The script is handed over. End your message now, without another tool call and without more words.";
        }
        if (++calls > MOST + STUBBORN) {
            host.giveUp();
            return "Too many calls: it is over.";
        }
        boolean late = (System.nanoTime() - began) / 1_000_000 > MILLIS;
        if ((calls > MOST || late) && !tool.equals("hand_over")) {
            return "You have used up your " + (late ? "time" : MOST + " calls") + ". Hand over the best script you have that compiles, and name in \"missing\" what it doesn't do; "
                    + "or tell the person in words that it didn't work out, and why.";
        }
        try {
            String said = switch (tool) {
                case "find_cards" -> findCards(text(in, "text"), text(in, "word"), text(in, "type"));
                case "read_cards" -> readCards(DeckTools.strings(in.path("names")));
                case "find_words" -> findWords(DeckTools.strings(in.path("queries")));
                case "try_script" -> tryScript(in.path("script").asText(""));
                case "hand_over" -> handOver(in);
                default -> "There is no tool " + tool + ".";
            };
            int left = MOST - calls;
            return Seen.cut(said, MOST_TEXT) + (left <= 5 && !handedIn ? "\n\n(" + Math.max(0, left) + " calls left)" : "");
        } catch (IllegalArgumentException e) {
            return "That didn't work: " + e.getMessage() + ".";
        } catch (RuntimeException e) {
            log.error("The tool {} of the card writer failed", tool, e);
            return "The tool failed. Go on without it.";
        }
    }

    private static String text(JsonNode in, String name) {
        return in.path(name).asText("").strip();
    }

    // ---- looking things up ------------------------------------------------------------------------------------------

    private String findCards(String text, String word, String type) {
        if (text.isEmpty() && word.isEmpty()) {
            throw new IllegalArgumentException("give a text or a word");
        }
        host.step("Looks for cards " + (text.isEmpty() ? "that use " + brief(word, 40) : "that say \u201c" + brief(text, 80) + "\u201d" + (word.isEmpty() ? "" : " and use " + brief(word, 40))));
        String w = word.replaceAll("\\(.*|[#\\s]", "");
        Set<Integer> using = word.isEmpty() ? Set.of() : help.cards(w).stream().map(Ir.CardProgram::id).collect(Collectors.toSet());
        if (!word.isEmpty() && using.isEmpty()) {
            return "No official card uses \"" + w + "\"" + (help.named(w).isEmpty() ? ": it is no word of the language. Look with find_words." : ".");
        }
        Predicate<Ir.CardProgram> fits = p -> !hidden.contains(p.id()) && (using.isEmpty() || using.contains(p.id())) && type(type).test(p);
        List<Ir.CardProgram> found = (text.isEmpty() ? help.cards(w) : help.like(text)).stream().filter(fits).limit(CARDS).toList();
        if (found.isEmpty()) {
            return "No card fits. Ask with other words, or without the type.";
        }
        StringBuilder b = new StringBuilder(text.isEmpty() ? "Cards that use it, the simplest first." : "The nearest first; none of them has to be the same.");
        for (int i = 0; i < found.size(); i++) {
            Ir.CardProgram p = found.get(i);
            b.append("\n\n## ").append(title(p)).append('\n').append(p.traits().text());
            if (i < WHOLE) {
                String rules = help.rules(help.script(p));
                b.append("\nRules:\n").append(rules.isEmpty() ? "(none: the traits are enough)" : Seen.cut(rules.strip(), MOST_RULES));
            }
        }
        return b + (found.size() > WHOLE ? "\n\n(read_cards gives the scripts of the others.)" : "");
    }

    private static Predicate<Ir.CardProgram> type(String type) {
        if (type.isEmpty()) {
            return p -> true;
        }
        String t = type.toUpperCase(Locale.ROOT).replace(' ', '_');
        for (CardType c : CardType.values()) {
            if (c.name().equals(t)) {
                return p -> p.traits().types().contains(c);
            }
        }
        throw new IllegalArgumentException("there is no type \"" + Seen.cut(type, 40) + "\"");
    }

    private static String title(Ir.CardProgram p) {
        return p.name() + " (" + p.traits().types().stream().map(t -> t.name().toLowerCase(Locale.ROOT).replace('_', ' ')).collect(Collectors.joining("/")) + ")";
    }

    private String readCards(List<String> names) {
        if (names.isEmpty()) {
            throw new IllegalArgumentException("name the cards");
        }
        host.step("Reads " + brief(String.join(", ", names), 120));
        StringBuilder b = new StringBuilder();
        for (String n : names.stream().limit(READ).toList()) {
            String plain = n.replaceAll("\\s*\\((?!ADV|G\\d)[^)]*\\)$", "");
            Ir.CardProgram p = Stream.of(false, true).flatMap(c -> registry.names().find(plain, null, c).stream()).filter(x -> !hidden.contains(x.id())).findFirst().orElse(null);
            b.append(b.isEmpty() ? "" : "\n\n").append(p == null ? "There is no card \"" + Seen.cut(n, 60) + "\"." : help.own(help.script(p), p.id(), p.name()).strip());
        }
        return b + (names.size() > READ ? "\n\n(Only " + READ + " at a time.)" : "");
    }

    private String findWords(List<String> queries) {
        if (queries.isEmpty()) {
            throw new IllegalArgumentException("say what you look for");
        }
        host.step("Looks up " + brief(String.join(", ", queries), 120));
        StringBuilder b = new StringBuilder();
        for (String q : queries.stream().limit(ASKED).toList()) {
            String asked = q.replaceAll("\\(.*", "").replaceFirst("^#", "").strip();
            List<Word> exact = help.named(asked.replace(' ', '_'));
            List<Word> found = new ArrayList<>(exact);
            Stream.concat(help.find(asked.replace('_', ' ')).stream().limit(WORDS / 2), help.near(asked.replace('_', ' ')).stream()).filter(x -> !found.contains(x)).forEach(found::add);
            b.append(b.isEmpty() ? "" : "\n\n").append("## ").append(Seen.cut(q, 60));
            if (found.isEmpty()) {
                b.append("\nNo word is called or explained so. The language may not have it: try other words, or find_cards with the sentence.");
            }
            found.stream().limit(exact.isEmpty() ? WORDS : exact.size() + WORDS / 2).forEach(w -> b.append('\n').append(line(w)));
        }
        return b.toString();
    }

    private String line(Word w) {
        String cards = help.cards(w.name()).stream().filter(p -> !hidden.contains(p.id())).limit(3).map(Ir.CardProgram::name).collect(Collectors.joining("; "));
        return "- `" + w.sign() + "` (" + w.kind().label() + ")" + (w.doc().isEmpty() ? "" : ": " + w.doc()) + w.values(false).stream().map(v -> " " + v + ".").collect(Collectors.joining()) + (cards.isEmpty() ? " Used by no official card." : " Used by: " + cards + ".");
    }

    // ---- writing ----------------------------------------------------------------------------------------------------

    /** The script under the card's own number and name, and without what only official cards have. */
    private String own(String script) {
        String s = script.strip().replaceFirst("^```\\w*\\R", "").replaceFirst("\\R```$", "").replace("\r", "");
        if (s.isEmpty()) {
            throw new IllegalArgumentException("there is no script");
        }
        if (s.length() > SCRIPT) {
            throw new IllegalArgumentException("the script is longer than " + SCRIPT + " characters");
        }
        return help.own(s, number, name).strip() + "\n";
    }

    private String tryScript(String script) {
        String s = own(script);
        CardScripts.Result r = CardScripts.compileCustom(number, s, crypt);
        if (!r.ok()) {
            host.step("Tries a script: " + count(r.errors().size(), "error"));
            return "It does NOT compile.\n" + messages(r.diagnostics(), s);
        }
        CardCheck.Report t = test(s, r);
        host.step("Tries a script: it compiles" + (t == null ? "" : t.passed() ? " and works at the test table" : ", and not all of it was seen at work"));
        return "It compiles." + (r.diagnostics().isEmpty() ? "" : " Warnings:\n" + messages(r.diagnostics(), s)) + "\n" + table(t, r.scripts().cards().getFirst().traits().crypt());
    }

    /** What the test table makes of it, null when its time is used up. */
    private CardCheck.Report test(String script, CardScripts.Result compiled) {
        CardCheck.Report known = tested.get(script);
        if (known != null || table <= 0) {
            return known;
        }
        long from = System.nanoTime();
        CardCheck.Report r = tries.check(compiled.scripts().cards().getFirst(), table);
        table -= (System.nanoTime() - from) / 1_000_000;
        tested.put(script, r);
        return r;
    }

    /** For the steps that people read. */
    private static String brief(String text, int most) {
        String t = text.replaceAll("\\s+", " ");
        return t.length() <= most ? t : t.substring(0, most).strip() + "\u2026";
    }

    private static String count(int n, String what) {
        return n + " " + what + (n == 1 ? "" : "s");
    }

    /** The compiler's messages, each with its line. */
    static String messages(List<Diagnostic> of, String script) {
        List<String> lines = script.lines().toList();
        String all = of.stream().limit(MESSAGES).map(d -> {
            int n = d.pos().line();
            String line = n >= 1 && n <= lines.size() ? lines.get(n - 1).strip() : "";
            return "- line " + n + (d.isError() ? "" : " (warning)") + ": " + d.message() + (line.isEmpty() ? "" : "\n    " + Seen.cut(line, 160));
        }).collect(Collectors.joining("\n"));
        return all + (of.size() > MESSAGES ? "\n(and " + (of.size() - MESSAGES) + " more)" : "");
    }

    /** What the test table found, for a model. */
    static String table(CardCheck.Report r, boolean crypt) {
        if (r == null) {
            return "The test table has no time left for this request: compare the script with the text yourself.";
        }
        StringBuilder b = new StringBuilder("THE TEST TABLE: ");
        b.append(r.stopped() != null ? "the card stopped the game: " + r.stopped() : r.cut() ? "the test took too long and was cut off." : r.passed() ? "every part was used and did something."
                : !r.offered() && !crypt ? "the card could not be used." : "not every part was seen at work.");
        r.missing().forEach(m -> b.append("\n! ").append(m));
        for (CardCheck.Use u : r.uses()) {
            b.append("\n- ").append(u.what()).append(", ").append(u.when()).append(u.by() == null ? "" : ", with " + u.by()).append(": ")
                    .append(u.changes().isEmpty() ? "nothing came of it" : Seen.cut(String.join("; ", u.changes()), 500));
            if (!u.log().isEmpty()) {
                b.append("\n    log: ").append(Seen.cut(String.join(" / ", u.log()), 600));
            }
        }
        if (!r.always().isEmpty()) {
            b.append("\n- as long as it is in play: ").append(Seen.cut(String.join("; ", r.always()), 600));
        }
        return b.append("\nCompare this with the card's text: the table sees what happened, not whether it is what the text says, and a trigger (on ...) that never went off is not named.").toString();
    }

    private String handOver(JsonNode in) {
        String s = own(in.path("script").asText(""));
        String summary = text(in, "summary");
        if (summary.isEmpty()) {
            throw new IllegalArgumentException("the summary for the person is missing");
        }
        CardScripts.Result r = CardScripts.compileCustom(number, s, crypt);
        if (!r.ok()) {
            return "Not handed over: it does NOT compile.\n" + messages(r.diagnostics(), s);
        }
        boolean seen = tested.containsKey(s);
        CardCheck.Report t = test(s, r);
        if (!seen && t != null && !t.passed() && calls < MOST) {
            return "Not handed over yet, as you haven't seen what the test table makes of this one. Hand the same script over again if it is right.\n"
                    + table(t, r.scripts().cards().getFirst().traits().crypt());
        }
        handedIn = true;
        host.handOver(new Handed(s, Seen.cut(summary, 2_000), DeckTools.strings(in.path("missing")).stream().filter(m -> !m.isBlank()).limit(10).map(m -> Seen.cut(m, 400)).toList(),
                r.diagnostics(), t));
        return "It is handed over. End your message now, without another tool call and without more words.";
    }
}
