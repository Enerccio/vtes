package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * What stands on a card, in fields: its name and its script's traits. Only the fields that the type has are there. Traits that have no field
 * stay as the script has them.
 */
class TraitForm extends Div {

    /** Told when the user changed something. */
    interface Changed {
        void to(String name, Ir.Traits traits);
    }

    private static final String ANY_OF = "any one of them";
    private static final String ALL_OF = "all of them";

    private final Changed changed;
    private final TextField name = new TextField("Name");
    private final MultiSelectComboBox<CardType> types = several("Type");
    private final ComboBox<CardType> kind = new ComboBox<>("Type");
    private final ComboBox<String> pool = cost("Pool cost");
    private final ComboBox<String> blood = cost("Blood cost");
    private final ComboBox<String> conviction = cost("Conviction cost");
    private final MultiSelectComboBox<String> clans = several("Clan");
    private final ComboBox<String> clan = new ComboBox<>("Clan");
    private final MultiSelectComboBox<DisciplineLevel> disciplines = several("Disciplines");
    private final ComboBox<String> how = new ComboBox<>("It needs");
    private final IntegerField capacity = number("Capacity", 1, 11);
    private final ComboBox<String> group = new ComboBox<>("Group");
    private final ComboBox<String> sect = new ComboBox<>("Sect");
    private final ComboBox<String> title = new ComboBox<>("Title");
    private final TextField city = new TextField("City");
    private final IntegerField life = number("Life", 1, 20);
    private final IntegerField strength = number("Strength", 0, 20);
    private final IntegerField bleed = number("Bleed", 0, 20);
    private final TextArea text = new TextArea("Card text");
    private final Checkbox burn = new Checkbox("Burn option");
    private final ComboBox<String> path = new ComboBox<>("Path");
    private final Div fields = new Div();
    private final Div rare = new Div();
    private final Details more = new Details("Less common", rare);

    /** The traits as the script has them. */
    private Ir.Traits now;
    /** The fields are being filled: nobody changed them. */
    private boolean filling;

    TraitForm(Changed changed) {
        this.changed = changed;
        addClassName("trait-form");
        name.setMaxLength(60);
        name.setValueChangeMode(ValueChangeMode.EAGER);
        text.setValueChangeMode(ValueChangeMode.EAGER);
        text.setMaxLength(2000);
        text.setMinRows(4);
        text.setMaxRows(16);
        text.setHelperText("[aus] is a Discipline's icon, [AUS] the superior one; /Name/ is a card's name");
        kind.setItems(CardType.VAMPIRE, CardType.IMBUED);
        kind.setItemLabelGenerator(CardType::csvName);
        types.setItems(Arrays.stream(CardType.values()).filter(t -> !t.crypt()).toList());
        types.setItemLabelGenerator(CardType::csvName);
        types.setHelperText("A second one for a card that is both");
        clans.setItems(Clans.ALL);
        clans.setHelperText("For whom the card is");
        clan.setItems(Clans.ALL);
        disciplines.setItems(Arrays.stream(Discipline.values()).flatMap(d -> Stream.of(false, true).map(s -> new DisciplineLevel(d, s))).toList());
        disciplines.setItemLabelGenerator(l -> l.discipline().names().getFirst() + (l.superior() ? " superior " : " ") + l);
        how.setItems(ANY_OF, ALL_OF);
        group.setItems(Stream.concat(Stream.of("ANY"), IntStream.rangeClosed(1, 7).mapToObj(String::valueOf)).toList());
        sect.setItems(constants(Type.SECT));
        title.setItems(constants(Type.TITLE));
        title.setItemLabelGenerator(t -> t.replace('_', ' '));
        path.setItems(Catalog.PATHS);
        for (ComboBox<?> c : List.of(sect, title, path, clan)) {
            c.setClearButtonVisible(c != clan);
        }
        for (HasValue<?, ?> f : List.<HasValue<?, ?>>of(name, types, kind, pool, blood, conviction, clans, clan, disciplines, how, capacity, group, sect, title, city, life, strength, bleed,
                text, burn, path)) {
            f.addValueChangeListener(e -> {
                if (!filling && now != null && e.isFromClient()) {
                    Ir.Traits t = value();
                    boolean other = !t.types().equals(now.types());
                    now = t;
                    if (other) {
                        show(name.getValue(), t); // other fields
                    }
                    changed.to(name.getValue(), t);
                }
            });
        }
        fields.addClassName("trait-fields");
        rare.addClassName("trait-fields");
        more.setWidthFull();
        name.addClassName("wide");
        text.addClassName("wide");
        disciplines.addClassName("wide");
        fields.add(name, types, kind, clan, clans, capacity, disciplines, how, pool, blood, conviction, sect, title, city, group, life, strength, bleed, text);
        rare.add(path, burn);
        add(fields, more);
    }

