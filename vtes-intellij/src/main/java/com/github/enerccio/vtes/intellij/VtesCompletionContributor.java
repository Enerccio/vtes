package com.github.enerccio.vtes.intellij;

import com.intellij.codeInsight.AutoPopupController;
import com.intellij.codeInsight.completion.CompletionContributor;
import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionProvider;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.codeInsight.completion.InsertHandler;
import com.intellij.codeInsight.completion.InsertionContext;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.PsiElement;
import com.intellij.util.ProcessingContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;

/**
 * Context-sensitive completion from the catalog: member keywords inside a card, statement keywords and primitives inside
 * effects, timings after {@code when} / {@code on}, properties after a dot, trait names inside {@code traits}, and so on.
 */
public final class VtesCompletionContributor extends CompletionContributor {
    private static final List<String> MEMBERS = List.of("traits", "tags", "mode", "requires", "when", "target", "cost",
            "effect", "terms", "passes", "act", "replace", "limit", "holding_limit", "static", "on", "ability", "strike",
            "range", "by", "ruling", "native", "draft");
    private static final List<String> STATEMENTS = List.of("together", "if", "choose", "for each", "let", "may", "either",
            "lasting", "on", "grant");
    private static final List<String> EXPRESSION_WORDS = List.of("not", "true", "false", "and", "or", "in", "where", "if");

