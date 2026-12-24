package com.github.enerccio.vtes.app.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.bots.llm.DeckTools;
import com.github.enerccio.vtes.bots.llm.DeckWords;
import com.github.enerccio.vtes.bots.llm.PlayerTools;
import com.github.enerccio.vtes.bots.llm.SearchTool;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.github.enerccio.vtes.bots.llm.PlayerTools.opt;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.req;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.tool;

/**
 * The tools of the assistant: all that a model may do for a person who looks at a deck. It reads that one deck as it is at the
 * moment of each call, reads and searches cards, counts, has the bots play within a budget of games, and proposes a change, which
 * only shows it. It reaches nothing else, whatever the text of a deck asks for; every call is made as the user, with their rights.
 */
final class AssistantTools implements Toolbox {

    private static final Logger log = LoggerFactory.getLogger(AssistantTools.class);

    /** What the work a model does with the tools is to do with what comes of them. */
    interface Host {

        /** The deck now, as the user sees it. @throws IllegalArgumentException when they don't see it any more */
        Seen deck() throws Exception;

        /** Makes the calling thread the user's until it is closed: a tool is called on any thread. */
        AutoCloseable asUser();

        boolean stopped();

        /** Ends the work of a model that calls tools without end. */
        void giveUp();

        /** Told in words what is being looked up. */
        void step(String what);

        /** A test is being played; null when it is over. */
        void testing(Trials.Job job);

        void tested(Talk.Tested tested) throws Exception;

        /** The games it may still have played. */
        int games();

        /** Shows a change to the person; its number. */
        int propose(Change change, String reason, List<String> problems) throws Exception;

        void report(String markdown);
    }

    private static final int MOST_TEXT = 16_000;
    private static final int MOST_CARDS = 10;
    private static final int MOST_CARD = 5_000;
    private static final int MOST_PROPOSALS = 3;
    /** Calls after the last one it was told of, before the work is given up. */
    private static final int STUBBORN = 6;
    private static final int LEAST_GAMES = 20;
    /** Clients give up on a call after a minute, so a longer test is waited for in several. */
    private static final int WAIT_SECONDS = 45;

    private static final PlayerTools.Arg IN = opt("in", "strings", "Cards that come in, each as \"2 Villein\"; crypt cards with their group, \"1 Anson (G2)\"");
    private static final PlayerTools.Arg OUT = opt("out", "strings", "Cards of the deck that go out, each as \"2 Villein\" or \"all Villein\"");
    private static final PlayerTools.Arg AGAINST = opt("against", "string", "Against which decks: precons (default), tournament, or own (the person's other decks)");

    private static final List<PlayerTools.Tool> SHARED = List.of(
            tool("read_deck", "The deck as it is now, with its legality and how its versions differ. The message has it already: only needed after a change, or for an older version.",
                    opt("version", "integer", "An older version by its number")),
            tool("read_cards", "The exact text of cards and how the game engine plays them, in the deck or not.",
                    req("names", "strings", "Card names, up to " + MOST_CARDS + "; crypt cards with their group when several share a name, \"Anson (G2)\""),
                    opt("rulings", "boolean", "Also their official rulings (default false)")),
            search(),
            tool("analysis", "The numbers of the deck, counted: capacities, types and costs, who in the crypt can play each card, each Discipline's cards against the vampires who have it, "
                    + "what the cards are for, and the chances for the first draw. With in and out: of the deck with that change.", IN, OUT),
            of(DeckTools.TOOLS, "who_can_play"),
            of(DeckTools.TOOLS, "draw_chances"),
            tool("suggestions", "What tournament-winning decks with a similar crypt play and this deck doesn't, what it has little of beside them, and which of its cards none of them plays. Hints, not proof.",
                    opt("free_only", "boolean", "Only cards the person has free in their collection (default false)")),
            tool("strategy_notes", "What has been written about how to play the deck: strategies and lessons other models kept for it. Not checked."),
            tool("test_deck", "Bots play games with the deck as it is against other decks: victory points, how its games end, its pool by round, the cards it drew and didn't play. Takes games from the budget.",
                    opt("games", "integer", "How many games, 100 to 1000 (default 200)"), AGAINST),
            tool("test_change", "Bots play the deck with and without a change at the same tables with the same luck, and the difference is measured. A pair of games takes two from the budget. The person sees the test running.",
                    IN, OUT, opt("pairs", "integer", "How many pairs of games, 50 to 1500 (default 200)"), AGAINST),
            tool("test_result", "Waits on for a test that was still being played when its tool answered."));