    /** Fills the fields; those that the type doesn't have are hidden. */
    void show(String cardName, Ir.Traits t) {
        filling = true;
        try {
            now = t;
            boolean crypt = t.crypt();
            boolean vampire = t.types().contains(CardType.VAMPIRE);
            boolean ally = t.types().contains(CardType.ALLY);
            boolean retainer = t.types().contains(CardType.RETAINER);
            boolean imbued = t.types().contains(CardType.POWER) || t.types().contains(CardType.CONVICTION) || t.convictionCost() != null;
            set(name, cardName == null ? "" : cardName);
            set(types, crypt ? Set.of() : Set.copyOf(t.types()));
            set(kind, crypt ? t.types().getFirst() : null);
            set(pool, t.poolCost());
            set(blood, t.bloodCost());
            set(conviction, t.convictionCost());
            set(clans, crypt ? Set.of() : Set.copyOf(t.clans()));
            set(clan, crypt && !t.clans().isEmpty() ? t.clans().getFirst() : null);
            List<DisciplineLevel> all = t.disciplines().stream().flatMap(List::stream).toList();
            set(disciplines, Set.copyOf(all));
            set(how, t.disciplines().size() > 1 ? ANY_OF : ALL_OF);
            set(capacity, t.capacity());
            set(group, t.group());
            set(sect, t.sect());
            set(title, t.title());
            set(city, t.city() == null ? "" : t.city());
            set(life, t.life());
            set(strength, t.strength());
            set(bleed, t.bleed());
            set(text, t.written());
            set(burn, t.burnOption());
            set(path, t.path());

            boolean master = t.types().contains(CardType.MASTER) || t.types().contains(CardType.EVENT);
            boolean strange = strange(t);
            disciplines.setReadOnly(strange);
            disciplines.setLabel(crypt ? "Disciplines" : "Disciplines it needs");
            disciplines.setHelperText(strange ? "Alternatives of several Disciplines are written in the script" : null);
            types.setVisible(!crypt);
            kind.setVisible(crypt);
            clans.setVisible(!crypt);
            clan.setVisible(crypt);
            how.setVisible(!crypt && !strange && all.size() > 1);
            pool.setVisible(!crypt);
            blood.setVisible(!crypt && !master || t.bloodCost() != null);
            conviction.setVisible(!crypt && imbued);
            capacity.setVisible(crypt);
            capacity.setLabel(vampire ? "Capacity" : "Life");
            group.setVisible(crypt);
            sect.setVisible(vampire);
            title.setVisible(vampire);
            city.setVisible(vampire && t.title() != null);
            life.setVisible(ally || retainer);
            strength.setVisible(ally);
            bleed.setVisible(ally);
            burn.setVisible(!crypt);
            if (t.path() != null || t.burnOption()) {
                more.setOpened(true);
            }
        } finally {
            filling = false;
        }
    }

    /** Alternatives of which one asks for more than one Discipline: more than the fields can say. */
    private static boolean strange(Ir.Traits t) {
        return t.disciplines().size() > 1 && t.disciplines().stream().anyMatch(g -> g.size() > 1);
    }

