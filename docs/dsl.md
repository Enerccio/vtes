# The card scripting language

How a card's behaviour is written. Why an external DSL at all is in `design.md` → Card scripting. The grammar is
`vtes-dsl/src/main/antlr4/.../Vtes.g4`, the vocabulary (primitives, properties, timings, constants, word lists) is
`vtes-dsl/src/main/java/.../catalog/Catalog.java`, and the scripts are `cards/*.vtes`.

Pipeline: `ScriptParser` (text → AST, syntax errors) → `CardDataCheck` (script vs CSV text and rulings) → `Compiler`
(names resolved, types checked, card-level members merged into modes) → `Ir.ScriptSet`, which the engine will interpret.
`CardScripts.compileDirectory` runs it all; `CardScriptsTest` runs it over `cards/` on every build.

## What comes from data, not scripts

Costs (pool, blood), required disciplines and clan, the `vteslibmeta.csv` requirements (e.g. "prince,justicar"), card
types, crypt capacity, disciplines, sect and title. A crypt card whose text is only its sect and title needs no script.

## A card

```
card 101223 "Mirror Walk" {          // id and the CSV name; both are checked
  replace until discard_phase(you)   // "Do not replace until your next discard phase."
  mode [tha] { effect { stealth(+1) } }
  mode [THA] {
    effect {
      stealth(+1)
      on blocked_before_resolution { together { lock(blocker); end_action() } }
    }
  }
}
```

Members at card level apply to every mode. A card with no `mode` has one implicit mode.

| Member | Meaning |
|---|---|
| `tags a, b` | Keyword tags (`unique`, `location`, `trifle`, `gun`, `wake`, `frenzy`, …). Keywords printed on the card's first line are required (`CardDataCheck`). |
| `mode [pre] "label" { … }` | A mode, selected by discipline levels (`[cel][pre]`: both), a card type (`[COMBAT]`, `[REACTION]`, `[ACTION MODIFIER]`), or both. Modes must match the card text's line markers one to one. The label tells apart modes with the same selector (Second Tradition). |
| `requires <bool>` | Extra requirement to play/use. |
| `when <timing> [if <bool>]` | The window it is used in. Without it, the card type's default window applies. |
| `target <name>: <type> [in <zone>] [where <bool>] [hidden]` | Chosen as played. `hidden`: not revealed (Govern the Unaligned). |
| `cost { … }` | Paid before the effect; only costable primitives. "Lock X **to** do Y" is a cost. |
| `effect { … }` | What it does (for an action card: on successful resolution). |
| `act <kind> directed\|undirected [{ modifiers }]` | Using it is an action of that kind; the block holds the action's own modifiers (`+1 stealth action`). Kinds: `bleed hunt political equip recruit employ burn other`. |
| `terms { … }` / `passes { … }` | Political action: choosing the terms (after the action succeeds), and what a passed referendum does. `passes` sees the names `terms` bound. |
| `replace until <event>` | Delayed replacement draw. Must agree with "Do not replace until" in the text. |
| `limit N per <scope> [per <subject>] [shared <tag>]` | Scopes `action combat round turn game unlock_cycle`; subject `card` (default) `minion player`; `shared hunting_ground`: one limit across all cards with that tag. |
| `holding_limit N [tag <tag>]` | A minion can have only N of this card (or of cards with the tag). |
| `static [during <timing>] [if <bool>] { modifiers }` | Continuous, while the card is in play; recomputed on every read. |
| `on <event> [if <bool>] { … }` | Trigger while the card is in play. |
| `ability ["label"] { … }` | An activated ability of a card in play: needs `when` or `act`. `by <methuselah>` says who may use it (default: the controller). |
| `strike ["label"] { [range close\|ranged] effect { … } }` | A strike the card provides. |
| `ruling "LSJ 19980302-2": "note"` | Cites a ruling; it must be a ruling of this card or one of its groups. |
| `native "id"` | Escape hatch: a registered Java implementation replaces the script. |

## Statements

Statements in a block run **in order**, each a full event through the pipeline: one statement per sentence of card
text. Effects joined by "and" in one sentence go in `together { … }` (one event batch, all or nothing).
This is ENGINE-CONV-002 (`design.md`).