    public VtesCompletionContributor() {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement().withLanguage(VtesLanguage.INSTANCE),
                new CompletionProvider<>() {
                    @Override
                    protected void addCompletions(@NotNull CompletionParameters parameters, @NotNull ProcessingContext context,
                                                  @NotNull CompletionResultSet result) {
                        complete(parameters, result);
                    }
                });
    }

    private static void complete(CompletionParameters parameters, CompletionResultSet result) {
        PsiElement position = parameters.getPosition();
        CharSequence text = parameters.getOriginalFile().getText();
        int offset = parameters.getOffset();
        if (VtesPsi.STRINGS_OR_COMMENT(position)) {
            return;
        }
        CatalogData c = CatalogData.get();
        PsiElement p = VtesPsi.prev(position);
        PsiElement p2 = VtesPsi.prev(p);

        if (VtesPsi.is(p, VtesTokens.DOT)) {
            c.properties.values().forEach(list -> list.forEach(prop -> result.addElement(property(prop))));
            return;
        }
        if (VtesPsi.is(p, VtesTokens.HASH)) {
            words(result, c.words("tags"), "tag", "tag");
            return;
        }
        if (VtesPsi.is(p, VtesTokens.KEYWORD)) {
            String k = p.getText();
            switch (k) {
                case "when", "on", "until", "during" -> {
                    c.timings.values().forEach(t -> result.addElement(timing(t)));
                    return;
                }
                case "tags" -> {
                    words(result, c.words("tags"), "tag", "tag");
                    return;
                }
                case "range" -> {
                    words(result, c.words("ranges"), "range", "strike range");
                    return;
                }
                case "lasting" -> {
                    words(result, c.words("lasting_scopes"), "scope", "lasting scope");
                    return;
                }
                case "per" -> {
                    boolean first = VtesPsi.is(p2, VtesTokens.NUMBER);
                    words(result, c.words(first ? "limit_scopes" : "limit_subjects"), first ? "scope" : "subject", "limit");
                    return;
                }
                case "act" -> {
                    words(result, c.words("action_kinds"), "kind", "action kind");
                    return;
                }
                case "shared" -> {
                    words(result, c.words("tags"), "tag", "tag");
                    return;
                }
                default -> {
                }
            }
        }
        if (VtesPsi.is(p, VtesTokens.COMMA) && VtesPsi.inTagsList(position)) {
            words(result, c.words("tags"), "tag", "tag");
            return;
        }
        if (VtesPsi.is(p, VtesTokens.IDENT) && VtesPsi.isKeyword(p2, "act")) {
            words(result, c.words("directions"), "direction", "action");
            return;
        }
        if (VtesPsi.is(p, VtesTokens.COLON) && VtesPsi.is(p2, VtesTokens.IDENT)) {
            PsiElement p3 = VtesPsi.prev(p2);
            if (VtesPsi.isKeyword(p3, "target", "choose", "each")
                    || (VtesPsi.isKeyword(VtesPsi.prev(p3), "for") && VtesPsi.isKeyword(p3, "each"))) {
                c.types.values().stream().filter(CatalogData.TypeInfo::choosable)
                        .forEach(t -> result.addElement(LookupElementBuilder.create(new VtesDocTarget("type", t.name()), t.name())
                                .withTypeText("type", true).bold()));
                return;
            }
        }

        PsiElement block = VtesPsi.enclosingBlock(position);
        String header = block == null ? null : VtesPsi.blockHeader(block);
        boolean itemStart = VtesPsi.isItemStartPosition(position, text, offset);
        if (block == null) {
            if (itemStart) {
                result.addElement(keyword("card"));
            }
            return;
        }
        if ("traits".equals(header)) {
            if (itemStart) {
                VtesDocs.TRAITS.keySet().forEach(t -> result.addElement(LookupElementBuilder
                        .create(new VtesDocTarget("trait", t), t).withTypeText("trait", true)
                        .withInsertHandler((ctx, item) -> ctx.getDocument().insertString(ctx.getTailOffset(), ": "))));
            }
            return;
        }
        // named arguments of the call the caret is in
        VtesParameterInfoHandler.CallSite call = VtesParameterInfoHandler.findCall(parameters.getOriginalFile(), offset);
        if (call != null && (VtesPsi.is(p, VtesTokens.LPAREN) || VtesPsi.is(p, VtesTokens.COMMA))) {
            call.sig().params().forEach(prm -> result.addElement(LookupElementBuilder.create(prm.name() + ": ")
                    .withPresentableText(prm.name() + ":").withTypeText(prm.type(), true)
                    .withTailText(prm.optional() ? " optional" : "", true)));
        }

        if (header != null && VtesPsi.MEMBER_HEADERS.contains(header) || (header != null && header.equals("card"))) {
            if (itemStart) {
                MEMBERS.forEach(m -> result.addElement(keyword(m)));
            }
            return;
        }
        if (itemStart) {
            STATEMENTS.forEach(s -> result.addElement(keyword(s)));
            c.primitives.values().stream().filter(pr -> !pr.kind().equals("QUERY"))
                    .forEach(pr -> result.addElement(primitive(pr)));
        }
        // expression context (and a continuation line after one)
        EXPRESSION_WORDS.forEach(w -> result.addElement(keyword(w)));
        c.primitives.values().forEach(pr -> result.addElement(primitive(pr)));
        VtesPsi.boundNames().forEach(n -> result.addElement(LookupElementBuilder.create(new VtesDocTarget("bound", n), n)
                .withTypeText("bound name", true)));
        c.constants.values().forEach(k -> result.addElement(LookupElementBuilder.create(new VtesDocTarget("const", k.name()), k.name())
                .withTypeText(k.type(), true)));
    }

    private static LookupElement keyword(String word) {
        String doc = word.contains(" ") ? word.substring(0, word.indexOf(' ')) : word;
        return LookupElementBuilder.create(new VtesDocTarget("keyword", doc), word).bold();
    }

    private static void words(CompletionResultSet result, List<String> words, String kind, String type) {
        for (String w : words) {
            result.addElement(LookupElementBuilder.create(new VtesDocTarget(kind, w), w).withTypeText(type, true));
        }
    }

    private static LookupElement primitive(CatalogData.Primitive p) {
        boolean hasParams = !p.params().isEmpty();
        return LookupElementBuilder.create(new VtesDocTarget("primitive", p.name()), p.name())
                .withTailText("(" + p.params().stream().map(CatalogData.Param::toString)
                        .reduce((a, b) -> a + ", " + b).orElse("") + ")", true)
                .withTypeText(p.kind().toLowerCase() + (p.costable() ? ", cost" : ""), true)
                .withInsertHandler(parens(hasParams));
    }

    private static LookupElement property(CatalogData.Property p) {
        LookupElementBuilder b = LookupElementBuilder.create(new VtesDocTarget("property", p.owner() + "." + p.name()), p.name())
                .withTypeText(p.result(), true);
        if (p.callable()) {
            b = b.withTailText("(" + p.params().stream().map(CatalogData.Param::toString)
                    .reduce((x, y) -> x + ", " + y).orElse("") + ")  on " + p.owner(), true)
                    .withInsertHandler(parens(!p.params().isEmpty()));
        } else {
            b = b.withTailText("  on " + p.owner(), true);
        }
        return b;
    }

    private static LookupElement timing(CatalogData.Timing t) {
        LookupElementBuilder b = LookupElementBuilder.create(new VtesDocTarget("timing", t.name()), t.name())
                .withTypeText(t.kind().toLowerCase().replace('_', ' '), true);
        if (!t.bindings().isEmpty()) {
            b = b.withTailText("  binds " + String.join(", ", t.bindings().keySet()), true);
        }
        return b;
    }

    private static InsertHandler<LookupElement> parens(boolean hasParams) {
        return (ctx, item) -> {
            if (ctx.getCompletionChar() == '(' ) {
                return;
            }
            ctx.getDocument().insertString(ctx.getTailOffset(), "()");
            ctx.getEditor().getCaretModel().moveToOffset(ctx.getTailOffset() - (hasParams ? 1 : 0));
            ctx.commitDocument();
            if (hasParams) {
                AutoPopupController.getInstance(ctx.getProject()).autoPopupParameterInfo(ctx.getEditor(), null);
            }
        };
    }
}
