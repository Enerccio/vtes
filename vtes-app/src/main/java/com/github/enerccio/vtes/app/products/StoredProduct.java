package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/** A user's product for drafts: a cube, or boosters by slots. */
@Entity
@Table(name = "draft_products")
public class StoredProduct extends OwnedEntity {

    @Column(nullable = false)
    private String name;

    @Lob
    private String description;

    /** Every user may see, copy and open it, with those of its cards they may use. */
    @Column(nullable = false)
    private boolean shared;

    /** {@link Contents#json}. */
    @Lob
    @Column(nullable = false)
    private String content;

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    void setDescription(String description) {
        this.description = description;
    }

    public boolean isShared() {
        return shared;
    }

    void setShared(boolean shared) {
        this.shared = shared;
    }

    String getContent() {
        return content;
    }

    void setContent(String content) {
        this.content = content;
    }

    /** What is in it. */
    public Contents contents() {
        return Contents.of(content);
    }
}
