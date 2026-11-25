package com.github.enerccio.vtes.cards;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CardDatabaseTest {

    static CardDatabase cards;
    static Rulings rulings;

    static Path root() {
        return Path.of(System.getProperty("vtes.root", ".."));
    }

    @BeforeAll
    static void load() {
        cards = CardDatabase.load(root());
        rulings = Rulings.load(root());
    }

    @Test
    void loadsBothCsvsWithEmbeddedNewlines() {
        assertEquals(4212, cards.all().size());
        Card.Library scalpel = (Card.Library) cards.find(101686).orElseThrow();
        assertEquals(List.of(CardType.ACTION_MODIFIER, CardType.REACTION), scalpel.types());
        assertEquals(List.of(List.of(Discipline.CELERITY, Discipline.PRESENCE)), scalpel.disciplines());
        assertTrue(scalpel.text().contains("\n[CEL][PRE]"));
        assertEquals("prince,justicar", ((Card.Library) cards.find(101353).orElseThrow()).requirement());
    }

    @Test
    void cryptDisciplineLevels() {
        Card.Crypt ayelech = (Card.Crypt) cards.find(201535).orElseThrow();
        assertEquals(7, ayelech.capacity());
        assertTrue(ayelech.disciplines().get(Discipline.AUSPEX));
        assertEquals("prince", ayelech.title());
    }

    @Test
    void rulingsIncludeGroupRulings() {
        assertTrue(rulings.referencesForCard(100001).contains("LSJ 19980302-2"));
        assertTrue(rulings.referencesForCard(200871).contains("LSJ 20090528-2-2"), "a tag with two suffixes (Lucian)");
        assertTrue(rulings.referenceExists("LSJ 19980302-2"));
        assertTrue(rulings.referencesForCard(100105).contains("RBK allies"), "a rulebook section tag (Ashes to Ashes)");
        // G00080 has per-card wording for Lord of Serenity ("all targets"); other members get the group text
        assertTrue(rulings.forCard(101123).stream().anyMatch(r -> r.text().contains("all targets are no longer in torpor")
                && r.references().contains("ANK 20210124")));
        // Puppet Master is in group G00001 (temporary control)
        assertFalse(rulings.forCard(101215).stream().filter(r -> "G00001|Temporary control".equals(r.group())).toList().isEmpty());
    }

    @Test
    void disciplineKinds() {
        assertEquals(Discipline.Kind.DISCIPLINE, Discipline.AUSPEX.kind());
        assertEquals(Discipline.Kind.NOT_A_DISCIPLINE, Discipline.MALEFICIA.kind());
        assertEquals(Discipline.Kind.NOT_A_DISCIPLINE, Discipline.STRIGA.kind());
        assertEquals(Discipline.Kind.VIRTUE, Discipline.VISION.kind());
        assertEquals(Discipline.Kind.TRAIT, Discipline.FLIGHT.kind());
    }

    @Test
    void aliases() {
        assertEquals(Discipline.THAUMATURGY, Discipline.find("Blood Sorcery").orElseThrow());
        assertEquals("Ministry", Clans.canonical("Follower of Set").orElseThrow());
        assertEquals(new DisciplineLevel(Discipline.PRESENCE, true), DisciplineLevel.parse("[PRE]").orElseThrow());
        assertTrue(DisciplineLevel.parse("[Pre]").isEmpty());
    }
}
