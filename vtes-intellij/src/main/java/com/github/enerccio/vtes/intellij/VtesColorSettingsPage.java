package com.github.enerccio.vtes.intellij;

import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.options.colors.AttributesDescriptor;
import com.intellij.openapi.options.colors.ColorDescriptor;
import com.intellij.openapi.options.colors.ColorSettingsPage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;
import java.util.Map;

/** Settings → Editor → Color Scheme → VTES Script. */
public final class VtesColorSettingsPage implements ColorSettingsPage {
    private static final AttributesDescriptor[] DESCRIPTORS = {
            new AttributesDescriptor("Keyword", VtesColors.KEYWORD),
            new AttributesDescriptor("Primitive call", VtesColors.PRIMITIVE),
            new AttributesDescriptor("Timing (when, on, until)", VtesColors.TIMING),
            new AttributesDescriptor("Property or predicate", VtesColors.PROPERTY),
            new AttributesDescriptor("Bound name (self, you, this, action…)", VtesColors.BOUND_NAME),
            new AttributesDescriptor("Constant (clan, sect, title, kind)", VtesColors.CONSTANT),
            new AttributesDescriptor("Type name", VtesColors.TYPE),
            new AttributesDescriptor("Tag (#gun, tags list)", VtesColors.TAG),
            new AttributesDescriptor("Trait name or named argument", VtesColors.TRAIT_OR_ARGUMENT),
            new AttributesDescriptor("Identifier", VtesColors.IDENTIFIER),
            new AttributesDescriptor("Inferior discipline / card type, lowercase ([pre])", VtesColors.DISCIPLINE_INFERIOR),
            new AttributesDescriptor("Superior discipline / card type, uppercase ([PRE])", VtesColors.DISCIPLINE_SUPERIOR),
            new AttributesDescriptor("Number", VtesColors.NUMBER),
            new AttributesDescriptor("String", VtesColors.STRING),
            new AttributesDescriptor("Card text (\"\"\"…\"\"\")", VtesColors.CARD_TEXT),
            new AttributesDescriptor("Line comment", VtesColors.LINE_COMMENT),
            new AttributesDescriptor("Block comment", VtesColors.BLOCK_COMMENT),
            new AttributesDescriptor("Braces", VtesColors.BRACES),
            new AttributesDescriptor("Parentheses", VtesColors.PARENTHESES),
            new AttributesDescriptor("Comma", VtesColors.COMMA),
            new AttributesDescriptor("Semicolon", VtesColors.SEMICOLON),
            new AttributesDescriptor("Dot", VtesColors.DOT),
            new AttributesDescriptor("Operator", VtesColors.OPERATOR),
            new AttributesDescriptor("Bad character", VtesColors.BAD)};

    private static final Map<String, TextAttributesKey> TAGS = Map.ofEntries(
            Map.entry("prim", VtesColors.PRIMITIVE),
            Map.entry("timing", VtesColors.TIMING),
            Map.entry("prop", VtesColors.PROPERTY),
            Map.entry("bound", VtesColors.BOUND_NAME),
            Map.entry("const", VtesColors.CONSTANT),
            Map.entry("type", VtesColors.TYPE),
            Map.entry("tag", VtesColors.TAG),
            Map.entry("arg", VtesColors.TRAIT_OR_ARGUMENT));

    @Override
    public @Nullable Icon getIcon() {
        return VtesFileType.INSTANCE.getIcon();
    }

    @Override
    public @NotNull SyntaxHighlighter getHighlighter() {
        return new VtesSyntaxHighlighterFactory.Highlighter();
    }

    @Override
    public @NotNull String getDemoText() {
        return """
                // Rötschreck, abridged
                card 101654 "Rötschreck" {
                  <tag>tags</tag> out_of_turn, frenzy
                  traits {
                    <arg>type</arg>: [COMBAT]
                    <arg>text</arg>: \"\"\"Only usable before range... {errata}\"\"\"
                  }
                  when <timing>strike_declared</timing>
                  target v: <type>vampire</type> where <bound>combat</bound>.<prop>involves</prop>(v)
                    and <bound>combat</bound>.<prop>strike_of</prop>(v).<prop>declared_aggravated</prop>
                  mode [pre] "Dodge" { effect { <prim>stealth</prim>(+1) } }
                  effect {
                    <prim>put_on</prim>(<bound>self</bound>, v)
                    <prim>end_combat</prim>(<arg>abort</arg>: true)
                    if not v.<prop>in_combat</prop> {
                      together { <prim>lock</prim>(v); <prim>send_to_torpor</prim>(v) }
                    }
                    for each m: methuselah where m.<prop>pool</prop> >= 2 { <prim>burn_pool</prim>(m, 1) }
                    <prim>bleed</prim>(<const>prince</const>, 2) /* block comment */
                  }
                  static { <prim>does_not_unlock</prim>(<bound>bearer</bound>) }
                  on <timing>unlock_phase</timing>(<bound>bearer</bound>.<prop>controller</prop>) { <prim>burn</prim>(<bound>self</bound>) }
                  ruling "LSJ 20010814": "note"
                }
                """;
    }

    @Override
    public @Nullable Map<String, TextAttributesKey> getAdditionalHighlightingTagToDescriptorMap() {
        return TAGS;
    }

    @Override
    public AttributesDescriptor @NotNull [] getAttributeDescriptors() {
        return DESCRIPTORS;
    }

    @Override
    public ColorDescriptor @NotNull [] getColorDescriptors() {
        return ColorDescriptor.EMPTY_ARRAY;
    }

    @Override
    public @NotNull String getDisplayName() {
        return "VTES Script";
    }
}
