package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pages of the products without a browser: what they show, and that a change is kept and can be undone. */
class ProductViewTest {

    private static final int BLOOD_DOLL = 100199;

    @TempDir
    Path data;

    /** Held here: the current page is known only weakly. */
    private UI ui;
    private AppContext context;
    private ProductService service;
    private User anna;
    private User bob;

    @BeforeEach
    void start() throws Exception {
        context = new AppContext(data);
        service = context.bean(ProductService.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        ui = new UI();
        UI.setCurrent(ui);
    }

    @AfterEach
    void stop() {
        UI.setCurrent(null);
        context.close();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Stream<Component> all(Component of) {
        return Stream.concat(Stream.of(of), of.getChildren().flatMap(ProductViewTest::all));
    }

    private static <C extends Component> List<C> all(Component of, Class<C> type) {
        return all(of).filter(type::isInstance).map(type::cast).toList();
    }

    private static Button button(Component of, String text) {
        return all(of, Button.class).stream().filter(b -> b.getText().equals(text)).findFirst().orElse(null);
    }

    private static ProductView page(String id) {
        ProductView v = new ProductView();
        v.show(id);
        return v;
    }

    private static <C extends Component> C tab(ProductView page, int tab, Class<C> type) {
        TabSheet tabs = all(page, TabSheet.class).getFirst();
        tabs.setSelectedIndex(tab);
        return type.cast(tabs.getComponent(tabs.getSelectedTab()));
    }

    @Test
    void theListHasYoursAndTheOfficialOnes() throws Exception {
        service.create("My cube", null, Contents.of(ProductPlan.cube(Map.of(BLOOD_DOLL, 3), 11)));
        List<String> links = all(new ProductsView(), Anchor.class).stream().filter(a -> a.getHref().startsWith("products/")).map(a -> a.getElement().getTextRecursively()).toList();
        assertEquals(26, links.size());
        assertEquals("My cubeCube, 3 cards, 1 different", links.getFirst());
        assertTrue(links.contains("Gehenna (2004)7 common, 3 uncommon, 1 rare"), links.toString());
        assertTrue(links.contains("The Unaligned (2014)8 common library, 3 common crypt \u00b7 a guess"), links.toString());
    }

    @Test
    void anOfficialSetCanBeOpenedAndCopiedButNotChanged() {
        for (Products.Shown s : context.bean(Products.class).official()) {
            ProductView page = page(s.id());
            assertEquals(null, button(page, "Undo"), s.id());
            assertTrue(button(page, "Copy to mine") != null, s.id());
            assertEquals(null, button(tab(page, 0, ProductCards.class), "Paste a list"));
            assertFalse(tab(page, 1, SlotsPanel.class).getElement().getTextRecursively().isEmpty());
            assertTrue(tab(page, 2, ProductChecks.class).getElement().getTextRecursively().contains("The table opens 30 boosters."), s.id());
            BoosterPanel boosters = tab(page, 3, BoosterPanel.class);
            assertEquals(s.contents().plan().slots().stream().mapToInt(Slot::count).sum(), all(boosters, Image.class).size(), s.id());
        }
        assertTrue(page("official:KoT").getElement().getTextRecursively().contains("One card of the set has no script yet and is never in one: "));
    }

    @Test
    void theSameSeedOpensTheSame() {
        BoosterPanel p = tab(page("official:SW"), 3, BoosterPanel.class);
        TextField seed = all(p, TextField.class).getFirst();
        seed.setValue("42");
        List<String> first = all(p, Image.class).stream().map(Image::getSrc).toList();
        seed.setValue("43");
        assertFalse(first.equals(all(p, Image.class).stream().map(Image::getSrc).toList()));
        all(p, IntegerField.class).getFirst().setValue(2);
        seed.setValue("42");
        assertEquals(first, all(p, Image.class).stream().map(Image::getSrc).toList().subList(0, 11));
        seed.setValue("");
        assertEquals(0, all(p, Image.class).size());
    }

    @Test
    void aPastedListIsKeptWithWhatIsNotKnown() throws Exception {
        String uuid = service.create("My cube", null, Contents.of(ProductPlan.cube(Map.of(), 2))).getUuid();
        ProductView page = page(uuid);
        List<String> names = new ArrayList<>(List.of("Blood Doll", "Bloof Doll", "3 Majesty"));
        ProductCards cards = tab(page, 0, ProductCards.class);
        ImportDialog d = cards.paste();
        all(d, TextArea.class).getFirst().setValue(String.join("\n", names));
        d.read.click();
        assertTrue(d.getElement().getTextRecursively().contains("1x Bloof Doll"), "it is shown before anything is kept");
        d.save.click();
        Contents kept = service.own(uuid).contents();
        assertEquals(2, kept.plan().cards().size());
        assertEquals(1, kept.plan().cards().get(BLOOD_DOLL));
        assertEquals(List.of("1x Bloof Doll"), kept.missing());
        assertTrue(page.getElement().getTextRecursively().contains("Not known: 1x Bloof Doll"));
        assertTrue(all(cards, Grid.class).stream().anyMatch(g -> g.getListDataView().getItemCount() == 2), "both are in the table");

        button(page, "Undo").click();
        assertEquals(Contents.of(ProductPlan.cube(Map.of(), 2)), service.own(uuid).contents());
        assertFalse(button(page, "Undo").isEnabled());
    }

    @Test
    void aSlotIsAddedAndChanged() throws Exception {
        String uuid = service.create("Mine", null, Contents.of(ProductPlan.boosters(List.of(new Slot(7, Pool.set("Gehenna")))))).getUuid();
        ProductView page = page(uuid);
        SlotsPanel slots = tab(page, 1, SlotsPanel.class);
        button(slots, "Add a slot").click();
        assertEquals(List.of(new Slot(7, Pool.set("Gehenna")), new Slot(1, Pool.set("Gehenna"))), service.own(uuid).contents().plan().slots());
        IntegerField second = all(slots, IntegerField.class).get(1);
        second.setValue(4);
        assertEquals(4, service.own(uuid).contents().plan().slots().getLast().count());
        assertTrue(second.isAttached() || all(slots, IntegerField.class).contains(second), "the field that is typed in stays");
        assertTrue(slots.getElement().getTextRecursively().contains("A booster has 11 cards."));
        assertEquals(11, all(tab(page, 3, BoosterPanel.class), Image.class).size());
    }

    @Test
    void whatIsNotSharedIsNotThere() throws Exception {
        String uuid = service.create("Mine", null, Contents.of(ProductPlan.cube(Map.of(BLOOD_DOLL, 20), 2))).getUuid();
        context.as(bob);
        assertTrue(page(uuid).getElement().getTextRecursively().startsWith("There is no such cube or booster"));
        context.as(anna);
        service.share(uuid, true);
        context.as(bob);
        ProductView page = page(uuid);
        assertTrue(button(page, "Copy to mine") != null);
        assertEquals(null, button(page, "Delete"));
        assertTrue(page.getElement().getTextRecursively().contains("by anna"));
    }
}
