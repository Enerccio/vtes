package com.github.enerccio.vtes.intellij;

import java.util.Map;

/** Short explanations of the language's own words, taken from docs/dsl.md. */
final class VtesDocs {
    private VtesDocs() {
    }

    static final Map<String, String> KEYWORDS = Map.ofEntries(
            Map.entry("card", "<code>card &lt;id&gt; \"Name\" { members }</code> — one card; the id and name are the VEKN ones, one card per file."),
            Map.entry("traits", "The card's data: type, clan, capacity, disciplines, text… The script is the card; the CSVs are only an import source. Required, once, at card level."),
            Map.entry("tags", "Keyword tags (<code>unique</code>, <code>location</code>, <code>trifle</code>, <code>gun</code>, <code>wake</code>, <code>frenzy</code>…). Keywords printed on the card's first line are required."),
            Map.entry("mode", "<code>mode [pre] \"label\" { … }</code> — a mode, selected by discipline levels, a card type ([COMBAT], [REACTION]) or both. Modes must match the card text's line markers one to one; <code>mode \"label\" { … }</code> with no selector is an \"Alternatively\" use with no marker."),
            Map.entry("requires", "Extra requirement to play or use the card (a boolean expression)."),
            Map.entry("when", "<code>when &lt;timing&gt; [if &lt;bool&gt;]</code> — the window the card is used in. Without it the card type's default window applies."),
            Map.entry("target", "<code>target name: type [in zone] [where bool] [hidden]</code> — chosen as the card is played. <code>hidden</code>: not revealed (Govern the Unaligned)."),
            Map.entry("hidden", "On a <code>target</code>: the choice is not revealed to the table."),
            Map.entry("cost", "Paid before the effect; only costable primitives. \"Lock X <b>to</b> do Y\" is a cost."),
            Map.entry("effect", "What the card does (for an action card: on successful resolution). Statements run in order."),
            Map.entry("terms", "Political action: choosing the terms of the referendum, after the action succeeds."),
            Map.entry("passes", "Political action: what a passed referendum does. Sees the names <code>terms</code> bound."),
            Map.entry("act", "<code>act &lt;kind&gt; directed|undirected [at name: methuselah [where bool]] [{ modifiers }]</code> — using it is an action of that kind (bleed hunt political equip recruit employ burn other)."),
            Map.entry("replace", "<code>replace until &lt;event&gt;</code> — delayed replacement draw. Must agree with \"Do not replace until\" in the text."),
            Map.entry("until", "Names the event or window a delayed replacement waits for."),
            Map.entry("limit", "<code>limit N per &lt;scope&gt; [per &lt;subject&gt;] [shared &lt;tag&gt;]</code> — scopes: action combat round turn game unlock_cycle; subjects: card minion player."),
            Map.entry("per", "Part of <code>limit N per scope [per subject]</code>."),
            Map.entry("shared", "<code>shared &lt;tag&gt;</code> — one limit across all cards with that tag (hunting_ground)."),
            Map.entry("holding_limit", "<code>holding_limit N [tag &lt;tag&gt;]</code> — a minion can have only N of this card (or of cards with the tag)."),
            Map.entry("draft", "<code>draft { text: \"\"\"...\"\"\" mode [aus] as [cel] }</code> — what the card can do besides in a game with draft effects."),
            Map.entry("as", "<code>mode [aus] as [cel] { … }</code> in a draft block — the [cel] mode with another requirement; <code>as above</code>: the card's only mode. In the braces: what is different."),
            Map.entry("tag", "Part of <code>holding_limit N tag &lt;tag&gt;</code>."),
            Map.entry("static", "<code>static [during timing] [if bool] { modifiers }</code> — continuous while the card is in play; recomputed on every read."),
            Map.entry("during", "Restricts a <code>static</code> block to a timing window."),
            Map.entry("on", "<code>on &lt;event&gt; [if bool] { … }</code> — a trigger while the card is in play; as a statement, a delayed trigger alive for the enclosing scope."),
            Map.entry("ability", "<code>ability [\"label\"] { … }</code> — an activated ability of a card in play; needs <code>when</code> or <code>act</code>."),
            Map.entry("strike", "<code>strike [\"label\"] { range …; effect { … } }</code> — a strike the card provides."),
            Map.entry("range", "<code>range close|ranged</code> — the range of a strike the card provides."),
            Map.entry("by", "Who may use an ability, or who makes a <code>choose</code> decision (default: the controller)."),
            Map.entry("ruling", "<code>ruling \"LSJ 19980302-2\": \"note\"</code> — cites a ruling; it must be a ruling of this card or one of its groups."),
            Map.entry("native", "<code>native \"id\"</code> — escape hatch: a registered Java implementation replaces the script. Each one means the language lacks a primitive."),
            Map.entry("together", "\"and\": the effects in the block are simultaneous, one event batch, all or nothing (ENGINE-CONV-002)."),
            Map.entry("if", "Checked when reached: a later sentence re-checks what it assumes. Also the condition of <code>when</code> / <code>on</code> / <code>static</code>."),
            Map.entry("else", "The other branch of an <code>if</code>; may be followed by another <code>if</code>."),
            Map.entry("choose", "<code>choose x: type [in zone] [where bool] [by methuselah] [{ … }]</code> — a decision. Without a block, <code>x</code> is bound for the rest of the enclosing block."),
            Map.entry("for", "<code>for each x: type [in zone] [where bool] { … }</code> — over every match at once (one batch, ENGINE-CONV-008)."),
            Map.entry("each", "Part of <code>for each</code>."),
            Map.entry("let", "<code>let x = expr</code> — names a value."),
            Map.entry("may", "Optional (\"may\", \"can\"): a decision for the controller."),
            Map.entry("either", "<code>either { … } or { … }</code> — the controller picks one."),
            Map.entry("lasting", "<code>lasting &lt;scope&gt; { … }</code> — modifiers, triggers and grants that hold for: action combat round first_round turn referendum game next_unlock."),
            Map.entry("grant", "<code>grant [\"label\"] { … }</code> — gives an ability for the enclosing <code>lasting</code> scope."),
            Map.entry("in", "Zone of a <code>target</code> / <code>choose</code> / <code>for each</code>, or set membership: <code>x in { a, b }</code>."),
            Map.entry("where", "A condition restricting what can be chosen."),
            Map.entry("at", "<code>act … at m: methuselah</code> — the target Methuselah of a directed action when it is not the default."),
            Map.entry("and", "Boolean and."),
            Map.entry("or", "Boolean or (or the second branch of <code>either</code>)."),
            Map.entry("not", "Boolean not."),
            Map.entry("true", "Boolean literal."),
            Map.entry("false", "Boolean literal."));

