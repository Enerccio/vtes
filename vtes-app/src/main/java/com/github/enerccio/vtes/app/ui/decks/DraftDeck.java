package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.tabs.Tab;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/** The deck of a draft: the editor of decks with the drafted cards in place of all cards, and the rules of limited play. Every change is kept. */
class DraftDeck extends VerticalLayout implements CardFinder.Host {

    private final Drafts drafts;
    private final DeckService decks;
    private final Map<Integer, Integer> pool;
    private final CardFinder finder;
    private final CardPanel card = new CardPanel();
    private final DeckTabs tabs = new DeckTabs();
    private final Tab cardTab = tabs.add("Card", card, null);
    private final Parts parts = new Parts(this);
    private final Div problems = new Div();
    private final Div cards = new Div();
    private final Deque<Deck> past = new ArrayDeque<>();
    private final Button undo = new Button("Undo", VaadinIcon.ARROW_BACKWARD.create(), e -> undo());
    private final Button suggest = new Button("Suggest a deck", VaadinIcon.LIGHTBULB.create(), e -> suggest());
    private final Button play = new Button("Play", VaadinIcon.PLAY_CIRCLE.create());
    private final Button ready = new Button("My deck is ready", VaadinIcon.CHECK.create(), e -> ready());
    private final Button empty = new Button("Take all out", e -> keep(List.of(), List.of()));
    private Seen seen;

    /** @param games shows where its games are begun */
    DraftDeck(Drafts drafts, DeckService decks, Seen seen, Runnable games) {
        this.drafts = drafts;
        this.decks = decks;
        this.seen = seen;
        this.pool = counts(seen.pool());
        card.pictures(seen.pictures());
        setSizeFull();
        setPadding(false);
        addClassNames("page-fill", "draft-deck");
        problems.addClassName("deck-problems");
        cards.addClassName("deck-cards");
        cards.setSizeFull();
        AnalysisPanel analysis = new AnalysisPanel(this);
        tabs.add("Analysis", analysis, analysis::show);
        List<Ir.CardProgram> all = pool.keySet().stream().map(seen.registry()::get).toList();
        finder = new CardFinder(new CardSearch(new CardRegistry(new Ir.ScriptSet(all, ""))), "In the deck", p -> count(p.id()), this);
        finder.column("Taken", p -> String.valueOf(pool.get(p.id())));
        finder.condition("Not in the deck yet", p -> count(p.id()) < pool.get(p.id()));

        ready.addThemeVariants(ButtonVariant.PRIMARY);
        ready.setTooltipText("The games begin when everybody\u2019s is; until the first one you can still change it");
        play.addThemeVariants(ButtonVariant.PRIMARY);
        play.addClickListener(e -> games.run());
        suggest.setTooltipText("The deck a bot would build of your cards; you can change it afterwards");
        empty.addThemeVariants(ButtonVariant.TERTIARY);
        Button save = new Button("Save to my decks", VaadinIcon.PLUS.create(), e -> save());
        save.setTooltipText("A copy of it as one of your ordinary decks");
        HorizontalLayout buttons = new HorizontalLayout(ready, play, suggest, undo, empty, save);
        buttons.addClassNames("deck-buttons", "deck-actions");
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        parts.part(Parts.Part.FIND, "Your cards", finder);
        SplitLayout right = new SplitLayout(parts.part(Parts.Part.DECK, "Deck", cards), parts.part(Parts.Part.BESIDE, "Card, analysis", tabs));
        right.setSizeFull();
        right.setSplitterPosition(55);
        SplitLayout split = new SplitLayout(finder, right);
        split.setSizeFull();
        split.setSplitterPosition(38);
        parts.show(seen.deck().crypt().isEmpty() ? Parts.Part.FIND : Parts.Part.DECK);
        add(parts, buttons, problems, split);
        expand(split);
        fill();
    }

    /** What was changed elsewhere: another tab, somebody else who is ready, a game that began. */
    void show(Seen s) {
        boolean same = s.deck().equals(seen.deck()) && s.people().equals(seen.people()) && s.ready() == seen.ready() && s.fixed() == seen.fixed();
        if (!s.deck().equals(seen.deck())) {
            past.clear();
        }
        seen = s;
        if (!same) {
            fill();
        }
    }

    private void ready() {
        DraftsView.run("changed", () -> seen = drafts.ready(seen.uuid(), true));
        fill();
    }

    private static Map<Integer, Integer> counts(List<Integer> cards) {
        Map<Integer, Integer> out = new java.util.TreeMap<>();
        cards.forEach(c -> out.merge(c, 1, Integer::sum));
        return out;
    }

    private int count(int card) {
        return Collections.frequency(seen.deck().crypt(), card) + Collections.frequency(seen.deck().library(), card);
    }

