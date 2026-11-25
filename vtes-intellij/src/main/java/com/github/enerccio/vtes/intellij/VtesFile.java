package com.github.enerccio.vtes.intellij;

import com.intellij.extapi.psi.PsiFileBase;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.psi.FileViewProvider;
import org.jetbrains.annotations.NotNull;

public final class VtesFile extends PsiFileBase {
    public VtesFile(@NotNull FileViewProvider viewProvider) {
        super(viewProvider, VtesLanguage.INSTANCE);
    }

    @Override
    public @NotNull FileType getFileType() {
        return VtesFileType.INSTANCE;
    }
}
