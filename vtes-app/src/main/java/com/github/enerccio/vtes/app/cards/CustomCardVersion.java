package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.model.BaseEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A custom card as it was published, numbered from 1. It never changes, but for its label. */
@Entity
@Table(name = "custom_card_versions")
public class CustomCardVersion extends BaseEntity {

    /** Null only while the platform's cleanup removes both. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cardId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private CustomCard card;

    @Column(nullable = false)
    private int number;

    @Column(nullable = false)
    private String name;

    @Lob
    private String script;

    /** {@code Ir.CardProgram.version()} of the script. */
    @Column(nullable = false)
    private String hash;

    @Lob
    private String look;

    /** Its art ({@link CustomCardImages}), or null. */
    @Column
    private String art;

    /** What its picture shows of its set ({@link Printed#json}), null for nothing. */
    @Lob
    private String printed;

    /** What the user calls it, or null. */
    @Column
    private String label;

    CustomCard getCard() {
        return card;
    }

    void setCard(CustomCard card) {
        this.card = card;
    }

    public int getNumber() {
        return number;
    }

    void setNumber(int number) {
        this.number = number;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public String getScript() {
        return script;
    }

    void setScript(String script) {
        this.script = script;
    }

    public String getHash() {
        return hash;
    }

    void setHash(String hash) {
        this.hash = hash;
    }

    public Look look() {
        return Look.of(look);
    }

    void look(Look look) {
        this.look = look.json();
    }

    public String getArt() {
        return art;
    }

    void setArt(String art) {
        this.art = art;
    }

    public Printed printed() {
        return Printed.of(printed);
    }

    void printed(Printed printed) {
        this.printed = printed.json();
    }

    public String getLabel() {
        return label;
    }

    void setLabel(String label) {
        this.label = label;
    }
}