    static final Map<String, String> BOUND = Map.ofEntries(
            Map.entry("self", "This card; the vampire on a crypt card."),
            Map.entry("you", "The controller of the card."),
            Map.entry("this", "The minion that plays or uses the card. Not bound on a master card."),
            Map.entry("bearer", "The minion the card is on."),
            Map.entry("action", "The current action (bound by action windows and action modifiers)."),
            Map.entry("referendum", "The current referendum (bound by referendum windows)."),
            Map.entry("combat", "The current combat (bound by combat windows and combat cards)."),
            Map.entry("opponent", "The opposing minion of this combat."),
            Map.entry("blocker", "The minion that blocked."),
            Map.entry("damage", "The pending damage event (damage windows)."));

    static final Map<String, String> TRAITS = Map.ofEntries(
            Map.entry("type", "Card types in brackets: <code>[ACTION MODIFIER]</code> <code>[COMBAT]</code>. Every card."),
            Map.entry("text", "The card text, a <code>\"\"\"…\"\"\"</code> string kept exactly (newlines, {errata} braces). Required; the checks read modes, keywords and \"Do not replace until\" from it."),
            Map.entry("clan", "Library: the required clan(s), comma-separated alternatives. Crypt: the clan."),
            Map.entry("disciplines", "Crypt and allies: what it has. Library: the requirement; brackets side by side = all needed, comma = alternatives."),
            Map.entry("capacity", "Crypt: the vampire's capacity (required)."),
            Map.entry("sect", "Crypt: Camarilla, Sabbat, Anarch, Independent, Laibon."),
            Map.entry("title", "Crypt: prince, justicar, primogen…"),
            Map.entry("city", "Crypt: the city of a title, a string."),
            Map.entry("group", "Crypt: the group number, or ANY."),
            Map.entry("advanced", "Crypt: an advanced version of the vampire."),
            Map.entry("pool_cost", "Library: pool cost (a number or X)."),
            Map.entry("blood_cost", "Library: blood cost (a number or X)."),
            Map.entry("conviction_cost", "Library: conviction cost (a number or X)."),
            Map.entry("burn_option", "Library: the card has a burn option."),
            Map.entry("requirement", "A vteslibmeta requirement the importer could not translate, kept until it is written as <code>requires</code>."),
            Map.entry("life", "Allies and retainers: starting life."),
            Map.entry("strength", "Allies and retainers: strength."),
            Map.entry("bleed", "Allies and retainers: bleed."),
            Map.entry("plays_as_capacity", "Allies: the capacity it counts as when playing cards as a vampire."));
}
