# The card scripting language

How a card's behaviour is written, for developers; for people who design cards there is the [manual](#the-manual). Why an external DSL at all is in `design.md` → Card scripting. The grammar is
`vtes-dsl/src/main/antlr4/.../Vtes.g4`, the vocabulary (primitives, properties, timings, constants, word lists) is
`vtes-dsl/src/main/java/.../catalog/Catalog.java`, and the scripts are in the `vtes-scripts`
module, `vtes-scripts/src/main/resources/cards/`: one file per card, `library/<id>-<slug>.vtes` or `crypt/<id>-<slug>.vtes` (the slug is the name in lowercase
ASCII with dashes). The compiler checks one card per file, the id in the name, and the folder. Deck membership is only
in `data/decks/`.

Pipeline: `ScriptParser` (text → AST, syntax errors) → `Compiler` (traits, names resolved, types checked, card-level
members merged into modes) → `ScriptChecks` (the rules against the script's own `text`, and cited rulings) →
`Ir.ScriptSet`, which the engine will interpret.
`CardScripts.compileCardFiles` runs it all on the files `CardScriptSources.load()` finds on the classpath (folder or jar);
`vtes-scripts`' `CardScriptsTest` does that on every build.

## The script is the card

A script holds everything about its card: its data in `traits` and its behaviour in the other members. The VEKN CSVs
are only an **import source**: `ImportCards` (in `vtes-scripts`) writes a new card's skeleton (traits, the play
requirement as `requires` when it translates, an empty mode per text marker) or, with `--update`, refreshes the traits
of existing scripts after a CSV refresh. `CardScriptsTest.scriptsAgreeWithTheImportedCsv` reports any drift between
the scripts and the CSV (`CardScripts.drift`); compiling never reads the CSV.

```
mvn -q -pl vtes-scripts exec:java -Dexec.args="data/decks/v5-tremere.txt 101654"   # new cards: skeletons
mvn -q -pl vtes-scripts exec:java -Dexec.args="--update data/decks/v5-tremere.txt" # traits from the CSV again
```

```
traits {
  type: [VAMPIRE]                     // card types in brackets: [ACTION MODIFIER] [COMBAT]
  clan: Toreador                      // library: the required clan(s), comma-separated alternatives
  capacity: 8
  disciplines: [AUS] [CEL] [for] [PRE] // crypt and allies: what it has; library: the requirement,
                                      //   side by side = all needed, comma = alternatives ([aus], [dom])
  sect: Camarilla
  title: prince
  city: "Buenos Aires"
  group: 6                            // or ANY
  text: """Camarilla Prince of Buenos Aires: +1 bleed."""
}
```

The text may have marks that only say how the card is drawn: `[B]…[b]` bold, `[I]…[i]` italic, `[N]…[n]` normal (without what is bold or italic by itself). `[D]` is the same as `(D)`. The compiled card's
`text` is without the marks and with `(D)`; `written` is as it stands in the script (`CardMarkup`).

| Traits | For |
|---|---|
| `type`, `text` (required), `clan`, `disciplines` | every card |
| `pool_cost`, `blood_cost`, `conviction_cost` (a number or `X`), `burn_option`, `requirement` | library cards |
| `capacity` (required), `sect`, `title`, `city`, `group`, `advanced` | crypt cards |
| `life`, `strength`, `bleed`, `plays_as_capacity` (and `disciplines`) | allies and retainers |
| `path` (one of the four Sabbat Paths as the CSV names them: `"Caine"`, `"Cathari"`, `"Death and the Soul"`, `"Power and the Inner Voice"`) | a vampire's printed path, or the path a library card requires |

`requirement: "..."` keeps a vteslibmeta requirement the importer could not translate ("1 Gehenna", "black hand"),
until someone writes it as `requires`. `text` is a `"""..."""` string, kept exactly (newlines, `{errata}` braces);
the checks read the modes, keywords and "Do not replace until" from it.

A crypt card whose text is only its sect and title ("Camarilla Prince of Cape Town.") has a script with its traits and
nothing else. A script with no rules on a card whose text has some is an error, so a forgotten ability is caught.
Coverage is whether the file exists.

## A card

```
card 101223 "Mirror Walk" {          // id and name
  traits { type: [ACTION MODIFIER] disciplines: [tha] text: """Do not replace until ...""" }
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
| `traits { … }` | The card's data (see above). Required, once, at card level. |
| `tags a, b` | Keyword tags (`unique`, `location`, `trifle`, `gun`, `wake`, `frenzy`, …). Keywords printed on the card's first line are required (`CardDataCheck`). `usable_locked`: "usable by a locked minion", locked or not (a ready one: never in torpor), as against `requires this.locked` for "only usable by a locked minion". `announced_count`: an action card announces a number as it is played, bound as `X` and offered for each X up to the cards in hand, its `requires` bounding it (Gift of Proteus: PIB 20150428). `announced_cost`: a cost reduction its card gives is chosen as the action is announced, not when the cost is paid (Ravnos Carnival: RTR 20111202). `still_controlled`: a card put on another Methuselah's minion stays controlled by its player (Puppet Master), as a master card does. `no_action` (on a mode): a reaction "usable even though there is no action", offered in the "as played" window outside actions and combat to a ready unlocked vampire (Rewind Time [TEM]). `kept_after_new_combat`: the card's "at the end of combat" effect is not lost to a new round or a queued combat, and comes when the combat ends, between two combats (Yawp Court, ANK 20180910-1). |
| `mode [pre] "label" { … }` | A mode, selected by discipline levels (`[cel][pre]`: both), a card type (`[COMBAT]`, `[REACTION]`, `[ACTION MODIFIER]`), or both. Modes must match the card text's line markers one to one. The label tells apart modes with the same selector (Second Tradition). `mode "label" { … }` with no selector is a way to play the card that the text gives with "Alternatively" and no marker (Emergency Preparations' `mode "unlock"`, `when minion_phase(you)`: an out-of-turn master card played in your own minion phase). |
| `requires <bool>` | Extra requirement to play/use. |
| `when <timing> [if <bool>]` | The window it is used in. Without it, the card type's default window applies. |
| `target <name>: <type> [in <zone>] [where <bool>] [hidden]` | Chosen as played. `hidden`: not revealed (Govern the Unaligned). |
| `cost { … }` | Paid before the effect (of an action: when it succeeds, so a blocked one costs nothing); only costable primitives. "Lock X **to** do Y" is a cost. |
| `effect { … }` | What it does (for an action card: on successful resolution). |
| `act <kind> directed\|undirected [at <name>: methuselah [where <bool>]] [{ modifiers }]` | Using it is an action of that kind; the block holds the action's own modifiers (`+1 stealth action`) and its delayed triggers (`on action_resolved { … }`: Force of Will's damage "even if the action is blocked"). What must hold while blocks are attempted or the bleed resolves (`stealth`, `intercept`, `bleed`, `cannot_block`, `cannot_be_blocked`) stands in the block, which may name the card's targets (Red List: `cannot_block(t)`): the `effect` runs as the action resolves, too late for them, and there the script check refuses them. The target Methuselah of `at` is chosen before the card's `target`s, so a target may name it (Distraction: `target t: minion where t.controller == m`). Kinds: `bleed hunt political equip recruit employ burn other`. Every mode of an action card has one (`act other undirected` for an action of no other kind): a mode without it is never offered, and the script check refuses it. `at` chooses the target Methuselah of a directed action as it is announced, when it is not the default (a bleed's default is your prey): Kindred Spirits is `act bleed directed at m: methuselah where m != you`. As the action resolves unblocked, the card's requirements, `requires`, each `target`'s condition and the cost are checked again; if one fails the action fizzles (`action.fizzled`: successful, with no effect; its `on action_resolved` still fires). A hunt action from a card gains only the blood its effect gives (Restricted Vitae's steal); `action.hunt_successful` is whether the hunt gained blood (a successful action that gained none is not a successful hunt). |
| `terms { … }` / `passes { … }` | Political action: choosing the terms (after the action succeeds), and what a passed referendum does. `passes` sees the names `terms` bound. |
| `replace until <event>` | Delayed replacement draw. Must agree with "Do not replace until" (or "Do not replace as long as this card is in play": `replace until leaves_play`) in the text. |
| `limit N per <scope> [per <subject>] [shared <tag>]` | Scopes `action combat round turn game unlock_cycle referendum`; subject `card` (default) `minion player name mode` (the minion using it, else the minion it targets); a card played from hand counts every copy and every mode of it, so "A vampire can play only one Quickness each round" is `limit 1 per round per minion` and "Only one Ashur Tablets can be played each turn" is `limit 1 per turn` (or `per name`, which counts every copy of a card in play too), "only one Hell-for-Leather can be played at a given Discipline each combat" `limit 1 per combat per mode`; `shared hunting_ground`: one limit across all cards with that tag. Several limits all apply. "During X, do Y" allows one Y per X with the card (Rulebook p. 16): write `limit 1 per turn` (or `per action` for "during an action"). A card whose text says "During ..." fails to compile if an ability with a `when` has neither a limit nor a lock cost (a lock makes it once already). |
| `holding_limit N [tag <tag>]` | A minion can have only N of this card (or of cards with the tag). |
| `static [during <timing>] [if <bool>] { modifiers }` | Continuous, while the card is in play; recomputed on every read. |
| `on <event> [if <bool>] { … }` | Trigger while the card is in play. |
| `ability ["label"] { … }` | An activated ability of a card in play: needs `when` or `act`. `by <methuselah>` says who may use it (default: the controller). |
| `strike ["label"] { [range close\|ranged\|long\|any] effect { … } [ability { … }] }` | A strike the card provides; `range long` is usable only at long range, `range any` at either range without being a ranged strike (Nightstick's prevention). An `ability` inside it comes with the strike and is used before strikes are chosen (`when maneuver` or `when before_range`): using it chooses the strike (.44 Magnum's optional maneuver, Sniper Rifle's range setting; `design.md` → Strikes chosen early). |
| `ruling "LSJ 19980302-2": "note"` | Cites a ruling; it must be a ruling of this card or one of its groups. |
| `draft { … }` | An effect for limited play, only in a game with draft effects: [Draft effects](#draft-effects). |
| `native "id"` | Escape hatch: a registered Java implementation replaces the script. |

## Draft effects

A `draft` block holds an effect printed for limited play (`docs/draft.md`). It counts only in a game with draft effects; without them the card is as if it had no block. It stands at card level, once, on a library card.

```
draft {
  text: """[dom] As [aus] above, but do not replace until after combat."""
  mode [dom] as [aus] { replace until combat_ends }
}
```

| In the block | Meaning |
|---|---|
| `text: "…"` | The draft text. For an official card it is that of `data/draft/draft-effects.tsv` (`DraftEffectsTest`). A line's icon or clan must have its mode. |
| `mode [cel] as [aus]` | The card's mode `[aus]`, for `[cel]`: the markers take the place of the mode's own and of the card's clan, Disciplines and path. No markers (`mode as [aus]`): for anyone. |
| `mode [Tzimisce] as above` | The card's only mode, for a clan (written with spaces or `_`). |
| `mode [cel] "name" as [aus] "other"` | A name for the mode, which the option shows (`draft` when there is none), and the name of the one it repeats. |
| `mode [cel] as [aus] { … }` | The same with differences, below. |
| `mode [cel] { … }`, `mode { … }` | An effect of its own. Nothing of the card is in it but its type and its costs: what stands at card level (`act`, `replace until`, `tags`, `static`) is written again if it is meant. A card type among the markers is the type of the card in that mode: `mode [Banu Haqim] [ACTION] { act other directed … }` (Warrant). |
| nothing: `draft { }` | A master card can be played as printed without its requirements (clan, Discipline, path, `requires`). |

What stands in the braces after `as` takes the place of **the same part** of the mode or of the card level:

- `requires`, `when`, `act`, `cost`, `effect`, `terms`, `passes`, `replace until`, `limit`, `holding_limit`, `tags`: the one there was. `requires true` is no requirement. `tags` are all of them.
- `target v`: the target of that name, in its place in the order. `on enters_play`: the triggers of that timing. `ability "x"`, `strike "x"`: the one of that name.
- `static` and `ruling` come to those there are, as does anything that has no counterpart.
- An empty `on enters_play { }` or `ability "x" { }` takes away what was there.
- `traits { pool_cost: 4 }`: a `pool_cost`, `blood_cost`, `conviction_cost`, `life`, `strength` or `bleed` of its own.

A strike's condition stands in its `strike { requires … }`.

Used by draft effects:

- `static { counts_as("Aye") }`: the card counts as one of that name, wherever it is; in play only in that mode. `card.goes_by("Aye")` asks it, and `count_named_on(name, or_named: "Orun")` counts a card that is both once
  (419 Operation, Despiral). An effect of another card that puts such a card in play puts it there in that mode.
- `pass_next_referendum(you, until_next_turn: true)` (Cryptic Rider); `choose_circle(self, like: v)`: the circle of that Blood Brother (Thicker than Blood).

A target can't be taken away: write such a mode out, as an effect of its own (Gramle, Power of All). In the IR the block is `CardProgram.draft`; `CardProgram.withDraft()` is the card with these modes after its own.

## Statements

Statements in a block run **in order**, each a full event through the pipeline: one statement per sentence of card
text. An `on` that follows `enter_combat` waits from the beginning of that combat (Abuse of Power: "At the end of that combat ..."). Effects joined by "and" in one sentence go in `together { … }` (one event batch, all or nothing).
This is ENGINE-CONV-002 (`design.md`).

| Statement | Meaning |
|---|---|
| `prim(args)` | A primitive from the catalog. |
| `together { … }` | "and": simultaneous. |
| `if <bool> { … } else { … }` | Checked when reached: a later sentence re-checks what it assumes, and is skipped if that no longer holds. |
| `choose x: <type> [in <zone>] [where <bool>] [by <methuselah>] [{ … }]` | A decision. Without a block, `x` is bound for the rest of the enclosing block. Choosing an `int` needs a `where` that bounds it. |
| `for each x: <type> [in <zone>] [where <bool>] { … }` | Over every match **at once** (one batch; ENGINE-CONV-008). |
| `let x = <expr>` | Names a value. |
| `may [by <methuselah>] { … }` | Optional ("may", "can"): a decision of the controller, or of `by` ("that Methuselah can move 1 blood": Blood Trade). |
| `either [by <methuselah>] { … } or { … }` | The controller (or `by`) picks one: "that Methuselah burns 1 pool unless they burn a vampire" (Antediluvian Awakening) is `either by turn_player`. |
| `lasting <scope> { … }` | Modifiers and `grant`s that hold for `action combat round first_round turn referendum game next_unlock`. |
| `on <event> [if <bool>] { … }` | A delayed trigger. It waits until the current action is over; an event of the turn's course (`on discard_phase(you)`) until the end of the turn; `on turn_begins` until it comes. It does not stand in a `lasting`. |
| `grant ["label"] { … }` | Gives an ability for the enclosing `lasting` scope. |

A `may` that is the whole body of an `on replacing` trigger is the choice offered beside the normal replacement draw
(Shilmulo Tarot); with `instead()` outside a `may` the replacement is mandatory (Visit from the Capuchin).

Where statements are allowed: `effect`, `terms`, `passes` and trigger bodies take effects and modifiers (a modifier
there lasts the current action); `cost` takes costable primitives, `choose`, `either`, `together`; `static` and `act`
take modifiers only; `lasting` takes modifiers and `grant`.

Not every modifier works in each of these places: most of those that the engine reads from cards in play stand only in a `static`, a few only in an effect or a `lasting`. The catalog says where (`Primitive.places()`, declared with
`standing`, `passing`, `once` and `modifier` in `Catalog`; its documentation ends with "Only in static." and the like), and the compiler refuses the others with a message that names the right place: `no_action_lock` in an effect asks
for a `static` on the card. In the same way it refuses an `on` within an effect for an event that no delayed trigger is told of (`Catalog.AWAITED`), a `replace until` for one that ends no such wait (`RELEASES`), and a `static during` a
window other than combat, `during_action` and polling (`DURING`). `CatalogPlacesTest` holds the lists against the engine, and `CustomCardGamesTest` checks on scripts written at random that whatever compiles is something the engine can
run. A new modifier says its places in the catalog.

## Expressions and names

Literals: `2`, `+1`, `"Blood Doll"`, `true`, `[aus]` / `[AUS]` (a discipline level: `v.has([aus])` is any level,
`[AUS]` superior), `#gun` (a tag). Operators: `+ - * /`, `== != < <= > >=`, `and or not`, `x in { a, b }`.
Properties: `v.blood`, `v.clan`, `action.acting.controller`, and predicates with arguments: `v.younger_than(this)`,
`referendum.has_cast(v)`, `points.of(m)`. Queries: `uncontrolled(you)`, `torpor()`, `library(you)`, `allocate(4, …)`,
`limit_allocation(points, m.pool)` (keep at most that many of the allocated points, the player choosing which).