    private void fill() {
        Deck deck = seen.deck();
        LimitedRules r = seen.rules();
        problems.removeAll();
        seen.problems().forEach(p -> {
            Div d = new Div(p);
            d.addClassName("deck-problem");
            problems.add(d);
        });
        if (seen.problems().isEmpty()) {
            Span legal = new Span(seen.people().isEmpty() ? "Ready to be played" : seen.fixed() ? "The games have begun: the decks stay as they are until everybody\u2019s picks are shown"
                    : !seen.ready() ? seen.open() ? "The others play against your deck as it was until you say that it is ready again" : "It can be played: say when it is ready"
                    : seen.waited().isEmpty() ? "Everybody\u2019s deck is ready" : "Your deck is ready. Not yet: " + String.join(", ", seen.waited()));
            legal.addClassName("deck-legal");
            problems.add(legal);
        }
        Span rules = new Span("At least " + r.crypt() + " crypt and " + r.library() + " library cards, " + LimitedRules.MOST_LIBRARY + " at most; any groups together"
                + (r.recursions() == 0 ? "" : "; " + (r.recursions() == 1 ? "1 recursion" : r.recursions() + " recursions")));
        rules.addClassName("deck-facts");
        problems.add(rules);
        cards.removeAll();
        if (deck.crypt().isEmpty() && deck.library().isEmpty()) {
            Div none = new Div("The deck is empty. Take cards from the list of what you drafted, or begin with the deck a bot would build of them.");
            none.addClassName("deck-owned");
            cards.add(none);
        }
        section("Crypt", DeckList.crypt(deck, seen.registry()));
        DeckList.library(deck, seen.registry()).forEach(this::section);
        boolean several = !seen.people().isEmpty();
        ready.setVisible(several && !seen.ready());
        ready.setEnabled(seen.problems().isEmpty());
        play.setVisible(!several || seen.ready());
        play.setEnabled(several ? seen.people().stream().noneMatch(Drafts.Person::waited) : seen.problems().isEmpty());
        undo.setEnabled(!past.isEmpty() && !seen.fixed());
        suggest.setEnabled(!seen.fixed());
        empty.setEnabled(!seen.fixed());
        tabs.show(deck, seen.registry());
        finder.refresh();
    }

    private void section(String title, Map<Ir.CardProgram, Integer> of) {
        if (of.isEmpty()) {
            return;
        }
        H3 h = new H3(title + " (" + of.values().stream().mapToInt(n -> n).sum() + ")");
        h.addClassName("deck-section");
        Div rows = new Div();
        rows.addClassName("deck-rows");
        of.forEach((p, n) -> {
            Div row = new Div(CardFinder.buttons(p, n, this), new Span(CardPanel.name(p)));
            row.addClassName("deck-row");
            if (p.traits().crypt()) {
                Span facts = new Span(DraftPool.facts(p));
                facts.addClassName("deck-facts");
                row.add(facts);
            }
            row.getElement().addEventListener("mouseenter", e -> card.show(p));
            row.getElement().addEventListener("click", e -> open(p)).setFilter("!event.target.closest('vaadin-button')");
            rows.add(row);
        });
        cards.add(h, rows);
    }

    @Override
    public void point(Ir.CardProgram p) {
        card.show(p);
    }

    @Override
    public void open(Ir.CardProgram p) {
        card.show(p);
        tabs.setSelectedTab(cardTab);
        parts.show(Parts.Part.BESIDE);
    }

    @Override
    public void change(Ir.CardProgram p, int by) {
        if (by > 0 && count(p.id()) >= pool.getOrDefault(p.id(), 0)) {
            Notification.show(pool.getOrDefault(p.id(), 0) == 1 ? "You took only one of it." : "All you took of it are in the deck.");
            return;
        }
        boolean crypt = p.traits().crypt();
        List<Integer> of = new java.util.ArrayList<>(crypt ? seen.deck().crypt() : seen.deck().library());
        if (by > 0) {
            of.add(p.id());
        } else {
            of.remove((Integer) p.id());
        }
        Collections.sort(of);
        keep(crypt ? of : seen.deck().crypt(), crypt ? seen.deck().library() : of);
    }

    private void keep(List<Integer> crypt, List<Integer> library) {
        Deck before = seen.deck();
        if (crypt.equals(before.crypt()) && library.equals(before.library())) {
            return;
        }
        DraftsView.run("changed", () -> {
            seen = drafts.deck(seen.uuid(), crypt, library);
            past.push(before);
        });
        fill();
    }

    private void undo() {
        Deck to = past.pop();
        DraftsView.run("changed", () -> seen = drafts.deck(seen.uuid(), to.crypt(), to.library()));
        fill();
    }

    private void suggest() {
        DraftsView.run("changed", () -> {
            Deck d = drafts.suggestion(seen.uuid());
            keep(d.crypt(), d.library());
            parts.show(Parts.Part.DECK);
            Notification.show("This is a bot\u2019s deck of your cards. \u201cUndo\u201d brings yours back.");
        });
    }

    private void save() {
        DraftsView.run("saved", () -> {
            var made = decks.create(seen.name(), null, "Drafted from " + seen.opened() + ".", Cards.of(seen.deck(), List.of()));
            Notification n = new Notification();
            Button go = new Button("Open it", e -> {
                n.close();
                DecksView.open(made.deck().getUuid());
            });
            go.addThemeVariants(ButtonVariant.TERTIARY);
            n.add(new Span("It is among your decks as \u201c" + made.deck().getName() + "\u201d. "), go);
            n.setDuration(8000);
            n.open();
        });
    }
}
