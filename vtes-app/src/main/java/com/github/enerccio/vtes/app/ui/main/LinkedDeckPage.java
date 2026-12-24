package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.LinkService;
import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.bots.DeckAnalysis.Who;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** The page of a deck shown by a link ({@link LinkedDeckServlet}) as HTML. All that comes from the deck goes through {@link #text}. */
final class LinkedDeckPage {

    private static final String STYLE = """
            :root { color-scheme: light dark; --line: #8885; --less: light-dark(#555, #aaa); --bad: light-dark(#a11, #f88); --link: light-dark(#15c, #8bf); }
            body { font: 16px/1.5 system-ui, sans-serif; margin: 0 auto; padding: 1em; max-width: 64em; overflow-wrap: anywhere;
              background: light-dark(#fff, #1c2431); color: light-dark(#222, #e8ebf0); }
            h1 { margin: 0; line-height: 1.2; }
            h2 { font-size: 1.3em; margin: 1.5em 0 0; }
            h3 { font-size: 1em; margin: 1em 0 .2em; }
            p { margin: .4em 0; }
            a { color: var(--link); }
            ul { list-style: none; margin: 0; padding: 0; }
            li { break-inside: avoid; }
            table { border-collapse: collapse; }
            td, th { text-align: left; padding: .1em 1em .1em 0; border-bottom: 1px solid var(--line); vertical-align: top; overflow-wrap: normal; }
            th, .less { color: var(--less); font-weight: normal; }
            td + td, th + th { text-align: right; }
            button { font: inherit; padding: .3em 1em; }
            .count { display: inline-block; min-width: 2.2em; font-weight: 600; }
            .bad { color: var(--bad); }
            .about { white-space: pre-line; }
            .bar { display: flex; flex-wrap: wrap; gap: .5em 1.5em; align-items: center; margin: .8em 0; }
            .library { columns: 18em; column-gap: 2em; margin-top: 1em; }
            .library > :first-child { margin-top: 0; }
            .numbers { display: flex; flex-wrap: wrap; gap: 0 3em; }
            .images { display: flex; flex-wrap: wrap; gap: .5em; margin-top: .5em; }
            .images figure { margin: 0; width: 10em; }
            .images img { width: 100%; min-height: 4em; border-radius: .4em; }
            """;

    private final StringBuilder out = new StringBuilder();

    private LinkedDeckPage() {
    }

    /** The one answer to an address that shows no deck, whatever the reason. */
    static String none(String nonce) {
        LinkedDeckPage p = new LinkedDeckPage();
        p.head("No such deck", nonce);
        p.out.append("<h1>There is no such deck</h1>\n<p>Ask the person who gave you the link for a new one.</p>\n");
        return p.end();
    }

    /**
     * @param context the app's path on the server
     * @param login   of the user who looks at it, null for a visitor
     * @param key     what the form to copy the deck sends along, for a signed-in user
     */
    static String of(LinkService.Linked deck, String token, String context, String nonce, String login, String key) {
        LinkedDeckPage p = new LinkedDeckPage();
        p.head(deck.name(), nonce);
        p.deck(deck, text(context) + "/linked/" + text(token), text(context), login, key);
        return p.end();
    }

    private void head(String title, String nonce) {
        out.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n<title>").append(text(title)).append("</title>\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n<meta name=\"robots\" content=\"noindex, nofollow, noarchive\">\n")
                .append("<meta name=\"referrer\" content=\"no-referrer\">\n<style nonce=\"").append(nonce).append("\">\n").append(STYLE).append("</style>\n</head>\n<body>\n");
    }

    private String end() {
        return out.append("</body>\n</html>\n").toString();
    }

    private void deck(LinkService.Linked linked, String address, String context, String login, String key) {
        Cards cards = linked.cards();
        CardRegistry registry = linked.known().registry();
        Deck deck = cards.deck(linked.name(), registry);
        out.append("<h1>").append(text(linked.name())).append("</h1>\n");
        if (linked.author() != null) {
            line("by " + linked.author(), "less");
        }
        if (linked.about() != null && !linked.about().isBlank()) {
            line(linked.about().strip(), "about");
        }
        out.append("<div class=\"bar\"><a href=\"").append(address).append("/deck.txt\">Save as text</a>");
        if (login == null) {
            out.append("<span class=\"less\">To copy the deck, <a href=\"").append(context).append("/\">sign in</a> and open the link again.</span>");
        } else {
            out.append("<form method=\"post\" action=\"").append(address).append("/copy\"><input type=\"hidden\" name=\"key\" value=\"").append(text(key))
                    .append("\"><button>Copy to my decks</button></form><span class=\"less\">Signed in as ").append(text(login)).append("</span>");
        }
        out.append("</div>\n");
        List<DeckRules.Problem> rules = DeckRules.check(cards.whole(""), registry);
        rules.forEach(r -> line(r.text(), "bad"));
        List<Integer> hidden = cards.custom().stream().filter(n -> registry.find(n).isEmpty()).toList();
        if (rules.isEmpty() && cards.missing().isEmpty() && hidden.isEmpty()) {
            line(cards.custom().isEmpty() ? "Legal" : "It follows the rules for decks", null);
        }

        Map<CardSets.Official, Integer> unscripted = cards.unscripted(registry);
        Map<Ir.CardProgram, Integer> crypt = DeckList.crypt(deck, registry);
        section("Crypt", crypt, unscripted, CardSets.Official::crypt);
        out.append("<div class=\"library\">\n");
        Map<String, Map<Ir.CardProgram, Integer>> library = DeckList.library(deck, registry);
        for (String type : DeckList.types(cards.whole(""), registry)) {
            section(type, library.getOrDefault(type, Map.of()), unscripted, o -> o.type().equals(type));
        }
        out.append("</div>\n");
        if (!hidden.isEmpty()) {
            out.append("<h3>Custom cards that this link doesn't show</h3>\n<ul>\n");
            hidden.forEach(n -> row(cards.count(n), linked.known().name(n), null));
            out.append("</ul>\n");
        }
        if (!cards.missing().isEmpty()) {
            out.append("<h3>Not known to this app</h3>\n<ul>\n");
            cards.missing().forEach(m -> out.append("<li>").append(text(m)).append("</li>\n"));
            out.append("</ul>\n");
        }
        custom(cards, linked.known());
        if (!deck.crypt().isEmpty() || !deck.library().isEmpty()) {
            numbers(DeckAnalysis.of(deck, registry), cards.size() - deck.crypt().size() - deck.library().size());
        }
        if (login != null) {
            images(cards, linked.known(), context);
        }
    }

    private void section(String title, Map<Ir.CardProgram, Integer> of, Map<CardSets.Official, Integer> unscripted, Predicate<CardSets.Official> fit) {
        Map<CardSets.Official, Integer> others = new LinkedHashMap<>(unscripted);
        others.keySet().removeIf(fit.negate());
        int n = of.values().stream().mapToInt(x -> x).sum() + others.values().stream().mapToInt(x -> x).sum();
        if (n == 0) {
            return;
        }
        out.append("<h3>").append(text(title)).append(" (").append(n).append(")</h3>\n<ul>\n");
        of.forEach((p, copies) -> row(copies, name(p), !p.traits().crypt() ? null : (p.traits().capacity() != null ? p.traits().capacity() : p.traits().life())
                + "  " + DeckList.disciplines(p) + "  " + DeckList.clan(p) + ":" + p.traits().group()));
        others.forEach((o, copies) -> row(copies, o.name(), null));
        out.append("</ul>\n");
    }

    private void row(int copies, String name, String facts) {
        out.append("<li><span class=\"count\">").append(copies).append("x</span>").append(text(name));
        if (facts != null) {
            out.append(" <span class=\"less\">").append(text(facts)).append("</span>");
        }
        out.append("</li>\n");
    }

    /** What the shown custom cards say: nobody can look them up elsewhere. */
    private void custom(Cards cards, Known known) {
        List<Ir.CardProgram> shown = cards.custom().stream().flatMap(n -> known.registry().find(n).stream()).toList();
        if (shown.isEmpty()) {
            return;
        }
        out.append("<h2>Custom cards</h2>\n");
        for (Ir.CardProgram p : shown) {
            out.append("<h3>").append(text(name(p))).append("</h3>\n");
            line(p.traits().text(), "about");
        }
    }

    // ---- the numbers --------------------------------------------------------------------------------------------

    private void numbers(DeckAnalysis a, int uncounted) {
        out.append("<h2>Numbers</h2>\n");
        if (uncounted > 0) {
            line((uncounted == 1 ? "1 card is" : uncounted + " cards are") + " not counted here: this page doesn't know what " + (uncounted == 1 ? "it does." : "they do."), "less");
        }
        int size = a.crypt().size();
        if (size > 0) {
            line("Average capacity " + String.format(Locale.ROOT, "%.2f", a.crypt().average()) + "; four of the crypt cost " + (a.crypt().least() == a.crypt().most()
                    ? a.crypt().least() : a.crypt().least() + " to " + a.crypt().most()) + ".", null);
        }
        out.append("<div class=\"numbers\">\n");
        if (size > 0) {
            table("Capacity", "Vampires", "In the first 4, this or less");
            a.crypt().capacities().forEach((c, n) -> cells(String.valueOf(c), String.valueOf(n), percent(a.crypt().openingUpTo(c))));
            out.append("</table></div>\n");
        }
        List<DeckAnalysis.DisciplineUse> used = a.disciplines().stream().filter(d -> d.cards() > 0).toList();
        if (!used.isEmpty()) {
            table("Discipline", "Cards", "Vampires", "In the first 4");
            used.forEach(d -> cells(d.discipline().names().getLast(), String.valueOf(d.cards()), d.vampires() + " of " + size, percent(d.opening())));
            out.append("</table></div>\n");
        }
        if (a.library().size() > 0) {
            table("Type", "Cards", "Share", "In the first hand");
            a.library().types().forEach(t -> cells(t.type(), String.valueOf(t.cards()), percent(t.share()), percent(t.opening())));
            out.append("</table></div>\n");
        }
        out.append("</div>\n");
        if (size > 0 && a.library().size() > 0) {
            List<DeckAnalysis.Playable> nobody = a.cards(Who.NOBODY);
            if (!nobody.isEmpty()) {
                line("Nobody in the crypt can play: " + nobody.stream().map(p -> name(p.card()) + " (needs " + p.missing() + ")").collect(Collectors.joining(", ")) + ".", null);
            }
        }
    }

    private void table(String... heads) {
        out.append("<div><h3>").append(text(heads[0])).append("</h3><table><tr>");
        for (String h : heads) {
            out.append("<th>").append(text(h)).append("</th>");
        }
        out.append("</tr>\n");
    }

    private void cells(String... cells) {
        out.append("<tr>");
        for (String c : cells) {
            out.append("<td>").append(text(c)).append("</td>");
        }
        out.append("</tr>\n");
    }

    // ---- the pictures, for a signed-in user -----------------------------------------------------------------------

    /** Folded, and each loaded only when it comes into view. The custom cards have their text above. */
    private void images(Cards cards, Known known, String context) {
        out.append("<h2>Card images</h2>\n<details><summary>Show them</summary>\n<div class=\"images\">\n");
        cards.all().forEach((id, n) -> {
            if (!CardRegistry.custom(id)) {
                out.append("<figure><img loading=\"lazy\" src=\"").append(context).append("/card-image/").append(id).append(".jpg\" alt=\"").append(text(known.name(id)))
                        .append("\"><figcaption>").append(n).append("x</figcaption></figure>\n");
            }
        });
        out.append("</div>\n</details>\n");
    }

    // ---- the parts ------------------------------------------------------------------------------------------------

    private void line(String text, String style) {
        out.append(style == null ? "<p>" : "<p class=\"" + style + "\">").append(text(text)).append("</p>\n");
    }

    private static String name(Ir.CardProgram p) {
        return p.name() + (p.traits().advanced() ? " (ADV)" : "");
    }

    /** Whole percent; what is not certain is never written as 0% or 100%. */
    private static String percent(double p) {
        long n = Math.round(100 * p);
        return n == 0 && p > 0 ? "<1%" : n == 100 && p < 1 - 1e-12 ? ">99%" : n + "%";
    }

    /** Safe between tags and in a quoted attribute. */
    static String text(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : (s == null ? "" : s).toCharArray()) {
            switch (c) {
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '&' -> b.append("&amp;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }
}