Phases of every Methuselah: `on unlock_phase(any: true) { … turn_player … }` ("During each Methuselah's unlock phase,
that Methuselah ..."). Zones: `hand(m)`, `ash_heap(m)` (`ash_heaps()` for every one: a target there, Grasp the Ghostly's
`target e: card in ash_heaps() where ...`, a target being otherwise chosen among cards in play), `library(m)`, `uncontrolled(m)`, `torpor()`, the top of one
(`top(library(m))`, `bottom(crypt(m))`, `top_cards(zone, n)`), a selection from one (`select(hand(m), 5, by: m, exact: true)`: "discards 5 cards
of their choice"; `library_only: true` leaves out crypt cards, as Ashur Tablets' ash heap choice does), its size (`count(zone)`). `limit 1 per turn per name` counts every copy of the card ("Only one Ashur
Tablets can be played each turn"). A trigger on a "would" event replaces it with `instead()` (Visit from the Capuchin's
`on replacing(you)`).

Constants: clans (`Toreador`, `Tremere_antitribu`; `Follower_of_Set` is the Ministry), sects (`Camarilla`), titles
(`prince`, `justicar`, `inner_circle`), action kinds (`bleed`, `political`), card types (`Equipment`, `Action_Modifier`).

Costs of X: `blood_cost: X` or `pool_cost: X`. The player chooses X as the card is played, from 0 up to what they can
pay (G00032; not for equipment and retainers, which are not offered with such a cost), and `requires` narrows it (Monkey Wrench: `requires X >= 1 and X <= 3`); Awe's votes are `votes(2 * X + 1)`.

Titles: `title(bearer, prince, city: "Berlin")` on a card representing a title. A vampire holds one title (the latest
gained replaces the one it had), and two claiming the same city contest it (no title for either). `capacity(bearer, +1)`
on a title card holds only while the title does. `crypt(m)` is a Methuselah's crypt; `minion(top(crypt(you)))` treats
its top card as a vampire (Soul Gem of Etrius). `on bearer_burned { … minion … }` runs when the card's bearer is burned:
the card is kept aside, in play, and the trigger must put it somewhere.

Abilities that call a referendum: "Vampires can call a referendum to burn this card" (Anarch Revolt, Fee Stake: Perth)
is an `ability { act political undirected … passes { burn(self) } }`, with `terms` too when the card has some. It is a
political action of the vampire that takes it (one each turn, +1 stealth), and the referendum is called by no card: its
caller has no card's vote, and may discard a political action card for one like the others (`referendum.caller`,
`referendum.called_by_card`).

Windows and events added for the Milestone 5 decks: `being_ousted` (binds `ousted`: "a Methuselah with no pool", Life
Boon, an out-of-turn master card), `unlock_phase_ends` (Anarch Revolt: "by the end of the unlock phase"),
`referendum_resolved` (Hartmut Stover: once the results are tallied), `successful_bleed`, `edge_gained` (binds
`gainer`). `static during combat` and `static during during_action` hold only while one is under way, with `combat` or
`action` bound (Martina Srnankova's intercept during bleeds, Stanislava against her opponents' retainers). Retainers are
employed with `act employ` implied by their card type (Rulebook p. 22): the life is the text's "with N life", or
`starting_life(self, N)` in a mode (Homunculus [PRO]). `in_action()` is true until the action is over (Heidelberg Castle's
"cannot be used during an action"). A combat card with no strike, maneuver, press or prevention and no `when` (Claws of the
Dead) is offered before range.

Added for the Milestone 8 decks ("Unnamed with snakes", "Taste of the bitter rose"):
- Windows: `bleed_would_succeed` (the acting Methuselah alone, once the others have declined to block and to play
  reactions: Spying Mission; nothing else is played after it until the action resolves, LSJ 19980105) and the event
  `bleed_about_to_succeed` just before the bleed resolves (Spying Missions already on the vampire, +2 each);
  `blood_hunt_burns` (binds `vampire`: Lay Low, played in place of the burn; abilities too: Count Zaroff) and `diablerie_begins` (binds `diablerist`,
  `victim`: as the diablerie begins, before the diablerist takes the blood, Ritual of the Bitter Rose, ENGINE-CONV-031).
- Counters owned by a Methuselah: `add_counters(m, 1, kind: "corruption", owner: you)`, `m.counters_of("corruption", owner:
  you)`, `remove_counters(..., owner: you)` (The Platinum Protocol's counters are each Methuselah's own).
- Effects: `bleed_fails()` (the bleed burns no pool and is unsuccessful, the action still successful), `lock_failed_blockers()`
  (Faceless Night [OBF]), `gain_discard_phase_action(you, 1)`, `diablerize(v)` (Amaranth: instead of torpor in combat),
  `hand_strike(aggravated: true)`.
- Modifiers: `opposing_discipline_cost(bearer, 1, [dom], or_discipline: [pre])` (Libertas), `retarget_cost(1)` (Narrow
  Minds), `plain_equipment_cost(you, -1)` (The British Museum), `blocks_as_vampire(self, 9, 2)` (Unleash Hell's Fury: a
  card in play that attempts to block as a 9-capacity vampire with +2 intercept, locked or not), `cannot_strike(m)`,
  `cannot_play_strike_cards(m)`, `damage_at_strike_resolution(m, 1)` (Thoughts Betrayed).
- Properties: `m.infernal` (tag `infernal`: does not unlock as normal, 1 pool to unlock, Rulebook p. 41),
  `v.can_diablerise`, `m.has_retainer`, `you.controls_tagged(#location)` (Neserian), `m.ousted`,
  `action.requires_sect(Anarch)` (a baron's counts, LSJ 20080603), `action.disciplines_used_by(this)` (Dabbler, cancelled
  cards included), `combat.round`.
