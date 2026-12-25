package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Player;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.drafts.Drafts.Taken;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** What everybody took and built, once that may be known; a card taken opens the pack it was taken from. */
class DraftOthers extends Div {

    private final Drafts drafts;
    private String shown;
    private Map<Integer, String> pictures = Map.of();

    DraftOthers(Drafts drafts) {
        this.drafts = drafts;
        addClassNames("draft-others", "tournament-page");
    }

    void show(Seen s) {
        boolean may = s.host() && s.people().stream().noneMatch(Drafts.Person::waited);
        String now = s.uuid() + s.open() + s.deck() + may + s.people().stream().map(Drafts.Person::name).toList();
        if (now.equals(shown)) {
            return;
        }
        shown = now;
        removeAll();
        if (!s.open()) {
            add(new Div("What the others took and built is shown when the first game or tournament of these decks is over"
                    + (s.people().isEmpty() ? "." : ", whoever plays it, or when the host shows it once all decks are ready.")));
            Button open = new Button("Show it now", VaadinIcon.EYE.create(), e -> DraftsView.run("opened", () -> {
                drafts.open(s.uuid());
                show(drafts.look(s.uuid()));
            }));
            open.setTooltipText(s.people().isEmpty() ? "You will know the decks you play against" : "To everybody in the draft");
            open.setVisible(may);
            add(open);
            return;
        }
        DraftsView.run("read", () -> {
            Drafts.Everybody all = drafts.everybody(s.uuid());
            List<List<Player>> pods = all.pods();
            pictures = all.pictures();
            Span about = new Span("Each passed to the next one below at first. Open a player; a card among their picks shows the pack it was taken from.");
            about.addClassName("deck-facts");
            add(about);
            for (int i = 0; i < pods.size(); i++) {
                if (pods.size() > 1) {
                    add(new H3("Table " + (i + 1)));
                }
                pods.get(i).forEach(p -> add(player(p, s.registry())));
            }
        });
    }

    private Details player(Player p, CardRegistry registry) {
        String clans = p.deck().crypt().stream().map(c -> DeckList.clan(registry.get(c))).collect(Collectors.groupingBy(c -> c, java.util.TreeMap::new, Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(3).map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
        Span name = new Span(p.name());
        name.addClassName(p.you() ? "tournament-you" : "test-player");
        Span facts = new Span(clans);
        facts.addClassName("deck-facts");
        Details d = new Details(new Span(name, facts));
        d.addOpenedChangeListener(e -> {
            if (e.isOpened() && d.getContent().findAny().isEmpty()) {
                d.add(cards(p, registry));
            }
        });
        return d;
    }

    private Div cards(Player p, CardRegistry registry) {
        Div crypt = list("Crypt", Map.of("", DeckList.crypt(p.deck(), registry)));
        Div library = list("Library", DeckList.library(p.deck(), registry));
        Div picks = new Div(new H3("Picks"));
        picks.addClassName("test-picks");
        List<Integer> left = new ArrayList<>(p.deck().crypt());
        left.addAll(p.deck().library());
        Div now = null;
        int booster = 0;
        for (Taken t : p.picks()) {
            if (t.booster() != booster) {
                booster = t.booster();
                now = new Div(new Span("Booster " + booster + ":"));
                picks.add(now);
            }
            Button b = new Button(CardPanel.name(registry.get(t.card())), e -> pack(t, registry));
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            b.addClassName("test-card");
            if (!left.remove((Integer) t.card())) {
                b.addClassName("test-out");
                b.setTooltipText("Not in the deck");
            }
            now.add(b);
        }
        Div all = new Div(crypt, library, picks);
        all.addClassName("test-deck");
        return all;
    }

    private static Div list(String title, Map<String, Map<Ir.CardProgram, Integer>> types) {
        Div all = new Div(new H3(title));
        all.addClassName("test-list");
        types.forEach((type, copies) -> {
            if (!type.isEmpty()) {
                Div head = new Div(type + " (" + copies.values().stream().mapToInt(n -> n).sum() + ")");
                head.addClassName("test-head");
                all.add(head);
            }
            copies.forEach((c, n) -> all.add(new Div(n + "x " + CardPanel.name(c))));
        });
        return all;
    }

    /** The pack a card was taken from. */
    private void pack(Taken t, CardRegistry registry) {
        Div tiles = new Div();
        tiles.addClassNames("card-tiles", "booster-tiles");
        for (int id : t.pack()) {
            Ir.CardProgram p = registry.get(id);
            Div frame = new Div(CardPanel.image(p, pictures));
            frame.addClassName("tile-picture");
            Span name = new Span(CardPanel.name(p));
            name.addClassName("tile-name");
            Div d = new Div(frame, name);
            d.addClassNames("card-tile", id == t.card() ? "draft-marked" : "draft-passed");
            tiles.add(d);
        }
        Dialog d = new Dialog();
        d.setHeaderTitle(CardPanel.name(registry.get(t.card())) + " was taken from " + (t.pack().size() == 1 ? "the last card" : "these " + t.pack().size()));
        d.setWidth("min(60em, 96vw)");
        d.add(tiles);
        d.getFooter().add(new Button("Close", e -> d.close()));
        d.open();
    }
}