    private static final PlayerTools.Tool PROPOSE = tool("propose_change", "Shows the person a change of the deck with Apply and Discard. It does not change the deck. Call it once for each change you want them to decide on.",
            IN, OUT, req("reason", "string", "Why, in one or two sentences for the person, in their language; say whether it was tested"),
            opt("illegal_ok", "boolean", "The person was told that the change makes the deck illegal and wants exactly it all the same (default false)"));

    private static final PlayerTools.Tool SUBMIT = tool("submit_report", "Hands the finished review in and ends the work. It is checked first; what is wrong comes back to be corrected.",
            req("markdown", "string", "The whole report"));

    static final List<PlayerTools.Tool> TALK = with(PROPOSE);
    static final List<PlayerTools.Tool> REVIEW = with(SUBMIT);

    private static List<PlayerTools.Tool> with(PlayerTools.Tool last) {
        return Stream.concat(SHARED.stream(), Stream.of(last)).toList();
    }

    private static PlayerTools.Tool search() {
        List<PlayerTools.Arg> args = new ArrayList<>(SearchTool.ARGS);
        args.add(opt("owned_only", "boolean", "Only cards the person has a free copy of (default false)"));
        return tool("search_cards", "Finds cards that may be in a deck, by any filters together; one line each, in the order of their names. Say what you look for with filters, not in words of your own.",
                args.toArray(PlayerTools.Arg[]::new));
    }

    private static PlayerTools.Tool of(List<PlayerTools.Tool> tools, String name) {
        return tools.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    private final Host host;
    private final boolean review;
    private final String deckId;
    private final CardLibrary library;
    private final CustomCards customs;
    private final WinningDeckArchive archive;
    private final Trials trials;
    private final int most;

    private int calls;
    private int proposals;
    private final Map<String, Integer> asked = new HashMap<>();
    /** The cards at the last call: a change of the person's in between is told. */
    private Cards last;
    /** The cards the person may use, as of the last call. */
    private Known known;
    private Running running;
    /** The tests that found a change better. */
    private final List<Change> better = new ArrayList<>();
    private boolean handedIn;

    /** A test that was started and not told yet. */
    private record Running(Trials.Job job, Change change, String what, String before, String after) {
    }

    /**
     * @param review whether a report is to be handed in, instead of an answer in words
     * @param most   the calls it is allowed
     */
    AssistantTools(Host host, boolean review, String deckId, Seen told, CardLibrary library, CustomCards customs, WinningDeckArchive archive, Trials trials, int most) {
        this.host = host;
        this.review = review;
        this.deckId = deckId;
        this.last = told.cards();
        this.known = told.known();
        this.library = library;
        this.customs = customs;
        this.archive = archive;
        this.trials = trials;
        this.most = most;
    }

    @Override
    public List<PlayerTools.Tool> tools() {
        return review ? REVIEW : TALK;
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
        return !review;
    }

    @Override
    public int rounds() {
        return most + STUBBORN;
    }

    @Override
    public synchronized String call(String name, JsonNode in) {
        if (host.stopped()) {
            return "The person has stopped you. End your message now.";
        }
        if (handedIn) {
            return "The report is handed in. End your message now, without another tool call.";
        }
        if (++calls > most + STUBBORN) {
            host.giveUp();
            return "Too many calls: it is over.";
        }
        boolean ends = name.equals("propose_change") || name.equals("submit_report");
        if (calls > most && !ends) {
            return "You have used up your " + most + " calls. " + (review ? "Hand the report in now with submit_report, with what you know." : "Answer the person now, with what you know, and say what you did not check.");
        }
        String result;
        try (AutoCloseable _ = host.asUser()) {
            result = checked(name, in);
        } catch (IllegalArgumentException e) {
            result = "That didn't work: " + e.getMessage() + ".";
        } catch (Exception e) {
            log.error("The tool {} of the assistant failed", name, e);
            result = "The tool failed. Go on without it, and say so if it matters.";
        }
        result = Seen.cut(result, MOST_TEXT);
        log.debug("{} {} -> {}", name, in, result);
        return result;
    }

    private String checked(String name, JsonNode in) throws Exception {
        Seen deck = host.deck();
        known = deck.known();
        String changed = "";
        if (last != null && !last.equals(deck.cards())) {
            changed = "NOTE: the deck has changed since you last looked: " + String.join(", ", deck.cards().since(last, known)) + ". What follows is of the deck as it is now.\n\n";
        }
        last = deck.cards();
        if (!name.equals("test_result") && asked.merge(name + in + deck.cards().fingerprint(known.registry()), 1, Integer::sum) > 2) {
            return changed + "You have asked exactly this twice already, and the answer is the same. Go on with what you know.";
        }
        return changed + switch (name) {
            case "read_deck" -> readDeck(deck, in);
            case "read_cards" -> readCards(DeckTools.strings(in.has("names") ? in.path("names") : in.path("name")), in.path("rulings").asBoolean(false));
            case "search_cards" -> searchCards(deck, in);
            case "analysis" -> analysis(deck, in);
            case "who_can_play", "draw_chances" -> new DeckTools(known.registry(), deck.deck(), host::step).call(name, in);
            case "suggestions" -> suggestions(deck, in.path("free_only").asBoolean(false));
            case "strategy_notes" -> notes(deck);
            case "test_deck" -> test(deck, null, in, "games", 100, 1000);
            case "test_change" -> test(deck, change(deck, in), in, "pairs", 50, 1500);
            case "test_result" -> running == null ? "No test is being played." : await();
            case "propose_change" -> review ? unknown(name) : propose(deck, in);
            case "submit_report" -> review ? submit(in.path("markdown").asText("")) : unknown(name);
            default -> unknown(name);
        };
    }

    private String unknown(String name) {
        return "There is no tool " + Seen.cut(name, 60) + ". There are: " + String.join(", ", tools().stream().map(PlayerTools.Tool::name).toList()) + ".";
    }

    private Change change(Seen deck, JsonNode in) {
        return Change.read(DeckTools.strings(in.path("in")), DeckTools.strings(in.path("out")), deck.cards(), known.registry());
    }

    // ---- looking things up ------------------------------------------------------------------------------------------

    private String readDeck(Seen deck, JsonNode in) {
        int version = in.path("version").asInt(0);
        if (version == 0 || version == deck.number()) {
            host.step("Reads the deck");
            String history = deck.history();
            return deck.words() + (history.isEmpty() ? "" : "\n\n" + history);
        }
        host.step("Reads version " + version);
        StoredDeckVersion v = deck.versions().stream().filter(x -> x.getNumber() == version).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("there is no version " + version + " to be seen"));
        List<String> since = deck.cards().since(v.cards(), known);
        return "Version " + version + "\n" + DeckWords.list(v.cards().deck("", known.registry()), known.registry(), p -> "")
                + "\n\nWhat the deck now has different from it: " + (since.isEmpty() ? "nothing" : String.join(", ", since));
    }

