package com.github.enerccio.vtes.intellij;

import com.intellij.lang.documentation.DocumentationMarkup;
import com.intellij.lang.documentation.AbstractDocumentationProvider;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.impl.FakePsiElement;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.stream.Collectors;

/** Quick documentation (hover, Ctrl+Q, the completion popup) for primitives, properties, timings and keywords. */
public final class VtesDocumentationProvider extends AbstractDocumentationProvider {

    /** The stand-in element for a completion item (it has no place in the file). */
    private static final class LookupDoc extends FakePsiElement {
        private final PsiElement context;
        final VtesDocTarget target;

        LookupDoc(PsiElement context, VtesDocTarget target) {
            this.context = context;
            this.target = target;
        }

        @Override
        public PsiElement getParent() {
            return context;
        }

        @Override
        public String getName() {
            return target.name();
        }
    }

    @Override
    public @Nullable PsiElement getDocumentationElementForLookupItem(PsiManager psiManager, Object object, PsiElement element) {
        return object instanceof VtesDocTarget t ? new LookupDoc(element, t) : null;
    }

    @Override
    public @Nullable PsiElement getCustomDocumentationElement(@NotNull Editor editor, @NotNull PsiFile file,
                                                              @Nullable PsiElement contextElement, int targetOffset) {
        if (contextElement != null && (VtesPsi.is(contextElement, VtesTokens.IDENT) || VtesPsi.is(contextElement, VtesTokens.KEYWORD))) {
            return contextElement;
        }
        return null;
    }

    @Override
    public @Nullable String generateDoc(PsiElement element, @Nullable PsiElement originalElement) {
        VtesDocTarget target = element instanceof LookupDoc l ? l.target : resolve(element);
        return target == null ? null : render(target);
    }

    @Override
    public @Nullable String getQuickNavigateInfo(PsiElement element, PsiElement originalElement) {
        VtesDocTarget target = element instanceof LookupDoc l ? l.target : resolve(element);
        return target == null ? null : target.kind() + " " + target.name();
    }

    private static @Nullable VtesDocTarget resolve(PsiElement e) {
        CatalogData c = CatalogData.get();
        String w = e.getText();
        if (VtesPsi.is(e, VtesTokens.KEYWORD)) {
            return VtesDocs.KEYWORDS.containsKey(w) ? new VtesDocTarget("keyword", w) : null;
        }
        if (!VtesPsi.is(e, VtesTokens.IDENT)) {
            return null;
        }
        PsiElement prev = VtesPsi.prev(e);
        PsiElement next = VtesPsi.next(e);
        if (VtesPsi.is(prev, VtesTokens.DOT)) {
            return c.properties.containsKey(w) ? new VtesDocTarget("property", c.properties.get(w).get(0).owner() + "." + w) : null;
        }
        if (VtesPsi.is(next, VtesTokens.COLON) && VtesDocs.TRAITS.containsKey(w)) {
            return new VtesDocTarget("trait", w);
        }
        if (VtesPsi.isTimingPosition(e) && c.timings.containsKey(w)) {
            return new VtesDocTarget("timing", w);
        }
        if (VtesPsi.is(prev, VtesTokens.COLON) && c.types.containsKey(w)) {
            return new VtesDocTarget("type", w);
        }
        if (c.primitives.containsKey(w)) {
            return new VtesDocTarget("primitive", w);
        }
        if (VtesPsi.boundNames().contains(w)) {
            return new VtesDocTarget("bound", w);
        }
        if (c.constants.containsKey(w)) {
            return new VtesDocTarget("const", w);
        }
        if (c.words("tags").contains(w) && (VtesPsi.inTagsList(e) || VtesPsi.is(prev, VtesTokens.HASH))) {
            return new VtesDocTarget("tag", w);
        }
        return null;
    }

