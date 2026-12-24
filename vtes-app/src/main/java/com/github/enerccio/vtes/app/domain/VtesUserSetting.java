package com.github.enerccio.vtes.app.domain;

import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

/**
 * The user settings of VTES: the platform's (language, theme, default model) and how the user arranged a page. The platform
 * reads them as {@link BaseUserSetting}. The discriminator is the name of the class, which {@link com.github.enerccio.llm.commons.domain.model.Setting} writes.
 */
@Entity
@DiscriminatorValue("VtesUserSetting")
public class VtesUserSetting extends BaseUserSetting {

    /** Of {@link com.github.enerccio.vtes.app.cards.CardPageLayout}, as text: one that can't be read any more must not keep the other settings from being read. */
    @ExtendedAttribute
    @Transient
    private String cardPageLayout;

    /** How the page of a card is arranged, null for the usual way. */
    public String getCardPageLayout() {
        return cardPageLayout;
    }

    public void setCardPageLayout(String cardPageLayout) {
        this.cardPageLayout = cardPageLayout;
    }
}
