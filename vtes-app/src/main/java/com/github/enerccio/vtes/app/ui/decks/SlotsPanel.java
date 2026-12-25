package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.cards.CustomSetService.Rated;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.OfficialBoosters;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.From;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Kind;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** What a booster is made of: the size of a cube's, or the slots, as a form or, for who can't change them, in words. */
class SlotsPanel extends Div {

    private static final List<CardType> LIBRARY = Arrays.stream(CardType.values()).filter(t -> t != CardType.VAMPIRE && t != CardType.IMBUED).toList();

    /** What a slot can be filled from. */
    record Source(From from, String set, String label) {
    }

    /** @param custom the custom sets the user may use */
    static List<Source> sources(List<Rated> custom) {
        List<Source> out = new ArrayList<>();
        out.add(new Source(From.PRODUCT, null, "The cards of these boosters"));
        out.add(new Source(From.LIST, null, "A list of its own"));
        custom.forEach(s -> out.add(new Source(From.SET, s.uuid(), s.name() + (s.owner() == null ? " (your set)" : " (by " + s.owner() + ")"))));
        CardSets.all().reversed().forEach(s -> out.add(new Source(From.SET, s.code(), s.name() + (s.year().isEmpty() ? "" : " (" + s.year() + ")"))));
        return out;
    }

    /** Slots to begin with: those of the official set, else the usual ones for the rarities that the set has. */
    static List<Slot> slots(From from, String set, CardStock stock) {
        if (from == From.SET && OfficialBoosters.of(set) != null) {
            return OfficialBoosters.of(set).plan().slots();
        }
        Set<Rarity> there = from == From.PRODUCT ? Set.of(Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE)
                : stock.set(set).values().stream().flatMap(List::stream).map(CardSets.Sheet::rarity).collect(Collectors.toSet());
        if (there.isEmpty()) {
            Pool all = new Pool(from, set, Set.of(), null, null, Map.of());
            return List.of(new Slot(8, all.only(false)), new Slot(3, all.only(true)));
        }
        Map<Rarity, Integer> usual = there.contains(Rarity.VAMPIRE) ? Map.of(Rarity.COMMON, 5, Rarity.VAMPIRE, 3, Rarity.UNCOMMON, 2, Rarity.RARE, 1)
                : Map.of(Rarity.COMMON, 7, Rarity.UNCOMMON, 3, Rarity.RARE, 1);
        return Arrays.stream(Rarity.values()).filter(r -> there.contains(r) && usual.containsKey(r))
                .map(r -> new Slot(usual.get(r), new Pool(from, set, Set.of(r), null, null, Map.of()))).toList();
    }

    private final List<Source> sources;
    private final BiConsumer<ProductPlan, List<String>> change;
    private final Span sum = new Span();
    /** What changes next is a number that its field shows already. */
    private boolean typed;
    /** The lines of the list just read that name no card. */
    private List<String> unknown = List.of();
    private ProductPlan plan;
    private CardStock stock;

    /** @param change told the changed plan, and the lines of a list that name no card; null for who can't change it */
    SlotsPanel(List<Rated> custom, BiConsumer<ProductPlan, List<String>> change) {
        this.sources = sources(custom);
        this.change = change;
        addClassName("slots");
    }

    void show(ProductPlan plan, CardStock stock) {
        this.plan = plan;
        this.stock = stock;
        sum.setText("A booster has " + ProductsView.cards(plan.slots().stream().mapToInt(Slot::count).sum()) + ".");
        if (typed) {
            typed = false;
            return;
        }
        removeAll();
        if (plan.kind() == Kind.CUBE) {
            cube();
        } else if (change == null) {
            plan.slots().forEach(s -> add(new Div(words(s))));
        } else {
            for (int i = 0; i < plan.slots().size(); i++) {
                add(slot(i));
            }
            Button more = new Button("Add a slot", VaadinIcon.PLUS.create(), e -> {
                List<Slot> slots = new ArrayList<>(this.plan.slots());
                Pool like = slots.isEmpty() ? Pool.product() : slots.getLast().pool();
                slots.add(new Slot(1, like.from() == From.LIST ? Pool.product() : new Pool(like.from(), like.set(), Set.of(), null, null, Map.of())));
                change(this.plan.withSlots(slots));
            });
            Div foot = new Div(more, sum);
            foot.addClassName("slots-foot");
            add(foot);
        }
        plan.problems(stock).forEach(p -> {
            Div d = new Div(p);
            d.addClassName("deck-problem");
            add(d);
        });
    }