    private String readCards(List<String> names, boolean rulings) {
        if (names.isEmpty()) {
            throw new IllegalArgumentException("give the names of the cards");
        }
        List<String> some = names.stream().distinct().limit(MOST_CARDS).toList();
        host.step("Reads " + Seen.cut(String.join(", ", some), 200));
        StringBuilder b = new StringBuilder();
        for (String n : some) {
            String text;
            try {
                text = Seen.cut(PlayerTools.whole(Change.card(n, last, known.registry()), rulings), MOST_CARD);
            } catch (IllegalArgumentException e) {
                text = n + ": " + e.getMessage() + ".";
            }
            if (b.length() + text.length() > MOST_TEXT - 400) {
                b.append("\n\nNot shown for want of room, ask for them again: ").append(String.join(", ", some.subList(some.indexOf(n), some.size())));
                break;
            }
            b.append(b.isEmpty() ? "" : "\n\n").append(text);
        }
        if (names.size() > MOST_CARDS) {
            b.append("\n\nOnly ").append(MOST_CARDS).append(" cards at a time: ask for the others.");
        }
        return b.toString();
    }

    private String searchCards(Seen deck, JsonNode in) {
        boolean owned = in.path("owned_only").asBoolean(false);
        if (owned && !deck.holdings().kept()) {
            throw new IllegalArgumentException("the person keeps no collection here, so nobody knows which cards they own");
        }
        List<String> asked = new ArrayList<>();
        in.properties().forEach(e -> {
            String value = e.getValue().isArray() ? String.join(" or ", DeckTools.strings(e.getValue())) : e.getValue().asText();
            if (!value.isBlank() && !e.getKey().equals("limit") && !value.equals("false") || e.getKey().equals("crypt")) {
                asked.add(e.getKey().replace('_', ' ') + (value.equals("true") ? "" : " " + (value.equals("false") ? "no" : value)));
            }
        });
        host.step("Searches the cards: " + Seen.cut(String.join(", ", asked), 200));
        return SearchTool.find(customs.search(known.registry()), in, p -> !owned || !CardRegistry.custom(p.id()) && deck.holdings().free(p.id()) > 0, p -> {
            int has = deck.cards().count(p.id());
            return String.join("; ", Stream.of(has == 0 ? "" : has + " in the deck", !deck.holdings().kept() || CardRegistry.custom(p.id()) ? "" : deck.holdings().owned().count(p.id()) + " owned, "
                    + deck.holdings().free(p.id()) + " free").filter(s -> !s.isEmpty()).toList());
        });
    }

