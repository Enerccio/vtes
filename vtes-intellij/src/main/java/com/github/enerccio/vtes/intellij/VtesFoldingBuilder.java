package com.github.enerccio.vtes.intellij;

import com.intellij.lang.ASTNode;
import com.intellij.lang.folding.FoldingBuilderEx;
import com.intellij.lang.folding.FoldingDescriptor;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Folds every multi-line {...} block, multi-line card text ("""...""") and block comments. */
public final class VtesFoldingBuilder extends FoldingBuilderEx {
    @Override
    public FoldingDescriptor @NotNull [] buildFoldRegions(@NotNull PsiElement root, @NotNull Document document, boolean quick) {
        List<FoldingDescriptor> result = new ArrayList<>();
        collect(root.getNode(), document, result);
        return result.toArray(FoldingDescriptor.EMPTY_ARRAY);
    }

    private static void collect(ASTNode node, Document document, List<FoldingDescriptor> out) {
        for (ASTNode child = node.getFirstChildNode(); child != null; child = child.getTreeNext()) {
            IElementType type = child.getElementType();
            TextRange range = child.getTextRange();
            if (type == VtesTokens.BLOCK) {
                if (spansLines(document, range)) {
                    out.add(new FoldingDescriptor(child, range));
                }
                collect(child, document, out);
            } else if ((type == VtesTokens.TEXT || type == VtesTokens.BLOCK_COMMENT) && spansLines(document, range)) {
                out.add(new FoldingDescriptor(child, range));
            }
        }
    }

    private static boolean spansLines(Document document, TextRange range) {
        return document.getLineNumber(range.getStartOffset()) != document.getLineNumber(range.getEndOffset());
    }

    @Override
    public @Nullable String getPlaceholderText(@NotNull ASTNode node) {
        IElementType type = node.getElementType();
        if (type == VtesTokens.BLOCK) {
            return "{ … }";
        }
        String text = node.getText();
        if (type == VtesTokens.TEXT) {
            String body = text.substring(3, Math.max(3, text.length() - (text.endsWith("\"\"\"") && text.length() >= 6 ? 3 : 0)));
            String first = body.strip().lines().findFirst().orElse("");
            if (first.length() > 60) {
                first = first.substring(0, 60);
            }
            return "\"\"\"" + first + " …\"\"\"";
        }
        return "/* … */";
    }

    @Override
    public boolean isCollapsedByDefault(@NotNull ASTNode node) {
        return false;
    }
}
