package com.github.enerccio.vtes.intellij;

import com.intellij.psi.PsiComment;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiWhiteSpace;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** Small navigation helpers over the flat token tree. */
final class VtesPsi {
    static final Set<String> BOUND_NAMES = Set.of("self", "you", "this", "bearer", "action", "referendum", "combat",
            "opponent", "blocker", "damage");
    static final Set<String> MEMBER_HEADERS = Set.of("card", "mode", "ability", "strike", "grant");

    private VtesPsi() {
    }

    static @Nullable PsiElement prev(@Nullable PsiElement e) {
        PsiElement p = e == null ? null : PsiTreeUtil.prevLeaf(e);
        while (p != null && (p instanceof PsiWhiteSpace || p instanceof PsiComment || isDummy(p))) {
            p = PsiTreeUtil.prevLeaf(p);
        }
        return p;
    }

    static @Nullable PsiElement next(@Nullable PsiElement e) {
        PsiElement p = e == null ? null : PsiTreeUtil.nextLeaf(e);
        while (p != null && (p instanceof PsiWhiteSpace || p instanceof PsiComment)) {
            p = PsiTreeUtil.nextLeaf(p);
        }
        return p;
    }

    private static boolean isDummy(PsiElement p) {
        return false;
    }

    static boolean STRINGS_OR_COMMENT(PsiElement e) {
        IElementType t = e.getNode().getElementType();
        return VtesTokens.STRINGS.contains(t) || VtesTokens.COMMENTS.contains(t);
    }

    static boolean is(@Nullable PsiElement e, IElementType type) {
        return e != null && e.getNode().getElementType() == type;
    }

    static boolean isKeyword(@Nullable PsiElement e, String... words) {
        if (!is(e, VtesTokens.KEYWORD)) {
            return false;
        }
        for (String w : words) {
            if (e.getText().equals(w)) {
                return true;
            }
        }
        return false;
    }

    /** The word of a {@code when} / {@code on} / {@code until} / {@code during} clause: a timing name. */
    static boolean isTimingPosition(PsiElement e) {
        return isKeyword(prev(e), "when", "on", "until", "during");
    }

    static boolean inTagsList(PsiElement e) {
        PsiElement p = prev(e);
        while (p != null) {
            if (isKeyword(p, "tags")) {
                return true;
            }
            if (!is(p, VtesTokens.COMMA)) {
                return false;
            }
            PsiElement name = prev(p);
            if (!is(name, VtesTokens.IDENT)) {
                return false;
            }
            p = prev(name);
        }
        return false;
    }

    /** The innermost enclosing {...} block of the element, or null at the top level. */
    static @Nullable PsiElement enclosingBlock(PsiElement e) {
        for (PsiElement p = e.getParent(); p != null; p = p.getParent()) {
            if (p.getNode() != null && p.getNode().getElementType() == VtesTokens.BLOCK) {
                return p;
            }
        }
        return null;
    }

    /** The first word of the item a block belongs to ({@code effect}, {@code mode}, {@code if}…), or null. */
    static @Nullable String blockHeader(PsiElement block) {
        PsiElement first = null;
        PsiElement p = prev(block.getFirstChild());
        while (p != null && !is(p, VtesTokens.LBRACE) && !is(p, VtesTokens.RBRACE) && !is(p, VtesTokens.SEMI)) {
            first = p;
            p = prev(p);
        }
        return first == null ? null : first.getText();
    }

    static boolean isItemStartPosition(PsiElement position, CharSequence text, int offset) {
        PsiElement p = prev(position);
        if (p == null || is(p, VtesTokens.LBRACE) || is(p, VtesTokens.RBRACE) || is(p, VtesTokens.SEMI)) {
            return true;
        }
        for (int i = Math.min(offset, text.length()) - 1; i >= p.getTextRange().getEndOffset(); i--) {
            if (text.charAt(i) == '\n') {
                return true;
            }
        }
        return false;
    }
}