    /** The traits as the fields have them; a trait that the type doesn't have goes with the type. */
    private Ir.Traits value() {
        boolean crypt = now.crypt();
        // the order they were chosen in stays: the first is the one the card is drawn as
        List<CardType> kinds = crypt ? kind.getValue() == null ? now.types() : List.of(kind.getValue()) : inOrder(now.types(), types.getValue());
        boolean vampire = kinds.contains(CardType.VAMPIRE);
        boolean ally = kinds.contains(CardType.ALLY);
        boolean retainer = kinds.contains(CardType.RETAINER);
        List<DisciplineLevel> levels = inOrder(now.disciplines().stream().flatMap(List::stream).toList(), disciplines.getValue());
        if (crypt) {
            levels = levels.stream().sorted(java.util.Comparator.comparing((DisciplineLevel l) -> l.superior()).thenComparing(l -> l.discipline().abbreviation())).toList();
        }
        List<List<DisciplineLevel>> needs = strange(now) ? now.disciplines() : levels.isEmpty() ? List.of()
                : !crypt && ANY_OF.equals(how.getValue()) ? levels.stream().map(List::of).toList() : List.of(levels);
        return new Ir.Traits(kinds, text.getValue(), crypt ? null : pool.getValue(), crypt ? null : blood.getValue(), crypt ? null : conviction.getValue(), !crypt && burn.getValue(),
                crypt ? clan.getValue() == null ? List.of() : List.of(clan.getValue()) : inOrder(now.clans(), clans.getValue()), needs,
                crypt ? null : now.requirement(), crypt ? capacity.getValue() : null, vampire ? sect.getValue() : null, vampire ? title.getValue() : null,
                vampire && title.getValue() != null && !city.isEmpty() ? city.getValue().strip() : null, crypt ? group.getValue() : null, crypt && now.advanced(),
                ally || retainer ? life.getValue() : null, ally ? strength.getValue() : null, ally ? bleed.getValue() : null, ally ? now.playsAsCapacity() : null, path.getValue());
    }

    /** What is chosen, in the order it has been in, new ones last. */
    private static <T> List<T> inOrder(List<T> was, Set<T> chosen) {
        List<T> out = new ArrayList<>(was.stream().distinct().filter(chosen::contains).toList());
        chosen.stream().filter(c -> !out.contains(c)).forEach(out::add);
        return List.copyOf(out);
    }

    /** Nothing can be changed while the script's traits can't be read; what the fields say stays. */
    void lock(boolean on) {
        fields.getElement().setAttribute("inert", on);
        rare.getElement().setAttribute("inert", on);
        setClassName("locked", on);
        // before a script was read there is nothing to show, and no type that says which fields apply
        fields.setVisible(!on || now != null);
        more.setVisible(!on || now != null);
    }

    void focusName() {
        name.focus();
    }

    /** Leaves a field alone that says so already: the caret stays where it is. */
    private static <T> void set(HasValue<?, T> field, T value) {
        if (!java.util.Objects.equals(field.getValue(), value)) {
            field.setValue(value == null ? field.getEmptyValue() : value);
        }
    }

    private static List<String> constants(Type type) {
        return Catalog.constants().values().stream().filter(c -> c.type() == type).map(c -> (String) c.value()).distinct().toList();
    }

    private static <T> MultiSelectComboBox<T> several(String label) {
        MultiSelectComboBox<T> b = new MultiSelectComboBox<>(label);
        b.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);
        return b;
    }

    private static ComboBox<String> cost(String label) {
        ComboBox<String> c = new ComboBox<>(label);
        c.setItems(Stream.concat(IntStream.rangeClosed(0, 10).mapToObj(String::valueOf), Stream.of("X")).toList());
        c.setPlaceholder("none");
        c.setClearButtonVisible(true);
        return c;
    }

    private static IntegerField number(String label, int least, int most) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setStepButtonsVisible(true);
        f.setValueChangeMode(ValueChangeMode.EAGER);
        return f;
    }

    /** Something of the page's own under the fields. */
    void add(String title, Component what, boolean open) {
        Details d = new Details(title, what);
        d.setWidthFull();
        d.setOpened(open);
        add(d);
    }
}