- Tags: `not_equipment_in_play` (Living Manse: equipment in hand, a location in play, so not burned by Donnybrook),
  `archetype` (Dabbler's holding limit), `electronic`, `inconnu`.

Added for the Milestone 9 decks ("Bedlam Asylum", "Deranged & Unchained", "Saulot for EC") and Rötschreck:
- Windows: `strike_declared` (out-of-turn master cards after a strike is declared, before strikes resolve: Rötschreck;
  `combat.strike_of(m)` is the declared strike, with `declared_aggravated` and `effective_at_range`). `static during
  polling` holds while a referendum is polled, with `referendum` bound (Maldavis). `diablerie` and `successful_hunt` are
  triggers of cards in play too (Marta, Eddie Gaines).
- Control: `take_control(v, you, until_next_unlock: true)` (Malkavian Dementia: ends as the next unlock phase starts,
  before unlocking), `take_control(v, you, until_end_of_next_action: true, must_bleed_prey: true)` (Spirit Marionette
  [OBE]: the minion is offered only bleeds of its new controller's prey, then goes back after that action).
- Effects: `attempt_block(this, any_seat: true)` (Eagle's Sight [AUS]: only the seating restriction is lifted),
  `mark(self, v)` and `self.marked` (The Rack's chosen vampire, followed out of play and back), `imprint(self, this)`
  (Derange: the acting vampire's clan and sect, copied once as it is played), `look_at_hand(you, m)` (information only).
- Modifiers: `cannot_block_vampires(self)` (Mylan Horseed), `cannot_be_blocked_by_younger(this)` and `block_cost(this, 1)`
  (Neutral Guard: blood burned as a vampire declares the attempt; one who can't pay can't block), `long_range_each_round(this)`
  (Neutral Guard [obe]: set before Immortal Grapple's next round, PIB 20120214), `cannot_gain_edge(you)` (Leverage: an Edge it
  would gain is burned instead), `damage_reduction_from_clan(self, Baali)` (Saulot), `bleed_against(you, 4, -1)` (Aranthebes:
  read against the bleed's target), `title_votes(primogen, +1)`, `clan_and_sect_from(bearer, self)` (Derange's imprint),
  `off_turn_actions(Malkavian)` and `may_block_actions_on(self, Malkavian)` (Madness Network). `discipline` may be `lasting`
  (Dive into Madness [dem]).
- Properties: `m.victory_points` (whole points), `v.copies_on(self)` (copies of the card on the vampire: Dive into
  Madness's "no more than two"), `card.marked`.
- Tags: `scarce` (Rulebook glossary: influencing it out costs 3 pool for each vampire of its clan already controlled, by
  the clans they have now), `black_hand`.

Added for Black Hand:
- Modifiers: `gains_black_hand(bearer)` (a Sabbat vampire is Black Hand: Blooding), `gains_seraph(bearer)` (Seraph),
  `every_methuselah_votes(1)` (Vox Senis), `double_blood_costs(m)` (Thin-Blooded Seer), `immune_to_tag(bearer, #frenzy)`
  (Sire's Index Finger), `does_not_unlock(self)` on a card (Corporal Reservoir), `action_cost(m, 1, directed: true)`,
  `block_cost(m, 1, without: [obt])`.
- Effects: `pass_control_counterclockwise(self, sect: Sabbat)` (The Admonitions), `pass_next_referendum(you, sect:
  Sabbat)`, `loyal_votes(this, 3)` (Loyalist: the vampire's own votes against, counted only while it does not vote for).
- Properties: `v.black_hand`, `v.seraph`, `m.intercept`, `you.ready_vampires(black_hand: true)` and `(seraph: true)`,
  `you.marked_by_named(name)`, `you.played_master_from_hand`, `card.played_in_action_by(m)`, `combat.from_directed_action`,
  `strike.dodge`, `strike.ends_combat`, `strike.ranged`, `referendum.auto_pass`.
- Timings: `card_drawn` (drawer, drawn: every draw), and `damage_dealt` binds `aggravated` and `combat`.
- Tags: `seraph`, `watchtower`, `inscription` (a card stored on it is used by its bearer as if from hand, with the
  Thaumaturgy of the Inscription's level and its cost already paid).
- `coin_dodge(m)` (Gemini's Mirror [OBF]), `last_stand(you)`, `no_effect_on(card, minion)` (Resilient Mind), and
  `auction(..., extremis: true)` (Extremis Boon).
- A requirement `this != action.acting` on an action modifier (Cloak the Gathering [OBF]) lets the acting Methuselah's other
  ready vampires play it, locked ones too. A cancel `when as_played` during an action is offered to every ready minion, an
  action modifier for the acting Methuselah's (Touch of Clarity), a reaction for the others'. A stealth or intercept
  below 0 adds none, so it is usable at any time before resolution (Aranthebes, Perfect Paragon, LSJ 20020612).

Added for Gehenna:
- Modifiers: `cannot_use_weapons(m)` (Count Germaine's opponent), `press_to_continue_cost(m, 1)` (a press to continue costs
  1 blood), `no_replacement_while_acting(m)`, `burn_instead_of_torpor(m)` (Hector Trelane), `held_in_torpor(v)` (Carver's
  hostages: no leave torpor, rescue or diablerie), `gun_additional_strike(gun)` (Caseless Rounds: an optional additional
  strike, limited, once each round when the bearer strikes with the gun, only with it), `weapon_cost(m, -1)`,
  `must_bleed(m[, basic: true])` (Chain of Command's vampires, in a `lasting turn`; `basic`: only the basic bleed, Elen Kamjian), `untargetable_without(m, [obt])`,
  `weapon_damage_by_range(gun, close, long)`; `kind_cost(..., except_tag:)`, `blocker_cost(..., vampires_only: true)`,
  `directed_action_cost(..., except_clan:)`, `cost_change(..., blood:)`, `become_ally(..., placeholder: true)` (the card is a
  textless ally: Spell of Life's mummies, Khazar's Diary's wraiths; with `removed: true` removed from the game when it would
  leave play, Absimiliard's Army; `controller: you` brings a card from another Methuselah's ash heap in under you),
  `ready_vampires(min_capacity:)`.
- Effects: `release_replacement(card)` (a "do not replace until" released now: Black Hand Ritual), `decline_block(m)`,
  `return_from_storage(card[, locked: true])` (Descent into Darkness: the vampire back to the region it left),
  `rearrange_equipment(p)` (Nod: each equipment to a ready minion of theirs), `make_liaison(v)` (Rise of the Nephtali: the
  unique Independent title of liaison, 4 votes; a younger rival yields at once).

Added for Kindred Most Wanted:
- Modifiers: `becomes_red_list(m)` and `not_red_list(m)` (in a `lasting game`), `steals_burning_allies(v)`,
  `immune_to_aggravated_damage(m)`, `cannot_play_tagged(m, #grapple)`, `blocks_as_ally(v)`, `recruit_as_if(v, kind)`,
  `play_as_clan(m, clan)`, `play_as_sect(m, sect)`, `kind_starting_life(...)`, `vampire_action_cost(...)`,
  `must_diablerise(v)`, `cannot_take_undirected_actions(m)`, and `cannot_be_blocked(m, by: untitled)`.
- Effects: `copy_disciplines(card, vampire)`, `remove_named_everywhere(card)`, `remove_named(zone, card, n)`.
- Queries and properties: `red_list_count()`, `count_named(zone, card)`, `action.modifier_requiring(d)`,
  `action.used_discipline(m, d)`, `card.requires_title`, `m.others_control_kind(kind)`, `combat.damage_dealt_by(m)`,
  `combat.aggravated_dealt_by(m)`.
- Timings: `awarded` (a trophy placed on a vampire), `infernal_unlock_paid` (payer), the window `influenced` (vampire: right
  after it is influenced in, for out-of-turn master cards). `press_step` and `round_ends` inside an effect run once, at that
  step of the round; `replace until turn_ends`.
- Tags: `trophy`, `cancelable_by_blocker` (the blocking minion's Methuselah may cancel the card for 1 pool), `beretta`.

Added for Tenth Anniversary and its promos:
- Modifiers: `gains_infernal(m)` (Barbaro Lucchese's taint counters, in a `lasting game`), `cannot_bleed(m)` with no
  Methuselah (Caiaphas Smith cannot bleed at all), `acting_reaction_cost(m, 1, [dom])` (Orb of Ulain: reactions requiring
  the Discipline cost 1 more blood while the minion acts, once for each card), `discard_action_replaced_at_unlock()` (Port
  Authority: a discard phase discard is replaced only as its Methuselah's next unlock phase begins, before anything
  unlocks).
- Properties: `m.red_list` (the tag `red_list`), `m.bled_since_turn_of(p, more_than: 1)` (Retribution: a bleed of more
  than that many pool).
- Queries: `whose_turn()` (the Methuselah whose turn it is: Insurance Scam's "during your turn").
- Queries and properties: `anyone()` (an ability `by anyone()`, bound as `user`), `actions_this_turn()`,
  `gehenna_cards(of:, other_than:)`, `count_with_counters(kind)`, `m.ready_minions`, `m.ready_clans`, `m.actions_this_turn`,
  `m.hunted_since_turn_of(p)`, `m.vampires_with_counters(kind)`, `v.has_named(name)`, `v.has_tagged(tag)`,
  `v.succeeded_this_turn`, `v.actions_this_turn`, `v.combat_opponent`, `combat.previous_range`, `combat.minion_of(p)`,
  `referendum.declares_title(prince)`, `card.requires_any_discipline`.
- Timings: `methuselah_ousted` (ousted), `titled_to_torpor` (vampire), `becomes_liaison` (vampire), `pool_lost` (loser,
  amount, turn_player), and the window `titled_leaves_ready` (leaving: Leadership Vacuum, as another Methuselah's ready
  titled vampire leaves the ready region). `minion_phase_ends` and `pool_lost` inside an effect last the turn, and fire once,
  when their condition holds.
- Tags: `cancelable_for_pool` (any other Methuselah may cancel the card as it is played by burning 2 pool, its cost not
  paid), `keeps_control` (The Diamond Thunderbolt: offered as control of a vampire of its holder's is about to change),
  `any_turn` (an out-of-turn master usable on its player's own turn too). The title `liaison`.
- A cost of X on an action card (Chain of Command) or an ally (Reanimated Corpse, which reads `X` as long as it is in play): each X the acting minion can pay is an action of its own, `X` bound in
  its effect, the cost paid as the action succeeds.

Added for the Milestone 10 deck ("unnamed", Baali with Maleficia):
- Maleficia [mal] and Striga [str] are "not a Discipline" (`Discipline.Kind.NOT_A_DISCIPLINE`): `discipline(bearer, [mal])`
  in a static gives the level (Maleficia: one trifle basic, `static if bearer.copies_on(self) >= 2` superior), cards
  requiring it are played as usual, but only `Kind.DISCIPLINE` counts where a text or the kernel says Discipline:
  "a card requiring a Discipline" (Blood Weakens), the Disciplines used in an action (Dabbler), an ally card's traits.
- `on state_check if not bearer.infernal { burn(self) }` (Maleficia's "Burn this card if this vampire is not infernal"): a
  state check, made at the next step boundary after any event or lasting effect; it fires again while its condition holds,
  so its body must end the condition. `not_infernal(m)` makes a minion not infernal (no printed card yet; a test card).
- `on action_resolving` inside an effect: the action begins to resolve, successful or blocked, after the last reactions
  and before its effects or the block's lock and combat ("before action resolution": Forced Awakening).
- A card trigger `on action_resolved` (Infernal Servitor: "after it performs a successful action"), raised as each action
  is resolved; `on minion_burned if you.infernal_vampires == 0` (removed when you control no infernal vampire);
  `on minion_removed` (a minion removed from the game as its Methuselah is ousted, `had_tagged` reading the cards it
  had: The Black Throne).
- Modifiers: `cannot_play_reactions(t)` (Psalm of the Damned [mal]: neither reaction cards nor reaction abilities, for the
  action), `untargetable(self, 6)` (Veneficti: not the target of a directed action by an ally or a vampire with capacity 6
  or less), `play_as_vampire(self, [dai])` now meets requirements (Infernal Servitor [DAI]: basic level only).
- Effects: `block_fails()` also undoes a successful block before its resolution (Psychomachia [dai]): no lock, no combat,
  the burned action card set aside again, the action back to state A.
- Properties: `played.strike_card` (the card played has a strike: Evil Eye [mal]), `action.reactions_played` (a reaction
  card was played in the action, cancelled ones too: Perfectionist, LSJ 20070330), `you.infernal_vampires`;
  `m.counters_of("corruption")` with no owner counts every Methuselah's.
- Tags: `demon`, `mage`, `ghoul`, `acts_when_recruited` (an ally that may act the turn it is recruited).
- A mode marker with "and/or" ("[DAI][OBF] As above, and/or gain 1 pool": I am Legion) may be scripted as two modes of the
  same marker, each named.

Added for the Milestone 11 decks ("Carna with Guns" and "fakir matador"):
- Timings: `before_votes_cast` and `after_combat` for abilities too (Fakir al Sidi, Monster); `strike_chosen` (an aim, played
  once the strike is chosen: Target Vitals), `combat_would_end` (combat would end with both minions still ready, after the
  presses or as a round ended early, not after an abort unless it is `end_combat(abort: true, replaceable: true)`, Rötschreck's: Telepathic Tracking [AUS]), `press_step` (raised as the press step
  begins: Conquer the Beast's counters), `card_being_played` (raised as a card is played, before its "as played" window,
  binding `played`: Andrew Stuart, Devil-Channel: Hands [abo]).
- Effects: `fail_referendum()` (the referendum fails whatever the votes; no polling), `aim(m, n)` (+n damage of the strike's
  own type if the strike inflicts any, and the opponent cannot press this round), `new_round()` (instead of the end of
  combat; the effects waiting for that end are lost, unlocks excepted, RTR 20020501), `persist_until_combat_ends(v)` (the
  vampire that should go to torpor goes only once combat ends, wounded as one in torpor meanwhile; three rounds with no card
  end the combat: Undead Persistence [for]), `set_counters(card, n)` (also
  in a cost, to record a value as the card is played: Machine Blitz's weapon damage), `mandatory_press(m)`, `borrow_strike(card,
  minion, discipline)` in a strike card's cost and `use_borrowed_strike()` in its strike, with the predicates
  `card.borrowable_strike(m, d)` and `m.can_borrow_strike(d)` (Blood of the Cobra [QUI]). `move_to_ready(v, no_contest: true)` brings a crypt card in
  as a vampire of its own, contesting no minion or title (Illusions of the Kindred).
- Modifiers: `open_hand(player)` (Owl Companion: that Methuselah plays with the hand face up), `rescue_cost(..., rescuer:)`
  (Frondator's rescue costs 1 blood).
- Properties: `played.targets(card)` (a card being played that targets the card: frenzy cards against Devil-Channel).
- Tags: `play_stored` (the cards stored on it are played as from the hand, seen by all, never replaced, removed from the game
  when they would be burned: The Erciyes Fragments; one card's own player only, by one minion, with
  `store(card, holder, playable_by: m)`: Echo of Harmonies [MEL]), `discard_two_combat_to_cancel` (Target Vitals: the opposing Methuselah
  may discard two combat cards to cancel it as it is played).
- A `[REFLEX]` marker in a mode selector is no Discipline: the mode is labelled `reflex` (Devil-Channel: Hands [abo]).

Added for the Jyhad crypt (the first set ported whole, `JyhadCryptTest`):
- Timings: `press` (the press step, for abilities: Marty Lechtansi's press "can only be used during the press step",
  PIB 20150121), `edge_burned_for_vote` (binds `player`: Melissa Barton).
- Effects: `gain_edge(player)` (Jazz Wentworth takes the Edge from the central area), `discard_random(zone, n)` (each
  discard replaced: Dr. Jest), `treat_as_normal(damage, n)` (Merrill Molitor).
- Modifiers: `block_any_seat(m)` (Anneke: only the seating restriction is lifted, as Eagle's Sight's), `sees_top(viewer,
  owner, "library" | "crypt")` (Tusk, Grendel, Tiberius: information only, `PlayerView.seenTop`), `votes_with(m, clan)`
  (Astrid Thomas: the clan's vampires that cast votes cast them her way at the tally), `contest_cost(player, n)` (Democritus:
  a Methuselah contesting a card with the player pays n more pool; titles, paid in blood, are untouched), `no_block_lock(m)`
  (Justine), `edge_pool_to(m)` (Heather Florent: the Edge's pool as 1 blood on her), and `kind_cost(m, "equipment", -1, of:
  "pool")` (Black Cat).
- Properties and queries: `damage.aggravated`, `m.unlocked_at_turn_start` (Dr. Jest: ready and unlocked as the turn began,
  before anything unlocked), `m.held_locked` (does not unlock as normal: Fata Amria), `action.basic` (the rulebook's own action, no card giving it: Igo the Hungry),
  `m.may_hold(card)` (no second unique copy, no more than a holding limit: Lucian's steal), `edge_uncontrolled()`.

Added for the Jyhad library (`JyhadLibraryTest`):
- `master_discipline(bearer, [cel])` in a static: a Master: Discipline card, +1 level and +1 capacity (`card.master_discipline`
  reads it, so the text's wording doesn't matter).
- A strike card's optional maneuver is an `ability { when maneuver effect { maneuver() } }` inside its `strike` block, as a
  weapon's: the card can then be played in the maneuver step for it, committing the minion to that strike (Thrown Gate).
- `press(end_only: true)`: a press only usable to end combat (Open Grate). `replace until combat_ends` ("Do not replace until
  after combat": Dodge) and `replace until action_resolved` ("Do not replace until after the action": Arson; released as the
  action ends, however it ends).
- `bleed_cap(1)` in an act block: "If more than 1 pool is bled with this action, ignore the excess" (Cat Burglary, Night
  Moves); the pool burned by the bleed is at most that, whatever the bleed amount.
- `static { bleed_burn_cap(you, 2) }`: "If you would burn more than 2 pool to a bleed, you burn 2 pool instead" (Protected
  Resources), for the Methuselah who burns the pool, after every bleed modifier; the bleed amount is unchanged, so the
  bleed is still successful. `v.bleed`: a minion's current bleed amount (Justicar Retribution's "current bleed of 3 or more").
- Dark Sovereigns crypt: `random_card(zone)` (a card at random; none if the zone is empty), `look_at(viewer, card)`
  (information only), `move_to_crypt(card)` (top of its owner's crypt), `static { loses_abilities(card) }` (no abilities,
  no statics; Klaus van der Veken), `mark(self, card)` with any card and `self.marked_card`,
  `burned_over_combat_damage(m, 3)` (Franciscus), `title_contest_cost(m, 1)` (Wilhelm Waldburg),
  `blood_cost_change(m, +1, card_type: Combat, discipline: [cel], strike: true)` (strike cards only), and `transfers` in a
  `lasting turn` (Leandro). `kind_cost(self, "ally", -1)` matches allies (and "retainer" retainers) by type.
- Dark Sovereigns library: `lose_title(v)`, `action.card_requires([nec])` (the action card requires the Discipline),
  `named_in_play("Ventrue Headquarters")`, `immune_to_melee_weapons(m)`, `damage_retainer(r, n, aggravated: true)`,
  `blocker_cost(m, 1)` (the minion pays more to attempt a block), `cannot_block_clan(m, Nosferatu)`, and `stealth` in a
  `lasting turn`; `cannot_be_blocked_by_clan(m, c)` (Clan Loyalty), `action.stealth` and `action.intercept` (as they stand
  now: Forest of Shadows, Powerbase: Berlin), `m.vampire_count(not_sect: Camarilla)`, `card.requires_clan(Toreador)`,
  `m.controls_prince_of("Paris")` (The Louvre), `vampire(card)` (a card a condition has shown to be a vampire), and
  `optional_additional_strike` in a `lasting combat` (Vial of Garou Blood); `m.oldest_capacity(Brujah)`, `card.blood_cost` (`card.paid_blood_cost`: as its minion pays it, Watenda),
  `referendum.blood_hunt_on`, `coin_flip()`, `unlock_blood_cost(m, 1)` (Whispers of the Nictuku), the event `action_taken`
  (as an action is announced: Alternate Personality, Triole's Revenge), and `end_action(fails: true)` ("the action fails":
  it reached resolution, G00157; `after_combat: true` keeps it running until the combat it starts is over, Ensconced); `on enters_play(any: true)` with `entering` bound (Giovanni and Ravnos Acceptance:
  "as any Giovanni enters play").
- `press(minion: m)`: a press for a combatant named by a card not on it (Police Department, Mob Connections); `edge_holder()`:
  the Methuselah with the Edge, for "a Methuselah can burn the Edge to ..." (`by edge_holder()`); ammo:
  `combat.strike_of(this).weapon` and `weapon_damage(weapon, +1[, aggravated: true])` in a `lasting combat`.
- `referendum.voted_for(m)` / `referendum.voted_against(m)`: the Methuselah cast votes or ballots that way through any
  source (Scorn of Adonis, Bribes; read in the action's own `on referendum_resolved`). `lasting game { ... }`: for the
  remainder of the game (Camarilla Exemplary). `first_strike(m)`: every strike of the minion has first strike (Muddled
  Vampire Hunter).
- `m.vp_since_turn_of(you)`: the Methuselah gained a victory point since your last turn (Lextalionis).
  `torpor_instead_of_hunt(v)`: a vampire that must hunt goes to torpor instead (Pulled Fangs). `influence_surcharge(n)`:
  moving a vampire from the uncontrolled region costs n more pool (Masquerade Enforcement).
- `reverse_turn_order()` (Reversal of Fortunes), `set_oust_reward(n)` (Political Flux), `pass_next_referendum(you)`
  (Cryptic Rider), `set_strength(m, n)` in a `lasting combat` (Torn Signpost: the base strength, +X added to it).
- Out-of-turn master cards in combat: `when before_range` (Frenzy) or `when torpor_replacement` (Minor Boon, binding
  `vampire`); `round_press()`, `prevent_torpor(v)`, `cannot_bleed(m, player)`, `cannot_end_by_press(m)`,
  `cannot_maneuver_to_long(m)`. Damage each round in a `lasting combat`: `damage_before_range(n[, increasing: true])`,
  `press_step_damage(m, n)`; `aggravated_combat_damage()` (Dawn Operation). `action.attempting` (a block attempt under
  way), and the torpor actions as kinds: `action.kind == rescue` (also `leave_torpor`, `diablerise`).
  `lock_voters([except: you])` (Disarming Presence).
- `torpor_at_mend(v)` (Ashes to Ashes [thn]): the vampire goes to torpor at this round's mend step, the
  `torpor_replacement` window first (Decapitate, Amaranth, Undead Persistence), and combat ends with it.
- `actions_stealth(you, 1[, vampires_only: true])` in a `lasting turn` (Psychic Veil), `close_range_each_round(m)` (Storm
  Sewers), `aggravated_as_normal(m)` (Skin of Night), `weapon.combat_uses` (Glaser Rounds), `gain_votes(you, n)` (Ventrue
  Headquarters).
- `requires this.in_torpor` offers an action card to a vampire in torpor; `torpor_block()` in its act block: blocked, no
  combat, a blocking vampire may diablerise (Rapid Healing). `cannot_block_minion(m, acting)` (Blood Bond, with `mark`).
  `grant_optional_press` outside combat goes to the action's next combat (Fast Reaction [AUS]).
- `auction(card, first[, seller:, pays_to:, top_two_pay:, credit:, half_to_bank:])`: bids for control of the card
  (ENGINE-CONV-003; Malkavian Time Auction, Hostile Takeover, Temptation of Greater Power). `numbers_game(you_max,
  others_max)` (Game of Malkav) and `guess_numbers(max)` (Malkavian Prank): numbers chosen in secret, revealed at once.
- The table: `swap_seats(a, b)` (Dramatic Upheaval), `let order = pick_seating()` in the terms and `set_seating(order)`
  (Kindred Restructure); `on turn_begins(any: true)` with `skip_turn()` (First Tradition). `on card_unlocks` (binds
  `unlocked`), `on range_determined` (binds `combat`), `no_hunt_blood(m)`, `action.hunt_gain`, `card.copies_in_play`.
  `contested()`, `let y = pick_yields()` and `yield_contests(y)` (Praxis Solomon). Tags: `stays_in_play` and
  `no_transfers` (Brainwash), `outsider` (a combat card any Methuselah may play: Nosferatu Putrescence),
  `ordered_by_acting` (the card's triggers set off together during an action are ordered by the acting Methuselah: Tension in
  the Ranks, LSJ 20090208-2), `outlasts_oust` (a card in play that stays when its player is ousted, its counters on others still active: Shatter
  the Gate), `fizzles_if_all_targets` on a mode (an action of "up to two" targets fizzling only when every target is
  gone: Lord of Serenity [for]).
- Combat: `queue_combat()` in `when combat_would_end` and `combat.queued` (Psyche!); `on weapon_inflicted` (binds
  `weapon`, `victim`, `combat`) and `weapon.combat_damage` (Wooden Stake), with `lasting torpor { does_not_unlock(v) }`
  (the minion of its first modifier, while it stays in torpor); `damage_once_each_round(m[, aggravated: true])` (Flesh of
  Marble); `burn_after_strike(gun)` (Dragon's Breath Rounds); `damage(m, n, environmental: true)` in combat;
  `grant_optional_press(m, 1, continue_only: true)` (Mighty Grapple); `draw_extra_on_replace(you)` (Infernal Pursuit).
  Tags: `represents_equipment` (a combat card put on the minion that strikes from play: Zip Gun), `strike_from_hand`
  (with it, a card whose own strike puts it on the minion, played as that strike: Molotov Cocktail), `no_ammo`.
  `set_range(long_range)` in a strike's `ability { when before_range ... }` (Sniper Rifle, with `combat.from_block_by(m)`
  and `combat.blocker_had(card)`).
- Retainers: `damage_retainer(r, n)` (a retainer loses that much life, aggravated counting as normal, and is burned at 0:
  Body of Sun), `immune_to_damage_from(retainer, minion)` (Charnas the Imp); a retainer script with an `act` is offered as
  that action beside the plain employ (Charnas on another Methuselah's minion as a +1 stealth (D) action).
  `block_without_combat()` (the block resolves, the blocker locks, no combat: Ghoul Escort's `on blocked` trigger), and
  `combat.from_bleed_against(p)` (The Spawning Pool). `damage(m, n, unpreventable: true)` from an effect in combat is
  resolved at once, mend and torpor; outside combat any damage is resolved at once with no prevention (ENGINE-CONV-035).
- `first_of_type(zone, Equipment)` (Vast Wealth); `pool_for_votes(per, you_per)` (Business Pressure); `bleed_payer(p[, card])`,
  `action.bleed_payer`, `mark_player(card, p)` and `card.marked_player` (Major Boon); `mark_targets(card)` and `action.directed_at_marked(card)` (Marked Path: the Methuselah or set of Methuselahs an action was directed at, less the controller of the card's bearer, LSJ 20100527); `take_over_action(m)` and
  `action.can_take(m)` (Mask of a Thousand Faces); `pass_next_referendum_any()` and `terms` on an action card whose `act`
  is political, naming a political action card in hand as a target (Charming Lobby); `p.controls_named(name)` (Betrayer);
  `trade()` (Succubus Club).
- Dark Sovereigns' last cards: `m.bled_since_turn_of(p)`, `card.burned_since_turn_of(p)` (The Treatment, Compel the Spirit);
  `put_ally_in_play(c, minion: m)` (a retainer back on a minion; `chooser: p`, who makes the choices of its entry:
  Set's Call); `gain_discipline_level(v)` (Vial of Elder Vitae);
  `combat_cards_as_superior(d)` (Tremere Convocation); `coerce_votes(this, X[, change: true])` (Kindred Coercion);
  `strikes_from(m, card)` in a `lasting combat` (Veiled Sight [CHI]); `first_of_type(zone, type, tag: #weapon)` and
  `equip(m, c, free: true, no_contest: true)` (Horrid Reality); the timings `blood_reduced_to_zero` (Anathema),
  `vampire_burned` (binds `burner`, `burned`: Soul Stealing [nec]) and `master_phase_ends` (Père Lachaise), and
  `combat.burned(m)` (Soul Stealing [NEC]).
- Ancient Hearts: the tags `contract` (with `m.had_tagged(#contract)`, the tags of the cards a burned minion had: Husamettin,
  and `m.contract_for(v)`: The Khabar: Honor), `undodgeable` (a strike a dodge doesn't stop: Scorpion Sting [ANI]) and
  `own_minion_phase` (an out-of-turn master card its player may also play in their own minion phase: Absolution of the
  Diabolist); `cannot_have_tagged(m, #tag)` (Iliana), `cannot_have_ranged_weapons(m, except: name)` (Anachronism);
  `requires_clan()` with no clan (a card that requires any clan); `count(zone, crypt_only: true)`; `cancel_blood_hunt()`
  in the `blood_hunt_burns` window, now offered to every Methuselah, the vampire's controller first; `choose_clan(card)`
  (Clan Impersonation), `imprint(card, m, clan_only: true)` (Revelation of the Sire) and `imprint_sect(card, sect)` (Writ
  of Acceptance): a card on a vampire giving it a clan or a sect, the latest one of each winning; the timings
  `pool_gained` (binds `gainer`: The Realm of the Black Sun) and `after_strikes` (Island of Yiaros, and a card with that
  `when`); `m.votes`; `pass_next_referendum(p, any_turn: true)` (Malkavian Rider Clause); `replace_after_combat(card)`
  (a card burned from hand, replaced only after combat: The Death of My Conscience); `strike_damage(m, n, discipline: d)`
  (only strikes from cards requiring it: Increased Strength); `move_to_crypt(c, bottom: true)` (Memory's Fading Glimpse).
  An ability whose cost is a transfer needs no limit under "During ..." (Tomb of Rameses III): the transfers are its limit.
- Sabbat: the crypt's `ballots(m, n)` (the prisci, Gratiano's +1), `cannot_take_political_actions(m)` (Gillian Krader),
  `burned_instead_of_contest(m)` (Jimmy Dunn), `cannot_gain_title(m)`, `any_discipline_basic(m)` (Ian Forestal), `aim_from_library(m)` (Mikael Birkholm: the first aim of the library offered as he chooses a gun strike, free),
  `master_discipline_superior(m)`, `must_bleed_prey(m)`, `take_control(..., until_end_of_next_turn: true)` (Ayelea), the
  rescue cost by rescued (`rescuer`, `rescued`: Mitchell), `m.failed_bleed_since_turn_of(p)` (Donatien). The library's
  combat pieces: `cannot_maneuver_to_close(m)` and `cannot_press_to_continue(m)` (Terror Frenzy), `reflect_damage(m[,
  aggravated: true])` in a `lasting round` (Blood of Acid: the striker takes the damage it inflicts, environmental, after
  a second prevention pass), `no_fortitude_prevention(m)` (Soul Burn), `first_round_strikes(m)` and `m.first_round_strikes`
  (Shotgun Ritual, Eldritch Glimmer), `swap_strike_order()` (Rapid Thought [CEL]), `rechoose_strike(m)` (Primal Instincts
  [AUS]), `strike.melee`, `combat.inflicting(m)`, `combat.aim_of(m)` (an aim's damage on the minion's strike: Riposte),
  `combat.from_action(kind)`, and the timings `strike_damage` (a window
  after the strikes' damage is set, before prevention: Twisting the Knife, Machine Blitz), `damage_inflicted` (binds
  `minion`, `amount`: Disarm, Masochism, Pulled Fangs) and `would_burn` (binds `vampire`; a window of its controller as a
  vampire would be burned by diablerie or in combat: Reform Body's `torpor_instead_of_burn()`). Elsewhere:
  `cannot_unlock(m)` (The Sleeping Mind), `cannot_play_discipline_cards(m[, discipline][, card_type])` (Mind of a Child,
  Blessing of Chaos), `discipline_as_superior(m, d)` with `choose_discipline(card)` and `card.chosen_discipline` (Infernal
  Pact), `choose_discipline(card, count: 3)` with `chosen_disciplines_superior(m, card)` (Call the Great Beast's three
  Disciplines at the superior level, all different) and `card.became_vampire` (a library card that has become a vampire),
  `forces_withdrawal(p)` (Brinksmanship: an exhausted library and a short hand at the start of the unlock phase mean an
  attempt to withdraw, a failed one ousts, a successful one ousts `p`), `play_as_title(m, title, card)` (Will of the
  Council: the minion may play a card requiring the title as if it had it, burning the card named; only that card's
  requirements see it), `as_any_clan_and_sect(m)` (Mata Hari: cards requiring a clan or a sect are played as if she were of
  it, by her and, for master cards, by her controller; only the requirements of the card being played see it;
`once_each_game: true` each clan and sect once, `traits: true` also a title, Red List, Black Hand, Seraph or flight, or
the lack of one: Vidal Jarbeaux), the tag
  `red_list` (Rulebook p. 41: marking, its action and trophies are not built), `contest_paid_by(card, p)` (Thanks for the Donation), `seize(card, location)` (Political Seizure: the card
  contests a location as its copy, and takes it when the last copy would yield), `guards_locations(m)` (Guardian Ghoul: a
  location of yours another Methuselah's card would burn, you may burn the ghoul instead), `discard_action_cost(p, n)`
  (Camarilla Threat), `rock_paper_scissors(p, stakes)` (Malkavian Game: chosen in secret, a tie played again for 1 more),
  `ready_region(p)`, `in_combat()`, `card.bleeds`, `m.lacks_discipline_for(card)` (Infernal Familiar), `p.allies_and_retainers`
  (War Ghoul) and the timing `turn_ends` (Carrion Coffin, Leather Jacket). The tag `play_stored_combat` (Shadow Court
  Satyr): the combat card stored on the card is used once each combat by it, as from hand and as a vampire with the basic
  level of one of its Disciplines, and goes back onto it after use.
  For the Sabbat War precons: `torpor_over_combat_damage(m, n)` (Kraken's Kiss), in a `lasting combat`.
- Sabbat War: `directed_action_cost(m, n)` (Ambrosio: other Methuselahs' directed actions naming the minion cost n more
  pool), `action.targets_minion_of(you, except: self)` (Talley), `action.card` (Lobotomy's recruited ally:
  `minion(action.card)`), `must_take_card_action(m)` with the tag `forced_action` and an ability named `forced` (Lunatic
  Eruption's mandatory attack), `votes_for_blood()` in a `lasting referendum` of the terms (Blood Siege),
  `mirror(card, m)` (Reality Mirror: a combat card in an ash heap playable now as if from hand),
  `become_vampire(c, 1, Sabbat, placeholder: true)` (Shock Troops: a Master: Discipline card as a vampire with its
  Discipline), `grant_optional_press(m, 1, end_only: true)`, `no_fortitude_prevention(m, equipment: true)`,
  `cannot_dodge(m)`, `drain_at_strike_resolution(m, card, 1)` and `move_blood_from_card(card, m, n)` (Darkness Within),
  `combat_disciplines_superior(m)` (Haven Affinity), `requirement_cost(m, Tzimisce, [vic], -1)` (Little Tailor of
  Prague), `m.starting_life` (Vagabond Mystic). Then: `no_action_modifiers()` (in a `lasting action`: no action modifier
  cards for the rest of the action, Blood Siege), `set_city(card, city)` and `card.city` (a city set on a card, else the
  city of the minion's title: Blood Siege's archbishop of the prince's city). `look_at` and `look_at_hand` make the cards
  known to that Methuselah (`PlayerView.card`) while they stay in the zone they were seen in. A `bleed` with no minion
  named is always the acting minion's (a reaction's "reduce the bleed by 1").
- Sabbat, later: `coerce_votes(m, 1, change: true, younger: true)` (Kindred Manipulation),
  `action.targets_minion_of(you, sect: Sabbat)` (Communal Haven: Temple), `action.targets_minion(m)` (Chanjelin Ward: the action names that minion among its targets), `action.hunt_would_gain` (Succulent Vitae, Foul Blood: a hunt about to succeed gains blood), `action.blocked_by(m, since: n)` and `action.block_count` (Forced Awakening: the blocks that succeeded, from the `n`th on), `action.attempted_block_by(m)` (Blessing of
  Chaos), `damage.initial` (Superior Mettle [FOR]), `when would_burn` on a combat card of the opposing combatant (Orgy of
  Blood: `vampire` is the ally being burned).
- Ancient Hearts, later: `cannot_use_melee_weapons(m)` (Erosion), `aggravated_melee_strikes(m)` (Blood Agony),
  `announce_cost(m, n, kind: bleed, against: p)` (Seeds of Corruption, Tainted Vitae: burned as the action is announced),
  `take_action(m, bleed_prey: true)` (The Portrait), and an `if` inside a `lasting` block, its condition read live.
- Final Nights: `shuffle_top(library(p), n)` (Anatole), `take_control(..., until_unlock_of: p)` (Parmenides),
  `cannot_be_blocked_by_clan(m, clan, younger_only: true)` (Aisling Sturbridge), `cannot_take_directed_actions(m)` with
  `ready_named("Nefertiti")` (Aabbt Kindred), `every_hand_size(n)` (Jan Pieterzoon), `no_votes_against_with_counters(kind)`
  (Khay'tall), `action_cost(m, n, kind: bleed)` (an extra blood on one kind of action), `diablerist()` in the `would_burn`
  window (Crimson Fury), `card.mummy` (the Spell of Life mummies), `maneuver(long_only: true)` (Amria), `cannot_gain_blood(m)`
  (Blood Clots, Ex Nihilo), `inflicts_no_damage(m)` (Ex Nihilo), `cannot_play_superior(m)` (Fata Amria),
  `no_target_change()` (Contingency Planning), `edge_from_bleed(p)` (Edge Vitiation), `combat.damage_last_round(m)` and
  `combat.damage_this_round(m)` (Ecstatic Agony), `action.targets_card(c)` (Haunt, Guard Duty), `not_burned()` (Left for
  Dead: an ally that would be burned stays, with at least 1 life), `directed_stealth(n)` (National Guard Support),
  `sect_intercept(Camarilla, n)` (Priestess of Sekhmet), `clan_blood_cost_change(Giovanni, -1, discipline: [nec])` (the
  Paths), `only_card_actions(m, card)` (Reality), `lift_blood_curse()` (Tajdid), `swap_blocker(m)` (Shilmulo Deception),
  `return_action_card()` (Red Herring), `blood_cost_change(m, +1, maneuver_press: true)` (Wave of Lethargy),
  `strike_damage(m, n, hand_only: true)` and `melee_only: true` (Skin of the Adder, Wendell Delburton).
  Then: `immune_to_reactions(m, [dom])` (in a `lasting action`: reaction cards requiring that Discipline can't be played
  during the minion's action, unless they give intercept: Perfect Clarity), `reflect_hand_damage(m)` (the opposing hand
  strike's damage reflected: King of the Mountain [FOR]), `first_strike(m, hand_melee: true)` (hand strikes and melee
  weapon strikes only: Veil of Silence), `hand_size(p, n, after_round: r)` (only once a round after `r` has begun:
  Relentless Pursuit), `combat.additional` (the strike being chosen is an additional strike), and the tags
  `removed_after_play` (removed from the game instead of going to the ash heap after it is played, blocked, cancelled or
  failed: Reinforcements) and `not_additional`.
- Bloodlines: `circle(self, "Chicago")` (a Blood Brother's circle, a static), `choose_circle(self)` (New Blood),
  `m.same_circle(other)` (true for the minion itself and for one of the same circle), the tag `bystander` (a combat card
  played by a minion outside the combat: Octopod; with `from_torpor`, by a vampire in torpor too: Martyr's Resilience), `dodged_backlash` (Pounce: dodged, the striker takes 1 environmental damage and the opponent gets an optional press), `block_cost(m, n, younger_only: true)` (Ferox), `block_cost(m, n, what_they_can: true)` (Archon: a blocker with too little blood burns what it has and still blocks),
  `blocker_cost(m, n, older_only: true)`, `no_additional_strikes(m)` (Rigor Mortis) and `undodgeable_strikes(m)` (Shadow
  Feint), in a `lasting` block, `damage_at_strike_resolution(..., close_only: true)`, `become_vampire(..., clan: c)`,
  `referendum.cast_for(m)`, `no_block_lock` in a `lasting` block (Read the Winds), and `on discard_phase(you)` / `on
  turn_ends` inside an effect: a trigger for the rest of this turn, fired once (Engling Fury). A slave's ability is
  `when blocked_before_resolution` with a lock cost (offered to its controller as the block is about to resolve).
  Then: `torpor_on_hand_damage(m, blood)`, `optional_press_each_round(m, end_only: true)`, `random_discard_each_round(m)`,
  `sets_range(m)`, `grant_optional_maneuver(m, 1, next_round: true)`, the tag `slave`, `mend_for(damage, n)`,
  `action.enters_combat`, `on damage_dealt` (binds `minion`, `amount`, `long_range`; before prevention),
  `unusable_equipment(card)`, `face_down(card)` (out of play for the scope, so not burned by Baal's Bloody Talons or Cleave; read as `card.face_down`), `m.put_in_play_since_turn_of(p)`, `m.was_contested`, `damage_on_strike(m, n)`,
  `may_decline_strike(m)`, `cancel_maneuvers(m)`, the tag `fortitude_burns`, `untargetable(m, requiring: [dom])`,
  `cannot_be_blocked(m, by: infernal)`.
- Camarilla Edition: `strike_damage(m, n, ranged_only: true | gun_only: true)`, `first_strike(m, gun_only: true)`,
  `wake(m, reactions: [aus])` (woken for those reactions and blocks only), `arrange_top(zone, n)`, `die_roll(sides)`,
  `no_action_lock(m, kind: recruit)`, `no_replacement_in_minion_phase(p)`, `free_slave(m)`, `count_vampires(title:)`,
  `controls_named(..., ready: true)`, `coerce_votes(..., title:)`, `coerce_votes(t, 1, change: true, any_age: true, only: self)` (Mustafa: only he is coerced, by the Toreador's controller), `when blood_gained if this.gained_blood_in_combat` / `this.gained_blood_in_action` and `slake(b, this[, in_combat: true])` (Slake the Thirst: any gain of blood in the combat or action, its player choosing which), `extra_replacement_draw(..., discipline: [aus])`, the
  timing `discard_phase_ends`, the properties `m.freed`, `m.recruited_this_turn`, `card.discarded_this_phase`, and the
  tags `investment` and `bleed_or_vote`.
- Anarchs: `steal_bonus(m, n, discipline:)`, `cannot_rescue(m)`, `combat_cards_replaced_at_unlock(m)`, `hold_cost(card)`,
  `not_mortal(m)`, `gambit(p)`, `hunt_only(m)`, `must_strike_with(m, weapon)`, `equip_stealth(card, n)`, `hunt_stealth(n)`
  (in a `lasting` block too), `change_votes(v)`, `lose_victory_point(p)`, `merge_from_crypt(v)`, `crypt_showdown(n)`,
  `empty_crypts()`, `acting_minion()`, the properties `m.merged` (an advanced vampire's [MERGED] text: members guarded by
  `self.merged`, the `[MERGED]` marker is not a mode), `action.targets_location_of(p)`, `card.holds_copy_of(c)`,
  `card.last_bearer`, `m.has_equipment_tagged(t)`, `m.may_steal_tagged(other, t)` (the other minion has such equipment that this one may have), `card.in_uncontrolled`, `v.targetable` (the current action may target the minion), `card.crypt_capacity`; new options
  `put_in_play(..., controller:)`, `equip(..., cost_change:)`, `additional_strike(..., dodge_only:)`, `additional_strike(..., weapon:)` (only usable with that weapon: Kpist m/45),
  `directed_action_cost(..., blood:)`, `votes_for_blood(clan:, sect:, min_capacity:, double_above:)`, `counter_sect(kind, clan, sect)` (a vampire of the clan
  with such counters is of the sect, over its underlying sect: Tegyrius, Vizier's allegiance counters, in a `lasting game`),
  `pick_methuselahs(..., not_marked_by:)`, `set_counters(..., kind:)`, `vampires_with(..., sect:)`,
  `play_as_vampire(..., once_each_combat:)`; the tags `hold`, `haven` (one per minion), `unmovable_while_ready`,
  `double_mend`, `play_stored_magazine`, `directed_ally_controllers` (an action directed at every other Methuselah controlling an ally: Wave of
  Insanity [DEM]), `directed_all` (an action directed at every other Methuselah, each of whom may
  block: Petra Resonance), `directed_discipline_controllers` (an undirected mode directed at every other Methuselah
  controlling a card in play that requires its Discipline: Shepherd's Innocence [ANI]), `directed_clan_controllers` (an action
  directed at every other Methuselah controlling a younger ready vampire of the clan its `target k: clan` names as it is
  announced: Condemn the Sins of the Father), `ghoul_weapon` (a retainer that may use its employer's weapon instead of its damage: Ghoul
  Retainer), `also_before_strikes` (an `after_strikes` card offered before strikes are chosen too: Blood to Water), `when_choosing_strike`
  (a mode offered with the minion's strikes as it chooses one: Disguised Weapon [OBF]), `end_of_combat` (its `on combat_ends` is an "at the end of
  combat" effect, which its controller may resolve in the "combat would end" window, before or after Telepathic Tracking or
  Psyche!: Conquer the Beast, Trap, Molotov Cocktail, Horrid Reality, Escaped Mental Patient). An action card with `directed` and no `at` whose target is a card is directed at that card's
  controller (blocked as undirected when it is your own).
- Nights of Reckoning: `cut_library(p)` (the Methuselah may cut their library once, any number of cards to the bottom, or
  none: Unity). An ability action whose cost burns conviction has its imbued name, as the action is announced, which of
  its conviction cards it burns, when they differ (Travis).
- Third Edition: the timing `before_referendum` (a political action is successful, before its terms: Yawp Court; no
  referendum if the acting vampire is then not ready); `rock_paper_scissors(..., discards: true)`; `bleed_against(...,
  clan:)`; `tag_targeting_cost(minion, #tag, pool)`; `younger_reaction_cost(minion, blood)`; `double_votes_of(p)`;
  `hand_size_by_capacity(n)`; `no_uncontrolled_transfers(p)`; `gain_superior_discipline_of(minion, p)`;
  `grant_optional_maneuver(..., this_round: true)`; `extra_replacement_draw(..., card_type:)`; `untargetable(...,
  requiring_clan:)`; `count(zone, named:)`; `ready_vampires(unlocked: true)`; `action.equips_from_hand`; `put_on` with a
  card as the holder (a card on a weapon). An `on` in an effect made with no action under way (a master card's "once this
  turn, when ...": Danse Macabre) lives for the turn and fires once.
- Sword of Caine: `no_replacement_while_unlocked(minion)` (cards its controller plays in their turn are not replaced
  until it locks or the turn ends: Hagar Stone); `cannot_react_to(minion, acting)` (Blind Spot); the blocker kind
  `small_noninfernal` (Notorious Brutality); `next_actions_stealth(p, n)` (Veil the Legions [OBF]); `tag_pool_cost(#tag,
  n)` (Guarded Rubrics); `gain_discipline_of_victim(minion, victim)` (Cloak of Blood); `announce_cost(...,
  except_hunt_and_combat: true)` (Enrage [PRE]); `merge_from_crypt(v, anywhere: true)` and `v.advanced` (Epiphany);
  `coalition_votes(v)` (Unexpected Coalition); `v.votes_cast_since_turn_of(p)` (Tribunal Judgment);
  `m.successful_recruits_this_turn` (Nocturn); `action.directed_at_without(sect)` (Kestrelle Hayes: one of the
  Methuselahs a directed action is aimed at controls no ready vampire of that sect).
- Lords of the Night: `clan_intercept(minion, clan, n)` (Paolo Sardenzo: Giovanni get +1 intercept against him);
  `cannot_be_blocked_by_counters(minion, kind, owner)` (Nakhthorheb); `discipline_cards_no_capacity(minion)`
  (Seterpenre); `immune_to_named(minion, name)` (Johann Matheson: cards of that name cannot target him);
  `block_cost(..., sect:)` (Hafsa, The Watcher); `discard_random(..., no_replacement: true)` (Lady Constancia);
  `ready_regions()` (a zone of every ready minion, for `select` of several minions: Bloodlust); `tag_pool_cost(...,
  player:)` (Therbold Realty); `unlock_cost_off_turn(minion, pool)` (Burden the Mind); `no_equipment_bleed(minion)`
  (Camera Phone); `player_bleed(p, n)` with `p.bleeds_blocked` (Dream World [PRE]: "until a bleed action is blocked");
  `immune_to_retainers(minion)` (Eyes of Blades [AUS][CEL]); `cannot_play_cards(minion)` (Fantasy World);
  `clan_discipline(clan, [NEC])` (Khazar's Diary); `cannot_block_player(minion, p)` (Lesser Boon);
  `cannot_play_named(minion, name)` (Preternatural Strength); `spent_blood_to_card(minion, card, [cel], [qui])` (Retain
  the Quick Blood); `prevent_only_by_equipment(minion)` (Strike at the True Flesh); `maneuvers_presses_only(minion)`
  (Target Leg: only from cards requiring Obfuscate, Thaumaturgy or Flight); `blood_hunt_votes_against(n)` (Urban
  Jungle); `set_next_range(range)` (Target Head); `v.diablerized_clan_since_turn_of(other, p)` (Community Justice);
  `p.controls_type(type)`; `oldest_ready_capacity(clan)`; `card.became_ally`; `card.played_requiring([aus])` (the
  mode the card is played in requires the Discipline, where `requires_discipline` reads every mode: Hide the Mind); the tags `discard_one_combat_to_cancel`,
  `setite_discount` (a mode costing Followers of Set 1 less blood: Mental Maze) and `directed_all` on a mode (Poison
  the Well of Life [QUI]). `on damage_inflicted` inside an effect is a delayed trigger of the action, fired once when its
  condition holds (Target Head: "if any damage from this strike is successfully inflicted").
- Twilight Rebellion: `acting_reaction_cost(minion, n)` with no Discipline (Nergal: every reaction card);
  `card.from_uncontrolled` (the card last entered play from an uncontrolled region: Jack Drake, Twilight Camp);
  `reduce_capacity(v)` (Elixir of Distillation: until its controller locks it with a master phase action);
  `loses_title_benefit(v)` (No Confidence); `others_tagged(#tag, except: #tag)` (Poacher's Hunting Ground);
  `allocate(..., locations_equipment: true)` with `points.of_card(c)` (Revolutionary Council); `cannot_press(minion)`
  (Shoulder Drop); `breaking_oath(minion)` and the tag `keeps_control` on a reaction mode (Sound of a Breaking Oath);
  `linked_discipline(clan, from, to)` (Treaty of Laibach, ENGINE-CONV-004); `master_cost(p, n)` (Walks-With-Might);
  the tags `path` and `derivative`; `kind_cost(..., actions_only: true)` (Charisma, Erichtho: a reduction for recruit and
  employ actions only, not for Piper's recruit); `strike_resolved`, a combat timing after a pair of strikes has resolved,
  before additional strikes and the press step (Shoulder Drop); `equipped_from_hand`, an event binding `equipper` and
  `equipment` when a minion is equipped from hand other than by an equip action of its own (Topaz with Concealed Weapon);
  `equip_action_with(card)`, true while an equip action with that card is under way (Baseball Bat's unlock).
- Keepers of Tradition: `title_wins_contest(v)`, `own_title_contest_cost(v, n)`, `v.title_contested`,
  `cannot_gain_title(v, except_anarch: true)`, `bleed_against(..., titled: true)` (Hardestadt, Rafael, Ephor, Persona
  Non Grata, Freddy Gage); `immune_to_gehenna(v)` (Karen Suadela); the tag `acts_off_turn` and
  `v.hunted_successfully_this_turn` (the Ankou); `take_control(..., until_end_of_minion_phase: true)` (Miguel
  Cordovera); the timing `card_cancelled` binding `played` and `canceller` (Johannes Castelein);
  `tagged_in_play(#tag, unique: true)` (Santaleous); `master_disciplines_trifles(p)` (Reiner Stoschka);
  `location_burn_cost(p, n)` (Hiram "Hide" DeVries); `allocate(..., vampires: true)` (Dmitra Ilyanova);
  `coerce_votes(..., any_age: true, not_acting: true)` (Kateline Nadasdy); `referendum_under_way()` (Slag);
  `immune_to_weapons(m)` (Mictlantecuhtli); `strike_at_retainer(m, r)`, a hand strike too (Target Retainer);
  `combat.stole_from(a, b)` (The Oath); `mend_aggravated(v, n)` (Repair the Undead Flesh); `by: non_zombie_allies`
  (Force of Personality); `card.printed_level([dis])` (Soul Scan); out-of-turn master cards `when vampire_burned` in the
  window after a diablerie, before the blood hunt (Subdued by the Blood); `play_as_vampire` in a `lasting` block (Leech,
  Mouthpiece); `retainer_damage(r, n)`, more damage from a retainer's own damage at strike resolution, with its
  properties (Tainted Spring); the tag `hunt_burns_target` on a card whose hunt takes blood from its target, so a "+1
  hunt" comes from the bank (Loki's Gift [PRO]); `card.puts_itself_in_play` (a card whose effect puts it in play:
  Resilient Mind answers Form of Corruption as it is played); abilities `when blood_hunt_burns` (Count Zaroff's cancel);
  `choose x: ... by p`, the choice asked of that Methuselah (Flames of Insurrection).
- Ebony Kingdom: `call_blood_hunt(v)` (Abactor); `strike_cost(m, n, against: v)` (Lucian, the Perfect);
  `life_from_bearer(r)` (Ilomba); `cannot_block_older(m)` (Kuta); `damage_cap(m, n)` (Remnant of the Endless Storm);
  `life_steal_backlash(m)` (Tunnel Runner); `cannot_cancel_frenzy(m)`, in a `lasting` block too (Taming the Beast);
  `no_cards_requiring_title(m, except_sect: Laibon)` (Hiding in the Open); `block_cost(..., allies_too: true)` and
  `directed_action_cost(..., younger_and_allies: true)`, allies paying in life; `stored_names_as_superior(m, holder)`
  (Inceptor); `play_as_title(m, prince, named: "Blood Hunt", from_ash_heap: true)` and the title constant `imperator`
  (Imperator); `action.vp_gained_by(p)` (Edge of the World); `v.burned_vampire_of_since(p)` (Rubicon); a delayed
  `on block_failed` in an effect (Familial Bond).
- Heirs to the Blood: `no_pool_gain_own_turn(p)` (The Rising); `no_equipment_intercept(m)` (Din of the Damned);
  `cannot_use_ranged_strikes(m)` (Shadowed Eyes); `no_votes_for_blood_hunt(m)` (Warding the Beast); `votes_against_cost(m,
  n)` (De Sade); `m.may_steal_tagged(other, #tag)` (Fast Hands: the other minion has such equipment this minion may have);
  `card.burned_from_play`, `card.was_placeholder` (burned while it stood for something else: Pressing Flesh) (Blessed Resilience: in an ash heap, burned from play, not from an uncontrolled region or a
  contest).
- Danse Macabre: `played.directed_at(p)` and `played.targets_card_of(p)` (Esprit de Corps: the card being played is an
  action directed at that Methuselah, or names a card they control); `allocate(n, vampires: true)` (Public Vilification).
- The Unaligned: `damage_taken_bonus(m, n)` (Dam the Heart's River [qui]: strikes and damaging effects against the minion,
  environmental damage too); the tag `affects_opponent` (a card used on the opposing minion, kept off one immune to its
  tags: Dam against Blade of Enoch); `bleed_reduce_cost(n)` in an act block (Suspension of Disbelief [CHI]);
  `combat_acting_swapped(m)` (Nar-Sheptha); `mirror(card, m, own: true)` (Spiritual Guidance); `next_influence_transfers(p,
  n)` (The Capuchin); `play_from_ash_heaps(m, Combat)` (Vestgeir); `kind_cost(..., any_of_yours: true)` (Winterlich);
  `as_any_clan_and_sect(m, titles_and_sects: true)` (Vlad Tepes); `action.blocks_declined`, now true after resolution of
  an unblocked action too (Ophidian Gaze [PRE][SER]); `action.corruption_burned_by(p)` (Rise of the Fallen);
  `action.targets_location_or_equipment` (Bulscu); `count(zone, requiring: [pro])` and `c.requires_discipline([pro])`
  (Gift of Proteus: cards requiring a Discipline); `action.block_decided(p)` (Netwar [aus]: the Methuselah declined to block
  or has a block attempt under way or made); the event `employed_by_effect` (binds `minion` and `card`: an ally or
  retainer an effect brings in for that minion, Pack Alpha or Piper; Baba Yaga).
- Anarch Unbound: the basic action to become Anarch and its event `becomes_anarch` (Hackerspace);
  `become_anarch_cost(p, n)` (Brunhilde); `sect_requirement_cost(p, Anarch, n)` (Salvador Garcia: a card requiring a baron
  requires an Anarch); `choose_discipline(card, superior_of: m)` and `m.has_superior_discipline` (Field Training);
  `blood_cost_change(..., costing_blood: true)` (Jenna Cross); `steal_bonus(..., ranged_only: true)` (The Dracon);
  `first_round_strikes(m, discipline:)` (Al-Ashrad); `requirement_cost(..., clan_only:, allies_only:)` (Inyanga);
  `p.used_discard_action` (Count Jocalo).
- Anthology: `blood_hunt_votes_on(v, n)` (Styles Margs); `edge_votes(n)` (Eat the Rich).
- Lost Kindred: `clan_requirement_cost(m, Gargoyle, -1)` (Chalcedony: cards requiring the clan cost the minion less);
  `clan_blood_cost_change(..., player: p)` (Angelique: only that Methuselah's vampires); `choose_circle(card)` on any card
  (Achilles' Heel names a circle, read by `same_circle`); `put_ally_in_play(..., cost_change: -1)` (Children of Stone
  [VIS]); the tag `burns_leaving_ready` (Righteous Aura: burned before its vampire leaves the ready region).
- Fifth Edition, Anarch and New Blood: `no_votes_against(m, title)` (Samira), `block_library_cost(m)` (Parijat),
  `edge_votes(n, player:)` and `card_votes(p, n)` (Fiorenza Savona), `blood_hunt_votes_against(n, minion:)` (Jason "Son"
  Newberry), `reactions_not_replaced(m)` (Consign to Oblivion [OBL]), the tag `unmovable` (Vial of Zapathasura's Vitae),
  and the property `locked_minions` (Elen Kamjian).
- Fall of London and New Blood II: `block_cost(..., corrupted_by: p)` (Sergio Bueno: only blockers with that Methuselah's
  corruption counters pay), `block_cost(..., sect:)`; `action.targets_marked(card)` and the tag `mithraic` (Mithraic
  Cultist: an action aimed at Mithras or a card or member of the Mithraic Mysteries); `played.targets_tagged_of(p, #tag)`
  and the tags `operation_antigen` and `announced_lock` (Mobile HQ: the location's lock is paid as the action is
  announced, kept if the action fails); `coerce_votes(..., any_age:, not_acting:, change:)`.
- Fifth Edition (Companion), Thirtieth Anniversary, New Blood III and Sabbat V5: `m.follows("Cathari")` (a Sabbat vampire
  on that Path), `you.ready_vampires(path:)` (Privileged Position), `card.path` (the Path a library card requires:
  Sakura); `m.has_card_requiring_discipline` (Aniel); `rescue_cost(n, rescuer:, non_tremere: true)` (Saulot's Healing
  Touch); the title constant `guiding_wisdom` (Saulot's Guiding Wisdom: a unique Independent title worth 2 votes);
  `clan_requirement_cost(m, clan, n, or_discipline: [obl], blood_only: true)` (Roger de Camden: cards requiring Hecata
  or Oblivion cost him 1 less blood, once for a card requiring both); `action.pool_burned_by(p)` (Věnceslava: pool the
  Methuselah burned or paid during the action, by any effect); `about_to_end()` (Hunting the Quarry [cel]: used as
  combat is about to end, so no "would end" effect that starts a new round follows; `queue_combat()` marks it too,
  ANK 20191219); the tag `split_the_veil` for Split the Veil's shared limit; `bleed_intercept` (Elder Intervention, Pack Tactics) and
  `thin_air` (Into Thin Air, Lost in Crowds) for cards a minion cannot both play in one action. `either_ability` shares one limit between a card's abilities when the text offers one or the other (Gualtiero Ghiberti: "once each turn ... +1 stealth ... or increase the damage"). An ally card's `disciplines` may name
  alternatives (`[obl], [tha]`: Freakish Conglomeration), its requirement, never Disciplines the ally has.
- Card audit: the event `card_burned` (binds `card`, `burner`, `was_ready`: the minion that burned a card in play, its
  opponent in combat or the minion whose card or ability burned it: Aye, Code of Samiel) and `in_directed_action()`;
  `disciplines_of(m, other)` (Gestalt [SAN]: plays cards as if it had the other vampire's Disciplines, without having
  them); `change_votes(v, cast_only: true)` (Distant Friend [dom][pre]: only votes already cast); the tag
  `burns_if_prevented` (Dagger); `end_combat(after_resolution: true, unless_dodged: true)` (Autonomic Mastery [DOM]);
  `action.targets_minion_of(p, ally: true)` (Ahrimane Protectorate); `prevention_bonus(equipment, n)` (Blood Tempering);
  `p.ready_unlocked_minions` (Codex of the Edenic Groundskeepers); `action.made_anarch(v)` (CrimethInc.); `damage` on a
  retainer outside combat (Cryptic Mission); `optional_additional_strike(..., hand_only: true)` (Fractura [str]);
  `press_cost(m, n)` (Decompose [THN]: the minion's own presses, both kinds); `replace until card_resolved` (Deal with
  the Devil: replaced once the card's effect is done); `card.attached` (Frozen Object [TEM] in play on its own); an
  ability of a card tagged `limited` gives a limited bleed (Donate). A mode with no marker may stand for a card's two
  forms of an action ("this is a +1 stealth (D) action if the target minion is controlled by another Methuselah":
  Charnas the Imp, Bloodstone), its name shown in quotes in the offered option.
  `m.used_shared_this_turn(#tag)` and `use_shared_this_turn(m, #tag)` (Poacher's Hunting Ground: the per-minion shared
  limit inside a loop); `card.marked_by_named("Haunt")` (a location can have only one Haunt); `discipline_level(v, [pot])`
  (Proxy Kissed: one more level, not a Master: Discipline card); `combat.played_named("Groaning Corpse")`; the mode tag
  `one_blood_less` for "as above, but this card costs 1 fewer blood" (Hay Ride, Venenation); several `holding_limit 1
  tag <t>` lines, each kept (Polaris Coach: one haven and one vehicle); `p.contests_with(you, vampire: true)` and
  `win_contest(p, name)` (Clio's Kiss); `m.recruited`, `m.recruited_by` and `bleed_bonus_vs(m, p, bleed, stealth)`
  (Hexaped); `damage(..., never_aggravated: true)` (Psychic Assault); the event `card_moved` (Journal of Hrorsh);
  `no_replacement_while_acting(m, until_discard_phase:)` (Minor Curse, Skidmark); `referendum.chose(card)` (Promise of
  1528); `m.enslaved_to(clan)` (Potio Martyrium). Equipment put on with its requirements ignored (Alastor, Bauble)
  comes in at its inferior version (G00110), with no "when equipped" effect (LSJ 20090415). `replace until methuselah_ousted(you.prey)`
  (The Rising: that Methuselah's ousting only); `grant_optional_maneuver(..., long_only: true)` (Repulsion [pre]);
  `choose_discipline(card, superior_of: m, not_superior_on: v)` (Sanguine Instruction); `ready_vampires(..., torpor:
  true)` (Marijava Thuggee); `cannot_be_blocked(m, by: titled_vampires)` (Propaganda); `count(zone, crypt_only: true)`
  counts vampires, not imbued (Mark of the Damned). `grant_optional_maneuver(..., close_only: true)` (Angel's Gift: this round, only to
  get to close range); `action.targets_clan(clan)` (Saulot's Avenging Fist); `allocate(n, minions: true)` (Will-o'-the-Wisp);
  `no_more_named(name)`, in a `lasting game`, keeps every minion from playing cards of that name (Veles' Hunt). An action
  card's own triggers after its resolution go in its effect or terms (`on referendum_resolved` there): a top-level `on` is
  only for a card in play. `on turn_begins` made by an effect waits past its turn until it fires once
  (Summon Spirit Beast [SPI]: "after the end of your next minion phase"). A strike labelled "... with first strike" has
  first strike (Talith); a weapon destroyed by a first strike loses its strike (Rulebook p. 34).
  `play_as_title(m, title, blood: n, action_only: true)` (Matteus: "burn 1 additional blood to play an action card that
  requires an archbishop or cardinal").
  The events `retainer_burned` (binds `retainer`, `former_controller`: Cursed Abattoir) and `referendum_cancelled` (binds
  `caller`, `canceller`: Johannes Castelein); the effects `remove_random_from_game(zone, n, library_only:)` (The Gate of
  Acheron) and `cancel_tagged_effects(minion, #tag)` (Tranquility Shield: the lasting effects of frenzy cards used on it end);
  the modifiers `retainer_damage_reduction(retainer, n)` (Infection, Martyr's Resilience), `kind_instead(minion, "zombie")`
  (Pressing Flesh), `cannot_enter_combat_with(minion, other)` (The Oath), `sees_hands(player)` (Pulse of the Canaille) and
  `mends_two_per_blood(minion)` (Regenerative Blood); the options `optional_additional_strike(..., discipline:)` (Valerius
  Maior), `count(..., master:)` (Angelica) and `combat.played_named(name, by:)` (this round, by that minion: The Oath);
  the properties `cost_reduced` (Alan Sovereign), `action.blood_lost_by(m)`, `action.combat_ended_by(m)` (Momentary
  Delay) and `action.reactions_unplayable(m, other)` (Shilmulo Deception); the tags `directed_predator_prey` (Blessed
  Audience), `directed_bishop_controllers` (Inquisition, ENGINE-CONV-041) and, on a mode, `repeatable_costlier` (Nocturn
  [OBT]: the action may be taken again the same turn, 1 more blood each time). A card that "counts as a master: Discipline
  card" in play has `master_discipline` (Spontaneous Power); a weapon whose strike is lent to the opposing minion
  (`strikes_from`) keeps the strike while it stays on its bearer (Meat Hook).
  The window `blood_would_gain` (binds `gainer`, `gained` and `action`): a vampire would gain blood during an action, outside
  combat (a hunt, a diablerie, a steal, a card's effect; ENGINE-CONV-042); the effect `replace_gain([n])` in it takes n of that
  blood away, or all of it, and the card gives what it says instead (Final Loosening [aus], Azrael's ability).

Bound names: `self` (this card; the vampire on a crypt card, the ally on an ally card), `you` (the controller), `this`
(the minion that plays or uses it), `bearer` (the minion the card is on), `X` (on a card whose cost is X: the X chosen as
it is played, bounded by a `requires`: Monkey Wrench's `requires X >= 1 and X <= 3`), plus what the window binds:
`action`, `referendum`, `combat`, `opponent`, `blocker`, `damage`, `played` (the card being played: `as_played`,
`paying_cost`, `card_played`), `turn_player` (whose phase it is: every phase timing). A card type binds its default window's names (an action modifier has `action`, a
combat card has `combat` and `opponent`). Using a name the window does not bind is an error (`this` on a master card).

Arguments: up to as many positional arguments as there are required parameters fill the required ones
(`bleed(+1)`); more fill all parameters in order (`bleed(self, +1)`); named arguments fill the rest
(`stealth(+1, even_if_not_needed: true)`). A left-out optional argument is null in the IR, and the engine supplies the
default (for `bleed`, `stealth`, `intercept`, `votes`: this minion).

Types: `int bool string card minion vampire methuselah clan` (choosable), and `sect title action referendum combat strike
damage discipline tag zone allocation`. A vampire fits where a minion is expected, a minion where a card is.

**Words that a parameter takes.** A parameter that is only ever given certain words has them in the catalog, each with what it means where that isn't plain (`Values`; `Catalog.values(param)`): the phase of `in_phase("master", you)`, the kind of
minion of `cannot_be_blocked(this, by: allies)`, the cost of `kind_cost(..., of: "blood")`. Another word is an error that names the right ones, or the nearest when there are many. Where a card may have a word of its own (the kinds of ally and
retainer, the Blood Brothers' circles) the list has the usual ones, and only a slip of one of them gives a warning. Names of counters, cards and cities are free. A new `STRING` parameter says which of these it is; `ParameterWordsTest` and
`ParameterValuesTest` hold the lists against the official cards and the engine.

**Messages.** A name, query, effect, moment, property or tag that doesn't exist is answered with the nearest ones; a moment used as a condition with what asks for it (`master_phase(you)` after `if`: `in_phase("master", you)`), a word without
its quotes with the quotes (`Messages`). For custom cards the compiler also warns of an ability, a `static` or a trigger that needs the card in play when the card never stays there.

## Versions

Every compiled card carries `version`, a hash of its script text, and the script set carries one hash over all of them.
A game log records the set version (with the engine version) so a replay can tell when the scripts it was played with
have changed (`design.md` → Bots, training data).

## Limits

For every script: a number must fit 32 bits. In a game (`design.md` → ENGINE-CONV-043) arithmetic stays within 1,000,000 either way,
amounts within 10,000, and a division by zero is no value: a requirement that needs it doesn't hold, a statement that needs it can't be run.

A **custom card**, a user's own (`CardScripts.compileCustom(id, source, crypt)`, `docs/custom-cards.md`), is checked further by `CustomChecks`. It
is one card with an id from 1,000,000 to 8,388,607, and has at most:

| What | At most |
|---|---|
| The script | 20,000 characters, 300 statements |
| Brackets in each other; `else if` in a row; operators in one expression (a dot is one) | 40; 40; 200 |
| A number; a text in quotes; the card's text, the only one in three quotes | 999; 200 characters, without `@` and `\|`; 2,000 characters |
| Modes | 12, or 4 with `combine_modes` (every set of them becomes a mode) |
| Abilities, triggers, statics and strikes together; tags; targets of a play | 20; 20; 4 |
| `for each` in each other; `choose` with a body in each other | 3; 6 |
| Card types; clans; disciplines | 2; 12; 12 |
| Capacity; costs, life, strength, bleed | 1 to 11; 20 |
| The name | 60 characters, without `@`, `\|`, control and direction marks |

It has no `native` and no `ruling`. Every official script but for its rulings passes these checks. Three things get a warning: a `requirement` without `requires`, equipment or a retainer with a cost of X,
and an `act` on a card whose type is not played as an action.

## Adding a card

1. Import it (`ImportCards <id>`), then write its rules in `vtes-scripts/src/main/resources/cards/library/<id>-<slug>.vtes` (or `crypt/`), one statement per sentence of its `text`, "and" groups in `together`.
2. Cite the rulings that shaped the script with `ruling`.
3. If something is missing, add it to `Catalog` with a doc string (a primitive is something the engine implements once);
   record a choice the rules leave open as an `ENGINE-CONV-NNN` in `design.md`.
4. `mvn test -pl vtes-scripts -am`.

## Editor support (IntelliJ)

`vtes-intellij/` is an IntelliJ IDEA plugin for `.vtes` files: syntax and semantic highlighting with its own color scheme page
(Settings → Editor → Color Scheme → VTES Script), folding of `{ … }` blocks, card text (`"""…"""`) and comments, brace matching,
completion that follows the context (members inside a card, statements and primitives inside an effect, timings after
`when` / `on`, properties after a dot, trait names inside `traits`, tags, scopes, types), parameter hints for calls, and quick
documentation (hover or Ctrl+Q) for primitives, properties, timings and keywords.
Its vocabulary is `vtes-intellij/src/main/resources/vtes-catalog.tsv`, written from `Catalog` by `CatalogExport`; a test in
`vtes-dsl` fails when it is stale. After changing the catalog:
```
mvn -q -o -pl vtes-dsl -am compile
java -cp vtes-dsl/target/classes:vtes-cards/target/classes com.github.enerccio.vtes.dsl.catalog.CatalogExport vtes-intellij/src/main/resources/vtes-catalog.tsv
```
Build and install: the Gradle wrapper needs a JDK 17+ to run (the plugin compiles with JDK 26 at `--release 25`, as the IDE runs on 25);
`cd vtes-intellij && ./gradlew buildPlugin`, then Settings → Plugins → ⚙ → Install Plugin from Disk with `build/distributions/vtes-intellij-0.1.0.zip`.
`./gradlew test` runs the plugin tests in a headless IDE. It builds against the IDE in `~/Applications/IntelliJ IDEA.app` on macOS,
`~/.local/share/JetBrains/Toolbox/apps/intellij-idea-ultimate` elsewhere
(`-PideaPath=...` to change). If `~/.gradle` is not writable, set `GRADLE_USER_HOME` to another folder.

## The manual

`manual/` holds the manual for people who design cards, a [Retype](https://retype.com) site: `manual/cards` teaches the language and the card designer and lists wordings with their scripts,
`manual/reference` has every word. `tools/retype_build.sh` builds it into `site/` (ignored by git; Retype: `npm install --global retypeapp@4.6.0`), and the workflow `manual.yml` publishes it to GitHub
Pages from `master`. A part about the rest of the app would be a folder beside `cards`.

**One text for one thing.** The app's page `/card-guide` stays short and works without the site; it ends with links to the manual, whose address is `vtes.manual`. This document is about the compiler, the checks and the
decisions. What a word means stands only in the `Catalog`, from where the app's help, the plugin and the reference take it: a new word needs its explanation there, and nothing by hand elsewhere.

**The reference is written by `ManualReference`** (tests of `vtes-app`) and committed, so that the site needs neither Java nor Maven. After a change of the catalog, of a card script or of `ScriptHelp`:

```bash
mvn test -pl vtes-app -am -Dtest=ManualTest -Dsurefire.failIfNoSpecifiedTests=false -Dmanual.write=true
```

`ManualTest` fails while the pages in the repository are others. A new primitive finds its page by the patterns in `ManualReference.TOPICS`; one that lands on the wrong page is named in `ELSEWHERE`.

**Every script in `manual/cards` is tried** by `ManualTest`: it compiles as a custom card without a message, and whole cards work at the test table (`CardCheck`). A block that begins with `card` is a whole card. Before a
part of one, or before a table with scripts in its second column, stands a comment that says what it is a part of; readers don't see it:

| Comment | For |
|---|---|
| `<!-- in MASTER -->` | parts of a card of that type |
| `<!-- in EQUIPMENT ability -->` | parts of an ability; also `effect`, `static`, `cost`, `act`, `passes`, `strike` |
| `<!-- in MASTER if -->` | a condition or a value |
| `<!-- wrong -->`, `<!-- wrong in MASTER effect -->` | a mistake; the next block is the message it gives |
| `<!-- part -->` | a whole card of which the test table doesn't see everything |

In such parts `v`, `m`, `c` and `p` are a vampire, a minion, a card and a player that were chosen. The test also looks up the words named in the text and the links, and asks that `wordings/index.md` lists every heading of the wordings.