    private static String render(VtesDocTarget t) {
        CatalogData c = CatalogData.get();
        StringBuilder b = new StringBuilder();
        switch (t.kind()) {
            case "primitive" -> {
                CatalogData.Primitive p = c.primitives.get(t.name());
                if (p == null) {
                    return null;
                }
                definition(b, CatalogData.signature(p.name(), p.params()) + (p.result().equals("void") ? "" : ": " + p.result()));
                content(b, p.doc().isEmpty() ? "No description yet." : esc(p.doc()));
                sections(b, "Kind", p.kind().toLowerCase() + (p.costable() ? " (allowed in a <code>cost</code> block)" : ""),
                        "Parameters", params(p.params()));
            }
            case "property" -> {
                int dot = t.name().indexOf('.');
                String owner = t.name().substring(0, dot);
                String name = t.name().substring(dot + 1);
                CatalogData.Property p = c.properties.getOrDefault(name, List.of()).stream()
                        .filter(x -> x.owner().equals(owner)).findFirst().orElse(null);
                if (p == null) {
                    return null;
                }
                definition(b, owner + "." + (p.callable() ? CatalogData.signature(name, p.params()) : name) + ": " + p.result());
                content(b, p.doc().isEmpty() ? "No description yet." : esc(p.doc()));
                List<String> also = c.properties.get(name).stream().map(CatalogData.Property::owner).filter(o -> !o.equals(owner)).toList();
                if (!also.isEmpty()) {
                    sections(b, "Also on", String.join(", ", also));
                }
                if (p.callable() && !p.params().isEmpty()) {
                    sections(b, "Parameters", params(p.params()));
                }
            }
            case "timing" -> {
                CatalogData.Timing tm = c.timings.get(t.name());
                if (tm == null) {
                    return null;
                }
                definition(b, tm.params().isEmpty() ? tm.name() : CatalogData.signature(tm.name(), tm.params()));
                content(b, tm.doc().isEmpty() ? "No description yet." : esc(tm.doc()));
                sections(b, "Usable as", switch (tm.kind()) {
                    case "WINDOW" -> "a window (<code>when</code>, <code>static during</code>)";
                    case "EVENT" -> "an event (<code>on</code>, <code>replace until</code>)";
                    default -> "a window and an event";
                }, "Binds", tm.bindings().isEmpty() ? "nothing" : tm.bindings().entrySet().stream()
                        .map(e -> "<code>" + e.getKey() + "</code>: " + e.getValue()).collect(Collectors.joining(", ")));
            }
            case "keyword" -> {
                String d = VtesDocs.KEYWORDS.get(t.name());
                if (d == null) {
                    return null;
                }
                definition(b, t.name());
                content(b, d);
            }
            case "bound" -> {
                definition(b, t.name());
                String bound = VtesDocs.BOUND.get(t.name());
                if (bound == null) {
                    bound = "Bound by " + c.timings.values().stream().filter(tm -> tm.bindings().containsKey(t.name()))
                            .map(tm -> "<code>" + tm.name() + "</code>").collect(Collectors.joining(", ")) + ".";
                }
                content(b, bound);
                sections(b, "Note", "A name is usable only when the card type or the <code>when</code> window binds it.");
            }
            case "trait" -> {
                definition(b, t.name() + ":");
                content(b, VtesDocs.TRAITS.getOrDefault(t.name(), ""));
            }
            case "type" -> {
                CatalogData.TypeInfo ti = c.types.get(t.name());
                if (ti == null) {
                    return null;
                }
                definition(b, ti.name());
                content(b, ti.choosable() ? "Choosable in <code>target</code>, <code>choose</code> and <code>for each</code>." : "Not choosable.");
                if (!ti.parent().isEmpty()) {
                    sections(b, "Fits where expected", ti.parent());
                }
            }
            case "const" -> {
                CatalogData.Constant k = c.constants.get(t.name());
                definition(b, t.name() + (k == null ? "" : ": " + k.type()));
                content(b, "A constant of the language.");
            }
            default -> {
                definition(b, t.name());
                content(b, esc(t.kind()));
            }
        }
        return b.toString();
    }

    private static void definition(StringBuilder b, String text) {
        b.append(DocumentationMarkup.DEFINITION_START).append(esc(text)).append(DocumentationMarkup.DEFINITION_END);
    }

    private static void content(StringBuilder b, String html) {
        b.append(DocumentationMarkup.CONTENT_START).append(html).append(DocumentationMarkup.CONTENT_END);
    }

    private static void sections(StringBuilder b, String... headerAndHtml) {
        b.append(DocumentationMarkup.SECTIONS_START);
        for (int i = 0; i + 1 < headerAndHtml.length; i += 2) {
            if (headerAndHtml[i + 1] == null || headerAndHtml[i + 1].isEmpty()) {
                continue;
            }
            b.append(DocumentationMarkup.SECTION_HEADER_START).append(headerAndHtml[i]).append(":")
                    .append(DocumentationMarkup.SECTION_SEPARATOR).append(headerAndHtml[i + 1])
                    .append(DocumentationMarkup.SECTION_END);
        }
        b.append(DocumentationMarkup.SECTIONS_END);
    }

    private static String params(List<CatalogData.Param> params) {
        return params.stream().map(p -> "<code>" + esc(p.name()) + "</code>: " + esc(p.type()) + (p.optional() ? " (optional)" : ""))
                .collect(Collectors.joining("<br>"));
    }

    private static String esc(String s) {
        return StringUtil.escapeXmlEntities(s);
    }
}
