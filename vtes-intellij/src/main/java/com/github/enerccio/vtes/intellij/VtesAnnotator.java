package com.github.enerccio.vtes.intellij;

import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.psi.PsiElement;
import org.jetbrains.annotations.NotNull;

/** Meaning-level colors: what a name refers to in the catalog. Plain identifiers (your own names) keep the base color. */
public final class VtesAnnotator implements Annotator {
    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (element.getFirstChild() != null || !VtesPsi.is(element, VtesTokens.IDENT)) {
            return;
        }
        TextAttributesKey key = classify(element);
        if (key != null) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element).textAttributes(key).create();
        }
    }

    private static TextAttributesKey classify(PsiElement e) {
        CatalogData c = CatalogData.get();
        String w = e.getText();
        PsiElement prev = VtesPsi.prev(e);
        PsiElement next = VtesPsi.next(e);
        if (VtesPsi.is(prev, VtesTokens.HASH) || VtesPsi.inTagsList(e)) {
            return VtesColors.TAG;
        }
        if (VtesPsi.is(prev, VtesTokens.DOT)) {
            return c.properties.containsKey(w) ? VtesColors.PROPERTY : null;
        }
        if (VtesPsi.is(next, VtesTokens.COLON)) {
            return VtesColors.TRAIT_OR_ARGUMENT;
        }
        if (VtesPsi.isTimingPosition(e) && c.timings.containsKey(w)) {
            return VtesColors.TIMING;
        }
        if (VtesPsi.is(prev, VtesTokens.COLON) && c.types.containsKey(w)) {
            return VtesColors.TYPE;
        }
        if (VtesPsi.is(next, VtesTokens.LPAREN) && c.primitives.containsKey(w)) {
            return VtesColors.PRIMITIVE;
        }
        if (VtesPsi.boundNames().contains(w)) {
            return VtesColors.BOUND_NAME;
        }
        if (c.constants.containsKey(w)) {
            return VtesColors.CONSTANT;
        }
        return null;
    }
}