    private void cube() {
        if (change == null) {
            add(new Div("A booster has " + ProductsView.cards(plan.size()) + (plan.cryptEach() > 0 ? ", " + plan.cryptEach() + " of them from the crypt." : ".")));
            return;
        }
        IntegerField size = number("Cards in a booster", plan.size(), 1, ProductPlan.MOST);
        IntegerField crypt = number("Of them from the crypt", plan.cryptEach(), 0, ProductPlan.MOST);
        crypt.setHelperText("0: as they come out of the shuffled cube");
        for (IntegerField f : List.of(size, crypt)) {
            f.setStepButtonsVisible(true);
            f.addValueChangeListener(e -> {
                if (e.isFromClient() && size.getValue() != null && crypt.getValue() != null && !size.isInvalid() && !crypt.isInvalid()) {
                    change(plan.withSize(size.getValue(), Math.min(size.getValue(), crypt.getValue())));
                }
            });
        }
        Div row = new Div(size, crypt);
        row.addClassName("slot");
        add(row, new Div("The cube is shuffled and dealt: a copy is in one booster only."));
    }

    private static IntegerField number(String label, int value, int least, int most) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setValue(value);
        return f;
    }

    private Div slot(int i) {
        Slot s = plan.slots().get(i);
        IntegerField count = number("Cards", s.count(), 1, ProductPlan.MOST);
        count.addClassName("slot-count");
        count.addValueChangeListener(e -> {
            if (e.getValue() != null && !count.isInvalid()) {
                typed = true;
                Slot n = plan.slots().get(i);
                set(i, new Slot(e.getValue(), n.pool(), n.times(), n.in(), n.otherwise()));
            }
        });
        Checkbox sometimes = new Checkbox("Not always", !s.always());
        sometimes.setTooltipText("Each of these cards comes only with a chance, such as 1 in 8");
        sometimes.addValueChangeListener(e -> set(i, e.getValue() ? new Slot(count(i), s.pool(), 1, 8, null) : new Slot(count(i), s.pool())));
        Button out = new Button(VaadinIcon.TRASH.create(), e -> {
            List<Slot> slots = new ArrayList<>(plan.slots());
            slots.remove(i);
            change(plan.withSlots(slots));
        });
        out.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.LUMO_ICON);
        out.setAriaLabel("Remove slot " + (i + 1));
        out.setTooltipText("Remove the slot");
        Div first = new Div(count);
        pool(first, s.pool(), false, p -> {
            Slot n = plan.slots().get(i);
            set(i, new Slot(n.count(), p, n.times(), n.in(), n.otherwise()));
        });
        first.add(sometimes, out);
        first.addClassName("slot-line");
        Div row = new Div(first);
        row.addClassName("slot");
        if (!s.always()) {
            IntegerField times = number("Chance", s.times(), 1, 9_999);
            IntegerField in = number("in", s.in(), 2, 10_000);
            for (IntegerField f : List.of(times, in)) {
                f.addClassName("slot-count");
                f.addValueChangeListener(e -> {
                    if (times.getValue() != null && in.getValue() != null && !times.isInvalid() && !in.isInvalid() && times.getValue() < in.getValue()) {
                        typed = true;
                        set(i, new Slot(count(i), s.pool(), times.getValue(), in.getValue(), s.otherwise()));
                    }
                });
            }
            Div second = new Div(times, in);
            pool(second, s.otherwise(), true, p -> {
                Slot n = plan.slots().get(i);
                set(i, new Slot(n.count(), n.pool(), n.times(), n.in(), p));
            });
            second.addClassName("slot-line");
            row.add(second);
        }
        return row;
    }

    private int count(int i) {
        return plan.slots().get(i).count();
    }

    private void set(int i, Slot s) {
        List<Slot> slots = new ArrayList<>(plan.slots());
        slots.set(i, s);
        change(plan.withSlots(slots));
    }

    private void change(ProductPlan now) {
        change.accept(now, unknown);
        unknown = List.of();
    }

    /** The fields of a pool. @param none it may be nothing, null */
    private void pool(Div in, Pool p, boolean none, Consumer<Pool> set) {
        List<Source> all = new ArrayList<>(sources);
        Source nothing = new Source(null, null, "nothing");
        if (none) {
            all.addFirst(nothing);
        }
        Source now = p == null ? nothing : all.stream().filter(s -> s.from() == p.from() && Objects.equals(s.set(), p.from() == From.SET ? p.set() : null)).findFirst().orElse(null);
        if (now == null) {
            now = new Source(p.from(), p.set(), "A set that is not there");
            all.addFirst(now);
        }
        ComboBox<Source> from = new ComboBox<>(none ? "Otherwise" : "From");
        from.setItems(all);
        from.setItemLabelGenerator(Source::label);
        from.setValue(now);
        from.addClassName("slot-from");
        from.addValueChangeListener(e -> {
            if (e.getValue() == null) {
                from.setValue(e.getOldValue());
            } else if (e.isFromClient()) {
                set.accept(e.getValue().from() == null ? null : p == null ? new Pool(e.getValue().from(), e.getValue().set(), Set.of(), null, null, Map.of())
                        : new Pool(e.getValue().from(), e.getValue().set(), p.rarities(), p.crypt(), p.type(), p.cards()));
            }
        });
        in.add(from);
        if (p == null) {
            return;
        }
        if (p.from() == From.LIST) {
            Button list = new Button(p.cards().isEmpty() ? "Choose the cards" : "Change the list", e -> {
                ImportDialog[] d = new ImportDialog[1];
                d[0] = new ImportDialog(stock.registry(), ImportDialog.For.PRODUCT, lists -> {
                    Cards read = lists.stream().map(Cards::of).reduce(Cards.NONE, Cards::plus);
                    Map<Integer, Integer> cards = new TreeMap<>(d[0].replaces() ? Map.of() : p.cards());
                    read.all().forEach((card, n) -> cards.merge(card, n, (a, b) -> Math.min(ProductPlan.MOST, a + b)));
                    unknown = read.missing();
                    set.accept(new Pool(From.LIST, null, p.rarities(), p.crypt(), p.type(), cards));
                });
                d[0].open();
            });
            in.add(list);
        }
        MultiSelectComboBox<Rarity> rarities = new MultiSelectComboBox<>("Rarity");
        rarities.setItems(Rarity.values());
        rarities.setItemLabelGenerator(Rarity::word);
        rarities.setPlaceholder("any");
        rarities.setValue(p.rarities());
        rarities.addClassName("slot-rarity");
        rarities.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                set.accept(new Pool(p.from(), p.set(), e.getValue(), p.crypt(), p.type(), p.cards()));
            }
        });
        Select<String> kind = new Select<>();
        kind.setLabel("Kind");
        kind.setItems("Crypt and library", "Crypt", "Library");
        kind.setValue(p.crypt() == null ? "Crypt and library" : p.crypt() ? "Crypt" : "Library");
        kind.addClassName("slot-kind");
        kind.addValueChangeListener(e -> set.accept(new Pool(p.from(), p.set(), p.rarities(), e.getValue().startsWith("Crypt and") ? null : e.getValue().equals("Crypt"),
                e.getValue().equals("Crypt") ? null : p.type(), p.cards())));
        ComboBox<CardType> type = new ComboBox<>("Type");
        type.setItems(LIBRARY);
        type.setItemLabelGenerator(CardType::csvName);
        type.setPlaceholder("any");
        type.setClearButtonVisible(true);
        type.setValue(p.type());
        type.setVisible(!Boolean.TRUE.equals(p.crypt()));
        type.addClassName("slot-kind");
        type.addValueChangeListener(e -> set.accept(new Pool(p.from(), p.set(), p.rarities(), p.crypt(), e.getValue(), p.cards())));
        Span n = new Span(ProductsView.cards(plan.cards(p, stock).size()) + " fit");
        n.addClassName("deck-facts");
        in.add(rarities, kind, type, n);
    }

    // ---- in words -----------------------------------------------------------------------------------------------

    private String words(Slot s) {
        return s.count() + " \u00d7 " + words(s.pool()) + (s.always() ? "" : ", " + s.times() + " in " + s.in() + " times; otherwise " + (s.otherwise() == null ? "nothing" : words(s.otherwise())));
    }

    private String words(Pool p) {
        String what = p.rarities().isEmpty() ? "" : p.rarities().stream().map(Rarity::word).collect(Collectors.joining(" or ")) + ", ";
        String kind = p.type() != null ? p.type().csvName() + ", " : p.crypt() == null ? "" : p.crypt() ? "crypt, " : "library, ";
        String from = p.from() == From.SET ? sources.stream().filter(x -> Objects.equals(x.set(), p.set())).map(Source::label).findFirst().orElse("a set you may not see")
                : p.from() == From.LIST ? "from a list" : "from the cards of these boosters";
        return what + kind + from + " (" + ProductsView.cards(plan.cards(p, stock).size()) + ")";
    }
}
