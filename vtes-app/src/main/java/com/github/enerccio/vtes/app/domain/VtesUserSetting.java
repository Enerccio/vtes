package com.github.enerccio.vtes.app.domain;

import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

/**
 * The user settings of VTES: the platform's (language, theme, default model) and none of its own yet. The platform
 * reads them as {@link BaseUserSetting}; the discriminator is the one the platform's migration expects.
 */
@Entity
@DiscriminatorValue("UserSetting")
public class VtesUserSetting extends BaseUserSetting {
}
