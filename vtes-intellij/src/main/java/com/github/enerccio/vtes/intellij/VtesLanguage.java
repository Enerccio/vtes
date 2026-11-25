package com.github.enerccio.vtes.intellij;

import com.intellij.lang.Language;

public final class VtesLanguage extends Language {
    public static final VtesLanguage INSTANCE = new VtesLanguage();

    private VtesLanguage() {
        super("VTES");
    }
}
