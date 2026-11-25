package com.github.enerccio.vtes.intellij;

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;

import static com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey;

/** The color keys of the language; each shows up in Settings → Editor → Color Scheme → VTES Script. */
public interface VtesColors {
    TextAttributesKey KEYWORD = createTextAttributesKey("VTES_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);
    TextAttributesKey NUMBER = createTextAttributesKey("VTES_NUMBER", DefaultLanguageHighlighterColors.NUMBER);
    TextAttributesKey STRING = createTextAttributesKey("VTES_STRING", DefaultLanguageHighlighterColors.STRING);
    TextAttributesKey CARD_TEXT = createTextAttributesKey("VTES_CARD_TEXT", DefaultLanguageHighlighterColors.DOC_COMMENT);
    TextAttributesKey LINE_COMMENT = createTextAttributesKey("VTES_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT);
    TextAttributesKey BLOCK_COMMENT = createTextAttributesKey("VTES_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT);
    TextAttributesKey DISCIPLINE_INFERIOR = createTextAttributesKey("VTES_DISCIPLINE_INFERIOR", DefaultLanguageHighlighterColors.CONSTANT);
    TextAttributesKey DISCIPLINE_SUPERIOR = createTextAttributesKey("VTES_DISCIPLINE_SUPERIOR", DefaultLanguageHighlighterColors.METADATA);
    TextAttributesKey IDENTIFIER = createTextAttributesKey("VTES_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER);
    TextAttributesKey PRIMITIVE = createTextAttributesKey("VTES_PRIMITIVE", DefaultLanguageHighlighterColors.FUNCTION_CALL);
    TextAttributesKey PROPERTY = createTextAttributesKey("VTES_PROPERTY", DefaultLanguageHighlighterColors.INSTANCE_FIELD);
    TextAttributesKey TIMING = createTextAttributesKey("VTES_TIMING", DefaultLanguageHighlighterColors.LABEL);
    TextAttributesKey CONSTANT = createTextAttributesKey("VTES_CONSTANT", DefaultLanguageHighlighterColors.STATIC_FIELD);
    TextAttributesKey BOUND_NAME = createTextAttributesKey("VTES_BOUND_NAME", DefaultLanguageHighlighterColors.PREDEFINED_SYMBOL);
    TextAttributesKey TYPE = createTextAttributesKey("VTES_TYPE", DefaultLanguageHighlighterColors.CLASS_NAME);
    TextAttributesKey TAG = createTextAttributesKey("VTES_TAG", DefaultLanguageHighlighterColors.METADATA);
    TextAttributesKey TRAIT_OR_ARGUMENT = createTextAttributesKey("VTES_TRAIT_OR_ARGUMENT", DefaultLanguageHighlighterColors.PARAMETER);
    TextAttributesKey BRACES = createTextAttributesKey("VTES_BRACES", DefaultLanguageHighlighterColors.BRACES);
    TextAttributesKey PARENTHESES = createTextAttributesKey("VTES_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES);
    TextAttributesKey COMMA = createTextAttributesKey("VTES_COMMA", DefaultLanguageHighlighterColors.COMMA);
    TextAttributesKey SEMICOLON = createTextAttributesKey("VTES_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON);
    TextAttributesKey DOT = createTextAttributesKey("VTES_DOT", DefaultLanguageHighlighterColors.DOT);
    TextAttributesKey OPERATOR = createTextAttributesKey("VTES_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN);
    TextAttributesKey BAD = createTextAttributesKey("VTES_BAD", com.intellij.openapi.editor.HighlighterColors.BAD_CHARACTER);
}
