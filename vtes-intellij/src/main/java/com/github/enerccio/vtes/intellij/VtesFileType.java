package com.github.enerccio.vtes.intellij;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.fileTypes.LanguageFileType;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;

public final class VtesFileType extends LanguageFileType {
    public static final VtesFileType INSTANCE = new VtesFileType();

    private VtesFileType() {
        super(VtesLanguage.INSTANCE);
    }

    @Override
    public @NotNull String getName() {
        return "VTES Script";
    }

    @Override
    public @NotNull String getDescription() {
        return "VTES card script";
    }

    @Override
    public @NotNull String getDefaultExtension() {
        return "vtes";
    }

    @Override
    public Icon getIcon() {
        return AllIcons.FileTypes.Text;
    }
}
