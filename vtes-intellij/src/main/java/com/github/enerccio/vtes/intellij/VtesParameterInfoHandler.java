package com.github.enerccio.vtes.intellij;

import com.intellij.lang.parameterInfo.CreateParameterInfoContext;
import com.intellij.lang.parameterInfo.ParameterInfoHandler;
import com.intellij.lang.parameterInfo.ParameterInfoUIContext;
import com.intellij.lang.parameterInfo.UpdateParameterInfoContext;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The parameter hint popup of a call: {@code bleed(minion: minion?, amount: int)} with the current argument bold. */
public final class VtesParameterInfoHandler implements ParameterInfoHandler<PsiElement, VtesParameterInfoHandler.Sig> {
    public record Sig(String name, List<CatalogData.Param> params) {
    }

    public record CallSite(PsiElement nameLeaf, Sig sig, int index) {
    }

    @Override
    public @Nullable PsiElement findElementForParameterInfo(@NotNull CreateParameterInfoContext context) {
        CallSite site = findCall(context.getFile(), context.getOffset());
        if (site == null) {
            return null;
        }
        context.setItemsToShow(new Object[]{site.sig()});
        return site.nameLeaf();
    }

    @Override
    public void showParameterInfo(@NotNull PsiElement element, @NotNull CreateParameterInfoContext context) {
        context.showHint(element, element.getTextRange().getStartOffset(), this);
    }

    @Override
    public @Nullable PsiElement findElementForUpdatingParameterInfo(@NotNull UpdateParameterInfoContext context) {
        CallSite site = findCall(context.getFile(), context.getOffset());
        return site == null ? null : site.nameLeaf();
    }

    @Override
    public void updateParameterInfo(@NotNull PsiElement element, @NotNull UpdateParameterInfoContext context) {
        CallSite site = findCall(context.getFile(), context.getOffset());
        context.setCurrentParameter(site == null ? -1 : site.index());
    }

    @Override
    public void updateUI(Sig sig, @NotNull ParameterInfoUIContext context) {
        if (sig == null) {
            return;
        }
        StringBuilder text = new StringBuilder(sig.name()).append('(');
        int start = -1;
        int end = -1;
        for (int i = 0; i < sig.params().size(); i++) {
            if (i > 0) {
                text.append(", ");
            }
            if (i == context.getCurrentParameterIndex()) {
                start = text.length();
            }
            text.append(sig.params().get(i));
            if (i == context.getCurrentParameterIndex()) {
                end = text.length();
            }
        }
        text.append(')');
        if (sig.params().isEmpty()) {
            text.append("  — no arguments");
        }
        context.setupUIComponentPresentation(text.toString(), start, end, false, false, false, context.getDefaultParameterColor());
    }

    /**
     * Finds the call the offset is inside by scanning the text back to the unmatched '(' (stopping at a brace or
     * semicolon), then looks the name before it up as a primitive, a predicate or a timing.
     */
    static @Nullable CallSite findCall(PsiFile file, int offset) {
        CharSequence t = file.getText();
        int depth = 0;
        int commas = 0;
        int open = -1;
        int lastComma = -1;
        for (int i = Math.min(offset, t.length()) - 1; i >= 0; i--) {
            char ch = t.charAt(i);
            if (ch == ')') {
                depth++;
            } else if (ch == '(') {
                if (depth == 0) {
                    open = i;
                    break;
                }
                depth--;
            } else if (depth == 0 && ch == ',') {
                commas++;
                if (lastComma < 0) {
                    lastComma = i;
                }
            } else if (ch == '{' || ch == '}' || ch == ';') {
                if (depth == 0) {
                    return null;
                }
            }
        }
        if (open < 0) {
            return null;
        }
        int nameEnd = open;
        while (nameEnd > 0 && Character.isWhitespace(t.charAt(nameEnd - 1))) {
            nameEnd--;
        }
        int nameStart = nameEnd;
        while (nameStart > 0 && (Character.isLetterOrDigit(t.charAt(nameStart - 1)) || t.charAt(nameStart - 1) == '_')) {
            nameStart--;
        }
        if (nameStart == nameEnd) {
            return null;
        }
        String name = t.subSequence(nameStart, nameEnd).toString();
        PsiElement leaf = file.findElementAt(nameStart);
        if (leaf == null) {
            return null;
        }
        PsiElement before = VtesPsi.prev(leaf);
        CatalogData c = CatalogData.get();
        List<CatalogData.Param> params = null;
        if (VtesPsi.is(before, VtesTokens.DOT)) {
            var props = c.properties.get(name);
            if (props != null) {
                params = props.stream().filter(CatalogData.Property::callable).map(CatalogData.Property::params)
                        .findFirst().orElse(null);
            }
        } else if (c.primitives.containsKey(name)) {
            params = c.primitives.get(name).params();
        } else if (VtesPsi.isTimingPosition(leaf) && c.timings.containsKey(name)) {
            params = c.timings.get(name).params();
        }
        if (params == null) {
            return null;
        }
        int index = commas;
        // a named argument selects its own parameter
        int segStart = lastComma >= 0 ? lastComma + 1 : open + 1;
        String segment = t.subSequence(segStart, Math.min(offset, t.length())).toString().strip();
        int colon = segment.indexOf(':');
        if (colon > 0) {
            String argName = segment.substring(0, colon).strip();
            for (int i = 0; i < params.size(); i++) {
                if (params.get(i).name().equals(argName)) {
                    index = i;
                }
            }
        }
        return new CallSite(leaf, new Sig(name, params), index);
    }
}
