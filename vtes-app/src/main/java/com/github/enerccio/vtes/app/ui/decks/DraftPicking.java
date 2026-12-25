package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Neighbour;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyDownEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The pack in front of the user, what they have, and the card pointed at. A click chooses a card, "Take" or a double click takes it. Whatever is here the browser is told, so it is given
 * no more than what the user may know ({@link Seen}).
 */
class DraftPicking extends VerticalLayout implements CardFinder.Host {

    private final Drafts drafts;
    private final Consumer<Seen> next;
    private final Span at = new Span();
    private final Span clock = new Span();
    private final Div pod = new Div();
    private final DraftPeople people;
    private final Span wait = new Span();
    private final Div tiles = new Div();
    private final Span chosenName = new Span();
    private final Button look = new Button("Look", VaadinIcon.EYE.create(), e -> large());
    private final Button take = new Button("Take", VaadinIcon.CHECK.create(), e -> take());
    private final DraftPool pool = new DraftPool(this);
    private final CardPanel card = new CardPanel();
    private final Parts parts = new Parts(this);
    private Seen seen;
    private Ir.CardProgram chosen;
    private Div chosenTile;

    /**
     * @param next   told what there is after a pick
     * @param delete asks whether the draft is to go
     */
    DraftPicking(Drafts drafts, Seen first, Consumer<Seen> next, Runnable delete) {
        this.drafts = drafts;
        this.next = next;
        this.people = new DraftPeople(drafts);
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        addClassNames("page-fill", "draft-picking");
        H2 title = new H2(first.name());
        title.addClassName("deck-name");
        at.addClassName("draft-at");
        clock.addClassName("draft-clock");
        clock.getElement().setAttribute("role", "timer");
        clock.setTitle("The time for this pick");
        Anchor all = new Anchor("drafts", "All drafts");
        all.getElement().setAttribute("router-link", true);
        Button away = new Button(VaadinIcon.TRASH.create(), e -> delete.run());
        away.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        away.setAriaLabel("Delete the draft");
        away.setTooltipText("Delete the draft");
        away.setVisible(first.host());
        HorizontalLayout head = new HorizontalLayout(title, at, clock, all, away);
        head.setWrap(true);
        head.setSpacing("var(--lumo-space-m)");
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        pod.addClassName("draft-pod");
        tiles.addClassNames("card-tiles", "draft-tiles");
        take.addThemeVariants(ButtonVariant.PRIMARY);
        chosenName.addClassName("draft-chosen");
        Div bar = new Div(chosenName, look, take);
        bar.addClassName("draft-bar");
        wait.addClassName("draft-wait");
        Div pack = new Div(wait, tiles, bar);
        pack.addClassName("draft-pack");
        parts.part(Parts.Part.FIND, "Pack", pack);
        SplitLayout right = new SplitLayout(parts.part(Parts.Part.DECK, "Your cards", pool), parts.part(Parts.Part.BESIDE, "Card", card));
        right.setSizeFull();
        right.setSplitterPosition(46);
        SplitLayout split = new SplitLayout(pack, right);
        split.setSizeFull();
        split.setSplitterPosition(54);
        parts.show(Parts.Part.FIND);
        add(head, people, pod, parts, split);
        expand(split);
        show(first);
    }

    int picked() {
        return seen.picks().size();
    }

    void show(Seen s) {
        boolean same = seen != null && seen.picks().size() == s.picks().size() && seen.pack().equals(s.pack());
        seen = s;
        people.show(s);
        card.pictures(s.pictures());
        at.setText("Booster " + s.booster() + " of " + s.boosters() + " \u00b7 card " + Math.min(s.picks().size() + 1, s.cards()) + " of " + s.cards());
        clock.setVisible(s.millis() >= 0);
        if (s.millis() >= 0) {
            clock.getElement().executeJs("clearInterval(this.ticks); const end = Date.now() + $0;"
                    + "const tick = () => { const s = Math.max(0, Math.ceil((end - Date.now()) / 1000)); this.textContent = s + ' s'; this.classList.toggle('draft-late', s <= 10); };"
                    + "tick(); this.ticks = setInterval(() => this.isConnected ? tick() : clearInterval(this.ticks), 250);", (double) s.millis());
        }
        pod(s);
        wait.setVisible(s.pack().isEmpty());
        String whom = s.waited().isEmpty() ? "" : " Now " + String.join(", ", s.waited()) + (s.waited().size() == 1 ? " picks." : " pick.");
        wait.setText(s.picks().size() == s.cards() ? "You have all your cards. You build your deck of them when everybody is done." + whom : "The next pack has not come yet." + whom);
        if (same) {
            return; // what is chosen stays chosen
        }
        tiles.removeAll();
        chosen = null;
        chosenTile = null;
        List<Integer> pack = new ArrayList<>(s.pack());
        pack.sort(Comparator.comparing((Integer c) -> !s.registry().get(c).traits().crypt()).thenComparing(c -> CardNames.key(s.registry().get(c).name())));
        for (int id : pack) {
            Ir.CardProgram p = s.registry().get(id);
            Div tile = tile(p);
            tiles.add(tile);
            if (id == s.chosen() && chosen == null) {
                mark(p, tile);
            }
        }
        if (chosen == null) {
            mark(null, null);
        }
        pool.show(s.picks(), s.registry());
    }