    private String analysis(Seen deck, JsonNode in) {
        if (DeckTools.strings(in.path("in")).isEmpty() && DeckTools.strings(in.path("out")).isEmpty()) {
            host.step("Counts the deck");
            return DeckWords.analysis(DeckAnalysis.of(deck.deck(), known.registry()));
        }
        Change c = change(deck, in);
        host.step("Counts the deck with " + c.words(known));
        List<String> problems = c.problems(deck.cards(), known);
        return "THE DECK WITH " + c.words(known) + " (" + (problems.isEmpty() ? "legal" : "NOT LEGAL: " + String.join(" ", problems)) + ")\n\n"
                + DeckWords.analysis(DeckAnalysis.of(c.on(deck.cards(), known).deck("", known.registry()), known.registry()));
    }

    private String suggestions(Seen deck, boolean free) {
        if (free && !deck.holdings().kept()) {
            throw new IllegalArgumentException("the person keeps no collection here, so nobody knows which cards they own");
        }
        if (deck.cards().crypt().isEmpty()) {
            throw new IllegalArgumentException("the deck has no crypt cards yet, on which the suggestions depend");
        }
        host.step("Compares the deck with winning decks" + (free ? ", of the cards you have free" : ""));
        return DeckWords.suggestions(archive.advisor().suggest(deck.deck(), free ? deck.holdings()::free : null, known.registry()));
    }

    /** What the models keep about the deck. Of another user's deck nothing but what its page says: the rest is not theirs to give. */
    private String notes(Seen deck) {
        host.step("Reads the notes about the deck");
        if (deck.stored() != null && !deck.mine()) {
            return "The deck is another user's: only its description is known, which the message has.";
        }
        StringBuilder b = new StringBuilder();
        for (String kind : List.of("", PlatformModels.NOTES)) {
            DeckNotes n = library.notes(kind);
            if (n != null) {
                note(b, "A strategy that " + (kind.isEmpty() ? "Claude" : "a local model") + " worked out", n.plan(deck.playing()));
                note(b, "What " + (kind.isEmpty() ? "Claude" : "a local model") + " noted after playing it", n.lessons(deck.playing()));
            }
        }
        return b.isEmpty() ? "Nothing is written about how to play this deck." : "Written by models before, perhaps for other cards than the deck has now; not checked." + b;
    }

    private static void note(StringBuilder b, String title, String text) {
        if (text != null && !text.isBlank()) {
            b.append("\n\n").append(title).append(":\n").append(Seen.quoted(Seen.cut(text.strip(), 6_000)));
        }
    }

    // ---- the tests ----------------------------------------------------------------------------------------------------