| Statement | Meaning |
|---|---|
| `prim(args)` | A primitive from the catalog. |
| `together { … }` | "and": simultaneous. |
| `if <bool> { … } else { … }` | Checked when reached: a later sentence re-checks what it assumes (Rötschreck's `if not v.in_combat`). |
| `choose x: <type> [in <zone>] [where <bool>] [by <methuselah>] [{ … }]` | A decision. Without a block, `x` is bound for the rest of the enclosing block. Choosing an `int` needs a `where` that bounds it. |
| `for each x: <type> [in <zone>] [where <bool>] { … }` | Over every match **at once** (one batch; ENGINE-CONV-008). |
| `let x = <expr>` | Names a value. |
| `may { … }` | Optional ("may", "can"): a decision. |
| `either { … } or { … }` | The controller picks one. |
| `lasting <scope> { … }` | Modifiers, `on` triggers and `grant`s that hold for `action combat round first_round turn referendum game next_unlock`. |
| `on <event> [if <bool>] { … }` | A delayed trigger, alive as long as the enclosing scope (by default the current action). |
| `grant ["label"] { … }` | Gives an ability for the enclosing `lasting` scope. |

Where statements are allowed: `effect`, `terms`, `passes` and trigger bodies take effects and modifiers (a modifier
there lasts the current action); `cost` takes costable primitives, `choose`, `either`, `together`; `static` and `act`
take modifiers only; `lasting` takes modifiers, `on` and `grant`.

## Expressions and names

Literals: `2`, `+1`, `"Blood Doll"`, `true`, `[aus]` / `[AUS]` (a discipline level: `v.has([aus])` is any level,
`[AUS]` superior), `#gun` (a tag). Operators: `+ - * /`, `== != < <= > >=`, `and or not`, `x in { a, b }`.
Properties: `v.blood`, `v.clan`, `action.acting.controller`, and predicates with arguments: `v.younger_than(this)`,
`referendum.has_cast(v)`, `points.of(m)`. Queries: `uncontrolled(you)`, `torpor()`, `library(you)`, `allocate(4, …)`.

Constants: clans (`Toreador`, `Tremere_antitribu`; `Follower_of_Set` is the Ministry), sects (`Camarilla`), titles
(`prince`, `justicar`, `inner_circle`), action kinds (`bleed`, `political`), card types (`Equipment`, `Action_Modifier`).

Bound names: `self` (this card; the vampire on a crypt card), `you` (the controller), `this` (the minion that plays or
uses it), `bearer` (the minion the card is on), plus what the window binds: `action`, `referendum`, `combat`,
`opponent`, `blocker`, `damage`. A card type binds its default window's names (an action modifier has `action`, a
combat card has `combat` and `opponent`). Using a name the window does not bind is an error (`this` on a master card).

Arguments: up to as many positional arguments as there are required parameters fill the required ones
(`bleed(+1)`); more fill all parameters in order (`bleed(self, +1)`); named arguments fill the rest
(`stealth(+1, even_if_not_needed: true)`). A left-out optional argument is null in the IR, and the engine supplies the
default (for `bleed`, `stealth`, `intercept`, `votes`: this minion).

Types: `int bool string card minion vampire methuselah clan sect title` (choosable), and `action referendum combat strike
damage discipline tag zone allocation`. A vampire fits where a minion is expected, a minion where a card is.

## Versions

Every compiled card carries `version`, a hash of its script text, and the script set carries one hash over all of them.
A game log records the set version (with the engine version) so a replay can tell when the scripts it was played with
have changed (`design.md` → Bots, training data).

## Adding a card

1. Write it in `cards/<deck or theme>.vtes`, one statement per sentence of the CSV text, "and" groups in `together`.
2. Cite the rulings that shaped the script with `ruling`.
3. If something is missing, add it to `Catalog` with a doc string (a primitive is something the engine implements once);
   record a choice the rules leave open as an `ENGINE-CONV-NNN` in `design.md`.
4. `mvn test -pl vtes-dsl -am`.