    /** Who sits where, how many packs lie with each, and where they go. */
    private void pod(Seen s) {
        pod.removeAll();
        List<Neighbour> all = s.left() ? s.pod() : s.pod().reversed();
        int you = 0;
        while (!all.get(you).you()) {
            you++;
        }
        Span to = new Span("You pass " + (s.left() ? "left" : "right") + " to");
        pod.add(to);
        for (int i = 1; i < all.size(); i++) {
            Neighbour n = all.get((you + i) % all.size());
            Span one = new Span(n.name() + (n.packs() > 0 ? " (" + n.packs() + ")" : ""));
            one.addClassName(i == 1 ? "draft-next" : "draft-other");
            pod.add(one);
            Span arrow = new Span("\u2192");
            arrow.getElement().setAttribute("aria-hidden", "true");
            arrow.addClassName("draft-other");
            pod.add(arrow);
        }
        Span self = new Span("you");
        self.addClassName("draft-other");
        pod.add(self);
        Span waiting = new Span(s.waiting() == 0 ? "No pack waits behind this one" : s.waiting() == 1 ? "1 pack waits behind this one" : s.waiting() + " packs wait behind this one");
        waiting.addClassName("draft-waiting");
        waiting.setVisible(!s.pack().isEmpty());
        pod.add(waiting);
    }

    private Div tile(Ir.CardProgram p) {
        Image image = CardPanel.image(p, seen.pictures());
        image.getElement().executeJs("this.addEventListener('error', () => { this.style.visibility = 'hidden'; })");
        Div frame = new Div(image);
        frame.addClassName("tile-picture");
        Span name = new Span(CardPanel.name(p));
        name.addClassName("tile-name");
        Div d = new Div(frame, name);
        d.addClassNames("card-tile", "draft-tile");
        d.getElement().setAttribute("role", "button").setAttribute("tabindex", "0").setAttribute("aria-label", CardPanel.name(p));
        d.getElement().addEventListener("mouseenter", e -> point(p));
        d.addClickListener(e -> mark(p, d));
        d.getElement().addEventListener("dblclick", e -> {
            mark(p, d);
            take();
        });
        ComponentUtil.addListener(d, KeyDownEvent.class, e -> {
            if (e.getKey().equals(Key.ENTER)) {
                if (d == chosenTile) {
                    take();
                } else {
                    mark(p, d);
                }
            }
        });
        return d;
    }

    private void mark(Ir.CardProgram p, Div tile) {
        if (chosenTile != null) {
            chosenTile.removeClassName("draft-marked");
        }
        chosen = p;
        chosenTile = tile;
        chosenName.setText(p == null ? seen.pack().isEmpty() ? "" : "Choose a card" : CardPanel.name(p));
        take.setEnabled(p != null);
        look.setEnabled(p != null);
        if (p != null) {
            tile.addClassName("draft-marked");
            card.show(p);
            DraftsView.run("carried on", () -> drafts.choose(seen.uuid(), p.id()));
        }
    }

    private void take() {
        if (chosen != null) {
            int card = chosen.id();
            DraftsView.run("carried on", () -> next.accept(drafts.pick(seen.uuid(), picked(), card)));
        }
    }

    /** The chosen card over the whole page, for a small window. */
    private void large() {
        CardPanel panel = new CardPanel();
        panel.pictures(seen.pictures());
        panel.show(chosen);
        Dialog d = new Dialog();
        d.setHeaderTitle(CardPanel.name(chosen));
        d.setWidth("min(28em, 96vw)");
        d.add(panel);
        Button ok = new Button("Take", VaadinIcon.CHECK.create(), e -> {
            d.close();
            take();
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Close", e -> d.close()), ok);
        d.open();
    }

    @Override
    public void point(Ir.CardProgram p) {
        card.show(p);
    }

    @Override
    public void open(Ir.CardProgram p) {
        card.show(p);
        parts.show(Parts.Part.BESIDE);
    }

    @Override
    public void change(Ir.CardProgram p, int by) {
        // nothing can be given back
    }
}