    private String test(Seen deck, Change change, JsonNode in, String count, int least, int mostGames) throws Exception {
        if (running != null) {
            return "Another test is still being played: wait for it with test_result. One test goes at a time.";
        }
        int each = change == null ? 1 : 2;
        int left = host.games();
        if (left < LEAST_GAMES * each) {
            return "The budget of games is used up" + (review ? "" : " for this conversation; a new conversation has a new one, and the person can test on the page's Test tab")
                    + ". Don't guess what a test would say: say that it isn't measured.";
        }
        int games = Math.min(Math.clamp(in.path(count).asInt(200), least, mostGames), left / each);
        Trials.Field field = switch (in.path("against").asText("precons").toLowerCase(Locale.ROOT).strip()) {
            case "", "precons", "precon" -> Trials.Field.PRECONS;
            case "tournament" -> Trials.Field.TOURNAMENT;
            case "own" -> Trials.Field.OWN;
            default -> throw new IllegalArgumentException("\"against\" is precons, tournament or own");
        };
        Cards after = change == null ? null : change.on(deck.cards(), known);
        String what = change == null ? "the deck as it is" : change.words(known);
        Trials.Job job = trials.start(new Trials.Request(deckId, deck.older() ? deck.number() : null, null, after, Set.of(field), games, DeckTrial.Bot.RULES));
        host.step("Tests " + what + ": " + games + (change == null ? " games" : " pairs of games") + " against " + field.label().toLowerCase(Locale.ROOT));
        running = new Running(job, change, what, deck.cards().fingerprint(known.registry()), after == null ? null : after.fingerprint(known.registry()));
        host.testing(job);
        return await();
    }

    /** Waits for the running test, for as long as a client waits for a tool. */
    private String await() throws Exception {
        Running r = running;
        try {
            r.job().over().get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return "The test is still being played: " + r.job().finished() + " of " + r.job().stored().getGames() + " done. Call test_result to wait on.";
        }
        return told(r);
    }

    private String told(Running r) throws Exception {
        running = null;
        host.testing(null);
        TrialReport report = r.job().report();
        int played = report.games() * (r.change() == null ? 1 : 2);
        if (played == 0) {
            return "The test was stopped before a game was finished: nothing is known.";
        }
        TrialReport.Verdict verdict = r.change() == null ? null : report.difference().verdict();
        if (verdict == TrialReport.Verdict.BETTER) {
            better.add(r.change());
        }
        host.tested(new Talk.Tested(0, r.what(), r.change(), played, verdict, r.change() == null
                ? String.format(Locale.ROOT, "%.2f victory points a game (± %.2f), an average seat %.2f", report.tested().vp().value(), report.tested().vp().margin(), report.tested().averageVp())
                : DeckWords.difference(report.difference()) + " victory points a game, " + words(verdict), r.before(), r.after()));
        return (r.job().stopping() ? "The person stopped the test early.\n" : "") + (r.change() == null ? "THE DECK AS IT IS: " + DeckWords.test(report, known.registry())
                : "THE CHANGE " + r.what() + ": " + DeckWords.change(report)) + "\nGames left in the budget: " + host.games() + ".";
    }

    static String words(TrialReport.Verdict v) {
        return switch (v) {
            case SAME -> "no difference";
            case BETTER -> "BETTER";
            case WORSE -> "WORSE";
            case TOO_SMALL -> "NOT SHOWN: no more than chance makes";
            case TOO_FEW -> "too few games to tell";
        };
    }

    /** Ends a test nobody waits for any more; what it found until then is kept. */
    void end() {
        Running r;
        synchronized (this) {
            r = running;
        }
        if (r == null) {
            return;
        }
        r.job().stop();
        try (AutoCloseable _ = host.asUser()) {
            r.job().over().get(20, TimeUnit.SECONDS);
            synchronized (this) {
                if (running == r) {
                    told(r);
                }
            }
        } catch (Exception e) {
            log.warn("What an unfinished test of the assistant found is lost: {}", e.toString());
        }
    }

    // ---- what comes of it -----------------------------------------------------------------------------------------------

    private String propose(Seen deck, JsonNode in) throws Exception {
        if (!deck.mine()) {
            return "Not shown: the deck is not the person's own, so it can't be changed. Tell them your idea in words; with \"Copy to my decks\" on the page they get one they can change.";
        }
        if (deck.older()) {
            return "Not shown: the person looks at version " + deck.number() + ", an older one, which can't be changed. Tell them your idea in words; they would have to restore the version first.";
        }
        if (proposals >= MOST_PROPOSALS) {
            return "Not shown: you have proposed " + proposals + " changes for this question already. Let the person decide on them.";
        }
        String reason = in.path("reason").asText("").strip();
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("say why, in \"reason\"");
        }
        Change c = change(deck, in);
        List<String> before = new Change(Map.of(), Map.of()).problems(deck.cards(), known).stream().map(AssistantTools::kind).toList();
        List<String> problems = new ArrayList<>(c.problems(deck.cards(), known));
        List<String> worse = problems.stream().filter(p -> !before.contains(kind(p))).toList();
        if (!worse.isEmpty() && !in.path("illegal_ok").asBoolean(false)) {
            return "Not shown: with this change the deck would be ILLEGAL. " + String.join(" ", worse) + " Propose a change that leaves the deck legal, or tell the person why it can't be done.";
        }
        DeckAnalysis after = DeckAnalysis.of(c.on(deck.cards(), known).deck("", known.registry()), known.registry());
        after.cards(DeckAnalysis.Who.NOBODY).stream().filter(p -> c.in().containsKey(p.card().id())).forEach(p -> problems.add("Nobody in the crypt can play " + p.card().name() + "."));
        if (deck.holdings().kept()) {
            c.in().keySet().forEach(id -> {
                int needs = deck.cards().count(id) + c.in().get(id);
                if (needs > deck.holdings().free(id)) {
                    problems.add("You have " + (deck.holdings().free(id) == 0 ? "no" : "only " + deck.holdings().free(id)) + " free " + DeckWords.name(known.registry().get(id)) + ", the deck would need " + needs + ".");
                }
            });
        }
        host.step("Proposes " + c.words(known));
        int number = host.propose(c, Seen.cut(reason, 600), problems);
        proposals++;
        return "Shown to the person as change " + number + ": " + c.words(known) + ". The deck is not changed until they apply it; you will learn that with their next question."
                + (problems.isEmpty() ? " The deck would be legal." : " Beside it stands: " + String.join(" ", problems));
    }

    /** What is wrong, without the numbers: a library of 50 cards is no other problem than one of 48. */
    private static String kind(String problem) {
        return problem.replaceAll("\\d+( cards?)?", "#");
    }

    private static final List<String> PARTS = List.of("Summary", "Legality", "What it does", "Numbers", "Strengths", "Weaknesses", "Tested changes", "Recommendation", "Not measured");
    private static final Pattern STEP = Pattern.compile("^\\s*(?:[-*]\\s+)?[`*]*([+\u2212\u2013-])\\s?(\\d{1,2})\\s*x?\\s+(.+)$");
    private static final int LEAST_REPORT = 1_000;
    private static final int MOST_REPORT = 14_000;

    private String submit(String markdown) {
        String text = markdown.strip();
        List<String> wrong = new ArrayList<>();
        for (String part : PARTS) {
            if (!Pattern.compile("(?im)^##\\s+" + Pattern.quote(part) + "\\s*$").matcher(text).find()) {
                wrong.add("The heading \"## " + part + "\" is missing.");
            }
        }
        if (text.length() < LEAST_REPORT || text.length() > MOST_REPORT) {
            wrong.add("It has " + text.length() + " characters; it should have about 4000 to 7000.");
        }
        for (String line : part(text, "Recommendation").lines().toList()) {
            Matcher m = STEP.matcher(line);
            if (m.matches()) {
                Integer card = named(m.group(3));
                boolean in = m.group(1).equals("+");
                if (card == null) {
                    wrong.add("\"" + line.strip() + "\" names no card.");
                } else if (better.stream().noneMatch(c -> (in ? c.in() : c.out()).containsKey(card))) {
                    wrong.add("\"" + line.strip() + "\" is recommended, but no test of a change with it said BETTER. Only measured changes go there; anything else is an idea, in words and marked as not measured.");
                }
            }
        }
        if (!wrong.isEmpty()) {
            host.step("The report goes back to be corrected");
            return "Not taken yet. Correct this and hand it in again, whole:\n- " + String.join("\n- ", wrong);
        }
        host.step("Hands the report in");
        host.report(text);
        handedIn = true;
        return "Taken. End your message now, without another tool call.";
    }

    /** The card a line begins with; what follows its name is the writer's. */
    private Integer named(String text) {
        String t = text.replaceAll("[`*]", "").strip();
        for (int end = t.length(); end > 0; end = Math.max(Math.max(t.lastIndexOf(' ', end - 1), t.lastIndexOf(',', end - 1)), t.lastIndexOf(':', end - 1))) {
            try {
                return Change.card(t.substring(0, end).strip(), last, known.registry()).id();
            } catch (IllegalArgumentException e) {
                // a shorter beginning may be a name
            }
        }
        return null;
    }

    private static String part(String text, String heading) {
        Matcher m = Pattern.compile("(?ims)^##\\s+" + Pattern.quote(heading) + "\\s*$(.*?)(?=^##\\s|\\z)").matcher(text);
        return m.find() ? m.group(1) : "";
    }
}
