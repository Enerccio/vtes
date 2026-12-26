# Design notes

Living document. Each section is either **Rulebook** (official, with a page reference),
**Design** (our architecture) or **Convention** (our interpretation where the rules are silent).

## Goals
1. **Goldfish simulator.** Solo draws, transfers and pool curve, with stats such as "P(bleed + stealth by turn 3)".
2. **Rules engine.** Full 5-player game state with enforced rules.
3. **Bots.** Rule-based first, then search and/or LLM-driven.

Cards are added incrementally. The priority is a kernel that holds up against underspecified rules.

## Architecture principles (Design)

### Small kernel, base rules as modules
The kernel owns zones, game state, events, timing windows and agent questions. The basic actions
(bleed, hunt, recruit, equip, employ, political action) are written as modules with the same API as
card scripts. That way a card that changes a base rule just modifies a module and needs no
special case in the kernel.

### Event pipeline
Every state change goes through:
```
propose(event) → modifiers (+X / prevent) → replacements ("instead", "cannot") → apply → triggers ("after", "when")
```
Continuous effects are recomputed whenever a value is read, never written into state. Every effect
has a scope (action, combat, round, turn, permanent), and cleanup is scope expiry.

### Agents
The engine never decides anything on a player's behalf. Every choice is a question to an agent,
with the legal options attached. Humans, scripted bots, LLM bots and the judge all use the same
interface. Hidden information is enforced through per-player views. A seeded RNG plus the log of
answers gives deterministic replay, undo, and state cloning for search.

### Ruling escape hatch
- If a script or the kernel can't resolve a situation, it raises `RulingNeeded(situation, options)`
  instead of guessing.
- A judge agent answers it. The judge is a human, or an LLM given the card text and rulings.
- Answers are stored as data keyed by situation, so the same case resolves the same way next
  time. Each stored answer also becomes a regression test.
- Judge-only manual overrides (move card, set blood/pool, undo), JOL-style. A game should never get stuck.

### Testing
- A scenario DSL: set up a board state in a few lines, play a sequence of cards, assert the result.
- Rulings in `data/rulings/` are the test backlog: per-card and per-group rulings, each with a cited
  source. Every ruling should eventually be covered by a scenario or tagged as not testable.
  Group rulings (for example `G00022|Usable during the polling step`) cover cross-cutting timing questions
  and are a good guide to which windows the kernel needs.
- First step (done): the known nasty interactions are written as scenarios (`NastyInteractionsTest`), each disabled with the
  kernel piece or script it waits for; the kernel grows until each can be enabled. The base rules it runs have their own
  scenarios with rulebook pages (`BaseRulesTest`).
- **The scenario DSL is Java** (`vtes-engine/src/test/.../Scenario.java`), not a text format yet: a table in a few lines
  (`s.ready("Anna", "Ayelech", 3)`, `s.hand(...)`, `s.pool(...)`, `s.turn("Anna", Phase.MINION)`), then a script of answers
  (`s.run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks")`) matched against the labels of the options the engine offers.
  A question the script doesn't answer gets its pass option; the run stops at the turn player's next phase-level question.
  So a scenario exercises the real legal-move generation, and a failure prints the question with its options.

## Engine kernel (Design)
Built in `vtes-engine` (Milestone 1 slice), interpreting the card IR directly.
- **An explicit task stack**, not a call stack: a phase, an action, a combat is a `Task` that runs until it finishes, pushes
  children, or asks a question. Where the game is inside an action is data, so a game can be copied at any question and the
  copy continues on its own (bot search). Tasks hold only immutable values, so copying a task is a shallow clone.
- **Mutable state with a deep `copy()`**, instead of the immutable/persistent state first planned (Technology and modules): a table holds a few hundred
  cards, so a copy is a few microseconds, and the code stays plain. Revisit only if profiling bot search says so.
- **Questions** carry every legal option, each with a stable id; the answers by id plus the seed replay the game exactly
  (`FullGameTest` replays random games with both precons). A question whose only option is to pass is not asked: the engine
  moves on. That is invisible in the game state; the app hides the timing (docs: no tells from legal moves).
- **Cards the kernel can't run yet are not offered**: legal-move generation checks the card's whole program against the
  primitives, queries and properties the kernel runs (`Prims`) and leaves it out on anything else, never guessing. The
  expressions are checked too, so a card is never left half-resolved when its effect reaches a query the kernel can't
  evaluate (Liquidation's `top_cards`, found by the games with the Milestone 2 and 3 decks).
- **Effects run as a task** (`EffectTask`) with the remaining work and the bindings as values: `choose`, `may` and `either`
  ask the controller; `together` and `for each` are one batch, ousts waiting until the batch ends (ENGINE-CONV-008). Targets
  are chosen as the card is played, only from combinations where every target exists; a card target defaults to cards in
  play, the ready and torpor regions included and the uncontrolled region not (Rulebook p. 8).
- **What plays so far:** action modifiers and reactions (discipline modes, blood and pool costs, once per minion per action,
  the bleed limit, stealth and intercept only when needed), with sequencing in states A and C (acting Methuselah first, then
  the target or prey and predator, then the rest clockwise, the impulse back to the acting Methuselah after any card, p. 8);
  target changes (Deflection, Telepathic Misdirection) send the action back to state A with the block passes cleared
  (p. 26). Action cards (cost paid on success, burned if blocked, effect after the bleed) and equipping from hand. Master
  cards as master phase actions, with the trifle bonus (p. 9); a master card with nothing left to do but stay (a location,
  abilities or statics) stays in play. Statics of cards in play: stealth, intercept, bleed, cannot block, cannot be
  blocked (with `except` and `by`), does not unlock, cost changes.
- **Abilities of cards in play** (`Abilities`, `AbilityTask`): offered to the card's controller (or `by`) in their `when`
  window: the turn player's unlock, master and influence phases (taking no master phase action), "as the action is
  announced", and during an action for the bearer as the acting minion, blocker or reacting minion (stealth and intercept
  only when needed, as for cards). "As the action is announced" is a round of sequencing of its own, before the modifiers
  and reactions of state A (Rulebook p. 24). A cost must be payable to offer the ability ("Lock X to do Y" needs X
  unlocked, p. 16; pool, blood, transfers), and while paying it only the payable `either` options and `choose` candidates
  are offered. Limits are counted per turn, action or game, per card, minion or player, or shared by a tag ("only one
  hunting ground each turn"); "During X, do Y" allows one Y per X with that card (p. 16, Vessel is its example), so scripts
  write it as `limit 1 per turn` (the hunting grounds, Vessel). Wider View's "You can use 1 transfer to ..." is not that
  template and may be repeated while transfers last.
- **Abilities that are actions** (`act` in an ability: burn Pentex(TM) Subversion, Toreador Grand Ball, Wasserschloss) are
  offered to every ready unlocked minion of the turn player, `requires` deciding who may not (Pentex's bearer). Directed at
  the card's controller; at your own card the action is blocked like an undirected one, by prey and predator (p. 24). The
  ability's cost is paid when the action succeeds (p. 25), and a blocked one burns nothing. So is the cost in an action card's
  own text (`cost { … }`: Enticement burns the Edge, Panacea 1 blood), before its effect; when it can't be paid any more, the effect doesn't happen.
- A master card in play is controlled by the Methuselah who played it, even on another Methuselah's minion (p. 9).
- **Political actions** (`ReferendumTask`): any ready vampire, one each turn, undirected, +1 stealth (Rulebook p. 22). When
  the action succeeds its cost is paid, then the terms are chosen (p. 27): `allocate` asks point by point, offering only
  new recipients once the points left are needed for `min_recipients`. Polling runs in the turn-based mode of
  ENGINE-CONV-001 (impulse order of an undirected action; anything but "done" gives the impulse back to the acting
  Methuselah; closed when all are done in a row). Vote sources: ready vampires (title votes, p. 28 and the Sabbat and Laibon
  titles of p. 40, plus votes from cards), the calling card (its caller's vote), the Edge burned for 1 vote, one political
  action card discarded from hand (and replaced) by each other Methuselah. A source's votes are all cast one way and are
  counted as it has them when the referendum is resolved, so votes gained after casting go the same way and an abstaining
  vampire's are cancelled. Ties fail. In polling the acting minion plays action modifiers and the others' ready unlocked
  minions reactions (p. 28), and polling abilities of cards in play are offered (Elysium). After resolution, a round of
  "after resolution" cards (Voter Captivation). A title card on a vampire (Toreador Justicar) gives it that title.
  `lasting referendum` ("in this referendum, each ready Toreador gets +1 vote") is applied as the terms are chosen.
  Cards "only usable during the polling step of a political action" say so (`when polling if referendum.political`):
  a blood hunt's referendum is not called by a political action, and action modifiers and reactions can't be played in it
  at all (p. 35).
- **Combat** (`CombatTask`, `CombatState`; see Combat below for the rules it follows and the cases still open): rounds
  of before range, range (maneuvers alternating, the acting minion first), strikes (the acting minion chooses first; the
  hand strike is the default), resolution, damage resolution (prevention by the damaged minion's controller, then mend),
  presses (alternating, a press against a pending press to continue cancels it). Strike cards are played as the strike is
  chosen (cost, set aside, replaced) and go to the ash heap at the end of the round. Strikes from cards in play: a
  weapon's, the vampire's own (Flávio's dodge, once each combat). Prevention from cards in play (Kevlar Vest, with the
  damage's provenance: from a strike, which weapon). An `either` offers only the options usable now, so Resist Earth's
  Grasp is a maneuver in the range step and a press in the press step.
- **Triggers and lasting effects** (`Game.Trigger`, `Game.LastingEffect`). An `on` inside an effect is a delayed trigger
  that lives as long as the action it was made in; so far the kernel fires `blocked` and `blocked_before_resolution`.
  A `lasting` block lives for its scope: `turn`, `action`, `combat`, or `first_round`. Before a combat starts, the last
  two mean the action's resulting combat (Precognition), so they don't carry over to a later combat (LSJ 20010819-2). Its
  modifiers are read like statics (`cannot_repeat_action`), and a `grant` in it is offered as an ability of whoever
  granted it (Precognition's "prevent 1", `limit 1 per round`). The action is frozen into a lasting effect when it is
  made, so "the same action" means that action, not whatever action is running later.
- **A successful block** (Rulebook p. 26): the action card is burned, then the triggers fire, then the window before block
  resolution runs under sequencing. Only cards with `when blocked_before_resolution` can be played in it: Change of
  Target as an action modifier, others' reactions. Then the block resolves: the blocker locks and combat begins. If an
  effect ends the action first (`end_action`: Mirror Walk [THA], Change of Target), neither happens (p. 26, FAQ p. 47).
- **The same action** (p. 24): a minion takes an action with the same action card, or the same card in play, at most once
  each turn, even if it unlocks. Basic actions may be repeated unless a `cannot_repeat_action` says otherwise, and then
  only with the same target counts as the same action (Change of Target rulings, RTR 19950509). Actions provided by
  different cards in play are different (LSJ 20080725). Each action records its identity (`ActionState.key`).
- **Optional maneuvers for the resulting combat** (Spirit's Touch) wait on the action until its first combat, and are good
  for the whole of that combat. **"Do not replace until your next discard phase"** (Mirror Walk) leaves the hand short
  (FAQ p. 50); the card is replaced as that discard phase starts, before its discard phase action. That is the only
  release point so far.
- **Locked minions and wakes.** Only ready unlocked minions play reactions and attempt to block (Rulebook pp. 12, 25). A
  woken minion (`wake`: Eyes of Argus [AUS], On the Qui Vive) does both as though unlocked until the end of the action
  (glossary p. 44; `ActionState.woken`). A card "only usable by a locked minion" (its requirements include
  `this.locked`) is offered to locked minions. A card that declares a block attempt (`attempt_block`: Second Tradition's
  "unlock and attempt to block") is a block declaration: only in state A, by a Methuselah who may block the action and
  hasn't declined to (p. 26), and the action goes to state B. Card limits per unlock cycle ("one On the Qui Vive between
  their unlock phases") count the minion's controller's unlock phases (`PlayerState.unlocks`, counted as the unlocking is
  done), and so does `lasting next_unlock` (an ally under On the Qui Vive doesn't unlock in its next unlock phase).
  Wakes are offered in another card's as-played window during an action, outside combat.
- **Smaller rules from the rulings** (Milestone 1 coverage, `RulingsTest`): a card is offered only if its pool cost,
  changed for the targets chosen (Villein's +1 on a vampire that has one), is payable; a political action only if each
  `choose` of its terms has a candidate now (G00158); a vampire that must hunt but may not (Change of Target) is stuck
  and takes no action, and the others may still act (LSJ 19980112); an action whose acting Methuselah is ousted ends
  there, so no "after resolution" cards (RTR 19951110); the strikes' steals of blood resolving together are moved as one
  net change before damage resolution, so two Thefts of Vitae net out and nothing drains in between (ANK 20200123); a
  master card's cost and its effect are one batch for ousts (ENGINE-CONV-020).
- **Torpor actions and diablerie** (`Torpor`, Rulebook pp. 22-23, 34-35): leave torpor (an unlocked vampire in torpor,
  2 blood paid on success, +1 stealth); rescue and diablerise a vampire in any torpor region (directed at its controller
  with 0 stealth when it is another Methuselah's, else undirected with +1); the rescue's 2 blood split between the two
  vampires as the acting Methuselah chooses. A blocked leave torpor has no combat: the blocker locks (ENGINE-CONV-021)
  and, if a vampire, may diablerise the acting vampire, else the action fails with no cost. An effect that ends the action
  before block resolution (Change of Target, Mirror Walk [THA]) leaves no chance for diablerie (LSJ 20050105-2,
  PIB 20121216). Diablerie: the victim's blood to the diablerist (excess drains), the equipment it chooses to take, the
  victim burned, then the **blood hunt** (`ReferendumTask.bloodHunt`): no caller, so every Methuselah may discard a
  political action card for a vote; polling from the turn player (ENGINE-CONV-001); no action modifiers or reactions; if
  it passes the diablerist is burned. Diablerie step 4 (a Discipline for an older victim) is not built; step 5, a Red List
  victim, gives trophies (see "For Kindred Most Wanted").
- **For the Milestone 2 and 3 decks** (`NewDecksTest`, `ReplacementTest`):
  - **Triggers of cards in play** (`on` as a card member, `Triggers`): the kernel raises events (`Game.raise`: the
    phases of every Methuselah, enters and leaves play, goes to and leaves torpor, a card locks, a card is played,
    combat begins, a successful hunt, diablerie). A raise queues the triggers it sets off and releases the delayed
    replacements waiting for it; `Game.drain` runs them at the next step boundary, never inside a running effect, play,
    replacement or ability, so a trigger never cuts into the middle of a sentence. A trigger whose body the kernel can't
    run is logged and skipped.
  - **Entering play**: an "as enters play" window (`EntersPlay`, Anarch Convert) after the "when enters play" triggers.
  - **Replacement draws** are a task (`ReplaceTask`): an "instead" (Visit from the Capuchin) or another library
    (Agaitas, only as the card is played: LSJ 20020718; only while Agaitas is in play: LSJ 20100304), then Learjet's
    additional draw. Delays ("do not replace until") wait as `Game.Delayed` until their release point. **The hand rule**
    (p. 16: the hand matches the hand size) is a task too (`HandTask`): after the step that changed a hand or a hand size,
    draw up or discard down (to the owner's ash heap, not replaced), counting the replacements still owed. Scenario
    tables have it off unless a test turns it on, so a scenario's hand stays as written.
  - **Events** as the discard phase action (each once a game, p. 13); out-of-turn masters (one between your turns, a
    master phase action of your next master phase, p. 9; Archon Investigation); recruiting allies (p. 22, with cost
    changes: Erebus); the other Methuselahs' abilities in a phase (`OthersInPhase`, ENGINE-CONV-023; Keith Moody);
    zones, counters and the queries over them (`top`, `select`, `count`, the hand and ash heap); global rewrites read
    with the layer below (`capacity_cap`, `sect_rewrite`; ENGINE-CONV-022); damage reductions (Nephandus), the strike's
    and the hand strike's alike.
  - A statement naming something that doesn't exist (a `choose` with no candidate, the top card of an empty library)
    does nothing (`Unbound`), and the rest of the effect goes on.
- **The last nine cards of those decks** (`KernelPiecesTest`; `RunnableCardsTest` now asserts that every card of the
  three decks runs):
  - **The "as played" window** (`AsPlayedTask`, p. 16): every card played (from `PlayTask`, an action card as it is
    announced, a strike card as it is chosen) opens one, under sequencing (the acting Methuselah first, else the turn
    player), and only cancels go into it: combat cards by the opposing combatant (Bollix [pre]: `played.played_by`),
    out-of-turn master cards (Direct Intervention). Windows stack (`Game.asPlayed`), so a cancel can be cancelled. A
    cancelled card still counts as played (the same minion can't play it again this action, its limits are used, an
    out-of-turn master still takes a master phase action), its cost is paid unless the cancel says otherwise, and it is
    replaced at once, its "do not replace until" lost; nothing is drawn while the window is open. A cancelled action
    card: the minion doesn't lock and may play it again (its action record is undone); a cancelled strike card: another
    strike is chosen. Wakes go into the window too, during an action and not in combat (ANK 20210817).
  - **The paying_cost window** (`CostWindow`): before a card's cost is paid (a card played, or an action card's cost
    as the action succeeds), its player may use cost reductions (The Shard: 2 pool or blood, its player choosing which
    when the card costs both; minion cards too, ANK 20221102). Not yet for strike cards.
  - **Additional strikes** (p. 31): see Combat.
  - **Targeting** (Secure Haven): other Methuselahs' actions can't choose the minion as a target (LSJ 20031010), and
    cards targeting it cost more pool by type (master cards +1, its controller included, TOM 19951208-1). Not yet: a
    `choose` inside an action's effect or a referendum's terms (no deck card does that to another's minion).
  - **Blood Weakens**: during an action, a card requiring a Discipline played by a minion under it (action cards too:
    "during any action", ANK 20201015) is replaced at the end of the action, or at the next step boundary when any
    Methuselah's hand is empty, whichever comes first (`Delayed` with `end_of_action`).
  - **Minions burned in combat** raise `burned_in_combat`, and `on combat_ends` fires once the combat is over, reading
    it as `combat` (`Game.lastCombat`): FBI Special Affairs Division's 2 unpreventable damage, resolved by itself
    (`Game.damage`: the mend step with no prevention; only unpreventable damage is run outside combat).
  - **A card that becomes a vampire** (`become_vampire`, Childe of the Revolution): `CardInstance.minted` holds the
    traits the effect gave (capacity, clan copied once from the acting vampire per ENGINE-CONV-013, uniqueness), the sect
    is set, and the card moves to the ready region with no blood; `isVampire`, `capacity`, `clans`, `has` and `unique`
    read it, and it is dropped once the card leaves play (not a vampire in the ash heap, LSJ 20020115). Master:
    Discipline cards on any vampire give +1 level and +1 capacity. A lasting `must_hunt` makes the hunt mandatory until
    the vampire has hunted that turn.
  - **The minion phase as an impulse window** (ENGINE-CONV-005): the turn player may also use phase abilities between
    actions (`any_time` ones too: The Barrens, Dreams of the Sphinx); once they pass, the other Methuselahs clockwise
    may use theirs, anything used giving the impulse back to the turn player, and the phase ends when all pass in a
    row. `take_action` (Enkil Cog) lets a minion take an action now (`TakeActionTask`): its controller is the acting
    Methuselah, the turn player stays; offered only when the minion could take one; if the action card is cancelled
    as played, the minion may choose again (LSJ 20081213-1).
- **For the Milestone 4 deck** (`ArikaTurboTest`: the Arika Turbo loop and each new card):
  - **Costs of X** (Awe, and Monkey Wrench, which the kernel had silently never offered): each X the cost can be paid
    with is a play of its own (`play:card:mode:minion:X`), bound as `X` for the card's `requires` and effect; 0 or more
    (G00032).
  - **Action cards for locked minions** (Force of Will, "only usable by a locked vampire"): a locked ready minion is
    offered only the action cards whose requirements include `this.locked`; it stays locked.
  - **The action's own delayed triggers**: an `act` block may hold `on` (Force of Will's damage "even if the action is
    blocked"), made as the action is announced. `action_resolved` fires after a successful action's resolution, after
    the combat of a blocked one, and also when a blocked action is ended before its block resolves (Mirror Walk, Change of
    Target): it reached resolution (ANK 20220331). An action cancelled or ended before (The Kiss of Ra) fires nothing.
  - **Modifiers in an effect last the action**: a modifier other than the action's numbers (`cannot_block`,
    `cannot_be_blocked`) written in an effect is a `lasting action` (Seduction, Daring the Dawn, Elder Impersonation).
  - **Aggravated damage to a vampire in torpor** (outside combat): it is wounded already, so each point burns 1 blood or
    burns it (Rulebook p. 31). Two damages one after the other (Force of Will's, then Daring the Dawn's) send Arika to
    torpor with the first and burn her with the second, as one damage of 3 would.
  - **Titles** (Rulebook pp. 18, 39): a vampire holds one title, a title card's replacing the printed one and a later card
    an earlier one, so Arika with Praxis Seizure is a prince (2 votes), not Inner Circle. A prince or baron title has its
    city (`title(bearer, prince, city: "Berlin")`, printed `city` for crypt cards); two vampires in play claiming the same
    city, or a clan's justicar or Inner Circle title, both count as having none. A capacity given by a title card
    (`capacity`) holds only while the bearer holds that title (G00038), so a contested Praxis gives no +1.
  - **Soul Gem of Etrius** (`on bearer_burned`): a card with that trigger is not burned with its bearer but moved aside
    in play, and its trigger puts it somewhere. A burned vampire keeps its capacity as it burned (`lastCapacity`, the title
    card still on it: ENGINE-CONV-017), read by `younger_than` once it is in the ash heap. `move_to_ready` from out of play
    is a new minion (fresh per-turn records, so the next Arika acts again), and a unique copy of a card its controller
    already has in play is burned instead (p. 17), which sets the Gem off again (RTR 20010711). The diablerist is not
    offered the Gem (`diablerist_cannot_take`). A unique equipment you control already is not offered for equipping.
  - Distraction [CEL]'s "(D) lock a minion controlled by your predator or prey": `act ... at m` is chosen before the
    card's targets, so the minion is chosen among m's.
  - **Contested titles** (Rulebook p. 18): in its controller's unlock phase, after the unlocking (p. 3: "unlock all your
    cards and deal with any active contests"), a ready vampire whose unique title another vampire in play claims pays
    1 blood or yields; with no blood, or in torpor, it yields at once. A yielded title card is burned (glossary, "Title"),
    a yielded printed title is lost for the rest of the game, and a rival left alone by the yield acquires the title in
    its controller's next unlock phase (`CardInstance.titleWaits`); a rival gone any other way ends the contest at once
    (ENGINE-CONV-024). A vampire gaining a title loses the one it had (p. 39): its printed title is lost, an earlier
    title card is burned, so a yielded Praxis Seizure leaves Arika with no title, not Inner Circle again.
  - **The action's own "after resolution" effects are ordered with the cards** (Force of Will's damage, Daring the
    Dawn's): they wait in the after-resolution window, and the acting Methuselah may resolve them before or after
    playing cards there (Freak Drive, LSJ 20010715), in any order (LSJ 20040120-2); whatever is left resolves as the
    window closes. When the acting Methuselah has nothing to play there they resolve first, in the order made.
  - **Fizzled actions** (G00077, G00078, G00079, G00139; the rulebook has no word for it): an action card's action
    that resolves unblocked is checked once more. If the acting minion no longer meets the card's requirements (its
    Discipline and clan, its `requires`), a chosen target no longer meets its condition, the cost can't be paid in
    full, or the card in play that gives the action is gone (equipment no longer on the acting minion), the action
    **fizzles**: it is successful (`action.successful`, and `action.fizzled`; after-resolution cards such as Freak Drive
    [for] can follow it, and it counts as the same action) but has none of its effects (no bleed, so no Edge). The
    windows the card was played in (`when`) are not checked again. Its own after-resolution triggers still fire
    (ANK 20220331: Force of Will's damage). The cost is paid, unless the cost is the reason (ENGINE-CONV-025).
  - **Triggers of the unlock phase are effects the turn player orders** (p. 17: "you may choose the order"): raised as
    the phase's effects begin, they are offered beside the Edge and the abilities, so Arika's prey can use a location
    before burning it (ANK 20200629); with nothing to order them against they resolve in the order raised.
- **Found by the Milestone 2 and 3 rulings** (`DeckRulingsTest`):
  - **Cards usable "as a minion attempts to block"** (The Kiss of Ra) are offered to the side the attempt already
    favours too, not only to the side that needs stealth or intercept: a vampire leaving torpor (+1 stealth) can play it,
    since a vampire in torpor plays action modifiers during its action (Rulebook p. 34; RBK leave-torpor).
  - **An action ended before resolution without a successful block** (The Kiss of Ra) is effectively cancelled: the
    minion may take the same action again (ANK 20211015), though it took an action (the Enkil Cog's is used, ANK 20210124).
  - **A vampire that must hunt** may take any hunt action, Restricted Vitae's special hunt included, not only the basic
    one. A hunt from a card gains only what its effect gives (all of it from the target, RTR 20180511), and is a
    **successful hunt** only if it gained blood (`action.hunt_successful`; LSJ 20050720-2: The Anarch Free Press). A hunt
    counts as hunted from its announcement, blocked or not (Thirst, LSJ 20050727).
  - "Since your last turn" (Carlton Van Wyk) runs from the end of that Methuselah's previous turn, so a diablerie in
    another Methuselah's turn counts (LSJ 20020429; `PlayerState.previousTurn`).
  - A card that requires a baron counts as requiring an Anarch (Childe of the Revolution for Garibaldi-Meucci Museum,
    LSJ 20080603, ANK 20250320). Blood Trade's "no more boons" stops boons that go into play, not Consanguineous Boon, a
    political action (LSJ 20040531-2).
  - An ability action is offered only if a target exists that the actor's actions may target: Restricted Vitae's
    special hunt with only a younger vampire under another Methuselah's Secure Haven was offered with no target to
    choose (found by the tournament harness; action cards were already checked that way).
  - A vampire in torpor "cannot block or play reaction cards" (Rulebook p. 34; only ready minions do either, p. 25),
    unless a card says it may (Abandoning the Flesh, not scripted). The reactions were already offered only to ready
    minions (`TorporTest.noReactionsOrBlocksFromTorpor`), but a card's own block declaration was not checked:
    `attempt_block` now does nothing for a minion that isn't ready, and Organized Resistance unlocks only a ready
    Anarch. It had picked a locked one in torpor, whose combat ended as it began. Its "usable by a locked baron" (tag `usable_locked`) was not
    read either, so a locked baron was never offered it; now a locked ready minion may play a reaction with that tag. A trigger of a combat that is already over
    (Nephandus's optional press "each combat") then grants nothing (also found by the harness).
  - Scripts: Archon Investigation targets the bleeding vampire (Secure Haven: +1 pool, LSJ 20010817), Liquidation needs 7
    library cards (LSJ 20070901), Constant Revolution takes no more cards than the hand holds (LSJ 20090618), Ashur
    Tablets moves the chosen card to hand (its `choose` had no body, so it did nothing) and shows it (LSJ 20081129).
- **For the Milestone 5 decks** (`GangrelDecksTest`: each kernel piece with a card that uses it, then the rulings):
  - **Retainers**: employ retainer (Rulebook p. 22: any ready minion, undirected, +1 stealth, the cost paid on success),
    each mode its own action (Homunculus [pro] or [PRO], fixed once in play: RTR 19941109); the retainer goes on the
    employer with its life as counters, the text's "with N life" or `starting_life` (Homunculus [PRO]: 2). A retainer that
    has lost its abilities (Stanislava: "retainers employed by minions opposing Stanislava in combat") has no statics and
    no abilities. Retainers aren't struck yet (a ranged strike may target one, p. 32).
  - **The "being ousted" window** (Life Boon, ENGINE-CONV-026): a Methuselah at 0 pool or less whom another could keep in
    the game with a card is not ousted at once; the window opens at the next step boundary, under sequencing from the turn
    player, and the ousts are then checked again, all at once. Victory points go through `awardVp`, so a Life Boon takes
    the point its target would gain (the earliest Boon first, RTR 19951017), not while the booner is being ousted
    (RTR 20000501); the 6 pool stays with the target (LSJ 20021029). Half points are not awarded by the engine yet.
  - **Continuing as if unblocked** (Form of Mist [PRO]): after the block's combat the action goes back to state A,
    unblocked, with +1 stealth even if not needed. The Methuselahs who declined to block still may not (ANK 20190116),
    the modifiers and reactions played stay in effect (RTR 19941109), and a card's "on blocked" trigger fires again on a
    second block, so Spirit's Touch's maneuver and Precognition's prevention come again (LSJ 20010814-2). The burned action
    card comes back from the ash heap to be set aside again, and if it is no longer there the action can't continue
    (LSJ 20070808-1). A combat queued after the block's (Psyche!) drops the continuation (LSJ 19980109).
  - **Political abilities of cards in play** ("vampires can call a referendum to burn this card": Anarch Revolt, Fee
    Stake: Perth): a political action of the vampire, the referendum called by no card (`ReferendumTask.ofAbility`), so
    its caller may discard a political action card for a vote. After the tally, `referendum_resolved` (Hartmut Stover).
  - **Other pieces**: `static during combat` and `during_action` (read only while one is under way); strength, transfers
    (set as the influence phase starts, so Ingrid Rossler influenced out gives none that phase, RTR 20180303), standing
    votes, a Discipline from a card in play (Hand of Conrad) or raised until the next master phase (Camarilla Vitae
    Slave: the card's text, where the ruling's summary says unlock phase; it stays if the retainer goes, LSJ 19970224),
    halved and changed blood costs (The Ankara Citadel, Una), "cannot be blocked by vampires with capacity N or more"
    (The Signet of King Saul), a bleed bonus read live against the target's pool (Foreshadowing Destruction [DOM]),
    entering combat as an effect with the target as the acting minion (Deep Song [ANI]), a forced press (Talbot's
    Chainsaw), aggravated hand strikes and lasting `round` effects (Claws of the Dead; Bollix [tha]'s, never run before),
    an optional additional strike each round (Black Metamorphosis, a limited source), moving blood and cards between
    two vampires (Heidelberg Castle, excess blood to the bank, ANK 20170804), moving a vampire to the uncontrolled region
    with its cards (Banishment; its cards paused there, PIB 20140122), "pick one or more Methuselahs" in an effect.
  - The runnable check now reads an ability's or card's `when ... if` and `requires` expressions too: Heidelberg's
    `in_action()` had passed it unimplemented, so the ability was silently never offered.
- **Found by the Milestone 5 rulings and the last open ones** (`ContestTest`, `GangrelRulingsTest`, `DeckRulingsTest`):
  - **Contests of unique cards** (Rulebook p. 17): a unique card entering play (a master card put in play, a vampire
    moved to the ready region, equipment) while another copy is in play turns both face down and out of play
    (`Zone.CONTESTED`), with no impulse in between (Dreams of the Sphinx can't be locked "in response", RBK
    2-card-types); the check comes after the "as enters play" window, so Anarch Convert can remove himself and Erlik
    hands out his blood first (LSJ 20080526). Your own second copy is not offered (master cards, equipment), and one
    brought in another way is burned. In each unlock phase, after the title contests, its controller pays 1 pool or
    yields (burned); a card left alone turns face up in its controller's next unlock phase (ENGINE-CONV-028 for one that
    was on a minion). A contested card gives nothing (Elder Library's hand size, ANK 20221028), but a trifle played into
    a contest still gives its master phase action (RBK contested-cards). A title card whose title is contested gives no
    action (Fee Stake: Perth, LSJ 20070808-2). Titles keep their own contest, with blood (p. 18).
  - **A step after the strikes are chosen** (`combat.after_strikes`, before resolution): cards with no timing of their
    own in combat (Claws of the Dead) are played there, alternating from the acting minion.
  - **Illegalism's several Disciplines** (`combine_modes`): the registry adds a mode for each set of two or more of its
    modes, their costs, effects and requirements combined.
  - **Equipping inside an effect** (`equip`, Concealed Weapon) is not an action (G00131): `EquipTask` pays the
    equipment's own cost through the paying_cost window. Concealed Weapon's weapon is a target named as it is played
    (G00128, LSJ 20100130).
  - **The Shard before the cost is paid**: legality counts the reductions available (`Game.canPay`), so an otherwise
    unaffordable card or action is offered; an action card whose cost can't be paid without them asks for the
    reduction as it is announced, and the reduced cost is paid on success.
  - **Equipping from another minion you control** (Rulebook p. 21): a basic action, `equipfrom`, with no cost and
    +1 stealth; the card's requirements aren't checked, since it isn't played (Femur of Toomler, ANK 20180719-3); one
    card per action (the rulebook allows several named at once); blocked, it stays where it is. The rule bot never
    takes it.
  - **Equipment its bearer cannot use gives nothing** (Form of the Bat): its statics are dropped, so Hand of Conrad's
    Potence goes too (RTR 20010711).
  - **Abilities with no timing during damage resolution**: offered to the damaged minion's controller with the
    prevention, before the mend (The Coven, PIB 20121031). The other Methuselahs aren't asked there yet.
  - Smaller fixes: an ability action with its own `at` (Talbot's Chainsaw) was never offered (the directed target was
    read from its controller); a zone target whose card left before resolution is the next one of that name (The
    Sargon Fragment, LSJ 20010627).
  - Left to do, each waiting for a card that can bring it about: merging advanced vampires (no deck holds both
    versions; built for Anarchs, below), temporary control (no card steals a minion).
- **For the Milestone 6 decks** ("Magebabes" and "Polish Caine Murderhobos"; `MagebabesRulingsTest`,
  `CaineRulingsTest`, `RunnableCardsTest.milestoneSixDecksRunCompletely`):
  - **The end of a round comes after the presses** (`CombatTask`: additional strikes, presses, then `round_ends`):
    Disarm and Taste of Vitae are played there, the strike cards go to the ash heap after it, then the next round or
    the end of combat. A round that ends early (combat ended by a strike, a card, an opponent burned) still has its
    end, so those cards can be played (RTR 20030519, RTR 20001020, LSJ 20031201-2); an aborted combat has none.
  - **An after-combat window** in a blocked action (`when after_combat`, `ActionTask.AFTER_COMBAT_WINDOW`), under
    sequencing from the acting Methuselah, before the action is continued or ends: Cats' Guidance [ani] by the locked
    blocker (not from torpor: Rulebook p. 34), Shadow Boxing [OBF][POT] continuing the action as if unblocked when the
    blocker is no longer ready. `action.blocker` stays bound after the block.
  - **The "before votes and ballots are cast" sub-step** (`when before_votes_cast`, Rulebook p. 27): a round of
    sequencing between choosing the terms and polling (Closed Session). Votes below 0 are cast as 0 (Camarilla
    Conclave, G00146).
  - **Temporary control** (Puppet Master [DOM], group G00001): `take_control(..., until_end_of_turn: true)` keeps the
    previous controller in `CardInstance.controlReturnsTo`; at the end of the turn the minion goes back to that seat,
    in the same region (torpor too, LSJ 20010119), or is removed from the game when that Methuselah or the one who took
    it has been ousted (ANK 20181110). A card tagged `still_controlled` stays its player's while on another's minion
    (Puppet Master's card, like a master card, p. 9). Taking control during an action is offered in the
    acting Methuselah's windows of their own minion phase (G00108, LSJ 20020725), and in combat, which then ends
    (LSJ 20020618).
  - **`minion_burned`**, raised for a minion burned from the ready region or torpor (`was_ready`, `former_controller`):
    Tension in the Ranks. Several at once are one batch, in the engine's order (LSJ 20090208-2 lets the acting
    Methuselah order them; not built).
  - **Abilities in combat** (`Abilities.Window.COMBAT`, `when` a combat step) are offered with the combat cards, and
    combat cards' `limit`s are checked (Immortal Grapple's once per round counts a cancelled one, ANK 20200525-2). A
    `limit ... per name` counts by card name across the card's modes.
  - **Equipping runs the equipment's effect, putting doesn't** (`equip(..., ignore_requirements: true)` for Alastor's
    "put"): Helicopter comes in locked when equipped, even through Magic of the Smith, and unlocked when put on
    (LSJ 20100119, LSJ 20090415). Alastor's half cost is paid by the vampire chosen (LSJ 20040518).
  - **Sabbat Paths** (VEKN rulebook 1.1, "Vampire Sects"; the V5 rulebook has none): the four paths of the CSV, a path
    printed on the crypt card or taken in the influence phase, where each Sabbat vampire following none may burn 1 blood
    to follow one (the user's rule, from the online rulebook). Only a Sabbat vampire follows its path
    (`Game.follows`); a card requiring a path needs such a vampire. A path taken stays while the vampire is in play or
    waits out of it (ENGINE-CONV-007). The rule bot takes a path only for the cards in hand that need one.
  - **Pool changes are logged with their cause** (`Game.gainPool`, `burnPool`, `payPool`: "gains 1 pool (the Edge),
    now 8", "burns 1 pool (Anarch Revolt), 0 left", "pays 2 pool for Ashur Tablets"), oust rewards included, so the
    replay and play views show why a pool moved.
  - Found in a person's game: Nephandus's "burn a vampire in torpor" is (D), directed at the victim's controller, who
    may block it (p. 24); the script had it undirected. A Gangrel ousted there by Anarch Revolt was the card working
    as written.
- **For the Milestone 7 deck** ("Clown Car", a Ravnos swarm of Embraces and Week of Nightmares; `ClownCarTest`):
  - **Counters by kind** (`add_counters(..., kind:)`, `counters_of`): Week of Nightmares' nightmare counters on a card,
    separate from blood and life. **Stored cards** (`store`, `stored`, `CardInstance.stored`, `Zone.STORED`): Shilmulo
    Tarot's cards, face down and out of play, burned with it (G00028). **`become_ally`**: Jake Washington, a card that
    becomes a mortal ally with 1 life, not an ally outside play (LSJ 20071014). `events()` (every event in play) and
    `spend_discard_phase_action` (The Uncoiling's use by another Methuselah).
  - **Abilities in the as-played window** (Bleeding the Vine, Wash cancel a master card as it is played) and **the master
    phase action a cancel gives**: now, or at the next master phase for an out-of-turn master (`masterDebt`).
    **A cancelled trifle gives no bonus action** (LSJ 20090626): `MasterPhase` decides the bonus once the play is through,
    not as the card is chosen; Wash's own action is not a trifle bonus (ANK 20170124).
  - **The paying_cost window knows who plays the card** (`Game.payingMinion`, `played_by`): Ravnos Carnival's counters pay
    an action card's blood cost for a Ravnos (LSJ 20050408), and legality (`canPay`) counts them, so Sasha Miklos with 1 blood is
    offered the Embrace. Its counters are chosen as the action is announced (tag `announced_cost`, `Game.announcedReduction`), even when the Ravnos could pay alone (RTR 20111202), and are lost if the action is blocked (ENGINE-CONV-029); a reduction like The Shard's is still used at payment unless the cost is otherwise unaffordable.
  - **An optional "instead" leaves the normal draw open** (`ReplaceTask`): a replacement trigger that is a `may` (Shilmulo
    Tarot: "you can draw one of these cards instead") is offered beside the draw from the library; a mandatory one
    (Visit from the Capuchin) is still the only option. Choosing it runs what is inside the `may`.
  - A card trigger on a block (`on blocked`, Spleen) is raised with the blocker and action bound; the equip action runs
    the equipment's own effect (Shilmulo Tarot's two cards, not for a card put on: LSJ 20090506); the Tarot, played from hand,
    is replaced first, so its cards are the two after the replacement.
  - **A master card played in your own minion phase** (`CardPlays.Window.MINION_PHASE`): Emergency Preparations'
    "Alternatively ... you may play this card during your minion phase to unlock a vampire with a capacity above 7" is a
    second mode (`mode "unlock"`, `when minion_phase(you)`), offered to the turn player between actions with the
    actions and phase abilities. It is still an out-of-turn master card (ENGINE-CONV-030).
- **For the Milestone 8 decks** ("Unnamed with snakes" and "Taste of the bitter rose"; `SnakesRoseTest`):
  - **Infernal** (Rulebook p. 41): an infernal minion does not unlock as normal; in its controller's unlock phase they may
    burn 1 pool to unlock it (`UnlockPhase`, option `infernal:m`). The unnamed's strikes from his own card cost blood
    (paid as the strike is chosen), and he gains pool after a successful bleed.
  - **Counters owned by a Methuselah** (`add_counters(..., owner:)`, stored as `kind@seat`): The Platinum Protocol's
    corruption counters belong to the Methuselah who put them, and Revelation of the Serpent and Enchanting Gaze burn only
    their own. The minion getting one is chosen at resolution (ANK 20240706).
  - **The bleed "would be successful" window** (`ActionTask` state `WOULD_SUCCEED`, a `SoloWindow` of the acting
    Methuselah): after the others have declined to block and to play reactions, the acting Methuselah alone may play
    cards there (Spying Mission [OBF]), and then `bleed_about_to_succeed` is raised for the Spying Missions already on the
    vampire (+2 each, all at once). Nothing else is played after it until the action resolves (LSJ 19980105), so Archon
    Investigation and Deflection come before. `bleed_fails` makes the action successful with an unsuccessful bleed: no
    pool, no Edge.
  - **Failed blockers** (`ActionState.failedBlockers`): Faceless Night [OBF] locks the minions whose attempt fails after
    it is played, as the action resolves (ANK 20190509, ANK 20171017).
  - **A card that blocks as a vampire** (Unleash Hell's Fury, `blocks_as_vampire`): offered with the minions to the
    Methuselah an action is directed at, locked or not, with its own intercept; it is a vampire for that attempt
    (`is_vampire`, so The Kiss of Ra answers it), the same blocker for every attempt (Elder Impersonation's "cannot attempt
    to block again" holds it, LSJ 20100210), never locked (not a minion: Faceless Night leaves it); a block by it has no
    lock and no combat, its trigger burning it and damaging the acting minion first.
  - **Disciplines used in the action** (`ActionState.disciplines`, recorded as each card is played, before its "as played"
    window, so a cancelled card counts: Dabbler, ANK 20220411). **Extra discard phase actions** (Powerbase: Los Angeles).
  - **Costs read from cards in play**: a Discipline's cards cost other minions more blood while the bearer acts, blocks or
    fights, not once its block has failed (Libertas, LSJ 20080818); cards that redirect a bleed cost +1 blood (Narrow
    Minds); non-electronic, non-vehicle, non-weapon equipment costs 1 less blood and pool, from hand or not, the basic equip
    action included (The British Museum, ANK 20221026; the reduction off each cost as ENGINE-CONV-027).
  - **Equipment that is a location in play** (`not_equipment_in_play`, Living Manse): equipment in hand (the British
    Museum's type is read there, ANK 20220824), not equipment in play (Donnybrook can't burn it, `equipped` doesn't see it).
  - **The blood hunt's burn and the diablerie's end are windows** (`SoloWindow`): `blood_hunt_burns` before a passed blood
    hunt burns the vampire (Lay Low moves it to the uncontrolled region instead, with its blood: it comes back by the
    influence rule, TOM 19951209; the same move as Banishment's, to the last permanent controller's region, breaking
    temporary control, RTR 20000501), and `diablerie_begins` before the diablerist takes the victim's blood (Ritual of the Bitter Rose,
    ENGINE-CONV-031). **Diablerie in combat** (`diablerize`, Amaranth): the vampire that would go to torpor is
    diablerised by its opponent instead, with the blood hunt after it.
  - **Combat restrictions**: `cannot_strike` (no strike, no maneuver or press that comes with one, G00093; One With the
    Land [PRO] for the first round of each block's combat), `cannot_play_strike_cards` (a weapon's strike still usable:
    Thoughts Betrayed [DOM]), damage at the round's strike resolution (Thoughts Betrayed [dom], environmental, even
    against a dodge).
  - Smaller fixes: a per-minion limit on a location's ability counts the acting minion (The British Museum); a candidate
    whose `where` names something that doesn't exist is no match, not an error (Donnybrook's equipment on a location).
  - **Burn options** (`BurnOption`, Rulebook p. 17): a Methuselah who controls no ready minion meeting a burn-option card's
    requirements (its Disciplines, clan, path and `requires`) may discard it and replace it in any Methuselah's unlock
    phase, one each unlock phase, offered with the phase's effects (the turn player's, then the others' in
    `OthersInPhase`). A vampire in torpor doesn't count (LSJ 20091203: all your infernal vampires in torpor), a copy in play
    doesn't matter (LSJ 20100203-2). The rule's "or who is a legal target for it" is not read: only requirements.
  - A vampire coming back from the uncontrolled region (Lay Low, Banishment) is the same vampire: it keeps a yielded
    printed title lost (RTR 20000501), where one from the crypt or the ash heap is new.
  - Not yet: Ritual of the Bitter Rose's "while in combat with this vampire" half (a vampire burned by damage has no
    blood left, p. 32, so it would give nothing but for an effect that burns a vampire with blood in combat); a card
    changing the controller of a card on a minion (Living Manse's RTR 19960112: no scripted card does).
- **For the Milestone 9 decks** (`MalkaviansSaulotTest`, `RotschreckTest`; `NastyInteractionsTest`'s Sudden Reversal
  chain, Rötschreck through Majesty and Leverage are enabled):
  - **Rötschreck** (`CombatTask` state `STRIKE_DECLARED`): after the first strike is declared, and again once both are,
    the Methuselahs other than the turn player may play an out-of-turn master card there, clockwise, the round going on
    after all pass (LSJ 19990217). `combat.strike_of(m).declared_aggravated` reads the declared strike, not what it does,
    so it works against Majesty and a dodge (LSJ 20011005). `end_combat(abort: true)` drops the strikes, and `in_combat` is
    false once combat has ended, so the lock and the torpor follow outside combat.
  - **Madness Network** (`MinionPhase.offTurn`): when another Methuselah has the impulse in the turn player's minion phase
    (ENGINE-CONV-005), the actions of their unlocked Malkavians, ready or in torpor (RTR 19950509), with no blood only hunts
    (LSJ 20060508). The action to burn it may be blocked by any unlocked Malkavian beside the normal blockers
    (`ActionTask.blockerSeats`), a woken one too (LSJ 20041022-2). A Malkavian antitribu is not a Malkavian.
  - **Temporary control with other ends** (`CardInstance.controlUntil`): until the next unlock phase of the taker, ended
    before unlocking (Malkavian Dementia, ANK 20200629-2), or until the end of the next action, the minion offered only
    bleeds of its new controller's prey until then (Spirit Marionette [OBE], LSJ 20011216-2).
  - **Cancels during an action**: a card `when as_played` is offered to every ready minion, an action modifier for the
    acting Methuselah's, a reaction for the others' (Touch of Clarity, LSJ 20090425). Cards with no timing are not.
  - **Action modifiers by another minion** ("only usable by a ready vampire other than the acting minion", Cloak the
    Gathering [OBF]): a mode requiring `this != action.acting` is offered to the acting Methuselah's other ready vampires,
    locked ones too (RTR 19941109), one copy each (ANK 20200515).
  - **Blocks**: Eagle's Sight [AUS] lifts only the seating restriction (`any_seat`, RTR 19950413); Neutral Guard's block
    cost (blood burned as the attempt is declared, so a vampire with too little can't block), its long range each round
    (before Immortal Grapple's next round, PIB 20120214), "younger vampires cannot block"; Mylan Horseed cannot block
    vampires.
  - **Other pieces**: Leverage's "you cannot gain the Edge" (`Game.giveEdge`: burned instead); a lowered stealth or
    intercept adds none, so it is usable at any time before resolution (Aranthebes, LSJ 20020612; Perfect Paragon, Call of
    the Hungry Dead [nec], which this had kept from being offered at all); `bleed_against` read live against the bleed's
    target (Aranthebes, only while it is unlocked); damage from a clan reduced to 0 (Saulot against Baali); votes for a
    title in a referendum (Maldavis); a clan and sect copied onto a card as it is played and given to its bearer (Derange,
    LSJ 20070707; back to its own once the card goes, RTR 20201130); scarce (Rulebook glossary: 3 pool for each vampire of
    its clan already controlled, read with the clans they have now, LSJ 20011015); card triggers on `diablerie` and
    `successful_hunt`.
  - - **For the Milestone 10 deck** ("unnamed": The unnamed and The Horde with Maleficia; `MaleficiaTest`, 
  `RunnableCardsTest.milestoneTenDeckRunsCompletely`):
  - **Maleficia [mal] is not a Discipline** (its text; Later: Maleficia and Striga). Its level is the number of Maleficia
    trifles on the vampire (one basic, two superior), given by the trifle's statics, and cards requiring it are played
    as any others. Only `Discipline.Kind.DISCIPLINE` counts where a text or the kernel says Discipline: "a card requiring
    a Discipline" (`Game.requiresDiscipline`: Blood Weakens doesn't hold back a [mal] card's replacement), the
    Disciplines used in an action (`ActionState.useDisciplines`: Dabbler), and an ally card's own traits (Infernal
    Servitor's [dai] marks its modes, not a Discipline it has). "Burn this card if this vampire is not infernal" is a
    **state check** (`on state_check`: checked at the next step boundary after any event or lasting effect, firing while
    its condition holds). Infernal is read through `Game.infernal`, which a `not_infernal` modifier turns off (the vampire
    then unlocks as normal, p. 41). No printed card does that yet, so the test uses a card made for it (Test Absolution,
    in `Scenario.TEST_CARDS` only).
  - **A successful block that fails before its resolution** (Psychomachia [dai]: "the block fails, and the action
    continues"): `block_fails` in the window before block resolution undoes the block (no lock: LSJ 20030902-1, no
    combat), the action card comes back from the ash heap to be set aside as for Form of Mist, and the action goes back
    to state A with that blocker unable to block it again. [pre] unlocks the vampire and ends the action, which reached
    resolution, so it is the same action if tried again (RTR 20020501).
  - **Abilities of another minion during an action** (The Horde: "can lock to give another acting infernal minion +1
    bleed", from torpor too, G00027): an ability whose `requires` has `self != action.acting` is offered to the acting
    Methuselah's other minion in the acting windows, as Cloak the Gathering's other vampire.
  - **Allies playing cards as a vampire** (Infernal Servitor [DAI], G00011): `play_as_vampire` meets a basic Discipline
    requirement (`CardPlays.meetsDisciplines`); an ally tagged `acts_when_recruited` may act the turn it is recruited,
    not in another Methuselah's turn (ANK 20200930). It is removed from the game after its successful action
    (`action_resolved`, now raised for cards in play) or when its controller has no infernal vampire left.
  - **Other pieces**: `cannot_play_reactions` (Psalm of the Damned: no reaction cards and no reaction abilities for the
    chosen minion this action), `untargetable` with a capacity (Veneficti: no directed action by an ally or a vampire
    of capacity 6 or less), `action.reactions_played` (a reaction cancelled as it was played counts: Perfectionist,
    LSJ 20070330), a strike from a card on the vampire with its own counters (Contagion [DAI]: the corruption counter
    and the steal are the strike's resolution, so a dodge stops them, ANK 20200909), a two-type card's role by who plays
    it (Sense the Sin: action modifier for the acting Methuselah, reaction for the others), Evil Eye [mal]'s cancelled
    strike card leaving the opposing minion with no strike for the round.
- **For the Milestone 11 decks** ("Carna with Guns" and "fakir matador"; `CarnaFakirTest`):
  - **A referendum that fails** (Fakir al Sidi: burn 3 blood before votes are cast, usable locked or in torpor, once each
    referendum, ANK 20220705): `fail_referendum` skips the polling and resolves it as failed, 0 to 0. Abilities are offered
    in the "before votes" sub-step.
  - **Aims** (Target Vitals): played as the strike is chosen (`combat.strike_chosen`), +2 damage of the strike's own type if
    the strike inflicts any (RTR 19970630; a dodge or a combat ends gets nothing, RTR 19960221), added before prevention,
    and the opponent cannot press this round. The opposing Methuselah may discard two combat cards (replaced) to cancel it as
    it is played.
  - **The combat would end** (Telepathic Tracking [AUS], `CombatTask` state `WOULD_END`): after the round's end, while both
    minions are ready, a window alternating from the acting minion, also when the round ended early (a strike or card ended
    combat, RTR 20030519), and after Rötschreck's abort, which it may replace (RTR 20020501), never after another abort. `new_round` starts the next round instead, and the effects
    waiting for the end of combat are lost, unlocks excepted (RTR 20020501): Form of Mist [PRO]'s continuation goes, Earth
    Meld [PRO]'s unlock (made as the strike resolves) stays. The round's end cards (Disarm, Taste of Vitae, Pulled Fangs)
    are offered in this window too, before or after Telepathic Tracking (LSJ 20021113), and so are the "at the end of
    combat" effects (tag `end_of_combat`), resolved there by their controller or else as the combat ends.
  - **Undead Persistence [for]**: the vampire that should go to torpor stays ready, wounded (damage treated as in torpor),
    gets an optional press, and goes to torpor when combat ends; three rounds with no card played end the combat. Once it is
    played the vampire is no longer going to torpor, so the torpor window closes: no Decapitate [POT] (RTR 20010711), no
    second Undead Persistence (LSJ 20030214).
  - **A card being played** (`card_being_played`, raised before its "as played" window, run at once): Andrew Stuart reveals
    his top card for each Thaumaturgy card he plays and cancels it if that card needs Thaumaturgy too, before anyone may
    cancel it (LSJ 20100728); Devil-Channel: Hands [abo] cancels a frenzy card that targets its vampire (`played.targets`,
    LSJ 20051113: Rötschreck).
  - **Cards played from a card in play** (The Erciyes Fragments, tag `play_stored`): the card stored there is offered with
    the hand (`Game.playable`), is seen by everyone (ANK 20200523), is never replaced (LSJ 20081126), can be cancelled as it
    is played (LSJ 20060106), and is removed from the game when it would go to the ash heap; a card returned to hand goes to
    its owner's (Delaying Tactics, LSJ 20050322). It is not in the hand: no vote for it (LSJ 20050118), and Concealed Weapon
    can't pick it (LSJ 20050913). The take ability is never offered in an "as played" window (RTR 20040501).
  - **Environmental damage is inflicted by no minion**: Carrion Crows' damage, at strike resolution even against a dodge,
    doesn't count for Disarm's "inflicted more damage" (LSJ 20010812) and isn't reduced by Nephandus (PIB 20111017).
  - **Smaller pieces**: an open hand (Owl Companion: the opposing Methuselah's hand, `PlayerView.handOf`), a rescue cost by
    rescuer (Frondator: 1 blood, whoever of the two pays it, PIB 20110918), a bleed modifier by the target's vampires
    (Martin Franckel), X blood costs for combat cards (Hidden Strength: X+1, X may be more than needed, RTR 20041202),
    `damage` bound for a card played in prevention (Rego Motum), abilities in the after-combat window (Monster), mandatory
    presses (Conquer the Beast), the `[REFLEX]` marker (Devil-Channel).
  - Not yet: Indomitability's "press" mode alone, a referendum's ordering against other "after combat" cards (Provision of
    the Silsila).
- **For the Jyhad crypt** (`JyhadCryptTest`: every Jyhad vampire runs, and a scenario for each piece):
  - **Sequencing in combat reaches the other Methuselahs** (Rulebook p. 8: in combat the defending Methuselah first, then
    every other one clockwise): once both combatants pass an alternating step, the Methuselahs outside the combat are asked,
    for abilities only (a combat card needs a minion in the combat), the impulse going back to the acting minion after any
    use. Mariel, Lady Thunder ends a combat she is not in that way, before range, her 1 unpreventable damage to each
    combatant after it ends (RTR 19970630). Not yet: the retainers' damage.
  - **Master phase actions gained as the phase begins are kept** (Anson, and Cybele, whose extra action had been reset by
    the phase's start and never given).
  - **The unlock phase**: the Edge's pool may go to a vampire as 1 blood (Heather Florent); a card contest costs more with
    Democritus ready on the other side (a title contest, paid in blood, does not: RTR 19950509); the turn player's minions
    unlocked as the turn began are recorded before anything unlocks (Dr. Jest's random discard, replaced at once).
  - **Votes cast with another vampire** (Astrid Thomas): at the tally, every Tremere that cast votes casts them her way, if
    she cast hers (RTR 20001020); one that cast nothing stays out (RTR 19941006).
  - **Smaller pieces**: blocking any seat's action (Anneke: only the seating lifted, so Seduction still stops her,
    RTR 20020501), no lock for a successful block (Justine, against capacity below 4), seeing the top card of a library or
    crypt (`PlayerView.seenTop`: Tusk, Grendel, Tiberius; the bots don't read it yet), taking the Edge from the central area
    (Jazz Wentworth), an equipment discount for one vampire (Black Cat), aggravated damage treated as normal (Merrill
    Molitor: Target Vitals' +2 stay aggravated, LSJ 20100527), the basic hunt's stealth taken away (Igo the Hungry, only
    the rulebook's hunt: PIB 20150820-2), stealing equipment as a strike (Lucian, only what he may hold), a press bought in
    the press step (Marty Lechtansi, PIB 20150121), a vampire defecting to the prey with more pool (Uriah Winter, from
    torpor too: RTR 19941109), the Edge burned for a vote as an event (Melissa Barton).
- **For the Jyhad library** (`JyhadLibraryTest`: every scripted Jyhad library card runs, and a scenario for each piece):
  - **Master: Discipline cards say what they give** (`static { master_discipline(bearer, [cel]) }`): half of Jyhad's print
    "Discipline." where the others print "Master: Discipline.", so the kernel no longer reads the text. Each is +1 level and
    +1 capacity, and none goes on a vampire with the superior level.
  - **A strike card played for its maneuver** (Rulebook p. 29: "the minion plays the strike card during this step instead of
    during the choose strike step"): offered in the maneuver step with the strike's own `ability { when maneuver }` (Thrown
    Gate, Aid from Bats), only when the strike could be used this round, the range aside (G00024). It is played then (its
    "as played" window, cost, replacement), set aside with the round's strike cards, and the minion is committed to it: in
    the strike step it is the only strike (pp. 29-30). Cancelled as played, the minion chooses any strike.
  - **What a combat card asks for** (its `requires`, the condition of its window and its `limit`s) is checked in one place,
    `CombatTask.allows`: for the cards of each step, for a strike card as a strike and for its maneuver, and for a strike played
    through Blood of the Cobra. "A given number each action" counts per combat in a combat outside an action. A mode that gives a
    strike for later (`strikes_from`: Mythic Form [PRO]) is no strike card itself. An X in the cost of a strike card is 0 (Fractura [cel]).
  - **"Do not replace until after combat"** (Dodge, Fake Out, Boxed In, Lucky Blow) is released as the combat ends, and
    **"after the action"** (Arson) as the action ends, blocked, ended or cancelled alike. A strike card chosen as the strike
    had been replaced at once whatever its text said; it follows its "do not replace" now.
  - A press "only usable to end combat" (`press(end_only: true)`: Open Grate, Read Intentions [aus]) answers the opposing
    press to continue. An ally whose text is only its data ("Unique mortal with 2 life. 2 strength, 0 bleed.": The Knights)
    is vanilla.
  - **A bleed with a cap** (`bleed_cap(1)` in the act block: Cat Burglary, Night Moves, "If more than 1 pool is bled with this
    action, ignore the excess"): the bleed amount is what it is (bleed modifiers can still be played, Leverage included),
    but the pool burned is at most the cap, read as the bleed resolves, so a bounce keeps it.
  - `must_hunt` as a static of a card in play (XTC-Laced Blood, put on a vampire as its hunt succeeds: an out-of-turn
    master in the after-resolution window), read like the lasting one: the vampire's only action is a hunt, even at capacity,
    until it has hunted that turn.
  - **A press given by a location to a combatant** (`press(end_only: true, minion: m)`, chosen among your minions in the
    combat: Police Department, Mob Connections), offered in the press step with the combatants' abilities.
  - **Ammo** (Manstopper Rounds, tag `ammo`): played after both strikes are chosen (the declared strikes are now recorded as
    that window opens), on a strike with a gun (`combat.strike_of(this).weapon`), `weapon_damage(gun, +1)` for the rest
    of the combat. "No more than one ammo card on a gun each combat" is counted per minion, which holds the gun.
  - **"+1 hunt"** (`hunt_bonus`: Aaron's Feeding Razor): the basic hunt gains that much more blood, and a hunt from a
    card that gains blood takes that much more from its target vampire (Amadeo, RTR 20030519). **A strike that hurts
    its own minion** (`damage(this, ...)` in the strike: Burst of Sunlight, Grenade at close range, burned after use).
    **Political Backlash** reads the referendum in the after-resolution window (`not referendum.passed`).
  - **"A Methuselah can burn the Edge to ..."** (Tragic Love Affair): an ability `by edge_holder()`, offered to whoever has
    the Edge, to nobody while it is in the central area.
  - **Who voted which way** (`referendum.voted_for(m)`, `voted_against(m)`: any source of the Methuselah's, their vampires,
    the calling card, the Edge, a discarded political action card), read by the action's own `on referendum_resolved`,
    which now fires at the tally beside the cards in play's: Scorn of Adonis burns 1 pool of each Methuselah who voted
    against, Bribes pays 1 pool to each other one who voted only for. A referendum that is cancelled is not tallied, so neither
    applies (Delaying Tactics, LSJ 20010209).
  - **`lasting game`** ("for the remainder of the game": Camarilla Exemplary's block cost). An ally whose **strikes all have
    first strike** (`first_strike(self)`, hand strikes too: Muddled Vampire Hunter). `open_hand` in a `lasting combat` (Aura
    Reading [aus]).
  - **An ally's strength and bleed come from its text** ("2 strength, 0 bleed") when its script has no such trait, as its
    life already did: Renegade Garou, Mylan Horseed, Thadius Zho, Hellhound, Arms Dealer and Ponticulus had been played at
    1 strength and 1 bleed (found as the Muddled Vampire Hunter's import came without its traits).
  - **Damage at the end of a round** (Pulled Fangs' 1 damage): a card in the end-of-round window that deals damage has it
    resolved at once, prevention, mend and torpor, then the window goes on; until now such damage was collected and never
    resolved. Only damage dealt in that window is resolved there (`CombatState.damageAtRoundEnd`). A first version that
    resolved whatever damage was left over looped whenever a strike had taken a combatant out of the round (Rowan Ring's
    torpor, a steal burning an ally), so the engine now also fails a game that runs 2,000,000 steps without a question
    (`Game.next`), naming its tasks and last log lines, instead of hanging (the fuzzer then reports the seed). The attached vampire cannot hunt, and **when it must hunt it goes to torpor instead**
    (`torpor_instead_of_hunt`: the turn player's mandatory option in place of the hunt). Its "two +1 stealth actions" count
    on the card (ANK 20170202-2: by whomever).
  - **"Since your last turn" for victory points** (`m.vp_since_turn_of(you)`, `PlayerState.vpTurn`: Lextalionis), and **a
    surcharge on influencing a vampire in** (`influence_surcharge`: Masquerade Enforcement, offered only when the pool
    covers it, copies adding up, LSJ 20020904). Third Tradition: Progeny is Childe of the Revolution's Camarilla twin; its
    new vampire cannot act that turn (`cannot_act` in a `lasting turn`). Elder Kindred Network reads the failed
    referendum's margin. Disguised Weapon equips from hand before range (Concealed Weapon's `equip`).
  - **Rules the table changes** (`reverse_turn_order`, `set_oust_reward`, `pass_next_referendum`): Reversal of Fortunes
    (ENGINE-CONV-006: only the next turn follows the direction), Political Flux (every beneficiary of simultaneous ousts gets
    the amount, LSJ 20100116, then the usual 6 again), Cryptic Rider (the next referendum a vampire of yours calls this
    turn passes automatically, with no polling, so nothing "during a referendum" is played in it: LSJ 19980107).
    Rumors of Gehenna marks its chosen Methuselahs with counters on the card they own and gives each a master phase
    action as their master phase begins. **A set strength** (`set_strength`, Torn Signpost: the base, lower too, with
    +X strength added to it, PIB 20130303, LSJ 20100813). Wolf Companion's bite is environmental damage at strike
    resolution, at close range only.
  - **Out-of-turn master cards in the steps of a combat** (`CardPlays.Window.COMBAT_STEP`): a master card timed for a
    step that alternates (`when before_range`, `when torpor_replacement`) is offered there to every Methuselah but the turn
    player, the combatants' with their combat cards and the others with their abilities (Jyhad crypt, above). Frenzy before
    range: `round_press()` gives the round a press to continue made by no minion, applied as the press step begins, before
    any other (G00101), and `cannot_end_by_press` keeps the frenzied vampire from pressing against it. Minor Boon as a
    vampire would go to torpor at the mend step: `prevent_torpor` keeps it ready and ends the combat (RTR 19950509-2), and
    `cannot_bleed(bearer, you)` stops its bleeds of you, a redirected one too (Choices leaves you out of a redirecting card's
    targets, PIB 20130711); it burns after its vampire's successful rescue of yours (`action.kind == rescue`: the torpor
    actions are now action kinds for conditions). Not yet: a vampire going to torpor outside combat.
  - **Damage each round from a lasting effect** (`damage_before_range`, `press_step_damage`): Weather Control's before
    range ([THA]: 1 more each round after the first), Drawing Out the Beast [ANI]'s in the press step, unpreventable and
    environmental (RTR 19970630). Drawing Out the Beast's is resolved at once (mend and torpor); Weather Control's waits
    while both minions play their pre-range effects, and all the damage dealt before range (Outside the Hourglass [TEM]'s
    too) is then prevented and mended together (ANK 20170930), even if the combat was ended before range. Weather Control damages the combatants' retainers the same. `cannot_maneuver_to_long` (no maneuver at close range: Drawing Out the Beast).
  - **Dawn Operation**: `aggravated_combat_damage` turns all damage on vampires in the resulting combat aggravated,
    environmental too, read at the mend (`CombatTask.wounds`), never after combat (LSJ 20020314); [for]'s "they can cancel
    their block attempt" is `may by action.blocker.controller { block_fails() }` when `action.attempting`.
    **Disarming Presence**: `lock_voters([except: you])` locks each vampire as it casts its votes in the referendum; the
    votes still count (RTR 19941109, RTR 19970425).
  - **Batch 11**: Psychic Veil (`actions_stealth` in a `lasting turn`, read by `Game.stealth` for the acting minion's
    actions after it, vampires only at [obf]); Storm Sewers (`close_range_each_round`, Neutral Guard's long range
    mirrored: the first to set the range wins, PIB 20120214); Skin of Night (`aggravated_as_normal` in a `lasting round`,
    read at the mend after Dawn Operation's aggravation); Glaser Rounds (`weapon.combat_uses`: the strikes declared with
    the weapon in this combat, counted as both strikes are chosen, so the ammo is offered from the second, RTR 19941109);
    Ventrue Headquarters (`gain_votes(you, 3)`: a vote source of the Methuselah's named after the card, offered and cast
    like the Edge's, in any referendum).
  - **Batch 12**: **actions from torpor** (Rapid Healing, Movement of the Slow Body): an action card whose requirements
    say `this.in_torpor` is offered to a vampire in torpor (`CardPlays.torporOnly`, as Force of Will's `this.locked`);
    `torpor_block()` in its act block makes a block end with no combat and a chance of diablerie for a blocking vampire,
    as the basic leave torpor (p. 23); no blood is paid (ANK 20181017). Not yet: Rapid Healing counting as a "leave
    torpor action" for other cards (LSJ 19980126). **A new combat after the block's** (Fast Reaction, Hidden Lurker): in
    the after-combat window, `enter_combat` starts it, a `lasting first_round` made before it reaching it, and an optional
    press granted outside combat waits for the action's next combat (`Game.pendingManeuvers`, a press entry); the
    acting Methuselah's other ready vampires are offered after-combat modes "other than the acting minion". A lasting
    effect remembers the action, not its blocker, so a script binds `let b = action.blocker` first. Not yet: the queued
    combat limit (RTR 20020501). **Blood Bond**: `mark(self, this)` and `cannot_block_minion(bearer, self.marked)`.
  - **Batch 13: auctions and secret numbers.** `auction(card, first, ...)` (`AuctionTask`) runs ENGINE-CONV-003, now
    built: open ascending bids in seating order from `first`, clockwise, the high bidder skipped, closed when every
    other bidder has passed in a row since the last bid; a pass is not final. A bid must be payable (LSJ 19990825): the
    pool, plus a `credit` (Temptation of Greater Power: up to 5 owed, `PlayerState.debt`, 1 pool paid in each discard
    phase), or twice the pool for a controller who pays only half (Hostile Takeover, `half_to_bank`). The winner takes
    control, permanently. Malkavian Time Auction: its player doesn't bid (`seller`, LSJ 20030604), the bids are paid
    to them, and the second highest bidder pays too (`top_two_pay`); a card won that was on another Methuselah's minion
    goes on a minion of the winner's choosing (LSJ 20030606), or is burned if they have none (ENGINE-CONV-032).
    **Numbers chosen in secret** (`NumbersTask`): Game of Malkav (`numbers_game(6, 5)`) and Malkavian Prank
    (`guess_numbers(4)`). The engine asks one Methuselah at a time, and each choice stays in the task, out of every
    `PlayerView`, until all are revealed together. Not yet: a sampled copy of the game for the search bot carries the
    choices made so far (the hand of counters is not dealt again). The rule bot bids the lowest bid up to 3 pool while
    its pool stays above its reserve, and picks its secret numbers at random. **Not ported:** Cunctator Motion and High
    Stakes ("only usable if playing for ante", banned since 1995; a virtual table has no ante), and Monocle of Clarity
    (a free question between players, answered truthfully: see its section).
  - **Batch 14: the table and the counters.** **A seating order** (`Game.seating`, `Game.around`): prey, predator, the
    next turn and every "clockwise" in the kernel read it, so Dramatic Upheaval (`swap_seats`) and Kindred Restructure
    (`pick_seating` in the terms, one seat to the left at a time, then `set_seating`) change the table. Not yet: the
    app's table still draws the seats in their first order. **Skipping a turn** (First Tradition: The Masquerade):
    `turn_begins` is raised before the unlock phase, and `skip_turn()` there ends the turn at once (ANK 20210110); the
    2 pool is paid in the unlock phase, ordered with its other effects. **`card_unlocks`**, raised only when a locked
    card unlocks, by any effect (Vampiric Disease, ANK 20170227, ANK 20221210-2), and **`range_determined`**, before
    strikes are chosen (ANK 20210422). `no_hunt_blood` (a hunt gains no blood, so it is not a successful hunt), and
    `action.hunt_gain` (Masquerade Endangered burns what the hunt gained: ENGINE-CONV-034). **Rules carried by counters**
    (Vampiric Disease): the card stays in play to hold them, one copy for all (ENGINE-CONV-033). **Contests ended by a
    referendum** (Praxis Solomon): `contested()`, and `pick_yields()` in the terms, one copy of each contested name.
    **Brainwash**: a master card on a card in an uncontrolled region that "remains in play" (tag `stays_in_play`), and no
    transfers to or from that card (tag `no_transfers`, LSJ 20010211). A card hidden from the chooser in another
    Methuselah's uncontrolled region or crypt is offered by its position there ("card 2 of Bob's uncontrolled region"),
    as at a table (LSJ 20040728). **Combat cards played from outside the combat**
    (Nosferatu Putrescence, tag `outsider`): offered to Methuselahs with no minion in the combat, after strikes are chosen,
    a vampire in torpor's Methuselah too (LSJ 20020416, ANK 20181101). Kindred Society Games: a `choose` with no
    candidate skips the rest of its block, so "burned if there is no younger locked vampire" is checked as the unlock phase
    ends. Sabbat Threat's counters belong to their Methuselah on the card in play; two copies in play are not capped
    together at two.
  - **Batch 15: combat.** **A queued combat** (Psyche! [CEL], `queue_combat()` in the "combat would end" window,
    `combat.queued`): once the combat has ended (the round's strike cards gone, "after combat ends" triggers and the "do
    not replace until after combat" replacements released, LSJ 20001122), a new combat begins between the same minions if
    both are still ready, still part of the action (LSJ 20021213); only one is queued (RTR 20020501), and Telepathic
    Tracking can't follow it (ANK 20191219). The effects that end combat and then do something after it are lost, unlocks
    excepted, as for Telepathic Tracking's new round (LSJ 19980109). **Weapon damage per combat** (`weapon.combat_damage`,
    `on weapon_inflicted`, after prevention, environmental damage aside): Wooden Stake sends a vampire that took more than
    1 from it to torpor, moves itself on, and `lasting torpor { does_not_unlock(v) }` holds while the vampire stays in torpor
    (a new scope, dropped as it leaves; it outlasts the Stake, LSJ 19980831). **Damage once each round**
    (`damage_once_each_round`, Flesh of Marble: the first point of a round gets through, the rest prevented; [pro] never
    aggravated damage, LSJ 20040812-2; with [PRO] the vampire keeps a normal point rather than an aggravated one,
    LSJ 20021001). **A card that represents equipment** (tag `represents_equipment`, Zip Gun): played before range as a
    card, put on the minion, its strike offered only from play, equipment for Form of the Bat and `equipped`; `no_ammo`
    keeps the ammo off it; its kick on the bearer is environmental damage (`damage(..., environmental: true)`, now run in
    combat: no bonus, reduction or provenance), once each combat. `burn_after_strike(gun)` (Dragon's Breath Rounds: after
    the strike's damage resolution, only if the gun struck in it). `round_press()` made during the press step gives the
    press at once (Trap's counter, burned as the step begins; Trap is Conquer the Beast's press made by no minion, so
    either combatant may press against it, LSJ 20040521). `grant_optional_press(m, 1, continue_only: true)` (Mighty
    Grapple [POT]). `draw_extra_on_replace(you)` (Infernal Pursuit [CEL], for the rest of the combat; the card is replaced
    before its effect, so its own additional card is drawn by the effect). Patagia: an optional maneuver each combat and,
    once each combat, 1 blood for the flight trait for the round (Rulebook glossary: flight only lets a minion use cards
    requiring it). **Sniper Rifle runs now**: `set_range(long_range)` (the first effect to set the range wins, G00127),
    a strike's ability `when before_range` offered like a strike's maneuver and committing the bearer to that strike,
    and `combat.from_block_by(m)` / `combat.blocker_had(card)` (the combat a block began, and the cards on the blocker
    as it began; a queued combat is neither). Eight rulings that waited for a follow-up combat are scenarios now (a
    block's lasting effects, Form of Mist's continuation, the rifle). With Undead Persistence the vampire goes to torpor
    as the first combat ends, so the queued combat doesn't begin, where LSJ 20030214 has it begin and end at once with
    the vampire not ready: the same outcome, unless a second Undead Persistence is played in it (not offered).
  - **Batch 16: retainers.** **Damage to retainers** (`damage_retainer`: Body of Sun's same damage on every retainer of
    both combatants, [pro]'s on the striker environmental, LSJ 19970801): life lost at once, aggravated as normal, burned at
    0; nothing prevents it yet. Ghoul Retainer's 1 damage at the initial strike resolution, close range only
    (ANK 20210929), environmental as a retainer's (glossary); or a weapon of its employer's not used that round, chosen by
    its employer's controller and run as if making the strike, the employer its bearer (tag `ghoul_weapon`, LSJ 20080210). **Ghoul Escort**: as its vampire is blocked, `on blocked` may burn it, unlock the vampire and
    `block_without_combat()` (the blocker still locks, no combat); not when the vampire leaves torpor (ANK 20181122-1).
    **Charnas the Imp**: a retainer with an `act` of its own is offered as that action too (a +1 stealth (D) action putting
    it on another Methuselah's minion; its option id ends in `:own`, and the minion phase now matches the action by its
    whole id), 1 damage to its employer in their unlock phase (ENGINE-CONV-035), immune to the employer's damage
    (`immune_to_damage_from`, RTR 19941109), moved to another minion as the employer burns (`on bearer_burned`). Not yet:
    Charnas put on another minion of your own. **The Spawning Pool**: blood stored from a ready Nosferatu in your unlock
    phase; locked before range in round 2 of the combat of your minion's block of a bleed against you
    (`combat.from_bleed_against(you)`, `combat.from_block_by`) for unpreventable damage equal to its blood, resolved at
    once.
  - **Batch 17: the last eight.** **Vast Wealth**: an equip action given by the card (`ability { act equip ... }`), the
    library's first equipment (`first_of_type(library(you), Equipment)`) equipped with its cost (RTR 19941109) as the
    action succeeds (TOM 19951107), then a shuffle; an equip action from a card in play no longer equips the card itself.
    **Brujah Frenzy**: an out-of-turn master after blocks are declined, ending the action unsuccessful, then the Brujah
    and a ready unlocked minion of another Methuselah enter combat, that minion locked, not blocking (RTR 19950906).
    **Business Pressure** (`pool_for_votes`, `PoolForVotesTask`): each Methuselah, from its player clockwise, says how much
    pool it burns for votes, a vote source of its own cast like the Edge's; the asking goes round again after anyone
    burns, a pass not final, until all have passed in a row (RTR 19960530: give and take, one pool at a time). **Major Boon** (`bleed_payer`, `action.bleed_payer`, `mark_player`,
    `card.marked_player`): you burn the pool for another's bleed, which is still successful, and the card stays; bled
    yourself, you burn it to have that Methuselah pay; a second Boon can't Boon the first (RTR 19970630), and only one
    may be burned on a bleed (LSJ 19990218); after it is played or burned, only the cards usable "when the bleed
    would be successful" may follow: no other action modifier or reaction (LSJ 20090205). **Mask of
    a Thousand Faces** (`take_over_action`, `action.can_take(m)`): another ready unlocked vampire of the acting Methuselah
    that could take the action (a vampire for vampires' actions, the action card's requirements, never an action from a
    card in play: LSJ 20020926) takes it over, the first unlocked; the acting minion of a running action may now change
    (`ActionState.acting`, read back by `ActionTask`). It is refused after an action modifier the masker couldn't
    have played (RTR 19980623); not yet after other effects (inherent stealth, Aching Beauty). **Charming Lobby**: an action card that is a political action names a political action card in hand as
    it is announced (`target pa: card in hand(you)`), and as it succeeds that card is played, its referendum called with
    its inherent vote (ANK 20220704) and replaced; [PRE]'s +2 votes are terms of the action card, run with the
    referendum's (`ReferendumTask.lobby`; the compiler now allows terms on an action whose `act` is political). If it
    passes, the next referendum called by any vampire passes automatically (`pass_next_referendum_any`, `Game.autoPassNext`;
    not a blood hunt, TOM 19950921). The political action card's own cost is paid as it is played, not as a cost of the
    action, so Ravnos Carnival can't pay it (LSJ 20091021). Not yet: a referendum "allowed by an effect in play".
    **Betrayer** (`controls_named`): whoever controls the chosen vampire burns 1 pool in each of their unlock phases
    and may burn 1 more to name one of their vampires; the right name burns it. Nobody pays while it is contested, and
    Betrayer burns with it (RTR 19941109). Not yet: the chosen vampire kept out of the table's views. **Succubus Club** (`trade`, `TradeTask`): its player
    names a partner and builds an offer item by item (pool, cards from hand, cards in play they control; pool, cards from
    the partner's hand by number, cards in play the partner controls), hand cards one for one so that no hand ends below
    its size; the partner accepts or declines it whole and picks the hand cards asked. Cards in play change controller
    for good, a card on a minion placed on one of the new controller's (as an auction's). The rule bot never trades (it
    declines both questions).
  - **The Jyhad library is ported**: 323 of its 326 cards, all but Cunctator Motion and High Stakes (ante) and Monocle of
    Clarity (batch 13).
- **For the Dark Sovereigns crypt** (`DarkSovereignsTest`: every DS vampire runs, a scenario for each piece):
  - **A random card from a zone** (`random_card(hand(m))`, Darius Styx) and **looking at a card** (`look_at`, Harrod's look
    into the prey's uncontrolled region: information only, logged). Darius puts an equipment or retainer he looked at on
    himself, or burns it if he may not hold it (TOM 19950407).
  - **Holding limits by tag are counted** (`Rearrange.mayHold`: "a minion may have only 1 vehicle" counts every vehicle, not
    copies of the name), and equipping from hand checks them; until now a second vehicle could be equipped.
  - **A card's effects cancelled** (`loses_abilities`, Klaus van der Veken's "cancel the effects of one of your prey's
    hunting grounds"): its abilities are not offered and its statics not read; Klaus marks one in the prey's unlock phase
    (`mark` now takes any card, read as `marked_card`).
  - **Damage counted per combat** (`CombatState.damageTaken`, after prevention): `burned_over_combat_damage` burns Franciscus,
    without torpor, once he has taken more than 3 in one combat. **A dearer title contest** (`title_contest_cost`, Wilhelm
    Waldburg: the rivals pay 1 more blood each unlock phase). **A crypt card to the top of the crypt** (`move_to_crypt`,
    Gaspare Giovanni). **Transfers lost for the turn** (`lasting turn { transfers(p, -10) }`, Leandro's mandatory choice).
  - Cost changes: "action cards and strike cards that require Celerity cost an additional blood" (`blood_cost_change(...,
    strike: true)`, Antoinette DuChamp, Magdalena Schaefer), an increase applying to a card costing nothing too;
    "allies and retainers cost Regina 1 fewer" (`kind_cost` now matches the card type as well as its kind).
- **For the Dark Sovereigns library** (`DarkSovereignsTest`, card by card; the cards not yet scripted are waiting, and
  `everyScriptedDsLibraryCardRuns` checks the rest):
  - **Losing a title** (`lose_title`, Command of the Harpies, Wrath of the Inner Circle): as a yield, the title card burned,
    a printed title lost. **What an action's card requires** (`action.card_requires([nec])`: Giuseppe, Dartmoor), and
    **a card of that name in play** (`named_in_play`, The Mausoleum's "if Ventrue Headquarters is not in play").
  - **Damage from melee weapons does nothing** (`immune_to_melee_weapons`, Werewolf Pack): a weapon whose strike isn't
    ranged. **A retainer immune to normal damage** (Spiritual Protector): `damage_retainer` now says whether the damage is
    aggravated (Body of Sun's is).
  - **A card leaving for the ash heap ends what was applied to it** (ENGINE-CONV-007): its yielded printed title, a title
    waiting, its sect set by an effect, so a vampire brought back by Possession [NEC] is new (LSJ 20040726).
  - **Blocks**: `blocker_cost` (Giovanni Discrimination: a Giovanni burns 1 more blood to attempt any block; one that can't
    pay can't attempt), `cannot_block_clan` (Destructive Secrets, for the turn), Incriminating Videotape's minion chosen as
    it is equipped (`mark`, so it stays with the card when stolen, TOM 19960114).
  - `stealth` in a `lasting turn` (Ignis Fatuus [chi]: -1 for the rest of the turn). The Corpse Minion's "burn X blood for
    +X intercept" is 1 blood for each +1, used as often as the blood lasts (TOM 19960109); Oxford University's "burn X
    pool" an `either` from 1 to 4 (an ability has no cost of X), Powerbase: Rome's "burn X counters" an ability for each X.
    An ability whose cost is a master phase action needs no limit under "During ..." (the check of the text): the actions are
    its limit. Riposte's damage comes after the combat it ends, at close range only, unpreventable (`on combat_ends`).
  - **Stealth and intercept as they stand** (`action.stealth`, `action.intercept`): Forest of Shadows' "+X stealth until the
    end of the turn ... only 1 greater than the blocking minion's current intercept" and Powerbase: Berlin's "burn X blood
    from it for +X intercept" burn exactly what makes the attempt fail or succeed by 1, the only amount both allowed and
    useful. Stealth or intercept in a `lasting` block counts as stealth or intercept for "only when needed" (and a `let`
    before it is read), so such a card is offered while a block is attempted. Clan Loyalty's block fails, unlocked
    (ANK 20180321), and that clan can't block the vampire for the turn (`cannot_be_blocked_by_clan`); Horrific Countenance
    undoes the block and makes the action unblockable.
  - **One target of two kinds** (Nosferatu Performance Art: "send a Toreador into torpor or burn a location that requires
    a Toreador"): a card target with either condition, and `vampire(x)` to send it to torpor. Sacrificial Lamb moves the
    equipment before its burn, a Soul Gem of Etrius excepted (LSJ 19970516). Shackles of Enkidu, put on the opposing
    minion before range, stay their player's (`still_controlled`), mark themselves used, and hold that minion (no unlock;
    2 blood in each of your unlock phases, not for an ally: RTR 19971201). Judgment: Death to the Brujah! is once a game
    (`limit 1 per game per name`), its combat an ability action directed at the Brujah's controller.
  - **An event as an action is announced** (`action_taken`, raised before anything is played in it): Malkavian Derangement:
    Alternate Personality flips a coin (`coin_flip()`, the game's seeded random, logged) and on tails the action fails
    (`end_action(fails: true)`: it reached resolution, so it can't be taken again, G00157, where an action merely ended is
    effectively cancelled); Triole's Revenge marks a hunt made at full capacity and burns the Ventrue once that hunt
    resolves unblocked (TOM 19951212-3). **A blood cost to unlock** (`unlock_blood_cost`, Whispers of the Nictuku): paid in
    the unlock phase, a minion that can't pay staying locked. Transfers spent by a card's ability are the turn player's
    (whose influence phase it is), not the card controller's.
  - Brujah Debate locks one of each Methuselah's oldest Brujah in their master phase (`oldest_capacity`, their choice among
    equals, a locked one too: LSJ 19980224, LSJ 20010508). The Hunt Club's vampire casts no votes in the blood hunt on
    it (`referendum.blood_hunt_on`). Shepherd's Innocence [ANI] moves your own Animalism equipment and retainers onto your
    vampires first, then takes the others'. Giovanni and Ravnos Acceptance: once it passes, each Methuselah may make each
    of their vampires of the clan Camarilla (`set_sect`), and again as one enters play (`on enters_play(any: true)`,
    `entering`).
  - **The last eleven** (`DarkSovereignsTest`, from `vialOfElderVitae` on): **"since your last turn"** for bleeds and burns
    (`m.bled_since_turn_of(you)`, `card.burned_since_turn_of(you)`: The Treatment's prince who bled you, Compel the Spirit's
    ally or retainer burned and still in the ash heap; [NEC] puts a retainer back on the acting minion, `put_ally_in_play(...,
    minion:)`, its starting life, no cost). **A chosen Discipline +1** (`gain_discipline_level(v)`, Vial of Elder Vitae: any
    Discipline not at superior, until the next unlock phase). **Combat cards as superior** (`combat_cards_as_superior([tha])`,
    Tremere Convocation: a basic level meets a superior requirement on combat cards only), with +1 stealth on actions whose
    card requires Thaumaturgy and a burn action a Malkavian takes at -1 stealth. **Votes coerced** (`coerce_votes(this, X[,
    change: true])`, Kindred Coercion: X vampires with capacity no higher than the reacting vampire's must abstain, or with
    [DOM] vote the way chosen; a cast vote is changed, RTR 19991001). **Reactions in another's combat** (`CardPlays.Window
    .COMBAT_REACT`: Legacy of Power, by a ready vampire of a combatant's Methuselah outside the combat, before range in round 1;
    both vampires to torpor only if the combat ended, so an ally is unaffected, RTR 19960112). **A strike given by a card for
    the combat** (`strikes_from(m, card)`: Veiled Sight [CHI]'s steal, the blocker's; [chi] takes the action's stealth to 0,
    so a block can succeed, and leaves 0 or less as it is, LSJ 20021211). **The library's first weapon** (`first_of_type(zone,
    Equipment, tag: #weapon)`, Horrid Reality: equipped with no cost and no contest, `equip(..., free: true, no_contest:
    true)`, burned when it doesn't meet the weapon's requirements, after combat burned or shuffled back). **Blood reduced to
    zero in combat** (`blood_reduced_to_zero`, checked at each step boundary in combat: Anathema, a loss from any source,
    RTR 19980623; not a vampire that entered with none, nor one burned by aggravated damage or a diablerie, LSJ 20021120,
    LSJ 20021122-2). **A vampire burned by the acting vampire** (the `vampire_burned` window after a diablerie, before the
    blood hunt, RTR 19991206: Soul Stealing [nec]; [NEC] at the end of a round in which the opponent was burned,
    `combat.burned(m)`, LSJ 20090922). **The end of the master phase** (`master_phase_ends`, raised once every Methuselah is
    done with it: Père Lachaise, France, its stored vampire's blood added with master phase actions, coming in at capacity).
  - Not ported: Madness of the Bard (a rhyme the table enforces) and Playing for Keeps (ante). Madness of the Bard
    could be scripted later for games among people only, with the rhyme checked by the app (see the legacy script set
    idea under Technology and modules).
- **For the VTES set** (`VtesSetTest`): its four cards of its own. Protected Resources caps the pool a Methuselah burns to
  a bleed (`bleed_burn_cap`, read as the bleed resolves, after every modifier, TOM 19960413), the bleed amount staying
  what it is, so it is still a successful bleed and gives the Edge (LSJ 20030211); the card burns after its controller's
  minion bleeds successfully, not after a bleed for 0 (LSJ 20030701-1). Justicar Retribution reads each vampire's current
  bleed (`v.bleed`, its statics and lasting modifiers, RTR 19980623). Elder Intervention: +2 intercept during any bleed
  against you, a redirected one too (RTR 19960530), replaced after the action. Shadow of the Beast: an optional maneuver
  each combat, and with [PRO] an optional press. Elder Intervention and Pack Tactics share one limit per minion and action
  (`limit 1 per action per minion shared bleed_intercept`): a vampire plays one of them in an action, not both. Into Thin Air and
  Lost in Crowds the same way (`shared thin_air`).
- **For Ancient Hearts** (`AncientHeartsTest`: every AH vampire and library card runs, a
  scenario for each piece):
  - **Contracts** (tag `contract`): Contract marks the Assamite chosen for it (`mark`) and gives it a (D) action to enter
    combat with the bearer. A burned minion remembers the tags of the cards it had (`CardInstance.burnedWithTags`, read as
    `had_tagged`), so Husamettin's trigger after burning "a vampire with a contract on them" sees it once the contract is
    burned with it; `contract_for(v)` (The Khabar: Honor); Iliana `cannot_have_tagged(self, #contract)`, read by
    `Rearrange.mayHold`. `minion_burned`, `burned_in_combat` and `leaves_play` now also fire the burned card's own triggers
    (Nakova's 4 damage as she is burned in combat).
  - **A strike a dodge doesn't stop** (tag `undodgeable`, Scorpion Sting [ANI]; G00109: the dodge has no effect).
  - **Absolution of the Diabolist**: the `blood_hunt_burns` window goes round every Methuselah, the vampire's controller
    first (Lay Low), the others with out-of-turn master cards; `cancel_blood_hunt()` keeps the vampire. Its "playable
    during your minion phase" is the tag `own_minion_phase` (the turn player may play it then, as ENGINE-CONV-030).
  - **A clan or a sect from a card on the vampire**: Clan Impersonation (`choose_clan`, any clan but Caitiff and the
    imbued creeds), Revelation of the Sire (`imprint(..., clan_only: true)`, +1 capacity), Writ of Acceptance
    (`imprint_sect`). The clan and the sect are read separately, the latest card of each winning (LSJ 20021209), so a
    Writ and a Clan Impersonation on one vampire both apply; Derange still gives both.
  - **Ranged weapons** (Anachronism, LSJ 20060825: any weapon with a ranged strike): `cannot_have_ranged_weapons`, and the
    ones on the vampire burned as it is played.
  - **The Realm of the Black Sun** (`pool_gained`, raised whenever a Methuselah gains pool), **Island of Yiaros** (`after_strikes`
    as a timing, `m.votes`), **Malkavian Rider Clause** (`pass_next_referendum(you, any_turn: true)`: whenever the next one
    is called), **The Death of My Conscience** (`replace_after_combat`: the cards burned from hand are owed until combat
    ends), **Increased Strength** (`strike_damage(..., discipline: [pot])`, from a card requiring it), **Memory's Fading
    Glimpse** (`move_to_crypt(..., bottom: true)`), **Mind Numb**'s stun (ENGINE-CONV-036), **Temptation** (counters,
    then control until the end of the turn), **Mummify** and **Mercy for the Weak** (their after-combat part on
    `combat_ends`, lost if combat goes on), Tomb of Rameses III (its transfers as an ability paid in transfers).
  - **Illusions of the Kindred**: `bottom(crypt(you))` moved in with `move_to_ready(v, no_contest: true)` (a vampire of
    its own, contesting no minion or title), its blood, then `enter_combat` from an `on combat_ends`, which counts as a
    combat waiting (`combat.pending_combat`: no Psyche!), and its removal at the end of that combat.
  - **The cards approximated at first, now built** (2026-12-01): Erosion's "cannot use melee weapons"
    (`cannot_use_melee_weapons`: their strikes are not offered); Blood Agony's melee weapon strikes aggravated too
    (`aggravated_melee_strikes`), [qui] for the round's initial strike only (an `if` in a `lasting` block, read live);
    The Portrait's bleed is the basic bleed of the prey at +1 stealth and +1 bleed (`take_action(..., bleed_prey: true)`,
    none if the vampire has bled this turn, LSJ 20021118); Seeds of Corruption's and Tainted Vitae's blood is burned as
    the action is announced, blocked or not, an action card's once it is not cancelled as played, and a vampire without
    the blood can't attempt the action (`announce_cost`; Seeds of Corruption's `action_cost` had only touched leaving
    torpor).
- **For Sabbat** (`SabbatTest`: every Sabbat vampire and library card runs, a scenario for each piece):
  - **The prisci block** (Rulebook p. 40): each ready priscus has 1 ballot (Gratiano +1, `ballots`), cast with its
    vampire's votes, all one way (p. 40); the side with more ballots in the sub-referendum gains the block's 3 votes, a
    tie abstaining. Ballots are counted as the vampire has them at the tally, as votes are.
  - **The crypt's pieces**: Jimmy Dunn burned instead of contested by a second Jimmy (`burned_instead_of_contest`), Ian
    Forestal's basic level of any Discipline, control until the end of the taker's next turn (Ayelea), "bled you
    unsuccessfully since your last turn" (Donatien, `PlayerState.failedBleedTurn`), no political actions (Gillian
    Krader), a rescue cost by the vampire rescued (Mitchell), no title gained, Master: Discipline cards at superior.
  - **Combat**: Blood of Acid's reflected damage (`reflect_damage`: environmental, after the strike damage's prevention,
    with a prevention pass of its own, ANK 20170427; aggravated with [VIC]), Soul Burn (the opposing weapon strikes do
    nothing this round, the Soul Burn strike resolving first of the two simultaneous ones so it reaches the weapon strike;
    no prevention from Fortitude cards), a **strike damage window** (`strike_damage`, alternating, after the strikes'
    damage is set and before prevention: Twisting the Knife, Machine Blitz), the damage inflicted read after prevention
    (`damage_inflicted`), the strike order swapped (Rapid Thought [CEL]), a strike chosen again (Primal Instincts [AUS]),
    strikes in the first round only (Shotgun Ritual), no maneuver to close and no press to continue (Terror Frenzy).
  - **A vampire that would be burned** (`would_burn`, a window of its controller: by diablerie, or burned in combat, those
    burns now resolved after the mend): Reform Body sends it to torpor instead, and a diablerie it escapes is unsuccessful,
    the diablerist taking nothing and no blood hunt called (LSJ 19970224). A reaction there is played by the vampire in
    torpor or locked ("usable by a vampire in torpor").
  - **Locations**: Political Seizure contests another Methuselah's location as its copy (`seize`), paying the contest in
    its unlock phases as any copy; when the last copy of the location would be yielded, the Seizure burns and its
    controller takes the location. Guardian Ghoul: a location of yours that another Methuselah's card would burn, you may
    burn the ghoul instead (`GuardTask`, asked as the burn happens). Thanks for the Donation has your prey pay your contest
    (`contest_paid_by`).
  - **Other pieces**: Camarilla Threat's +1 pool for discarding as the discard phase action; Malkavian Game's
    rock-paper-scissors (`NumbersTask`, chosen in secret, a tie played again for 1 more pool); the turn's end raised as an
    event (`turn_ends`: Carrion Coffin, Leather Jacket); no unlock (The Sleeping Mind); no Discipline cards, or not those of
    some Disciplines (Mind of a Child, Blessing of Chaos); a Discipline chosen and treated as superior (Infernal Pact); War
    Ghoul burns another ally or retainer as it enters play however it does (G00151), itself if there is none (RTR
    19961113); Shadow Court Satyr uses the combat card stored on him once each combat, as from hand and as a vampire with
    the basic level of one of its Disciplines, the card going back onto him (tag `play_stored_combat`; its blood cost paid in
    life; it is not in play, ANK 20190629).
  - **The Sabbat War precons' cards** (25 more: `SabbatTest.everySabbatWarPreconCardRuns`): `torpor_over_combat_damage`
    (Kraken's Kiss: to torpor once 4 or more damage is taken in the combat, counted after prevention from the card on).
    Built since (2026-12-01): Kraken's Kiss [VIC]'s steal strike in the later rounds (`strikes_from`, the card's second
    strike offered once it is in the ash heap); Inner Essence reduces one combat card's blood cost, once (a granted
    paying_cost ability); Kindred Manipulation changes only a younger vampire's votes (`coerce_votes(..., younger: true)`);
    Rave moves to each of your ready vampires in turn; Shadow Twin also hits a retainer (`damage_retainer`, and [OBT] puts
    nothing on it, LSJ 20010503); Sascha Vykos's +2 hand size once each turn.
  - **An action begins to resolve** (`action_resolving`, fired for the action's own delayed triggers as it goes to resolution
    unblocked, after the last reactions and the bleed's "would be successful" window, or as a block resolves, before the
    lock and combat): Forced Awakening's woken vampire that didn't block burns its blood then (LSJ 19990421), not after
    resolution. `burn_blood` is logged now.
  - **The cards approximated at first, now built** (2026-12-01): Communal Haven: Temple's intercept against actions that
    name a Sabbat vampire you control (`action.targets_minion_of(you, sect: Sabbat)`); Blessing of Chaos from the block
    attempt, failed or not (`action.attempted_block_by`, LSJ 20080818); Orgy of Blood as the opposing ally would be burned
    (the would-burn window now also goes to the opposing combatant's Methuselah after the burning minion's own, for combat
    cards); Superior Mettle [FOR] against the initial strike only (`damage.initial`); The Crimson Sentinel's soul counters
    removed once it is on another minion than the one it gained them on (a `state_check`); the Satyr's card is not
    cancelled as it is played, being used "as if played from your hand" (RTR 20001020: only cards played from hand in the
    normal way), and a card moved off him is no longer his (LSJ 20010716: it isn't stored on him any more). Twisting the
    Knife stays read before prevention: a strike inflicts its damage, and what is left after prevention is "successfully
    inflicted" (Rulebook p. 31); the card says "inflicts".
- **For Sabbat War** (`SabbatWarTest`: every Sabbat War card runs, a scenario for each piece; its precons' cards are in
  `SabbatTest`):
  - **Actions directed at a minion cost more** (`directed_action_cost`: Ambrosio Luis Monçada, San Nicolás de los
    Servitas): another Methuselah's directed action naming the minion among its targets burns that much more pool as it
    succeeds, with its cost; an action of the minion's own controller isn't directed at it (LSJ 20030214-2). Not yet: the
    surcharge is not checked when the action is offered. **What an action targets** (`action.targets_minion_of(m,
    except:)`: Talley, The Hound's +1 intercept, any one target being enough, RTR 20080808), and `action.card` (the ally a
    recruit action brings in: Lobotomy).
  - **A forced action** (Lunatic Eruption, `must_take_card_action` with the card's ability named `forced` and the tag
    `forced_action`): in its controller's minion phase the minion takes that action before any action that isn't
    mandatory (LSJ 20001127), unless it must hunt; once taken, or with none it can take, it is free (LSJ 20090226).
  - **Votes bought with blood** (Blood Siege, `votes_for_blood` in a `lasting referendum` of its terms): in polling each
    ready vampire may burn 1 blood for 1 vote, counted with its own votes at the tally (`ReferendumState.bloodVotes`).
  - **A card played from an ash heap** (Reality Mirror, `mirror(card, minion)`): the combat card chosen in the opposing
    Methuselah's ash heap is offered with the hand for the rest of the combat step, not replaced, back to the ash heap after,
    its Discipline requirement met with the basic level of one Discipline the vampire lacks; its other requirements stand
    (LSJ 20020426). Reality Mirror has no timing of its own, so it is played after strikes are chosen.
  - **Master: Discipline cards as vampires** (Shock Troops, `become_vampire(..., placeholder: true)`, G00113): each is a
    1-capacity non-unique Sabbat vampire with the basic level of its card's Discipline and none of the card's own text,
    which must hunt that turn and for the rest of the game has -1 stealth and can neither bleed nor take political actions.
  - **Combat**: optional presses only usable to end combat (`grant_optional_press(..., end_only: true)`: Bloodform [VIC],
    Personal Scourge [DEM]), damage equipment cannot prevent (`no_fortitude_prevention(..., equipment: true)`), no dodge
    (`cannot_dodge`: Skin Trap), 1 blood a round moved to a card at strike resolution, even at long range, before the mend
    (`drain_at_strike_resolution`: Darkness Within, LSJ 20051123), then half of it to the vampire after combat
    (`move_blood_from_card`), combat cards played as if at the superior level of every Discipline (Haven Affinity,
    `combat_disciplines_superior`).
  - **Smaller pieces**: allies and retainers requiring a clan or a Discipline cost less (`requirement_cost`: Little Tailor
    of Prague, ENGINE-CONV-027), `starting_life` as a property (Vagabond Mystic), San Nicolás burned instead of
    contested (`burned_instead_of_contest` now on any card), the paths' cheaper Discipline cards (The Path of
    Metamorphosis, of Night, of the Feral Heart).
  - **The cards approximated at first, now built** (2026-12-01): Blood Siege bans action modifiers for the rest of the
    action (`no_action_modifiers`) and its archbishop takes the prince's city (`set_city`, read before the title is lost; an
    archbishop contests any title to that city, Rulebook p. 40); Lobotomy's ally can't be the target of actions requiring
    Dominate or Presence (`untargetable(..., requiring:)`); a minion with two Lunatic Eruptions is stuck (LSJ 20041103);
    High Museum moves its 4 pool however its control changes (a `state_check` against the Methuselah it marks); Greta
    Kircher, locked or not, reduces the acting minion's bleed (found with it: a `bleed` with no minion named on a reaction
    went to the reacting minion, so Folderol, Ecstasy, Banner of Neutrality and Rewind Time [pre] reduced nothing; a
    bleed is now always the acting minion's); a card looked at (Courier, Patterns in the Chaos, a hand looked at) is known
    to that Methuselah while it stays where it was seen (`Game.known`, read by `PlayerView.card`; a sampled game forgets
    it). A trigger condition naming something that doesn't exist does not hold (no log line).
- **For Final Nights** (`FinalNightsTest`: every Final Nights card runs, a scenario for each
  piece; 385 cards with the reprints):
  - **Directed actions and their costs**: a minion that cannot take directed actions (`cannot_take_directed_actions`:
    Aabbt Kindred, unless a vampire named Nefertiti is ready, `ready_named`) is offered no bleed and no directed card or
    ability action; an extra blood for one kind of action (`action_cost(..., kind:)`), paid as the action succeeds;
    `directed_stealth` (National Guard Support: -1 stealth on every directed action); `edge_from_bleed` (Edge Vitiation:
    the bled Methuselah gets the Edge instead).
  - **A minion held to one card's action** (`only_card_actions`, Reality [chi]: no action but burning the card), and
    `cannot_play_superior` (Fata Amria). **The Blood Curse lifted** (`lift_blood_curse`, Tajdid: Assamites may diablerise
    for the rest of the game, `Game.bloodCurseLifted`).
  - **Blocks**: `swap_blocker` (Shilmulo Deception: another vampire of the blocker's Methuselah becomes the blocker),
    `return_action_card` (Red Herring: the action card back to its owner's hand, the action ended and failed),
    `cannot_be_blocked_by_clan(..., younger_only: true)` (Aisling Sturbridge).
  - **Hand size and votes**: `every_hand_size` (Jan Pieterzoon: every Methuselah's hand 1 smaller), votes cast only for
    with a counter (`no_votes_against_with_counters`, Khay'tall), `sect_intercept` (Priestess of Sekhmet).
  - **Costs**: `clan_blood_cost_change` (the Paths: Necromancy cards cost Giovanni 1 fewer blood), `blood_cost_change(...,
    maneuver_press: true)` (Wave of Lethargy: cards that give a maneuver or press cost more).
  - **Combat**: `inflicts_no_damage` and `cannot_gain_blood` (Ex Nihilo, Blood Clots), damage taken in the last round and
    this round (`CombatState.lastRoundTaken`, Ecstatic Agony), `maneuver(long_only: true)` (Amria), `strike_damage(...,
    hand_only|melee_only)` (Skin of the Adder [SER], Wendell Delburton), an ally that would be burned in combat kept with
    at least 1 life (`not_burned`, Left for Dead; burns of allies in combat are now deferred to the `would_burn` window as
    vampires' are, and the window offers master cards for an ally), the diablerist in that window (`diablerist()`, Crimson
    Fury). Temporary control until the taker's next unlock phase (`until_unlock_of`, Parmenides), `shuffle_top` (Anatole),
    the Spell of Life mummies (`mummy`).
  - **The cards approximated at first, now built** (2026-12-01): Perfect Clarity's immunity to Dominate and Presence
    reactions during the action (`immune_to_reactions`, a reaction that gives intercept excepted), King of the Mountain
    [FOR] reflecting only a hand strike's damage (`reflect_hand_damage`), Veil of Silence's first strike for hand strikes
    and melee weapons only (`first_strike(..., hand_melee: true)`), Red Herring stopping every vampire you control from
    the same action this turn (`player_cannot_repeat_action`), Reinforcements removed from the game however its play ends
    (tag `removed_after_play`), Relentless Pursuit [POT]'s +2 hand size only once another round starts (`hand_size(...,
    after_round:)`), Stutter-Step [CEL] not usable as an additional strike, and none after it that round (`combat.additional`,
    `no_additional_strikes`), Venenation against an ally's cost too, the block still made and only the combat cancelled
    (ANK 20181003), Garrote's burn an ability as the opposing vampire would go to torpor, even after a dodge (ANK
    20210612), Mirror Image [CHI] on any action other than a bleed, and Set's Call paid by the acting Methuselah.
  - **Found by its rulings** (`FinalNightsRulingsTest`, 2026-12-01):
    - **A target in an ash heap** (`target c: card in ash_heaps() where ...`): a target is otherwise chosen among cards in
      play, so Grasp the Ghostly and Daemonic Possession had never been offered. Such an action is undirected (G00122).
    - **An ally recruited in a mode** (Shambling Hordes [nec] or [NEC], Infernal Servitor [dai] or [DAI]): each mode is a
      recruit of its own, as employing a retainer is, and the ally keeps its mode (its [NEC] 4 life, its [DAI] plays as a
      vampire); every recruit had been the first mode, offered once per mode under the same id.
    - **Save Face** had no `bystander` tag, so it was never offered; now by a vampire in torpor too (LSJ 20020416).
      Marciana Giovanni gives her intercept from torpor (LSJ 20010813-2).
    - **Immune to normal damage after aggravated damage is treated as normal** (Ex Nihilo with Skin of Night,
      LSJ 20040120). **No card that gives an additional strike** for a minion that cannot use one, even for its other
      effect (G00137), from the choice of a strike that says so (Stutter-Step [CEL]).
    - Fata Amria is burned in the unlock phase even by an unlocked vampire, not by one that does not unlock as normal
      (`m.held_locked`, LSJ 20020109); Free States Rant only when its points can all be allocated (LSJ 20010810).
    - Left to do: about 45, each waiting for a scenario, after-combat effects ordered against each other (Monster,
      Provision of the Silsila), or "at the end of combat" effects (Psyche!).
- **For Bloodlines** (`BloodlinesTest`: every Bloodlines card and promo runs, a scenario for each piece; 196 cards):
  - **Circles** (Rulebook p. 41: each Blood Brother has a circle, one without a designation is its own circle of one):
    `circle(self, "Chicago")` as a static, `CardInstance.circle` set by `choose_circle` (New Blood picks a circle in play or
    its own), read by `Statics.circle` and `m.same_circle(other)` (Jerry moves blood only within his circle). Cards played
    by a Blood Brother outside the combat (tag `bystander`, Octopod) are offered with the combat cards to its Methuselah's
    ready minions outside the combat (`CardPlays.Window.COMBAT_STEP`).
  - **Slaves** (Rulebook p. 41): no directed action unless its controller controls a ready vampire of the master clan (a
    static over `you.ready_vampires(clan:)`), and when such a vampire of the same Methuselah is blocked, the slave may lock
    to cancel the combat, unlock the acting vampire and enter combat with the blocker (`block_without_combat`, `unlock`,
    `enter_combat`): an ability in the window before block resolution, a new ability window (`Abilities.Window.BLOCKED`).
    Gargoyles have Flight from their statics.
  - **Block costs by age** (`block_cost(..., younger_only: true)`: Ferox, younger vampires burn 1 blood to attempt to block
    him; `blocker_cost(..., older_only: true)` for the other way round). A vampire that can't pay can't attempt.
  - **Turn-scoped delayed triggers**: `on discard_phase(you)` and `on turn_ends` inside an effect live until that point of
    the current turn and fire once (Engling Fury [spi]'s unlock, Panacea, Muricia's Call); those of an earlier turn are
    dropped (`Game.TURN_TRIGGERS`).
  - **Combat**: `no_additional_strikes` (Rigor Mortis), `undodgeable_strikes` (Shadow Feint [CEL][OBF]: the vampire's
    strikes this round can't be dodged), `damage_at_strike_resolution(..., close_only: true)`, `become_vampire(..., clan:)`,
    `referendum.cast_for(m)`, `no_block_lock` in a `lasting` block (Read the Winds).
  - **The cards approximated at first, now built** (2026-12-01): a hand strike's damage sending the opponent to torpor at
    the mend step (`torpor_on_hand_damage`, Basilisk's Touch, counted per round from hand strikes only); an optional press
    each round and a random discard at each normal strike resolution (`optional_press_each_round`,
    `random_discard_each_round`, Fear of the Void Below); a range chosen by a combatant (`sets_range`, Internal Recursion
    [tem], before the each-round setters as a range fixed before combat, G00127); an optional maneuver for the next round
    only (`grant_optional_maneuver(..., next_round: true)`, Circle); slaves tagged `slave` (Armor of Terra); blood burned
    by another vampire mending the damage at the mend step, the damage still inflicted (`mend_for`, Brother's Blood); an
    action to enter combat (`action.enters_combat`, Lithrac); damage dealt before prevention, with the range
    (`damage_dealt`, Improvised Flamethrower); the blocked weapon equipped from the ash heap and unusable in the first
    round (`unusable_equipment`, Gift of Bellona [VAL]); half the cost from your own ash heap (Kiss of Lachesis [TEM]); a
    minion put into play since a Methuselah's last turn and never contested (`put_in_play_since_turn_of`, `was_contested`,
    Toy Chest Test); damage when striking and the choice not to strike (`damage_on_strike`, `may_decline_strike`,
    Putrefaction [THN], an option "no strike" when strikes are chosen); a maneuver cancelled once each round
    (`cancel_maneuvers`, Rigor Mortis [THN]: every maneuver goes through `Prims.maneuver`, which asks); a weapon burned
    when Fortitude cards prevented all of its strike's damage (tag `fortitude_burns`, Poker: prevention records whether
    the preventing card requires Fortitude); targets of actions requiring a Discipline and blocks by infernal minions
    (`untargetable(..., requiring:)`, `cannot_be_blocked(..., by: infernal)`, True Faith). New Blood may join any
    vampire's circle of one, another New Blood's too (ANK 20211113).
  - **Found by its rulings** (`BloodlinesRulingsTest`, 2026-12-01):
    - **A combat begun by an effect inside a combat waits for it to end** (Blissful Agony [VAL]'s strike, `enter_combat`
      during combat: `Game.combatsAfter`, run after a queued Psyche! combat); while one waits, `combat.pending_combat`
      holds, so neither another Blissful Agony nor Psyche! queues a second (LSJ 19971003, RTR 20020501). Telepathic
      Tracking still starts its new round, which drops it.
    - **The action card goes to the ash heap as the action resolves** (Rulebook p. 25: set aside "until the action
      resolves"), before the after-resolution window, so Echo of Harmonies [MEL] stores a political action card from
      there (LSJ 20050804). Echo's [mel] is offered to the acting Methuselah's other vampires in polling (a mode whose
      `requires` has `or` with `this != action.acting` now counts as one for another minion).
    - **Would-burn for a ready victim** (Ashes to Ashes against Amaranth's diablerie in combat): the window opens and an
      averted burn sends the vampire to torpor. **Cards from torpor in another's combat** (tag `from_torpor`, Martyr's
      Resilience, a bystander in torpor). **An action targeting a minion** (`action.targets_minion(m)`: Chanjelin Ward's
      fail, any one target, its controller's choice, G00161). The equip action from another minion names its card
      (`action.card`: Renewed Vigor's stealth on actions directed at a minion, PIB 20121210). Riddle Phantastique burns
      at 0 counters (a state check), Feline Saboteur [ANI][OBF] burns the library card before the random discard
      (ANK 20180725), Madrigal [MEL] counts only vampires that cast votes. The Edge and a shuffle are logged.
    - **Pounce**: dodged, its striker takes 1 environmental damage and the opponent gets an optional press (tag
      `dodged_backlash`, LSJ 19970801); with first strike, the opponent's strike chosen already doesn't resolve, a dodge
      excepted (LSJ 20011214). An ability `when combat` is offered in every combat step (Patagia's flight had never
      been offered).
    - Left to do: about fifty, each waiting for a scenario (Pounce, Siren's Lure, Draught of the Soul, Domain of
      Evernight), or a kernel piece (a Ghoul Retainer using a weapon, an unlock during an action).
- **For Camarilla Edition** (`CamarillaEditionTest`: every Camarilla Edition card and its 2002 promos runs but Will of
  the Council and Monocle of Clarity; 547 cards, most of them reprints):
  - **Strike bonuses by weapon or range** (`strike_damage(m, n, ranged_only: true | gun_only: true)`: Casino Reeds' +1 on
    ranged strikes even at close range, Joaquin Murietta's +1 with guns at long range), `first_strike(m, gun_only: true)`
    (Ruth McGinley: the strike's weapon carries the tag `gun`).
  - **A wake for some reactions only** (`wake(m, reactions: [aus])`, Helena: she may block, and play only reactions that
    require Auspex, as if unlocked; `ActionState.wakeOnly`), and abilities of a locked minion tagged `usable_locked`
    (Maris Streck's intercept, Edward Vignes, Victorine, Secret Passage) offered in the reaction window.
  - **Rearranging the top of a library** (`arrange_top(library(you), 5)`, `ArrangeTask`: Maris Streck; the cards are known
    to that Methuselah), **a die roll** (`die_roll(6)`, the game's seeded random, logged: Ozzy Hyde-White), **no lock for
    one kind of action** (`no_action_lock(m, kind: recruit)`, Marlena, with `m.recruited_this_turn` for her one recruit
    each turn), **no replacement in any minion phase** (`no_replacement_in_minion_phase(p)`, The Meddling of Semsith: the
    card is replaced as that minion phase ends), **the end of the discard phase** (`discard_phase_ends`, raised before
    `turn_ends`, with `card.discarded_this_phase`: Rachel Brandywine), **a freed slave** (`free_slave(m)`, `m.freed`:
    Virstania's Gargoyles are no longer slaves), Ira Rivers' extra replacement draw for cards requiring Auspex
    (`extra_replacement_draw(..., discipline:)`, played in any role), `count_vampires(title:)`, `controls_named(...,
    ready:)`, `coerce_votes(..., title:)` (any age), the tags `investment` and `bleed_or_vote` (Tyler's one bleed or vote
    each turn).
  - A label-only mode passes the script check when the text says "Alternatively" or "play before range is determined to"
    (High Ground's two uses).
  - **"As if he or she were a prince"** (Will of the Council, `play_as_title`): a card's requirements that fail for the
    primogen are checked again as if it held the title (`Game.titleProbe`); when the card is played that way, Will of the
    Council is burned and the card is recorded (`Game.titleGrants`), so its own requirements, its fizzle check too, keep
    seeing the title, and nothing else does. **Mata Hari** (`as_any_clan_and_sect`) the same way for any clan and sect
    (`Game.clanSectProbe`), even while The Grandest Trick treats her as an ally (LSJ 20070301), but a card's terms still
    read her own clan (Sacrifice, LSJ 20100526). Not ported: Monocle of Clarity.
  - **Found by its rulings** (`CamarillaEditionRulingsTest`, 2026-12-01):
    - **A strike's damage to its own striker is environmental** (Bomb, Grenade, Burst of Sunlight): Blood Fury's "weapon
      strikes do no damage" leaves it (LSJ 19980216).
    - **Block costs burn what the blocker has** (Archon, Camarilla Exemplary, Sabbat Priest: `block_cost(m, n,
      what_they_can: true)`, LSJ 19970707): a vampire with too little blood still blocks; copies add up (LSJ 19980225).
    - Archon is not a title card: a vampire may have two, each with its own action (RTR 20030519). Vast Wealth's action is
      offered only while the card's controller controls its bearer (RTR 19951017), and it burns an equipment the minion
      may not hold. Charming Lobby checks the political action card's own requirements. Shattering Blow needs equipment
      to destroy. Rowan Ring's "does not unlock" outlasts the ring (`lasting torpor`, LSJ 19980831). Ellison Humboldt's
      coercion is once each referendum.
    - **The redirect targets of a card are checked as it is offered** (Deflection with only a Minor Boon's Methuselah to
      bleed: not offered, PIB 20130711): `Abilities.exists` now reads `Choices.targetCandidates`.
    - **A card that only sets the range is not offered once the round's range is set** (High Ground after Storm Sewers,
      RTR 19970630).
    - **The effects after resolution are ordered** whenever there are two or more (Force of Will's damage and Day
      Operation's torpor, LSJ 20040120-2), even with no card to play.
    - **A new combat after the block's** (Fast Reaction, `enter_combat` in the after-combat window) drops Form of Mist's
      continuation, as a queued combat does (LSJ 19980109).
    - **An ousted Methuselah's minions go with every card on them**, another Methuselah's included (Charnas the Imp:
      removed from the game, not burned, ANK 20180408).
    - **Stealth or intercept inside a `choose`** counts for "only when needed" (Enid Blount's stealth from Edith).
    - **A card's block attempt keeps the minion's own restrictions** (Falcon's Eye [SPI], Eagle's Sight): a vampire
      under Seduction or Blood Bond is not offered it (it had been, and then blocked).
    - **A combat-ends strike dodged** still ends combat, but its other effects are dodged (Catatonic Fear [PRE]'s damage
      after combat, LSJ 19980526); that damage, undodged, is still the striking vampire's, so Nephandus reduces it
      (LSJ 20080630).
    - **A Master: Discipline card can't be moved onto a vampire with the superior level** (`may_hold`: Absorb the Mind
      [MYT], LSJ 20011205-2). Fast Hands and Fractured Armament need something to steal or destroy (RTR 19980928).
- **For Anarchs** (`AnarchsTest`: every Anarchs card and its promos of November 2002 to March 2003 runs but
  Brinksmanship; 261 cards):
  - **Merging advanced vampires** (Rulebook p. 36): in the influence phase, a Methuselah who controls one version of a
    vampire (ready or in torpor) and has the other in their uncontrolled region may pay 4 transfers and 1 pool to merge
    them (option `merge`); Gift of Experience takes the other version from the crypt (`merge_from_crypt`). The incoming
    card's counters and cards are burned, and it is stored on the one in play (`CardInstance.merged`), the pair a single
    vampire until burned, kept together in the uncontrolled region (Lay Low). `Game.program` then gives a combined
    program: the advanced card's traits and members, with the base card's statics, triggers, abilities and strikes added
    (the base's text applies, the rest of it doesn't). An advanced card's [MERGED] text is written as members guarded by
    `self.merged` (Lucita's archbishop title, Jeremy MacNeil, Lazarus, Marcus Vitel, Quentin King III, Ramona, Tegyrius,
    Alfred Benezri). Every lookup of a card's program now goes through `Game.find`/`Game.program`.
  - **Votes bought with blood, by who** (`votes_for_blood(clan:, sect:, min_capacity:, double_above:)`: Tegyrius, Vizier's
    Camarilla Assamites, Rant!'s anarchs, Mob Rule's 2 votes per blood above capacity 7); **Michael Luther** changes a
    vampire's votes, cast already or not (`change_votes`, as Kindred Coercion [DOM]'s change).
  - **Strikes and combat**: Ardan Lane steals 1 more with a Thaumaturgy strike (`steal_bonus`), Wind Dance [THA]'s
    additional strike may only be a dodge (`additional_strike(..., dodge_only: true)`), the Sword of Troile's bearer
    strikes with it at close range when it can (`must_strike_with`), the Sword of Nuln's damage costs twice the blood to
    mend (tag `double_mend`), Nedal's combat cards are replaced only in his controller's next unlock phase
    (`combat_cards_replaced_at_unlock`), Ghouled's ally plays a Potence strike card as a vampire once each combat
    (`play_as_vampire(..., once_each_combat: true)`), and the Magazine's ammo is played from it as from hand, staying on
    it (tag `play_stored_magazine`).
  - **Cards given to another Methuselah** (the Holds: `put_in_play(card, controller: m)`), whose stored card costs that
    Methuselah's vampires 1 more blood (`hold_cost`). **Havens**: a minion may have only one (`Rearrange.mayHold`).
    The Eye of Hazimel can't be moved while its bearer is ready (tag `unmovable_while_ready`, `Game.unmovable`), and
    burned it damages its last bearer (`card.last_bearer`, `CardInstance.lastHost`).
  - **Other pieces**: Gambit Accepted (`lose_victory_point`, and `gambit`: an extra victory point for the predator who
    ousts its player, or for its player at the end of a game they weren't ousted from), Petra Resonance
    (`crypt_showdown`, `empty_crypts()`), Étienne Fauberge's directed actions costing blood (`directed_action_cost(...,
    blood: true)`), Boss Callihan (`cannot_rescue`), Nosferatu Bestial (`hunt_only`), Sunset Strip's hunts and the
    Unlicensed Taxicab's equip action at +1 stealth (`hunt_stealth`, `equip_stealth`), Filchware's Pawn Shop's equip
    cost changed (`equip(..., cost_change:)`: 1 more pool, or 1 less pool or blood), Year of Fortune's Methuselahs not
    chosen for another copy (`pick_methuselahs(..., not_marked_by:)`), Ghouled's ally not mortal (`not_mortal`),
    `set_counters(..., kind:)`, `vampires_with(..., sect:)`, `acting_minion()`, `action.targets_location_of(p)`,
    `card.holds_copy_of(c)`, `card.in_uncontrolled`, `card.crypt_capacity`, `m.has_equipment_tagged(t)`.
  - **Found by its rulings** (`AnarchsRulingsTest`, 2026-12-01):
    - **Action cards directed at a card** ("(D) Burn a location controlled by your predator or prey", Smash and Grab;
      Harass, Army of Rats, the Condemnations, Revelations and some twenty more) had never been offered: an action card
      with `directed` and no `at` was turned away as "not yet". It is now directed at the controller of the card it
      targets (or the Methuselah it names), and at your own card blocked as an undirected one (Rulebook p. 24), as
      ability actions already were.
    - **A title gives nothing while its sect doesn't fit** (LSJ 20060904): a prince made Sabbat by Into the Fire, a bishop
      made Camarilla by Out of the Frying Pan, a Camarilla vampire under Fall of the Camarilla keep the title but cast no
      title votes (and a priscus no ballot) until the sect fits again (`Game.titleFitsSect`: Camarilla primogen, prince,
      justicar, Inner Circle; Sabbat bishop, archbishop, priscus, cardinal, regent; the Anarch baron; the Laibon magaji
      and kholo). A clan's title (justicar, Inner Circle, primogen) likewise needs its clan: the printed one, or the one
      its title card names (`Game.titleFitsClan`: Clan Impersonation, Derange, RTR 20201130). Such a title is yielded at
      once when it is contested; a new title yields it as any other.
    - Galaric's Legacy and Go Anarch now make the vampire Anarch (`set_sect`; they had only put themselves on it), a
      change of the actual sect that a Writ of Acceptance overrides, burning them (LSJ 20100811).
    - **An action directed at every other Methuselah** (tag `directed_all`, Petra Resonance, G00165): each of them may
      block, clockwise. **Once each referendum** (`limit 1 per referendum`, Michael Luther, LSJ 20041207). A merge ends a
      sect set on the vampire in play: the advanced card's wins (Marcus Vitel, ANK 20180524). An ally can't target
      Étienne Fauberge with a directed action, having no blood to pay, unless it acts as a vampire (LSJ 20030815). A ghoul
      made by Ghouled is no mortal (`of_kind("mortal")` reads `not_mortal`). Gather in any Methuselah's influence phase
      (ANK 20240118). The Unlicensed Taxicab's stealth on equipping it from another minion (LSJ 20060222). Molotov
      Cocktail is played as its throw strike (tag `strike_from_hand`), so a combat-ends strike stops it (ANK
      20200203-1), and Improvised Tactics [pot] before range gives its 2R strike (`CombatTask.givesStrike`).
  - **Withdrawing from the game** (Rulebook p. 38, `Game.startWithdrawal`, `resolveWithdrawal`): a Methuselah who begins
    the turn with an exhausted library and less than a full hand may announce the intent in the unlock phase; as their
    next unlock phase starts, they leave the game with 1 victory point, their predator gaining nothing, unless one of
    their minions entered combat or they lost blood or pool meanwhile (checked at every step boundary against the amounts
    last seen, so a loss made up later still counts). Withdrawn is out of the game (`PlayerState.withdrawn`). Under
    Brinksmanship (`forces_withdrawal`) the attempt is forced, a failed one ousts, and a successful one ousts its
    player; Gambit Accepted's predator gets its point from a withdrawal too (RTR 20040501). The rule bot never withdraws.
- **For Black Hand** (`BlackHandTest`: every Black Hand card and its November 2003 promo runs; 286 cards):
  - **The Black Hand and Seraphs** (Rulebook p. 40): a crypt card says it (tags `black_hand`, `seraph`), and a card can
    make a vampire one (`gains_black_hand`, Blooding: only while it is Sabbat, LSJ 20070322, G00012; `gains_seraph`,
    the Seraph referendum). `v.black_hand` and `v.seraph` read them, `you.ready_vampires(black_hand: true)` and
    `(seraph: true)` count them.
  - **A card drawn** (`card_drawn`, raised by every draw with the drawer and the card): Blackhorse Tanner sends one to the
    bottom of the library and draws another, once each turn. **The cards a minion played in the action**
    (`card.played_in_action_by(m)`: Henry Taylor takes a combat card of his back from the ash heap).
  - **Votes**: a source cast against at once (`gain_votes(you, 3, against: true)`, Loyalist), a vote for every
    Methuselah in each referendum (`every_methuselah_votes`, Vox Senis), the first referendum a vampire of a sect calls
    passing automatically (`pass_next_referendum(you, sect: Sabbat)`, Día de los Muertos), and `referendum.auto_pass`
    (Vox Domini can't fail such a referendum).
  - **Costs**: directed actions costing more blood (`action_cost(m, 1, directed: true)`: Talons of the Dead, Kaymakli
    Barrier), twice the blood for a vampire's cards, multiplication before additions (`double_blood_costs`, Thin-Blooded
    Seer, PIB 20150917), a block cost that minions with a Discipline don't pay and allies without it can't
    (`block_cost(..., without: [obt])`, Tenebrous Form [OBT]).
  - **Other pieces**: control passing counter-clockwise to a Methuselah with a ready Sabbat vampire, or the card burned
    (`pass_control_counterclockwise`, The Admonitions), a card immune to the cards of a tag (`immune_to_tag(bearer,
    #frenzy)`, Sire's Index Finger: they can't choose it), a card that does not unlock (Corporal Reservoir), the minion's
    `intercept` now (Legwork), `combat.from_directed_action` (Corpse Balloon), the declared strike's kind
    (`strike.dodge`, `strike.ends_combat`, `strike.ranged`: Creep Show, Abyssal Hunter, which `damage_dealt` now tells
    of aggravated damage), a master card played from hand this master phase (`you.played_master_from_hand`, Winchester
    Mansion), and `you.marked_by_named("Hand Intervention")`.
  - **Extremis Boon**: the "being ousted" window is offered to the Methuselah being ousted too, and the boon's auction
    (`auction(..., extremis: true)`) keeps them in: the lowest bid must (ANK 20190827), the high bidder's pool goes to
    them and the losers pay nothing (LSJ 20031121), and the card goes into play under its player's control, marking the
    high bidder, who may steal up to 2 pool as a master phase action until it is bought off for 6. Only one "being
    ousted" window is open at a time, so the oust waits for the auction.
  - **Gemini's Mirror [OBF]** (`coin_dodge`): a coin for each strike against the vampire, tails having no effect on it
    as a dodge would, until heads comes up (the vampire only, LSJ 20031118).
  - **Lessons in the Steel**: "when damage is successfully inflicted on this vampire" is played in the press step of a
    round in which some got through (`combat.damage_this_round`); a card timed for the press step is offered there.
  - **Resilient Mind** (`no_effect_on(played, bearer)`): in the "as played" window of a Dementation, Dominate, Obeah or
    Serpentis action or combat card that names the vampire, 1 blood makes each step of the card naming it do nothing.
    An action card's "as played" window now knows its targets (`played.targets`).
  - **Last Stand** (`last_stand`): when another Methuselah is ousted, the turn ends once the action is over, with no
    discard phase, the card burns, and the ousted Methuselah's predator takes the next turn (LSJ 20090731).
  - **Inscription** (tag `inscription`): a Thaumaturgy card from hand is stored on it, its blood cost paid by the acting
    vampire; the bearer may use it as if from hand, as though it had Thaumaturgy at the Inscription's level, paying
    nothing, every other requirement standing (LSJ 20031116), and the Inscription burns once the card is through. The
    waiver is read by card name for the bearer, so a copy of the same card in hand would get it too; a pool cost is not
    paid as the card is inscribed.
  - **Found by its rulings** (`BlackHandRulingsTest`, 2026-12-13):
    - **Loyalist's votes are the vampire's own** (`loyal_votes`, G00159): not playable by a vampire voting for
      (LSJ 20031115); its votes are then cast against at once (LSJ 20031119), and the 3 count only while it does not
      vote for (LSJ 20031115).
    - **The acting minion in a lasting effect of the action is read live** (Ministry's +1 intercept against a Sabbat
      acting vampire follows Mask of a Thousand Faces, ANK 20190416).
    - **An out-of-turn master mode of a card** ("alternatively ... as an out-of-turn master": Vox Senis's 3 votes) is
      offered in its window, and cancelled as it is played (LSJ 20031201); it had never been offered.
    - **The turn player's "end of the unlock phase" effects come before the others' phase abilities** (Anarch Revolt's
      burn before Owain Evans's blood, LSJ 20100723).
    - **A burn option's requirement counts an action modifier's vampire in torpor** (Council of Seraphim, Deep Cover
      Agent: a Seraph in torpor may still play them).
- **For Gehenna** (`GehennaTest`: every Gehenna card and the promos of early 2004 run; 156 cards):
  - **The title of liaison** (Rise of the Nephtali, `make_liaison`): a unique Independent title with 4 votes, held as a
    title is (`CardInstance.liaison`), contested by title; "if this title would be contested with a younger vampire, the
    younger vampire immediately yields instead", so a younger one gains nothing and an older one takes it from a younger
    holder at once. Gaining it yields the title the vampire had (p. 39). `becomes_liaison` is raised and releases the
    Gehenna events' replacements waiting for it.
  - **A titled vampire leaving the ready region** (Leadership Vacuum): a window of every other Methuselah, clockwise from
    the turn player, as another Methuselah's ready titled vampire goes to torpor, the ash heap or out of the game
    (`TitledLeft`, `titled_leaves_ready`), with its votes as it had them in the ready region; the card is an out-of-turn
    master its player may use on their own turn too (tag `any_turn`). `titled_to_torpor` is raised for the replacements.
  - **Keeping control** (The Diamond Thunderbolt, tag `keeps_control`): as a `take_control` of a vampire would move it to
    another Methuselah, its controller is offered the card first (`KeepControl`); played, the change doesn't happen and
    the vampire gains 1 blood. **A card any Methuselah may cancel for 2 pool** (tag `cancelable_for_pool`: Personal
    Involvement), in its "as played" window, its cost not paid.
  - **A cost of X on an action card** (Chain of Command): each X the acting minion can pay is an action of its own, X
    bound in the effect and paid as the action succeeds. Its vampires come in with 1 blood and must bleed (`must_bleed`, a
    bleed above any other action), and go to the bottom of the crypt once one of them bleeds successfully or the minion
    phase ends: turn-scoped delayed triggers (`pool_lost`, `minion_phase_ends`) now fire once, when their condition holds.
  - **A textless placeholder ally** (Absimiliard's Army: `become_ally(..., placeholder: true)`): the top card of the library
    is a 2-life ghoul with none of its own text (`Game.program` gives an empty program, G00113) and is removed from the game
    whenever it would leave play.
  - **Hostages** (Carver's Meat Packing and Storage): `held_in_torpor` keeps the vampire from leaving torpor, being rescued,
    diablerised or moved to the ready region. **Stored vampires** (Descent into Darkness): the vampire goes out of play onto
    the card and comes back, locked, to the region it left (`return_from_storage`, `CardInstance.storedFrom`).
  - **Rearranging equipment** (Nod, `Rearrange.Equipment`): each Methuselah moves equipment between their ready minions,
    what each may hold.
  - **Combat**: no weapons for the opponent (`cannot_use_weapons`, Count Germaine), burned instead of going to torpor
    (`burn_instead_of_torpor`, Hector Trelane, his opponent's controller gaining 4 pool), a press to continue that costs
    blood, a gun's own additional strike (`gun_additional_strike`, Caseless Rounds), a gun's damage by range,
    `combat.previous_range` (the range of the round before), `combat.minion_of(p)`.
  - **Smaller pieces**: abilities usable by anyone (`by anyone()`, bound as `user`), the actions of the turn
    (`actions_this_turn`, per minion and in all), a minion that succeeded this turn, "hunted since your last turn",
    `gehenna_cards()` (Gehenna events in play), counters by kind counted across the table, cost changes that leave out a
    tag, a clan or allies, the Gehenna events' release points (`methuselah_ousted`, `titled_to_torpor`, `becomes_liaison`),
    and `pool_lost` (raised whenever a Methuselah burns or pays pool: Poison Pill).
  - **Found by its rulings** (`GehennaRulingsTest`, 2026-12-13):
    - **A referendum with no terms** goes straight to its "before votes" sub-step (Poison Pill had never been offered).
    - **Nod** takes every Methuselah's plan for each equipment first and moves them all at once, so two vehicles can swap
      (ANK 20190617-1); a minion may hold what it will hold once the moves are done.
    - **A dodged strike still burns its own weapon** (Flash Grenade: only its lock is dodged, RTR 20041202), a
      combat-ends one too; the lock comes after combat even when Majesty unlocked the opponent (LSJ 20040601).
    - **Descent into Darkness** gives a temporarily controlled vampire to its permanent controller (LSJ 20040526), brings
      it back to the region it left remembering what was applied to it, with the cards on it unlocked, and no damage after
      the action's resolution reaches it while stored (Daring the Dawn, LSJ 20040616).
    - **A vampire burned instead of going to torpor** (Ahriman's Demesne [OBT], Hector Trelane) gets no window for Undead
      Persistence (LSJ 20040608).
    - **An action's "after combat ends" effect is made before the combat** it starts (Games of Instinct, Pillars Fall,
      Blood Brother Ambush, Conscripted Statue): written after `enter_combat`, it had been made once that combat was over,
      so it never applied.
    - Leadership Vacuum's X is fixed as it is played (counters of its own, Goth Band changing nothing, ANK 20221024);
      Loner counts only the minions still controlled (LSJ 20040830); Aura of Invincibility goes on the vampire only from
      the ash heap; Principia Discordia [ser] and Siphon may choose a vampire with no blood (RTR 20010711); Gear Up [nec]
      names its card as the action is announced (LSJ 20010627); Seal of Veddartha may be equipped by a younger vampire,
      for its Disciplines only (LSJ 20030607); a vampire that must bleed but can't take a directed action (Aabbt Kindred)
      doesn't hold the minion phase open; an out-of-turn master card found both as a combat play and as a step play
      (Frenzy) is offered once; a delayed replacement is logged as it is drawn.
- **For Tenth Anniversary** (`TenthAnniversaryTest`: every card of the set and its promos of late 2004 and January 2005
  runs, a scenario for each new card; 194 cards, all but nine reprints):
  - **Port Authority**: a card discarded as the discard phase action is replaced as its Methuselah's next unlock phase
    begins (`unlock_begins`, raised before the unlocking), so no other unlock effect can be ordered before it
    (ANK 20200629-2, LSJ 20091208).
  - **Barbaro Lucchese** makes a minion infernal (`gains_infernal`) once it has two taint counters, and changes his own
    clan; **Echo** gets +1 strength against a Red List minion (`m.red_list`); **Orb of Ulain** makes the reactions of
    five Disciplines cost 1 more blood while its ally acts (`acting_reaction_cost`); **Caiaphas Smith** cannot bleed, burns
    a vampire that blocks him after the combat, and goes to his controller's predator when his controller's turn begins
    with him unlocked; **Polaris Coach**'s vampire can't block or react to actions not directed at it; **Rastacourere**
    lowers a titled vampire's title votes and capacity; **Retribution** answers a bleed of more than 1 pool since your
    last turn (`bled_since_turn_of(..., more_than:)`); **Insurance Scam** burns your locations for 1 pool each, during
    your turn (`whose_turn()`).
- **For Kindred Most Wanted** (`KindredMostWantedTest`: every card of the set runs, 314 with the reprints; a scenario for
  each kernel piece):
  - **The Red List** (Rulebook p. 41): a minion is Red List by its card (tag `red_list`) or by a card in play
    (`becomes_red_list`: Red List, Trumped-Up Charges; `not_red_list`: Priority Shift). In their master phase a Methuselah
    may spend a master phase action to mark a Red List minion for the turn (option `redmark`); a ready vampire of theirs
    may then enter combat with it as a +1 stealth (D) action (option `redlist`), not without the mark.
  - **Trophies** (`TrophyTask`): a vampire that burns a Red List minion in combat, by a directed action or by diablerie
    may take a master trophy card from its controller's hand, library or ash heap onto it, then any trophy in play not yet
    awarded may be moved to it by its controller. Placed, a trophy raises `awarded` (Trophy: Wealth's counters).
  - **Right after influencing a vampire in** (`influenced`, `InfluencedWindow`): the turn player may play an out-of-turn
    master card naming it (Proxy Kissed), with `vampire` bound.
  - **An infernal unlock paid** (`infernal_unlock_paid`, raised as the 1 pool is burned: Ruins of Charizel stores it).
  - **Allies stolen instead of burned** (`steals_burning_allies`, The Book of Going Forth by Night): an ally opposing the
    bearer in combat that would be burned is taken by the bearer's controller, locked, with at least 1 life.
  - **An action's own "this round" triggers** (`on press_step`, `on round_ends` inside a combat card's effect): run once,
    at that step of the round (Backstep's and Haymaker's presses, Baal's Bloody Talons' burn). "Do not replace until after
    the current turn" (Sonar) is released as the turn ends.
  - **Smaller pieces**: untitled minions that can't block (`cannot_be_blocked(..., by: untitled)`, Anarch Secession, which
    makes a prince or archbishop a baron of the same city), a minion's own Disciplines copied (`copy_disciplines`: Dual
    Form [PRO]'s copy), every copy of a vampire removed from the crypts, uncontrolled regions and ash heaps (`remove_named_everywhere`:
    The Name Forgotten), cards of a name counted and removed from an ash heap (`count_named`, `remove_named`: Victim of
    Habit), the Red List minions in play counted for votes (`red_list_count`: Trumped-Up Charges), aggravated damage that
    does nothing (`immune_to_aggravated_damage`), cards of a tag a minion can't play (`cannot_play_tagged`: Immense Size
    and grapples), the Disciplines of the action modifiers played (`action.modifier_requiring`, `action.used_discipline`:
    Phased Motion Detector, Ossian), a card a blocker's Methuselah may cancel for 1 pool (tag `cancelable_by_blocker`: True
    Love's Face), a political action card taken from the ash heap by an action (Bujo), and the crypt's grants
    (`blocks_as_ally`, `recruit_as_if`, `play_as_clan`, `play_as_sect`, `kind_starting_life`, `vampire_action_cost`,
    `must_diablerise`, `cannot_take_undirected_actions`).
  - **Found by its rulings** (`KindredMostWantedRulingsTest`, 2026-12-14):
    - **The blood hunt after a diablerie waits for the trophies** (LSJ 20050222): Trophy: Diablerie put on the diablerist
      is there before the blood hunt is decided, and burns once its action resolves.
    - **An ability "when the bleed would be successful"** (Dis Pater) is offered in that window with the cards, so
      Deflection and the other modifiers come before it (LSJ 20050422).
    - **A strike with a target needs one**: no "steal equipment as a strike" with nothing to steal (Samuel Haight, RTR
      19980928). **A vampire that may only diablerise** (`only_diablerie`, Undying Thirst): its only actions are diableries,
      none with Humanitas, and it may hunt when it must. **Cards at the end of a round from torpor** (Revelation of Wrath,
      ANK 20201122).
    - **An out-of-turn master card played on your own turn** outside the master phase (Proxy Kissed) still uses a master
      phase action of your next one and is your one out-of-turn master until then (PIB 20150524). **A political action card
      played from the ash heap** (Bujo) gives no vote, and its caller may discard another for one.
    - Trophy: Retainers puts the retainer in its highest mode the vampire meets and pays its blood cost (LSJ 20080803);
      Victim of Habit takes fewer than three copies, the prey burning pool only for three; The Name Forgotten, Sudario
      Refraction and Edged Illusion [CHI] did less than their text (an unbound name, the card itself chosen, a minion it may
      not target).
    - **A ranged strike at a retainer** (Rulebook p. 33): at long range a ranged strike, not a dodge or a combat-ends
      one, may be aimed at a retainer of the opposing minion as it is chosen ("... at Raven Spy"), its damage taken from
      the retainer's life at once; the opposing minion's dodge doesn't stop it (Earthshock, its employer's flight aside,
      LSJ 20060509).
    - **A weapon's ranged strike from a card** (`weapon_strike(ranged: true)`, Projectile): only a weapon with a ranged
      strike, and the gun the minion maneuvered with still allowed as its initial strike (LSJ 20050304, LSJ 20050224-3).
    - **Retainers employed by an effect pay through the paying_cost window** (`EmployTask`: Pack Alpha with The Shard,
      RTR 20070707). **Locations that are equipment** (Catacombs) may go on a minion that cannot have equipment (Enkidu,
      Lorrie Dunsirn, LSJ 20050315), and keep working there.
    - **Ossian** gains 1 life at the end of each round for each blood the opposing vampire burned at the mend
      (`combat.mend_blood_of`), above his starting life (ANK 20171109), and his first-round restriction reads the Auspex
      cards played in any action (`combat.used_discipline`, LSJ 20050201), so a Sniper Rifle can't commit its bearer.
    - **Groundfighting** reads the cancelled card's mode tags (`restricts_strikes`: Thoughts Betrayed [DOM], Shape Mastery;
      `restricts_equipment`: Terror Frenzy [ani], only when the anarch has a weapon), not Withering [THN]'s Discipline ban.
    - **Sudario Refraction** names its three cards as the action is announced, and an empty library and a short hand
      draw them up before the random discard (LSJ 20080612-2). **Lorrie Dunsirn**'s press and additional strike are
      mandatory. **Deviki Prasanta** puts no Discipline card on a vampire at that superior level.
    - **"[MERGED] Independent"** (`merged_sect`: Tariq, Valerius) wins over the base card's sect, an anarch token burned as
      it merges (ANK 20180523); merged **Kemintiri** has her title's 3 votes, and calls Anathema as a justicar without a
      justicar's votes (G00069). **Call the Great Beast**'s counters need a real Baali, so Mata Hari keeps it at her
      capacity. **Sonja Blue** contested by a new copy is removed from the game, the new one face down until its next
      unlock phase (LSJ 20070829-2).
  - Not yet: Web of Knives Recruit's "no more than
    two each unlock phase".
- **For Legacies of Blood** (`LegaciesOfBloodTest`: every card of the set and its 2005 promos runs, 468 with the reprints;
  a scenario for each kernel piece):
  - **The Laibon titles**: a kholo title card goes only on the oldest ready untitled Laibon of its clan
    (`oldest_untitled_capacity`), and moves to the next oldest when its bearer no longer is one; Overseer gives each Guruhi
    a vote in its referendum and ignores the votes and ballots a magaji casts for it (`ignore_votes_for_title`); Hall of
    Hades' Court doubles a minion's votes (`double_votes`).
  - **The end of the influence phase** (`influence_phase_ends`, raised as the phase ends): Choir burns then, unless a
    Hanging Fermata was played in that phase, an out-of-turn master offered to its player during their own influence
    phase (`CardPlays.Window.INFLUENCE`; ENGINE-CONV-037).
  - **Igoli's Loyalty** (`IgoliTask`): the offer goes round from the acting Methuselah's prey to the acting Methuselah
    (LSJ 20051026), each refusal burning the Ishtarri's blood for 1 more pool from the bank, until one accepts and casts
    all their vampires' votes and ballots for; at the tally each vampire that cast against burns 2 blood.
  - **The same action again** (Massassi's Honor, `repeat_action`, `RepeatTask`): after the blocked action, another Osebo
    must attempt the same action with the same target, offered alone and not declined, the cards the first minion played
    in it stored for it; the card burns after that action, or at once if it can't be taken.
  - **A combatant swapped** (`swap_combatant`: Free Fight's Blood Brothers before range, Ohoyo Hopoksia locking to take
    the combat), the combat going on with the new minion.
  - **Cards stored for any vampire of a Methuselah** (Persistent Echo, `store(..., by_any_of:, as_if:)`): any of their
    vampires plays the card as if from hand with [mel] (or [MEL]) for it until it resolves, and the Echo burns.
  - **Smaller pieces**: Redistribution's moves of blood and equipment within the circle (`Rearrange.Circle`), the next
    action's +1 stealth (Tangle Atropos' Hand [TEM], `next_action_stealth`), cards replaced only after the action (Truth of
    Blood's random discards), a strike that adds a second minion's strength (Winged Second, `extra_striker`), damage only
    Fortitude or Visceratika can prevent (Death of the Drum), a burn in each press step (Battle Frenzy), hand strikes only
    for additional strikes (Skin of the Adder), a Ghoul Retainer's weapon burned instead (Duma Rafiki), no strike but a
    dodge or a combat-ends one (Tanginé against a Salubri), capacity +2 for other Methuselahs' cards (Orun), a chosen
    Discipline +1 level (Spontaneous Power), cards played as a vampire with a Master: Discipline card's Discipline (Bima)
    or once each turn or combat (Ananasi Vampirephile), a basic level for an extra blood (Phagian), contests paid in blood
    (Olugbenga), discards put on the library (Pandora's Whisper [MYT]), locking other copies of a card as a cost (Aye's
    "lock three of his or her Aye"), block costs and blocks by capacity (Redcap Wilder, Predator's Mastery [ABO]), and
    `played_named_last_turn`, `action_modifiers_in_hand`, `bled_this_turn`, `printed_life`, `redirects`,
    `damage_taken_by`, `chose_minion_of`, `targets_card_on`.
  - A condition that names something that doesn't exist (`action.card` of a basic action) does not hold when legality
    reads it, as it doesn't when the effect runs: Tangle Atropos' Hand [tem] and [TEM] had never been offered against a
    basic bleed.
  - The opponent of a minion that is not in the combat names nothing (`combat.opponent_of`), so a condition reading it
    does not hold: Kamiri wa Itherero's trigger reads it before it checks that she is in the combat (found by the
    fuzzer).
  - An action whose target is gone by the time it is chosen is not taken: nothing is announced or paid yet (found by the
    fuzzer).
  - **Found by its rulings** (`LegaciesOfBloodRulingsTest`, 2026-12-14):
    - **A minion burned by a directed action** (`action.burned_minion_of(p)`): Brick Laying, Cryptic Mission, Jar the
      Soul, Consignment to Duat and Smash and Grab burning an ally set off Predator's Transformation [ABO]'s (D) mode
      (G00015), a mode of its own beside the combat one; an ally whose life is burned to 0 is burned.
    - **A range set before combat** (Squirrel Balance, Asanbonsam Ghoul: `set_range` during the action) waits for the
      combat and is applied as its first round begins, the first one set winning (G00127); it had done nothing.
    - **Orun and Aye only for a Laibon** (ANK 20221208); Orun's 2 capacity for other Methuselahs' cards is read by
      Aranthebes' bleed against you (LSJ 20051110). Three Aye wake their locked bearer: a wake ability is offered to a
      locked minion in the reaction windows.
    - **An action ended before resolution after a block and a continuation** (Tangle Atropos' Hand after Form of Mist
      [PRO]) counts as taken: it may not be taken again (ANK 20210124).
    - Goblinism [pot] may burn your own location, undirected (LSJ 20090324); Eurayle's unlock is directed at the
      controller of the minion, undirected at your own (PIB 20121210).
    - Dog Pack put on after the opposing minion declared a combat-ends strike (Summon Spirit Beast [spi]) leaves that
      strike with no effect (ANK 20190412). Summon Spirit Beast's retainers come in at no cost.
    - Antonio d'Erlette's mage pays its cost after a paying_cost window, so Powerbase: Tshwane reduces it (LSJ
      20090920-2). Unwholesome Bond [SAN] by Angelo, in any circle, picks one circle (`any_circle`), each uncontrolled
      Angelo or New Blood a circle of one (ANK 20211113).
    - A political action with a cost of X (The Eldest Command Undeath) is offered for each X, its terms reading it; it had
      never been offered. Heaven's Gate [obe] is played by a vampire outside the combat as an ally would burn (tag
      `bystander` in the would-burn window), and its ally cannot be in combat for the turn (`cannot_enter_combat`): no
      Psyche! (ANK 20220429).
    - A card that makes the action unblockable by the blocker (Daring the Dawn) may be played while a block attempt is
      under way, and the attempt then fails (No Secrets From the Magaji burns, LSJ 20090810). No Secrets' "block as if
      unlocked" is no wake: blocks only (`wake(..., blocks_only: true)`, LSJ 20070208). A declared combat-ends strike
      whose minion can no longer use one (Dog Pack put on after a Majesty) has no effect. Maabara's stored card is
      revealed to every Methuselah (`reveal`, ANK 20200523).
    - Rockheart [VIS] prevents half of the strike it is played on and, from the next round, half of each strike (PIB
      20120116); its lasting prevention had halved the same strike again. Static Virtue for a Laibon influenced in last
      influence phase takes Aye and Orun in pairs, as many of each (`count_name`, LSJ 20051127).
    - A card that replaces itself (Roll, group G00089) does it as its own "instead" of the replacement draw (`on
      replacing` heard from the ash heap): only while it is in the ash heap (RBK targeting-of-cards), not once cancelled
      as it was played (LSJ 20080630), and when a delay ends (The Meddling of Semsith, LSJ 20100527); with Visit from the
      Capuchin its player chooses (ENGINE-CONV-038). Transfusion [THN] counts only the damage its vampire's strikes
      inflicted in the combat (`combat.inflicted_in_combat_by`, ANK 20200517).
    - Genina goes to torpor as a blood hunt on her passes, with no window in which she would burn, so no Lay Low
      (`torpor_instead_of_blood_hunt`, ANK 20220810); merged Helena is Independent and immune to demons' damage, outside
      combat too (`immune_to_damage_from_kind`, LSJ 20010627), and chooses any X for Kindred Coercion, paying no blood
      (LSJ 20051117); Eze's unlock is used even when the action left him unlocked (LSJ 20051211); Jibade's stealth counts
      an action card that recruits (`action.recruits_ally`: The Summoning [PRE], LSJ 20091207).
    - A cost that can't be paid even reduced uses no reduction (Nergal's ability stays unused when the action fizzles, LSJ
      20091021-2); Wamukota continues an action from torpor (LSJ 20011022).
- **For Nights of Reckoning** (`NightsOfReckoningTest`: every card of the set and its promos of early 2006 runs, 63 cards; a
  scenario for each kernel piece). The hunters, by the VEKN imbued appendix (see Hunters, below):
  - **Imbued** (`Imbued`): mortal allies from the crypt, influenced in as vampires are, with life for blood, a creed for a clan
    and virtues read as Disciplines of one level (`Discipline.Kind.VIRTUE`). `is_imbued`, `monster` (a vampire, or a
    non-mortal, non-animal ally or retainer), `you.ready_imbued`, `you.imbued_in_play`, `random_monster(p)`.
  - **Conviction**: in their controller's unlock phase each imbued may get 1 conviction card from hand (replaced) or ash
    heap, at most 5 on it; an imbued entering play with none may take one from library, hand or ash heap
    (`Imbued.GainConviction`, not Liz Thornton: tag `no_entry_conviction`). Conviction costs (`[N CONVICTION]`) are paid by
    burning them (`burn_conviction`, payable in an ability's `cost`); `gain_conviction` and `conviction` for cards.
  - **Powers**: gained as a +1 stealth action of an imbued meeting the power's virtue, the imbued unlocking if it succeeds,
    one copy of each on it; used by locking the power and paying its conviction (`ability ... cost { lock(self);
    burn_conviction(bearer, N) }`). Edge Explosion lets each imbued hold and use one power whose requirements it doesn't
    meet (`unmet_power`).
  - **The incapacitated region** (`Zone.INCAPACITATED`): an imbued at 0 life goes there instead of burning
    (`incapacitate`); it leaves by burning 3 conviction in its controller's unlock phase, or any other way (`recover`), with
    1 more life up to its starting life. Any minion may burn an incapacitated imbued as a (D) action, taking its equipment
    (option `burnimbued`); then each ready imbued may burn 1 conviction for 1 unpreventable damage to the acting minion
    (ENGINE-CONV-039).
  - **Against monsters**: intercept `against: monsters`, `cannot_be_blocked(..., by: monsters | small_monsters)` (a vampire
    under capacity 7, or a monster ally costing less than 4 pool), a directed action's cost in blood or life, or only for
    monsters (`directed_action_cost(..., or_life:, monsters_only:)`), a strike tax (`strike_tax`: Imprison, every strike
    but a combat-ends one costs the monster 1 more blood or life, a strike it can't pay not offered), Expiate (`expiate`:
    the imbued burns 5 conviction in the press step to burn itself and the opposing monster; else 1 conviction as combat
    ends), Inflict (`reflect_damage(..., inflict: true)`: the damage a hand strike or melee weapon inflicts on the imbued,
    after prevention, is inflicted on its striker too).
  - **Smaller pieces**: Blood Cult Awareness Network's -1 stealth and +1 blood on "any action to put a vampire or ghoul in
    play or to add counters to an uncontrolled vampire" (`action.brings_vampire`: Call the Great Beast's 11th counter,
    LSJ 20060815; Undue Influence, G00076; not Web of Knives Recruit, LSJ 20060616-2); Victor Pelletier yields a title at
    once when it would be contested (`title_yields_contest`); `action.targets_imbued`, `card.first_of_name_in_play`,
    `card.takes_control`, `card.requires_imbued`. In the app an incapacitated imbued is drawn in its seat's torpor area.
  - **Found by its rulings** (`NightsOfReckoningRulingsTest`, 2026-12-17): Angel of Berlin's ability with no timing is
    offered in the action's windows; cards on an incapacitated imbued work. The Crusader Sword may be equipped by any
    minion, unusable but by an imbued or a minion with True Faith (LSJ 20030607). A reaction of another minion that gives
    the blocker intercept (Donate) is offered as the block is attempted. Imprison's extra blood on a strike card is part
    of the card's cost, so cost reductions apply (Eye of Hazimel, G00144); an effect that adds a strike cost or lets the
    minion not strike, made after a strike commitment (Imprison after the Sniper Rifle set the range), lets the committed
    minion choose not to strike (G00152, ENGINE-CONV-012). Damage an effect deals after range and before the strikes resolve,
    ending combat with it (Shame: environmental, RTR 19970630), is resolved at the round's end, as Pulled Fangs' is.
    Unity's cut is offered (`cut_library`, any number of cards, LSJ 20060413); Travis names the conviction he burns as
    his action is announced (RTR 20111202); Inez's power from the library or hand comes "as she enters play", before a
    contest, as Victor's title does (LSJ 20080526); a power whose modes name no Discipline reads its virtue from its
    traits, so "a power that requires innocence" finds Hide.
  - Not yet: Inflict leaves a retainer's damage aside, Smite burns electronic equipment as it is played rather than as its
    strike resolves, Shame doesn't check Humanitas, and Call the Wild Hunt picks
    the animals by `select`.
- **For Third Edition** (`ThirdEditionTest`: every card of the set and its 2006 promos runs, 544 with the reprints; a
  scenario for each kernel piece):
  - **Before the referendum** (`before_referendum`, Yawp Court): once a political action is successful, before its terms
    are chosen, abilities are offered in the action's impulse order; if the acting vampire is no longer ready after them
    (sent to torpor in the combat Yawp Court starts), the action ends with no referendum (LSJ 20060902).
  - **Rock-Paper-Scissors with discards** (`rock_paper_scissors(m, 0, discards: true)`, Cracking the Wall): a tie makes
    each discard a card at random, otherwise the loser discards their hand, each card replaced.
  - **A master card's delayed trigger outside an action** (Danse Macabre's "once this turn, when ... performs a successful
    action"): an `on` made with no action under way is a trigger of the turn, fired once.
  - **Smaller pieces**: a bleed bonus against you by clan (`bleed_against(..., clan:)`: Hektor, Harold Zettler), frenzy cards
    on a vampire costing more pool (`tag_targeting_cost`: Lord Aaron Wesley Wilkshire), reactions costing younger vampires
    more blood while a vampire acts (`younger_reaction_cost`: Conrad Adoula), a Methuselah's vampires' votes doubled
    (`double_votes_of`: Orlando Oriundus), hand size by capacity above 7 (`hand_size_by_capacity`: Servius Marius
    Pustula), no transfers to or from the uncontrolled region (`no_uncontrolled_transfers`: King's Rising), a level of a
    Discipline another ready vampire has at superior for the rest of the game (`gain_superior_discipline_of`: Nickolai),
    an optional maneuver for the first round (`grant_optional_maneuver(..., this_round: true)`: Antón de Concepción),
    Count Vladimir's additional card after a combat card (`extra_replacement_draw(..., card_type: Combat)`), a card on a
    weapon (`put_on` takes any card as its holder: Forger's Hammer, `action.equips_from_hand`), cards requiring a clan
    kept off the bearer (`untargetable(..., requiring_clan:)`: Martinelli's Ring), copies of a name in a zone
    (`count(zone, named:)`: Botched Move), and ready unlocked vampires counted (`ready_vampires(unlocked: true)`:
    Ensemble).
  - **Found by its rulings** (`ThirdEditionRulingsTest`, 2026-12-18): an ability action's limit ("once each turn, a Sabbat
    vampire can call a referendum": Black Forest Base) is used as the action is attempted, blocked or not (LSJ 20091224);
    it had never been counted, so every vampire could take it. Blade of Enoch may be equipped by a younger vampire, which
    can't strike with it (LSJ 20030607). New Management is directed at the controller of the location it takes, so it may
    take one of your own (LSJ 20080803-2); it had been directed at another Methuselah only.
    Yawp Court's damage reads whether the acting vampire was ready as the combat ended (`combat.ready_at_end`), so
    Rötschreck's torpor after the combat ends still leaves it (LSJ 20080821), and it is not lost to a queued combat
    (tag `kept_after_new_combat`): it comes between the two (ANK 20180910-1). A card of two types is the type it is
    played as for reaction surcharges (Conrad Adoula, Orb of Ulain): Fata Amria as a strike costs no more
    (PIB 20150924-2).
    Lord Aaron Wesley Wilkshire's +1 on frenzy cards is paid in blood or pool, as the Methuselah playing the card
    chooses (LSJ 20060831). Martinelli's Ring keeps its bearer from a card requiring a banned Discipline or clan that
    puts itself on the bearer (Mummify, LSJ 20080212).
- **For Sword of Caine** (`SwordOfCaineTest`: every card of the set and its promo of January 2007 runs, 59 cards; a
  scenario for each kernel piece):
  - **Replacement held while a vampire is unlocked** (Hagar Stone, `no_replacement_while_unlocked`): a card its
    controller plays during their own turn is not replaced until he locks or the turn ends (a delay released by
    `card_locks` of Hagar or `turn_ends`).
  - **Blocks and reactions against one acting minion** (Blind Spot, `cannot_react_to`): while the first vampire acts this
    turn, the other minion neither blocks nor plays reactions. Notorious Brutality keeps non-infernal vampires with
    capacity below 6 off the block (`small_noninfernal`).
  - **The next actions of a Methuselah** (Veil the Legions [OBF], `next_actions_stealth`): the next X actions their
    minions take this turn, after the current one, get +1 stealth (`PlayerState.veilActions`).
  - **Costs**: Gehenna cards cost an additional pool while Guarded Rubrics' bearer is ready (`tag_pool_cost`); Enrage [PRE]'s
    vampire burns 2 blood to attempt any action but a hunt or an action to enter combat (`announce_cost(...,
    except_hunt_and_combat: true)`, `Eval.entersCombat`).
  - **A Discipline from the victim** (Cloak of Blood, `gain_discipline_of_victim`): the Disciplines the victim has are read
    before the diablerie burns it, and the diablerist gains a level of one for the rest of the game.
  - **Merging from anywhere** (Epiphany, `merge_from_crypt(..., anywhere: true)`): the advanced version from the
    uncontrolled region or the ash heap, else the crypt; `v.advanced`.
  - **Votes**: Unexpected Coalition gives each Brujah antitribu that casts votes +1, none counted if its player abstains
    or any Brujah antitribu votes against it (`coalition_votes`); Tribunal Judgment reads the votes a vampire cast in
    the most recent referendum since its player's last turn (`votes_cast_since_turn_of`, `Game.lastVotesCast`), as its
    terms are chosen.
  - Nocturn unlocks its recruiter after the recruiter's first successful recruit ally action of the turn
    (`successful_recruits_this_turn`).
  - **Found by its rulings** (`SwordOfCaineRulingsTest`, 2026-12-18): Tattoo Signal's "a minion may have only one" is a
    holding limit, so a ready Seraph that has one already still keeps the burn option away (LSJ 20070410); Trophy: Chosen
    makes a Seraph only of a vampire that was Black Hand before it (its own Black Hand holds once kept); Taunt the Caged
    Beast [ANI]'s combat has the prey's vampire as the acting minion (LSJ 20070319); a card whose own delay is released in
    your turn while Hagar Stone is unlocked waits for his, the longer one (LSJ 20070320-1); a trigger of the unlock phase
    whose card left play before it was resolved does nothing (Khobar Towers used on Nocturn, ANK 20170625); Kestrelle
    Hayes reads every Methuselah a set-directed action is aimed at (`action.directed_at_without(Sabbat)`, PIB 20150526);
    an action card cancelled as it is played is not one of Veil the Legions [OBF]'s next X actions, where one cancelled
    after (Tangle Atropos' Hand) is (LSJ 20070526).
  - Not yet: Nocturn [OBT]'s second recruit at +1 blood, and Eccentric Billionaire's "only one Billionaire for a given
    card" (each is offered as the cost is paid).
- **For Lords of the Night** (`LordsOfTheNightTest`: every card of the set and its promos of June 2007 runs, 296 with the
  reprints, 150 new; a scenario for each kernel piece):
  - **Blocks and intercept by who**: Giovanni get +1 intercept against Paolo Sardenzo (`clan_intercept`); minions with
    any of your corruption counters cannot block Nakhthorheb (`cannot_be_blocked_by_counters`); Camarilla vampires burn
    1 blood to attempt to block Hafsa, The Watcher (`block_cost(..., sect:)`); Lesser Boon's minion cannot block your
    minions (`cannot_block_player`).
  - **Disciplines**: Master: Discipline cards give Seterpenre no capacity (`discipline_cards_no_capacity`); Khazar's Diary
    with 7 counters gives Giovanni superior Necromancy (`clan_discipline`).
  - **Costs**: Therbold Realty's locations cost its controller 1 less pool (`tag_pool_cost(..., player:)`); Mental Maze
    costs Followers of Set 1 less blood (mode tag `setite_discount`); Burden the Mind's minion costs 1 pool to unlock by an
    effect outside its controller's turn, or the effect does nothing (`unlock_cost_off_turn`); blood a vampire under
    Retain the Quick Blood spends on Celerity or Quietus cards goes onto the card (`spent_blood_to_card`).
  - **Bleeds**: Dream World [PRE] gives each of your minions +1 bleed for the turn until a bleed action of yours is
    blocked (`player_bleed`, guarded by `bleeds_blocked`); Camera Phone keeps other equipment from raising its bleed
    (`no_equipment_bleed`).
  - **Combat**: the aims Target Hand, Head and Leg act once damage from the strike is inflicted (an `on damage_inflicted`
    in an effect is a delayed trigger of the action, fired once its condition holds); Target Head may be cancelled by one
    combat card discarded (tag `discard_one_combat_to_cancel`) and sets the next round's range (`set_next_range`); Target
    Leg allows only maneuvers and presses from cards requiring Obfuscate, Thaumaturgy or Flight
    (`maneuvers_presses_only`, optional ones none); Strike at the True Flesh leaves only equipment to prevent the damage
    (`prevent_only_by_equipment`); Eyes of Blades [AUS][CEL] makes its vampire immune to retainers (`immune_to_retainers`).
  - **Smaller pieces**: Urban Jungle's 2 votes against blood hunts (`blood_hunt_votes_against`); Fantasy World's "cannot
    play cards" (`cannot_play_cards`); Preternatural Strength's "cannot play Torn Signpost" (`cannot_play_named`); cards
    of a name that cannot target Johann Matheson (`immune_to_named`); a random discard with no replacement (Lady
    Constancia); several minions chosen with `select(ready_regions(), X)` (Bloodlust, Command the Legion); `directed_all`
    on one mode (Poison the Well of Life [QUI]); `diablerized_clan_since_turn_of` (Community Justice), `controls_type`,
    `oldest_ready_capacity`, `became_ally`. A strike card's "do not replace until your unlock phase" (Eyes of Blades)
    waits for its player's next unlock phase.
  - **Found by its rulings** (`LordsOfTheNightRulingsTest`, 2026-12-18): a strike that sends the opposing vampire to
    torpor (Entombment [OBT], Coma, Rowan Ring, Rabbat) wounds it, so it goes at the mend step through the window for "should
    go to torpor", and Undying Tenacity holds it until combat ends (LSJ 20090622-2); it had gone at once. A weapon's hand
    strike (Bundi) is a melee weapon strike too, so Bundi's prevention answers it (LSJ 20071020). Nightstick's prevention
    strike is usable at long range (`range any`, ANK 20260522). Khazar's Diary puts a minion card (a vampire, an imbued or
    an ally) from an ash heap into play as its wraith; it had looked for a card played by a minion, so it was never offered.
    Therbold Realty's "1 less blood or pool" comes off a location's blood cost too, and off equipment that is a location
    (`tag_pool_cost(..., blood: true)`: Palatial Estate, LSJ 20080107); it had reduced only pool costs of cards played.
    Nine action cards had scripts with no `act` (Blithe Acceptance, Command the Legion, Covenant of Blood, Form of
    Corruption, Heart of Darkness, Rayzeel's Song [ani], Shared Nightmare, Sheepdog, Whispers from the Dead [nec]), so they
    were never offered; each mode of an action card now needs one, the script check says so. The Eternal Mask's burn
    needs the vampire it brought back in play (LSJ 20070928-1), and a card that comes back out of an ash heap, a hand, a
    library, a crypt or the removed cards is no longer the card a mark named (LSJ 20040726). Hide the Mind cancels a
    combat card only when the mode played requires Auspex (`played.played_requiring([aus])`: not Anesthetic Touch played
    with Obeah, PIB 20130704); it had read every mode. Spell of Life burns five copies in play whoever controls them
    (LSJ 20090428), where it had burned only its player's, all of them. Public Trust, Loss [QUI], Camera Phone, Dream
    World [pre] and The Eternal Mask [ser] give their +bleed in the `act` block, as the action's numbers; it had been in
    their effect, which runs after the bleed, so it never counted. Public Trust [PRE] chooses its uncontrolled vampire as
    the action is announced (ANK 20240706). Unholy Penance [PRE] goes on the opposing minion once the combat has ended
    (RTR 19970630), where it had gone on as the strike resolved. Agent of Power is a Master: Discipline card (Bima and
    Shock Troops can use it) and chooses its Discipline as it comes into play, however it does (LSJ 20071001-1); as a
    Shock Troops vampire it is a placeholder, its text not applying, as `become_vampire(..., placeholder: true)` had never
    marked it. A burned mummy or Diary wraith goes to its owner's ash heap as the card it is (LSJ 20071014, PIB
    20130128-2), where every textless ally had been removed from the game; only Absimiliard's Army's are. A wraith from
    another Methuselah's ash heap comes into play under the Diary's player, where it had come in under its owner.
    Condemn the Sins of the Father names its clan as the action is announced and is directed at every Methuselah
    controlling a younger vampire of it (RTR 20081119); it had been directed at the prey. A combat that replaces the
    block's (a slave's, Blood Brother Ambush, Malleable Visage) begins as the block resolves, so Mental Maze played after
    the slave still ends the action with no combat (ANK 20171212); it had begun at once. A minion removed from the game as
    its Methuselah is ousted leaves the ready region for The Black Throne's contract (`minion_removed`, ANK
    20180129-2). Set's Curse becomes an ally only if its target was burned (ANK 20190422). Abilities "if a minion would
    be burned" (Charigger, The Axe) are offered in the would-burn window, in combat and as a diablerie begins, to the
    burning minion's Methuselah first and then the opposing combatant's or the diablerist's (ANK 20230816), so Heaven's
    Gate comes before and Charigger's removal before the Soul Gem of Etrius (LSJ 20071003-2); it had never been
    offered. Powerbase: Zürich burns the Edge as its action is blocked (ANK 20220116); its trigger had been in the
    effect, which a blocked action never runs. Mata Hari may be chosen by a contract that chooses as it is played
    (Dirty Contract, LSJ 20070708), not by one whose choice is its own effect (Clandestine Contract, LSJ 20071109); a
    vampire playing Closed Session as a Camarilla vampire (Kemintiri [MERGED]) still votes under it (LSJ 20050128-2).
  - Not yet: Promise of 1528 in the polling step of a political action that names its Giovanni; Eyes of Blades [aus][cel]
    prevents 1 damage that is not a strike's, where its text says a retainer's; Will-o'-the-Wisp [chi] takes its X+1
    points as one point on each of X+1 minions.
- **For Twilight Rebellion** (`TwilightRebellionTest`: every card of the set, Blood Shadowed Court's reprints and the
  promos of February 2008 run, 57 new cards; a scenario for each kernel piece):
  - **Linked Disciplines** (Treaty of Laibach, `linked_discipline`): each Follower of Set has Thaumaturgy at its Serpentis
    level and each Tremere Serpentis at its Thaumaturgy level, read from the layer below every link (ENGINE-CONV-004),
    so the level is set, lower too (LSJ 20080205).
  - **A capacity reduced until a master phase action** (Elixir of Distillation, `reduce_capacity`): a counter of the
    vampire, never below capacity 1, the excess blood draining; in their master phase its controller may spend a master
    phase action to lock it and end the reduction.
  - **A vampire put in play from the uncontrolled region** (`card.from_uncontrolled`, read in `on enters_play`): Jack
    Drake and Twilight Camp make it Anarch.
  - **Stealing burned instead** (Sound of a Breaking Oath, `breaking_oath`): an action of another Methuselah taking
    control of the minion burns it and deals the acting minion 1 unpreventable damage. Its [AUS][DOM] reaction is
    offered as the steal would succeed (`KeepControl`, beside The Diamond Thunderbolt): it goes on the minion first.
  - **Allocation to cards** (Revolutionary Council: `allocate(..., locations_equipment: true)`, `points.of_card`): points
    go to Methuselahs, locations and equipment in play, each card given a point burned if it passes.
  - **Smaller pieces**: every reaction costing more while Nergal acts, a title without its benefit (No Confidence twice:
    no title votes), master cards costing more pool (Walks-With-Might), hunting grounds of other Methuselahs counted
    (Poacher's Hunting Ground: `others_tagged`), no press for the round (Shoulder Drop), Haven Hunting's new combat when
    both combatants are ready as the combat ends.
  - **Found by its rulings** (`TwilightRebellionRulingsTest`, 2026-12-18):
    - **An action card with a cost of X is offered for each X**, even when X = 0 is not legal (Chameleon: "requires X
      >= 1"), and the X is bound when its requirements are read as it is played; it had never been offered. Chameleon may
      take one of your own vampires (LSJ 20080803-2), not a merged one.
    - **Piper** recruits or employs with the Anarch's own cost reductions, not those for an action (Charisma, Erichtho:
      `kind_cost(..., actions_only: true)`), in the highest mode the Anarch meets, paying blood from it; the ally it
      brings in cannot act that turn. Its check of the card's requirements uses no "as if" grant: Mata Hari can't meet a
      clan through it (LSJ 20050119), and Zhenga's recruit ability doesn't apply (not an action). Soul of the Earth does.
    - No Confidence's vampire counts as untitled, and its contested title is yielded at once (LSJ 20080602); No
      Confidence doesn't require an Anarch (a sect required is read case-insensitively, "Requires an anarch").
    - Blade Clot: in its unlock phase, a ready vampire's controller chooses torpor or the burn; an older vampire's rescue
      burns all its counters. Haven Hunting is not offered with a combat already queued, and its new combat drops the
      other effects due as that combat ended (Form of Mist [PRO]'s continuation), unlocks excepted (LSJ 19980109).
    - Keystone Kine's ally is chosen as the action resolves, an imbued's cost being its starting life (ANK 20220528), and
      its burn is a directed action's, so a Red List ally gives a trophy. Detect Authority doesn't answer an action aimed
      at equipment. Nergal's +1 blood is for reactions only: a card of two types played as his action modifier costs
      nothing more (PIB 20150924-2).
    - Topaz takes the equipment from the prey's hand with no cost and no requirements (LSJ 20080702-4), after Concealed
      Weapon too (`equipped_from_hand`, PIB 20150105-2). Baseball Bat equipped by Concealed Weapon is replaced at once and
      unlocks nobody; equipped by its own action and then by Gift of Bellona [VAL], it waits for the action's end.
    - Shoulder Drop is played after the strikes resolve, before an additional strike and the press step
      (`strike_resolved`, ANK 20171225). Crypt's Sons' cancelled combat leaves no room for Obedience.
- **For Keepers of Tradition** (`KeepersOfTraditionTest`: every card of the set and its promos of August to November
  2008 runs, 466 with the reprints, 186 new; a scenario for each kernel piece):
  - **Titles**: a vampire contesting Hardestadt's or Rafael de Corazon's title yields it in its own unlock phase
    (`title_wins_contest`); Ephor's vampire makes another yield a contested title (`v.title_contested`); a contest of
    one's own costs more (`own_title_contest_cost`); Persona Non Grata keeps every title but an Anarch's away
    (`cannot_gain_title(..., except_anarch: true)`); titled vampires get +1 bleed against Freddy Gage's controller
    (`bleed_against(..., titled: true)`).
  - **Who a Gehenna event affects**: Karen Suadela, while a prince, is untouched by Gehenna events (`immune_to_gehenna`:
    their statics naming her are dropped, so she hunts under Restricted Vitae).
  - **Off-turn actions of one vampire** (tag `acts_off_turn`): the Ankou's (D) action burning a vampire that hunted
    successfully this turn (`v.hunted_successfully_this_turn`) is offered when its Methuselah has the impulse in another
    Methuselah's minion phase. Miguel Cordovera is taken and unlocked by his controller's predator for their minion phase
    (`take_control(..., until_end_of_minion_phase: true)`).
  - **A cancel answered** (`card_cancelled`, raised as a card is cancelled, with its canceller): Johannes Castelein's
    canceller burns 2 pool. Santaleous cancels a master card for 3 blood and bleeds +1 for each unique hunting ground
    (`tagged_in_play(#hunting_ground, unique: true)`).
  - **Masters and costs**: with Reiner Stoschka ready, Master: Discipline cards are trifles
    (`master_disciplines_trifles`); Zelios pays a location's pool cost with his blood; Hiram "Hide" DeVries makes an
    action burning his controller's location cost 1 more blood (`location_burn_cost`).
  - **Referendums**: Dmitra Ilyanova's blood goes to ready vampires (`allocate(..., vampires: true)`); Kateline Nadasdy
    makes a vampire of any age abstain (`coerce_votes(..., any_age: true, not_acting: true)`); Slag sees the replacements
    of cards played or discarded in a referendum.
  - **Combat**: Mictlantecuhtli is immune to damage from weapons (`immune_to_weapons`); Target Retainer aims the strike
    at a retainer of the opposing minion at any range (`strike_at_retainer`, a hand strike too); The Oath answers a steal
    (`combat.stole_from`); Repair the Undead Flesh burns blood for aggravated damage at the mend
    (`mend_aggravated`); Force of Personality's vampires pay to block and non-zombie allies can't
    (`by: non_zombie_allies`).
  - **After a diablerie** (`CardPlays.Window.DIABLERIZED`): an out-of-turn master card of any Methuselah in the window
    after the victim burns, before the blood hunt (Subdued by the Blood). Soul Scan reads a printed level
    (`card.printed_level([obf])`).
  - **Found by its rulings** (`KeepersOfTraditionRulingsTest`, 2026-12-18):
    - **Vidal Jarbeaux** meets a clan or a sect once each game, the copy of him and a cancelled card counting
      (`Game.asIfUsed`); the card he plays is his clan's for its own effects (Enforcer resolves and goes on him), his
      controller's master cards too (Tremere Convocation), never through a card not played normally (Piper). He meets
      a title the same way, as a member of its sect, each title once (Beyond Reproach as a prince, then Corruption's
      Purge as a justicar; a card requiring a titled vampire takes one of them), and the vampire traits: Red List, Black
      Hand, Seraph and flight, or the lack of one (`as_any_clan_and_sect(..., traits: true)`, `Game.traitGrants`: the
      card's own requirements and effects see it, nothing else does; LSJ 20050128, LSJ 20081120-1).
    - **A political action's terms are read as it is offered with its vampire as the acting one**: Veles' Hunt, whose
      terms name `action.acting`, had never been offered. An action card's `action_taken` is raised once its "as played"
      window is over and it was not cancelled (Waiting Game).
    - **The window as a passed blood hunt would burn a vampire offers abilities** (Count Zaroff's cancel, more than once
      each turn: RTR 20180511); it had offered cards only.
    - **A strike card's extra blood (Lucian's) is part of its cost as it is chosen as the strike**, so a reduction comes
      off it (Jann Berger: nothing for Thrown Gate as the strike, 1 blood for it played for its maneuver, LSJ 20090529).
    - **Sword of Nuln** doubles the blood to heal its aggravated damage (Repair the Undead Flesh pays 4 or 6 a point) and
      no longer doubles damage made aggravated (Dawn Operation). **Tainted Spring**'s +1 on a damage-dealing retainer
      is its own damage, environmental, close range only (`retainer_damage`). Loki's Gift [PRO]'s +1 hunt comes from the
      bank. A weapon's damage outside combat spares a vampire immune to weapons (Talbot's Chainsaw on Mictlantecuhtli).
    - Both Coterie Tactics blockers lock; Karen Suadela, a prince, keeps her sect under Fall of the Camarilla and is
      chosen by Recalled to the Founder but not burned; The Becoming counts as capacity 1 in the uncontrolled region;
      Walker Grimes's cost is his controller's only; Kateline Nadasdy cancels a priscus's ballot; Flames of Insurrection's
      vampire is chosen by each Methuselah; Yawp Court calls no referendum once Warsaw Station has taken the acting
      vampire out of the ready region; Warsaw Station brings back a vampire sent to torpor in the action, which then
      ends, with no Ambulance to continue it; Resilient Mind answers Form of Corruption as it is played, which then
      can't steal its vampire; Unleash Hell's Fury, a vampire with 0 blood, blocks under Camarilla Exemplary's cost but
      not Tenebrous Form [OBT]'s; Demdemeh's ally keeps its life and loses its retainer's abilities; a round ended before
      range (Alpha Glint) is at its default range, or the one an effect set (Neutral Guard [obe]).
  - Not yet: Vidal Jarbeaux's "X votes" title, The Oath after a Taste of Vitae, and Veles' Hunt's "or is canceled".
- **For Ebony Kingdom** (`EbonyKingdomTest`: every card of the set and the promos of April 2009 runs, 58 new cards; a
  scenario for each kernel piece):
  - **A blood hunt called with no diablerie** (Abactor, `call_blood_hunt`): after its hunt succeeds, a blood hunt
    referendum on the vampire, as if it had committed diablerie.
  - **A strike tax against one vampire** (Lucian, the Perfect, `strike_cost(..., against:)`): every strike against him
    costs 1 more blood or life, a strike card's tax part of its cost, so a minion that can't pay has no such strike.
  - **Damage taken from the bearer** (Ilomba, `life_from_bearer`): a life Ilomba would lose, or a burn, is a blood or
    life of the minion it is on instead, that minion burned when it has none; the retainer stays.
  - **Smaller pieces**: no block of an older vampire (`cannot_block_older`, Kuta), damage over 2 from one effect
    ignored (`damage_cap`, Remnant of the Endless Storm), a vampire stealing from Tunnel Runner taking that much
    environmental damage with the strike's (`life_steal_backlash`, ANK 20200517), no cancel of frenzy cards
    (`cannot_cancel_frenzy`, Taming the Beast), cards requiring a non-Laibon title kept off a Laibon
    (`no_cards_requiring_title`, Hiding in the Open), block and directed-action costs that allies pay in life
    (`block_cost(..., allies_too:)`, `directed_action_cost(..., younger_and_allies:)`), a victory point gained in
    the action (`action.vp_gained_by(p)`, Edge of the World), a vampire that burned one of yours since your last turn
    (`v.burned_vampire_of_since(p)`, Rubicon), copies of the cards stored on Inceptor played as if at superior
    (`stored_names_as_superior`), and the unique Camarilla title of Imperator (3 votes, 3 more in blood hunts, and Blood
    Hunt from hand or ash heap as a prince: `play_as_title(..., named:, from_ash_heap:)`). A delayed `on block_failed`
    in an effect fires as the attempt fails (Familial Bond).
- **For Heirs to the Blood** (`HeirsToTheBloodTest`: every card of the set and the storyline promos of May 2010 runs,
  329 cards with the reprints, 173 new; a scenario for each kernel piece):
  - **Pool gained in your own turn** (The Rising, `no_pool_gain_own_turn`): without the Edge or a victory point it goes to
    the blood bank, every gain of pool alike (Off Kilter's, ANK 20181105); the Edge a bleed gives comes before the
    effects after it, so the unnamed's 2 pool are gained (LSJ 20100210-2).
  - **Equipment that gives no intercept** for the action (Din of the Damned), **no ranged strikes** (Shadowed Eyes),
    **blocks from any seat** of a rescue by an action card (Lord of Serenity), **votes in a blood hunt** (Warding the
    Beast), a basic level of a Discipline for one vampire at a blood's cost (as Phagian's).
  - **An action card's diablerie** (Cloak of Blood, Warding the Beast [VAL]) is committed outside combat too, the victim
    in torpor and the actor ready.
  - **A vampire an effect burns** gets the window for "if this vampire would be burned" (`EffectBurnTask`, beside the
    windows of combat and diablerie): Byzar against Sacrificial Lamb goes to torpor, the Lamb then giving no blood and
    leaving his equipment on him (LSJ 20100423, LSJ 20091217).
  - **A strike that steals a weapon** is offered only when the striker may have it (`m.may_steal_tagged(other, t)`: Fast
    Hands and Helen Fairchild, LSJ 20010210).
  - **Votes against that cost blood** (De Sade's `votes_against_cost`): a vampire without the blood can't cast against,
    and the cost is paid as the votes are first cast (ANK 20221019).
  - **Found by its rulings** (`HeirsToTheBloodRulingsTest`): Grotesque with no location to choose removes itself from
    the game as it enters play; Shattering Crescendo [mel] needs a second copy in hand (LSJ 20100208-2); Danylo fetches no
    equipment that is a location; equipping the Journal of Hrorsh puts no counter on it (LSJ 20100207-2); Catacombs, Local
    1111 and Winchester Mansion are locations (Helen Fairchild may have them, LSJ 20050315); Pressing Flesh takes an ally
    from any ash heap; Raw Recruit burns the blood and cards on its vampire (LSJ 20100302-2); Iron Heart reads the mode a
    card is played with (Virtuosa at [mel] is no Presence card, PIB 20130704). A vampire whose burn is averted in a running
    combat while ready (Byzar under Amaranth's diablerie) goes to torpor at the next torpor step of that combat, so
    Amaranth may be played on him again (`CombatState.torporAgain`). Cards in a combat card's "as played" window may come
    from a ready minion outside the combat (tag `bystander`) or one in torpor (`from_torpor`): Bliss. Damage an effect
    deals in the torpor, additional-strike or press step, not a strike's, is resolved at the round's end (Potio
    Martyrium). A cost of X reads as 0 where a card's cost is compared (Reanimated Corpse for Summon History). **An ally with a cost of X**
    (Reanimated Corpse) is recruited with each X the minion can pay as an action of its own; the ally keeps it (`CardInstance.costX`, until
    it leaves play), its script reads it as `X`, and `capacity_or_cost` gives it as what the ally cost (Khobar Towers, ANK 20170716): zero
    when it came into play without its cost. `capacity_or_cost` counts pool and blood of an ally; an action card that became
    one has a cost of zero (Set's Curse, LSJ 20080804). Morphean
    Blow goes on the opponent only once the combat has ended, so Telepathic Tracking drops it. Momentary Delay is offered
    after a slave took the blocker's combat; Hay Ride's card is played after the block's combat and never replaced; Byzar
    yielded in a contest is burned; Raw Recruit's second action is an action to put a vampire into play (no sterile
    vampire, Blood Cult Awareness Network's -1 stealth, LSJ 20011212); Blessed Resilience takes only a vampire burned from
    play (`card.burned_from_play`, ANK 20210813).
  - Not yet: Fractura's hand strikes, Decompose, Morphean Blow [VAL]'s continuation, The Rising's pool against Kindred
    Spirits' own gain, Great Symposium, Guide and Mentor, the Amulet of Temporal Perception's once each turn, Dark Steel,
    Mind of the Wilds after the first round, Mikael Birkholm's aim, Momentary Delay's order against Freak Drive.
- **For Danse Macabre** (`DanseMacabreTest`: every card of the set runs, 34 cards; a scenario for each kernel piece):
  - **Black Hand for the rest of the game** (Gerald FitzGerald: `gains_black_hand` in a `lasting game`).
  - **An action card aimed at you as it is played** (`played.directed_at(p)`, `played.targets_card_of(p)`): Esprit de
    Corps [POT][PRE] burns to cancel one requiring Dementation, Dominate or Presence.
  - **Blood allocated among vampires** (Public Vilification: `allocate(3, vampires: true)`, each point moving a blood of
    the chosen vampire; with less blood the first points move what there is, LSJ 20010606).
  - **Found by its rulings** (`DanseMacabreRulingsTest`): Drozodny names the political action card as the action is
    announced (LSJ 20010627); Synner-G unlocks after an electronic equipment is equipped from hand another way, Pier 13
    (PIB 20150105-2).
- **For The Unaligned, Anarch Unbound and Anthology** (`TheUnalignedTest`, `AnarchUnboundTest`, `AnthologyTest`: every
  card of the three sets runs, with The Unaligned's storyline promos of February 2015; 109 new cards; a scenario for each
  kernel piece):
  - **Becoming Anarch** (Rulebook p. 24, an advanced rule): an undirected action of a ready untitled non-Anarch vampire,
    costing 2 blood, or 1 when its controller controls another ready Anarch; Brunhilde makes it free
    (`become_anarch_cost`). A vampire becoming Anarch, by this action or an effect that sets its sect, raises
    `becomes_anarch` (Hackerspace's counter). Cards that make a vampire Anarch "considered" so (The Red Question, Field
    Training) change its actual sect, and burn once a later sect given by another card wins (Writ of Acceptance,
    LSJ 20100811).
  - **Damage taken** (Dam the Heart's River [qui], `damage_taken_bonus`): each strike and damaging effect against the
    opposing minion in combat does 1 more, environmental damage too (Gianna di Canneto's, ANK 20181128). A frenzy card
    used on the opposing minion is not offered against one immune to frenzy cards (Blade of Enoch, ANK 20220409).
  - **The acting minion swapped for a combat** (Nar-Sheptha, `combat_acting_swapped`): the opposing minion chooses first and
    goes first in each step, while she is on the vampire in combat.
  - **Combat cards from an ash heap**: Spiritual Guidance's card from its player's own ash heap for the whole combat,
    removed from the game when it would be burned (`mirror(..., own: true)`); Vestgeir's from another Methuselah's ash
    heap (`play_from_ash_heaps`).
  - **Smaller pieces**: The Capuchin's transfers in his owner's next influence phase as he comes back
    (`next_influence_transfers`); Salvador Garcia's cards requiring an Anarch, a baron's included, cost 1 less
    (LSJ 20080603); Suspension of Disbelief [CHI]'s blood on cards that reduce or redirect the bleed; Styles Margs's blood
    hunt votes; Eat the Rich's Edge worth more votes; Vlad Tepes meets titles and sects, never a clan; Winterlich's
    changelings cost any of his Methuselah's minions less.
  - **Found by its rulings** (`TheUnalignedRulingsTest`, `AnarchUnboundRulingsTest`): Gianna di Canneto's damage is not
    offered after a combat-ends strike (ANK 20211130); Ophidian Gaze [PRE][SER] cancels an action modifier played after a
    successful referendum (Voter Captivation, ANK 20180909): blocks stay declined after resolution; Priority Contract's 3
    pool as its minion is removed with its ousted Methuselah (ANK 20180129-2): the minions of an ousted Methuselah leave the
    ready region while they and the cards on them are still in play, so those cards hear it; The Line reduces the blood
    cost of any card played as an action, a retainer's too (ANK 20181007); Saatet-ta's boost reads no blocker where there
    is none, and she is shuffled back into her owner's library when she is burned. The action to become Anarch reads its
    cost for the acting vampire's controller (Brunhilde's had applied to nobody).
    Dam the Heart's River [qui]'s +1 is kept as its combat ends, for the damage that combat's cards deal after it
    (Catatonic Fear [PRE], Mariel's damage: ANK 20170111, G00091), and adds to the press step damage of Dagon's Call
    (PIB 20150520). Nar-Sheptha's swap is read again at each new round, so it ends once she is burned (ANK 20211022), and
    she is read after Deep Song [ANI] changes the acting minion, so she wins over it. Gift of Proteus announces its number
    of Protean cards with the action (tag `announced_count`: offered for each X up to those in hand, not counted again as
    it resolves), and puts all those left on it when fewer remain (PIB 20150428). An ally or retainer an effect brings in
    for a minion (Pack Alpha, Piper) raises `employed_by_effect`, which Baba Yaga's once-each-turn unlock hears
    (PIB 20150105-2). Vlad Tepes playing a card through a title he meets "as if" is of that title's sect for the card's
    terms and effects (LSJ 20050128), so he may Archon himself (ANK 20201028), under Fall of the Camarilla too. Netwar [aus]
    waits for the targeted Methuselah to declare or decline a block (`action.block_decided`, LSJ 20100507). Protection
    Racket's titled +1 is read live, so it follows Mask of a Thousand Faces (ANK 20190416). A vampire that gains a
    corruption counter after casting votes against Khay'tall's referendum abstains, its votes cancelled (PIB 20141026-2).
    Provision of the Silsila finds a contract burned as its minion left the ready region (Priority Contract, PIB 20150512).
- **For Lost Kindred** (`LostKindredTest`: every card of the set runs, 41 cards with the reprints, 34 new; a scenario for
  each kernel piece):
  - **Costs by the card's clan requirement**: cards requiring a Gargoyle cost Chalcedony 1 fewer blood or pool
    (`clan_requirement_cost(m, Gargoyle, -1)`, off each cost, ENGINE-CONV-027); Angelique's cheaper Necromancy cards are
    for the Harbingers of Skulls of her own Methuselah (`clan_blood_cost_change(..., player: you)`).
  - **A circle named by a card** (Achilles' Heel): `choose_circle` takes any card, and the Blood Brothers of that circle
    bleed the controller of the vampire it is on for 1 more while that vampire is in torpor. A Blood Brother's printed
    circle is read from its script when another static's condition asks for it (statics read no statics there,
    ENGINE-CONV-022).
  - **A retainer employed for less** (Children of Stone [VIS]: `put_ally_in_play(..., cost_change: -1)`, off each cost),
    and [tha]'s equip action equipping from hand for 1 less (`equip(..., cost_change: -1)`).
  - **A card burned before its vampire leaves the ready region** (tag `burns_leaving_ready`: Righteous Aura), however it
    leaves: to torpor, or to an uncontrolled region with its cards (Banishment, ANK 20180511-1).
  - **A strike card that uses the committed weapon**: a minion committed to a melee weapon's strike by its maneuver (Blade
    of Bellona) may strike with it through a card that uses a melee weapon strike (Blessed Blade, ANK 20180704), as a
    gun committed by its maneuver may be shot with Projectile; the weapon struck with is the committed one.
  - **Smaller pieces**: the Gargoyle slaves of the set (Chalcedony, Porphyry, Verbruch to the Tremere, Sheela Na Gig to
    the Tremere antitribu), Marie-Pierre entering combat after another Samedi's combat (her combat is not the action's,
    so no Obedience, ANK 20180929, and it drops Form of Mist's continuation), Michaela's cancel of a grapple or aim
    while she is in combat, Zizi unlocking a Blood Brother of the circle while Viri is ready, Alvusia's counters for
    Tremere and Gargoyles influenced in, Unleash the Hounds [VIS]'s +1 bleed for each ready Tremere (or Tremere
    antitribu, for a Sabbat slave), Necrosis [THN]'s press-step damage, Relentless Reaper [THN]'s new round.
  - `weapon_strike` with no such weapon left does nothing (found by the fuzzer: Blessed Blade had been offered to a
    minion with no melee weapon; it now requires one).
- **For Sabbat Preconstructed** (`SabbatPreconstructedTest`: every card of the set and the promos of 2019 to the 2020
  Promo Pack 2 runs, 8 new vampires; a scenario for each): nothing new in the kernel but the merged vampire's traits. A
  merged vampire keeps the vampire traits its base card's text names (Black Hand, Seraph, Red List, infernal), since the
  base card's text applies (Rulebook p. 36): merged Yazid Tamari is an Anarch, Black Hand and a Seraph (ANK 20180524,
  `SabbatPreconstructedRulingsTest`).
- **For Fifth Edition, Fifth Edition: Anarch and New Blood** (`FifthEditionTest`, `FifthEditionAnarchTest`,
  `NewBloodTest`: every card of the three sets runs, with the Secrets of New York and New Blood Brazil bundles and the
  promos of 2020 and 2021; 147 new cards, a scenario for each kernel piece):
  - **Votes**: a primogen that cannot cast votes against a referendum a prince calls (`no_votes_against(m, prince)`,
    Samira); the Edge and a discarded political action card worth one more vote for one Methuselah (`edge_votes(n,
    player:)`, `card_votes`, Fiorenza Savona); votes against a blood hunt counted only when the vampire casts against
    (`blood_hunt_votes_against(n, minion:)`, Jason "Son" Newberry).
  - **Blocks**: a block attempt that burns the top card of the blocker's library, none with an empty library
    (`block_library_cost`, Parijat, the Dark Oracle's wraith and zombie allies).
  - **Replacement**: reaction cards played during the minion's action are not replaced until it ends
    (`reactions_not_replaced`, Consign to Oblivion [OBL]).
  - **Smaller pieces**: a card that can't be moved at all (tag `unmovable`, Vial of Zapathasura's Vitae, its Ravnos sent
    to torpor as it is burned), `m.locked_minions` (Elen Kamjian must bleed while her Methuselah controls a locked minion),
    a stun after a failed referendum (Hellene Panhard, ENGINE-CONV-036), Evan Klein's coin as an action is aimed at him,
    and the two "Only usable during X or during Y" modes of Protected District, which the script check now allows.
  - A card's requirements checked again as its action resolves (the fizzle check) bind the acting minion as `this`: a
    card of combined modes (The Platinum Protocol) had stopped the game there (found by the bot games with the new decks).
  - **Found by its rulings** (`FifthEditionRulingsTest`): a minion that must take the basic bleed (`must_bleed(m, basic:
    true)`, Elen Kamjian) is not offered a bleed action card in its place (Flurry of Action, ANK 20211009-2), and is stuck
    for the turn when the bleed becomes mandatory after it has bled another way; unlocked after its forced bleed, it is
    free (LSJ 20090226). An ally's "Celerity or Potence" grant (`exclusive: true`, Grey Thorne) now keeps it from a card
    requiring both (Meia Lua, ANK 20180731-1); the argument had been read nowhere. Nonu Dis adds blood once each master
    phase (ANK 20220617). Hunger of Marduk [THA]'s 2-blood steal is marked on the vampire for the round, the card's own
    counter being lost as it goes to the ash heap. Parijat's library cost: ENGINE-CONV-040.
- **For Fall of London, New Blood II, Fifth Edition (Companion), Thirtieth Anniversary, New Blood III and Sabbat V5**
  (`FallOfLondonTest`, `FifthEditionCompanionTest`, `ThirtiethAnniversaryTest`, `NewBloodThreeTest`, `SabbatV5Test`: every
  card of the six sets runs, with the promos left over and Lambach and Legion; a scenario for each kernel piece):
  - **Blocks and intercept by who**: a block cost only for minions with a Methuselah's corruption counters
    (`block_cost(..., corrupted_by:)`, Sergio Bueno), +1 intercept against actions aimed at Mithras or a card or member
    of the Mithraic Mysteries (`action.targets_marked`, Mithraic Cultist), and a location locked as its ally's action is
    announced, staying locked if the action fails (tag `announced_lock`, Mobile HQ, ANK 20221102).
  - **The Paths of V5's Sabbat** are the Sabbat Paths the kernel already had: `m.follows(path)`, `ready_vampires(path:)`
    (Privileged Position: two ready vampires on the Path of Power and the Inner Voice), `card.path` (Sakura, The
    Merciless: an action requiring the Path of Death and the Soul).
  - **Combat about to end** (`about_to_end`, Hunting the Quarry [cel]; `queue_combat` likewise): no "would end" effect
    that starts a new round may follow it (ANK 20191219), so Telepathic Tracking is not offered after it.
  - **A combat after the action's resolution** (Hedonism, as Siren's Lure's): its combat is a combat waiting, so Psyche! is
    not offered before it (LSJ 20021121), Obedience can't cancel it (LSJ 19991025) and Cats' Guidance comes after it
    (RTR 19980623).
  - **Pool burned in an action** (`action.pool_burned_by(p)`: Věnceslava, The Implacable gains 1 pool after her action
    made her prey burn some, not once its effects have ousted her controller, ANK 20220808).
  - **Smaller pieces**: an ally's Discipline requirement written as alternatives (Freakish Conglomeration: "[obl] or
    [tha]", its requirement, not Disciplines it has); a rescue cost for a non-Tremere (Saulot's Healing Touch); the
    Salubri title of Saulot's Guiding Wisdom; a clan or Discipline requirement cost that takes off blood only, once for a
    card requiring both (Roger de Camden).
  - Found with them: an ability's cost that names one of its targets ("lock another copy of this ally", Bone Shambler;
    "discard a card requiring Oblivion", Roger de Camden) was checked before the target was bound, so the ability was
    never offered; a target "in your uncontrolled region" chosen as a card is played (Break the Bonds [pre], Feast of the
    Soul's Secrets [DOM], Brutal Influence) had no candidate, the default domain being the cards in play; "any action ...
    costs an additional blood or life" (Blood Cult Awareness Network, and Torpid Blood's actions by vampires in torpor) was
    charged on leave torpor only, and now on every action as it succeeds; Roger de Camden's discount reaches allies and
    retainers recruited or employed; old scenarios name the vampires the new prints duplicate by id.
- **Open rulings, now that every card is scripted** (`OpenRulingsTest`, 2026-12-20): scenarios for rulings that had
  waited for a card. They found: only one combat may wait in an action (RTR 20020501), so no after-combat card starts a
  combat while one is queued (Hidden Lurker, Fast Reaction, Follow the Alpha, Pocket Out of Time [TEM] after Hedonism);
  WMRH Talk Radio's pool counts only blocks made after it was used (`blocked_by(m, since:)`, ANK 20230319); a card played
  in the action is still known to triggers drained once the action has ended (`Game.lastAction`), and the strike cards
  chosen as strikes are recorded with the action (`ActionState.struck`), so Henry Taylor and Marthe Dizier find them;
  a card of two types counts as a combat card only when played as one (`played_as_combat_in_action_by`, LSJ 20031221).
  Dagger offers its second Dagger after its own equip action from hand too, and after Gift of Bellona [VAL] equips it
  once blocked (LSJ 20100421); it had answered only equips that were no action. Mind of the Wilds keeps the blocker from
  a combat-ends strike for the whole action (LSJ 20100308), where it had held for the first round only.
  Amulet of Temporal Perception's "only once each turn" is counted on the card (tag `grant_once_each_turn`), so a second
  copy gives a second use (ANK 20230316); it had been usable for every card.
  The justicar title cards choose only a Camarilla vampire, and are not played with none (G00034, LSJ 20041026).
  The rulings first marked not testable for want of a card are revisited (2026-12-20): an action card that is an equip
  action (Magic of the Smith, Anonymous Freight, TOM 19960130) equips through its own effect, where it had put itself on the
  vampire, and its stealth is the card's alone, where the basic equip action's +1 had been added to it; an infernal
  vampire under a "does not unlock as normal" effect may still be unlocked for a pool (G00005, LSJ 20050114), where it had
  not been offered. A Soul Gem of Etrius drawing an imbued reads its starting life as its capacity and puts it, with
  the Gem, empty into the incapacitated region (LSJ 20060323), where an imbued had always gone to the uncontrolled region. Obedience
  is not offered once a slave has taken the acting vampire's place in the combat (`action.block_combat_cancelled`, ANK
  20171212); Beast, The Leatherface of Detroit, who cannot play action cards, can't play a location that is equipment from
  hand, but Vast Wealth's action gives him one (LSJ 20050413-1). Rötschreck's abort may still be replaced
  (`end_combat(abort: true, replaceable: true)`): Telepathic Tracking starts a new round or Psyche! queues a combat, and
  then its lock and torpor, now made as combat ends (`on combat_ends`), don't happen, the card staying on the vampire
  (RTR 20020501); the abort had closed the "combat would end" window.
  The rulings owed a scenario (2026-12-20) found: state B runs under sequencing, so once the acting Methuselah has
  passed with the block about to succeed, the blocker's Methuselah may still play a reaction other than a target change or
  intercept (`block.react`), and a blocker that locks during its attempt fails to block unless it was woken earlier
  (Visions of Zapathasura [OBF][PRE], G00136); a weapon struck with again in a round gets no second limited additional strike,
  where its strike had not been offered at all (Kpist m/45, whose additional strike is now only usable with the gun:
  `additional_strike(..., weapon:)`); Kevlar Vest's 2 against a gun strike may be split over two 1-damage gun strikes
  (LSJ 20081210).
  A block cost made after the attempt was declared (Tenebrous Form [OBT]) is asked of the blocker, who pays it or
  resigns the attempt paying nothing (G00088, LSJ 20031121-2); equipment with Discipline modes equipped by an effect
  (Magic of the Smith fetching an Inscription) runs at the highest mode the vampire meets (G00132); The Rack's chosen
  vampire's controller decides whether it gains the blood, the Rack's controller only while they control it
  (ANK 20200130-2); Lutz von Hohenzollern's pool is not burned once the referendum's effects have ousted his controller
  (ANK 20220808).
  A vampire laid low while another Methuselah controls it for good goes to that Methuselah's uncontrolled region and
  is removed from the game with them (ANK 20200408-2); an ability action directed with no Methuselah named (Succubus's
  steal) is directed at the controller of the minion it targets, so an ally it burns is burned by a (D) action (ANK
  20220507); "the basic level of any Discipline" (Ian Forestal, Infernal Familiar) meets one Discipline of a card, two
  such effects together no more (G00084, G00085); a draw up (Nicomedes) under Infernal Pursuit [CEL] brings its
  additional card with each card drawn (ANK 20180925-1); only a vampire may take the action to become Anarch (p. 24).
  A Ghoul Retainer uses its employer's Jar of Skin Eaters with no blood on it, not being its bearer (ANK 20171003);
  Shatter the Gate's card stays in play when its player is ousted, so its counters still burn pool (tag `outlasts_oust`,
  LSJ 20100206-2); Undele's referendum returns its cards by name, another copy coming back for one removed during
  polling (LSJ 20100917); Lord of Serenity [for] chooses its two vampires as it is announced and fizzles only when
  neither is in torpor any more (tag `fizzles_if_all_targets`, G00080); Barrenness [MAL] reads Orun's capacity before
  its minimum of 1 (ANK 20180719-1); Safe Passage's reaction surcharge leaves an imbued's reaction power alone.
  Mikael Birkholm takes the first aim from the top of his library as he strikes with a gun (`aim_from_library`), plays it
  as if from hand at no cost, and shuffles the library; none after an aim of his was cancelled (LSJ 20100511), and the aim
  may go on his Light Intensifying Goggles (LSJ 20100209). Pressing Flesh brings an imbued back as a zombie ally with no
  creed or virtues (LSJ 20100211), and takes no card burned while it stood for something else (`card.was_placeholder`,
  LSJ 20100325-2); it takes only allies burned from play. Under The Rising, pool an action card gives its own Methuselah
  needs the Edge or a victory point before the action as well as after it (Kindred Spirits, LSJ 20100206-2), and the
  predator ousting its prey takes the point before the pool (LSJ 20100208). Loving Agony [VAL]'s unlock is a grant usable
  until the combat ends (ANK 20180618).
  A card used from an Inscription is not played normally, so the vampire may still play its own copy in that action
  (ANK 20180627-1); the inscribed copy is offered beside the hand's ("from Inscription"). A weapon turned face down for
  the rest of the action (`face_down`: Dagger's and Kerrie's ranged strike) can't be used and is not burned by Baal's
  Bloody Talons or Cleave (LSJ 20100211-2); Baal's Bloody Talons is played once the melee strike is chosen. Triggers of
  a card tagged `ordered_by_acting` set off together during an action are ordered by the acting Methuselah (Tension in the
  Ranks, LSJ 20090208-2); Cleave's end-of-action burn is one of the action's own effects, ordered with the others.
  Powerbase: Barranquilla at 0 counters may first take one from the Church of the Order of St. Blaise (LSJ 20050105-1).
  Vlad Tepes chooses how he meets a title requirement: an action he may take as several titles is offered once for each
  ("as a prince"), and a city title met that way is of a city of his own (PIB 20150306), so Anarch Secession makes him its
  baron. Mustafa's votes are forced by the Toreador's controller (`coerce_votes(..., only:)`), the last one used having
  the final say (LSJ 20090304-2). Business Pressure is asked round again after any burn, one pool at a time if wished
  (RTR 19960530). Blessing of the Beast takes its cards before it is replaced (PIB 20150428). The acting minion's "after
  resolution" cards are offered in the after-combat window of a blocked action too, so Freak Drive comes before Momentary
  Delay (LSJ 19981028).
  Ensconced [VIS] makes the action fail but keeps it running until the end of the combat it starts
  (`end_action(fails: true, after_combat: true)`, LSJ 20070217), failed even after a Form of Mist continuation
  (LSJ 20070214-2). A contested card on a vampire stored by Descent into Darkness leaves the contest with it, its rival
  left alone, and contests again as the vampire returns (LSJ 20080816). Several "if blocked" effects are ordered by the
  acting Methuselah before any other card (G00105, ANK 20220116); copies of one card doing the same thing are not asked.
  Slake the Thirst answers any gain of blood of its vampire in the combat or action (`blood_gained`, `slake`,
  `Game.bloodGains`): its player picks the gain when there are several, one card's moves to a vampire counting as one
  (Redistribution, LSJ 20100203), the same gain again (LSJ 20100206-2), after a diablerie before its blood hunt (ANK
  20201228) and after the action's resolution (LSJ 20100325). Damage done at once to Ilomba and its bearer is ordered by
  its controller, Ilomba's loss now or after the bearer's damage resolution (LSJ 20090617-2). Strix [STR] is a reaction of
  the bled Methuselah once the acting one is done with the "would be successful" window; the bleed burns nothing but
  succeeds, the Edge gained, and its combat comes once the action has resolved, before the effects after resolution (ANK
  20200221). A delayed trigger whose condition names something that doesn't exist (an action's blocker when there is
  none) doesn't fire.
- Not yet: diablerie's Discipline, the end of combat's stages (below),
  the event pipeline's replacement stage, phase-level impulse windows outside the minion phase (the others
  are still asked once after the turn player, ENGINE-CONV-023).
  - **Found by the words of parameters** (`ParameterValuesTest`; the words are in the catalog, `docs/dsl.md`): the kinds of minion that a
    restriction or an intercept names are read in one place, `Statics.is` (Righteous Endeavor's intercept is against infernal minions,
    not against non-vampires); `kind_cost` knows weapons, off each cost the weapon has (Izhim abd Azrael, Jennifer "Flame61"
    Vidisania, ENGINE-CONV-027); `of_kind` sees what an ally is instead (`kind_instead`, Pressing Flesh); Kiss of Lachesis burns any
    retainer; Collapse the Arches follows any directed action (`combat.from_directed_action`). A trigger of a card is heard only
    while the card is in play: Cobra Fangs [SER] sets one that waits for that vampire's next turn, and Grasp the Ghostly stays in
    play with the equipment it marks (ENGINE-CONV-033).
  - **Nobody steals from themselves** ("You cannot steal a card from yourself", Rulebook p. 44, Steal): an ability that is an action or
    a referendum handing its card to the acting Methuselah whatever happens is not offered while they control it
    (`Abilities.stealsFromItself`: the Powerbases, Chronicle of the Lost Tribe, The Line, Marrakesh Codex, The Shard). What stands
    behind a condition or a choice is not looked at; Skaald, which is put on another vampire, says it in its script.

## Technology and modules (Design)
Java web app, following marginalia's stack (now the library llm-vaadin-commons): Java 25, Vaadin Flow, Spring XML (no Boot), Hibernate +
SQLite + Flyway, WAR on Jetty, Maven multi-module.

**The engine is not entity/repo/service shaped.** Bots need to simulate thousands of games per decision, so the
engine core is plain Java, with no Spring, JPA or proxies. It is deterministic (seed + agent answers → same game)
and has cheap state copies (in the end a deep copy of mutable state, see Engine kernel). Entity → repository → service is used only around it, for
persisted data.

```
vtes/
  pom.xml          parent
  vtes-cards/      card model + loaders (CSV, rulings YAML, KRCG json); pure Java
  vtes-dsl/        ANTLR grammar, parser, type checker, compiler → engine effects
  vtes-engine/     kernel: state, event pipeline, windows/impulse, agent questions; pure Java
  vtes-scripts/    the card scripts as resources (cards/library/<id>-<slug>.vtes, cards/crypt/...), one per card,
                   with CardScriptSources to load them; its tests compile every script, so a broken one fails the build
  vtes-bots/       agents: scripted (evaluation + search), LLM, later learned
  vtes-app/        Vaadin + Spring XML + Hibernate/SQLite/Flyway webapp
```

- **vtes-app entities:** `User`, `Deck` (+ `DeckCard`), `Game` (seed, seating, event log, conventions used),
  `JudgeRuling` (situation key → answer), `BotProfile`. Services: `DeckService` (import Amaranth/VDB/TWDA formats),
  `GameService` (runs the engine, persists the log), `RulingService`. UI: deck builder, game table (server
  push), judge console for open `RulingNeeded` questions.
- **Official card data is not in the database.** It's the compiled card scripts of `vtes-scripts`, loaded at startup into
  an immutable in-memory registry. Mutable data (decks, games, rulings) is persisted.
- **Custom cards** (playtesting new cards, card design) are just scripts: a user writes a card in the same language, it is
  stored in the database (`CustomCard`: owner, script text, version hash) and compiled by the same compiler with the same
  checks, and a game's registry is the official cards plus the custom cards its decks use. The rules need no change,
  since the engine only ever reads compiled programs. Custom card ids come from their own range so they never collide
  with VEKN ids, and the game log records each custom card's script hash like an official one, so replays still work
  after the card is edited. The registry, the checks and the limits, the cards in the database (`app.cards`: `CustomCardService`,
  `CustomCards` for the registries), their pictures (`app.cards.draw`, frames and fonts from the folder `card-assets`), the pages
  (`ui.cards`, `/cards`) and the ways to try a card (`TableSetup` and `TableFacts` in the engine, `CardCheck` in the bots, `CardTries`)
  are built, and so are their use in decks, games and saves (`Known`, `GameCards`, `SavedGames`) and the help for writing them
  (`ScriptHelp`, `/card-guide`): `docs/custom-cards.md`, ENGINE-CONV-043 and 044.
- **Idea, not built (2026-11-27): a legacy script set, the cards exactly as printed.** A second set of scripts beside
  `vtes-scripts` (say `vtes-scripts-legacy`, the same one-file-per-card layout), for playing a card as it was originally
  written: the Jyhad printing and other pre-errata wordings, **with no rulings and no errata applied**: the script follows
  the printed text alone (the `{…}` errata segments of the CSV dropped, the old text taken from the printing, e.g. the
  Final Nights Aabbt Kindred's "are not unique and do not contest"), and its `ruling` lines are not allowed. A game names
  its script set, the registry is built from that set (falling back to the current scripts for a card the legacy set
  leaves out, or not, a choice for the table), and the game log records the set and each script's hash as it does
  now, so a replay still finds the right version. What this needs: the printed text per printing (KRCG's `prints[]` has
  the sets, not the old text, so it is typed in or taken from scans), the drift test checking a legacy script against
  its printing instead of the CSV, and the engine conventions kept apart, since a convention that fills a gap the
  rulings later closed may read differently there. The kernel stays one: rules changes between rulebooks (Jyhad's
  rulebook vs V5) would be options of the base modules, not a second engine.
  **Madness of the Bard** belongs here too (noted 2026-11-30): its effect is a rhyme the table enforces, which no bot can
  take part in. It could be scripted for games among people only (no bot seat: the game refuses it otherwise), the app
  checking the rhyme (a rhyming dictionary, or the other players confirming it) and applying the card's penalty.
- **Decided (2026-11-25): `vtes-app` depends on marginalia's `marginalia-platform`** (`io.github.enerccio:marginalia-platform`,
  1.9.1 at the time of the decision; module `../marginalia/marginalia/platform`). It provides users/login, settings, AI model config,
  OpenAI-compatible inference, the Vaadin UI shell (workspace, dialogs, jobs, notifications), and `MockLLMServer`/`PlatformTestBase` for tests,
  so VTES doesn't build auth or LLM plumbing. Accepted cost: VTES follows marginalia's release cycle (pin the version, bump deliberately).
  **Moved (2026-11-29) to `llm-vaadin-commons`** (`io.github.enerccio:llm-vaadin-commons`, now 1.1.0, `../llm-vaadin-commons`): the
  same platform split out of Marginalia as a library of its own, packages `com.github.enerccio.llm.commons.*`, naming no
  application. VTES names itself in `META-INF/build-info/build-info.properties` (`application-name=VTES`,
  `application-id=vtes`): the id prefixes the platform's settings (`vtes.data`, `VTES_DATA`, `vtes.session-cookie`), the
  data folder (`~/.vtes`, as before), cookies, browser storage and backups (`vtes-*.sqlite`). The login line under the form
  is the app's (`VtesPage.getAppAdditionalInformation`: name and version). The library's `Resource` gained two columns,
  copied as the app's `V2__resource_extended.sql`. Existing logins are asked again (the cookie names changed); the stored
  data holds no platform class names, so nothing else moves. VTES now follows the library's release cycle instead.
  **1.1.0:** `V5__platform_1_1.sql` has the platform's new columns and tables (the card arbiter of a GPU, webhooks). Hibernate checks
  the tables of every entity, so the webhooks have their entities and tables, but no beans: the app offers no webhooks, no
  login of clients and no card arbiter. `VaadinSessionScope` is declared: a `ui.access` task runs on whichever thread unlocks the
  session, often a game's or a model's, and there too the session beans (`user`) are those of the page. `MigrationTest` starts the
  app on a database of version 4 with a user, a deck and a collection.
  The library is the Git submodule `llm-vaadin-commons`, so a commit of VTES names the commit of the library it is built with. It is a module of the
  reactor only with the profile `platform`: every application on it installs the same version 1.1.0 into `~/.m2`, so a plain `mvn install` must not put
  VTES's pin there unasked. The Docker build installs the pin into its own repository.
  **Only `vtes-app` (and the LLM agents in `vtes-bots`, behind an interface) may depend on it.** `vtes-cards`, `vtes-dsl` and `vtes-engine` stay
  platform-free, so the engine remains plain, fast Java for bulk simulation.
- **Built: `vtes-app`, a first view** (a WAR, `mvn jetty:run` in `vtes-app/`). Its Spring XML, persistence unit and
  migrations are its own, modeled on the platform's `test-application-config.xml` (the platform ships none): the platform's
  services and entities, the platform's two test migrations folded into the app's first one (`vtes-migration/V1__platform.sql`), and
  `VtesUserSetting` as the user settings. Data lives in `~/.vtes` unless `vtes.data` names another folder.
  Packages: `ui.main` (the bootstrap: initializer, servlets, app shell, and the pages, each a `VtesPage` behind the
  platform's login with the header: `/`, `/decks`, `/decks/<id>`, `/play`, `/computer-players`, `/replay` and `/strategy`; and `/linked/<token>`, which needs no login), `ui.decks` (the deck pages), `decks` (the users' decks), `statistics` (the saved games of a deck), `players` and `ui.players` (the computer players), `ui.play` (the play view), `ui.home` (the home page and the administration), `ui.replay` (the
  replay view and the canvas element), `replay` (plain Java around the engine: deck lists, bot games, snapshots),
  `images` (the card images), `suggestions` (the archive of winning decks), `domain` (entities).
  - **Home (`/`)**: what the app has (scripted cards, playable decks, the ways to `/play` and `/replay`) and, for administrators, the
    administration. **Update** (`UpdateTile`, the platform's `UpdatePanel` and `UpdateService`) is there on a Docker server whose update
    watcher has run: the version that runs (`git.properties`, written into the WAR by `git-commit-id-plugin`), the newest commit, the button, the log;
    app and watcher meet in the files of `update` in the data folder (`docs/deploy.md`). There is no HTTP API for it: the app has no page for API keys.
    `/health` (the platform's `HealthServlet`) is the container's health check. **Card images**: how many of the scripted cards' images are on disk, and a download
    of the missing ones. The download reads KRCG's card data (`static.krcg.org/data/vtes.json`, about 10 MB, streamed for
    each card's `id` and `url` only; the URLs aren't derived from names, e.g. `catalinavegag6.jpg`), then fetches each
    image in a background thread, its progress pushed to the page. The images are kept in `images` in the app's data
    folder, or the folder named by `vtes.images` (`jetty:run` uses the repository's `data/images`, the folder of
    `scripts/fetch_images.sh`). **The art is copyrighted**: never bundled in the app, and `/card-image/<id>.jpg` serves it
    only to a logged-in user.
  - **The replay view** (`/replay`; `/play` is the live game, below): 2 to 5 seats, a deck and a bot for each (decks from `data/decks/`, only those whose every card has a
    script; the others are listed with the reason), a seed, Play. The game is played to the end at once and kept as
    steps: each step is a decision that wrote to the log, with a `TableSnapshot` of the table after it. A step ends where
    the engine stops for the next question, since it writes the lines of a decision as it runs on (a play is logged as
    it resolves), so the log is read after `next()`, not after `answer()`. Back, forward, first, last, autoplay (a poll
    interval) and the arrow keys move through the steps; the log shows the lines so far, the current step's marked.
  - **The table is drawn on a canvas** in the browser (`frontend/vtes-table.js`, a custom element): the server sends
    only the snapshot as JSON. The seats sit around the table as at a real one, a regular polygon (two face each
    other), each turned toward its Methuselah, the camera's seat at the bottom read straight ("follow turn" moves the
    camera to the turn player; "flip cards" draws every seat upright in its place). A seat, from the middle out: cards
    in play, the ready region, the uncontrolled region beside torpor, the hand, then a line with the Methuselah. The
    wheel zooms around the pointer, dragging pans, a double click resets the view. Each card is drawn with its
    image once loaded (a coloured card with its name when there is none), and hovering a card shows it large. As at a
    table: a locked card is turned sideways, and **the cards on a minion are tucked under it**, each sticking out by its
    title band, a card on one of those further out (the tree flattened, nearest first); when the minion is locked the
    whole stack turns, so the titles stick out to the right. Counters sit on a card's top corner, inside the visible
    band for a tucked card: blood red, life green (allies, retainers, imbued; the engine doesn't run them yet). A replay is a finished game, so hands and uncontrolled regions are shown; a live game will draw
    one player's view (`PlayerView`).
  - **The play view** (`/play`, `ui.play.PlayView`, `play.LiveGame`): 2 to 5 seats, a deck for each, one seat "You" and the
    others bots, a seed, Start. The table is the replay's canvas, drawn for the person's seat: the other Methuselahs'
    hands and uncontrolled regions are cards face down with no id (`TableSnapshot.of(game, viewer)`). `LiveGame` runs
    the engine, answering the bots' questions, until it asks the person; the question goes to the canvas as a `Prompt`
    (the options with the cards each is about, read from the option ids: `LiveGame.refs`) and the answer comes back as
    the `vtes-answer` event (question number and option id, a stale number is ignored). On the canvas a card with options
    is highlighted and the first option is written on it, a click opens all of them, and a hand card can be dragged onto
    the table to play it; options that are not about a card on the table are buttons in the bar under the table, and "All
    options" lists every one. **What stops the game** (`Prompt.Mode`): `MANDATORY` (no way to decline: a forced hunt, a
    target, a contested title; orange, steady), `TURN` (the person's own phases: the game waits, nothing is required, "Next
    phase" or the N key passes; gold), `DECISION` (a block, the votes, the strike: the game waits for the explicit decline,
    as in Timing; gold), and `WINDOW` (everything else that is optional: reactions and modifiers in others' actions, the
    abilities of others' phases, and the unlock phase when only the Edge, abilities and triggers are left to use). A
    window does **not** wait: its cards flash lightly, a bar counts down, and the table passes for the person when the
    time (3, 5, 10 s or "wait for me", a setting) runs out; the timer stops while a menu is open or a card is dragged.
    **Acting implies passing**: in the person's own turn the options of the phases still to come are offered too, dashed,
    found by playing the question on a copy of the game with the phases passed (`LiveGame.later`); choosing one passes the
    phases in between (a master card dropped in the unlock phase skips the rest of it, the Edge with it) and, if the play
    is no longer there when its phase arrives, the person gets the question as it is, with a notice.
  - **Automatic games and games with a model** (`play.GameRunner`): with no seat "You" the game is automatic: the bots play it
    while it is watched, every card face up (`TableSnapshot.of(game, -1)`), each step that writes to the log staying on the
    table for a time (the Speed setting), with Pause and Continue; it ends at the replay's turn limit if nobody wins. A seat
    can be "Claude Sonnet" (`Bot.CLAUDE`, an `LlmAgent` with the deck's plan); its reasons are lines of the log in an
    automatic game, never in one a person plays. Both kinds of game run on a thread of their own, because a model takes
    seconds over a decision: `LiveGame.step` plays one decision and publishes an immutable `Frame` (table, question, log,
    result, who is thinking), the only thing the page reads, drawn by push. A person's answer goes to the same thread. Leaving
    the page or starting another game drops the decision in progress and ends the models' processes. A game of a person
    against the quick bots is played in the request, as before. `/replay` doesn't offer the model: it plays a whole game while
    the page waits.
  - **Computer players** (`/computer-players`, `ui.players.PlayersView`; package `players`, tables `computer_players` and `player_memories`): a name, who plays (a bot, an AI of the
    platform, or Claude for administrators), and for a model a few words on how it likes to play (300 characters). A player is its user's own or shared with every user, and goes to the trash first.
    On `/play` "Played by" lists them after the kinds of bots, and a named one sits at one seat only; the table, the "Played by" line of `/replay`, the save (a `player` line: id, name, memory and
    its version, never the text) and "Played by" in the numbers of a deck have its name, the last one it had. The page stands beside Play in the menu, since a player is made for a seat, while
    `/strategy` stays with the decks: what is known of one deck is in `DeckNotes`, what a player learned with any deck is in its memory.
    *A memory belongs to a player and a user* (`PlayerMemory`): a shared player remembers apart for each user it plays with. Only that user reads, changes, clears or forgets it and turns learning off, not even the
    player's owner, so notes about a person are read by that person alone, and nobody writes into what another's game is played by. The versions are kept, the last 20 (`Memory`), each with where it came from:
    a game, the person, or cleared. A bot has none, and the page says so.
    *It doesn't change during a game.* The version the game began with is in the prompt, also when the save is carried on; for another user, or when the player or its memory is gone, the seat plays on under its
    name without one and learns nothing.
    *Learning* (`Learning`) begins when the game is over, on a thread of its own, so leaving the page doesn't lose it. A game teaches once (by the save's id); one left in the middle, one that failed, and one whose
    model was lost teach nothing. A failed or useless answer keeps the memory as it was. Two games at once with one player are both learned from: one after the other for each memory, the second beginning from what the first wrote,
    and when a person changes the text meanwhile, the learning starts again once from the changed one.
    *Names are data*: letters, digits and a few signs, at most 40, unique for a user, and not the label of a bot. The text of a memory is in no log and in no exception (`Memory.toString`, `ComputerPlayersTest`), and in the kept
    chat of a game its place says only that it is left out, since every user can read that chat.
    *One local model a game*: a player's AI is the game's local model, also for the seats of "Local model"; two players with different ones are refused with their names, and the page warns while they are chosen. A shared player
    whose AI the user can't use is played by the AI the user chooses. Purging a user removes their players with everybody's memories of them, and the user's own memories.
  - **The action on the table** (`TableSnapshot.Stack`, `ActionState.stack/aims`): while an action runs, the cards played in it
    (the action card first, then each modifier, reaction and combat card, with who played it) are drawn in a strip beside
    the acting minion, and a curved arrow runs from the action to each of its targets: a Methuselah's name line (a
    bleed), a minion or a card, or a Methuselah's uncontrolled region or hand when the target is a card the viewer can't
    see (Govern the Unaligned's hidden vampire: the snapshot never sends its id to another viewer). A "D" marks a directed
    action. A card set aside for the action is shown in its strip, not among the cards in play. In a combat the two minions are
    joined by arrows both ways with the round and the range between them, and the round's strike cards join the strip. The strip
    has a tab that collapses it (the arrows stay) to see the cards below, and hovering one of its cards shows it large.
  - **Saved games** (`replay.SavedGames`, `SavedGame`): a game is its decks (as card ids), its seed and every answer by
    option id, which replay it exactly, in a text file of `games` in the data folder (`vtes.games` names another). The play
    view saves on the Save button, when the game ends, when another game is started and when the page is left; `/replay`
    lists them (the latest first; `/replay?game=<id>` opens one) and plays one again to where it was saved (`ReplayService.replay`). A save names the bot of each seat too,
    and by an `origin` line for each seat the deck's id and version (`SavedGame.Origin`; a save without them has the decks' names only).
    **A save the game no longer fits** (other card scripts, or an engine that asks something else) ends in `NoLongerReplays`, whose message is for the person: whether the cards or
    the rules differ, after which decision and on which turn. `ReplayService.Answers` finds it, for a replay, for carrying on in `/play` and for the numbers of a deck's games alike: an answer that is
    no option, answers left over at the end, or another end than the one saved. The pages show the message; it is no error in the log.
    **The bots play to their decks' plans** (→ Bots, deck plans) on `/play` and in the bot games of `/replay`, as in the deck tests (`CardLibrary.botPlan`;
    a model has its notes instead). A save has the plan of each such seat as it was, with the cards it may name (`replay.BotPlan`, a `plan` line), so the bots decide
    alike when the game is carried on, whatever became of the deck; a save without such lines goes on with bots without plans. A plan that can't be used is
    logged and left out. A replay asks no bot: it needs the answers only.
    **Claude is for administrators** (`play.ClaudeAccess`, asked by `/play`, `/strategy`, the assistant and the card writer): `claude -p` runs on the login of whoever runs the server.
    `LiveGame` gets the models of its seats from the page (`Map<Bot, Models>`) and begins no game with a seat it has none for, so nobody else's game reaches Claude. For
    others the choice is off with the reason; a saved game with a seat of Claude stays saved and can be replayed, and says why it can't be carried on.
    What the models of a game were sent and answered is kept beside it (`<game>.chat.gz`, `llm.Chat`). `/replay` shows it in a *Model
    chat* tab (`ui.replay.ChatPanel`): a row for each decision, the step's rows marked, a click opening the whole text and
    what was looked up, with a button to go to that moment of the game.
  - **Back and Forward** (the platform's `PageHistory`, started by `VtesPage` for every page): an open dialog is a step of the
    browser, so Back closes it as Esc does. A page's content that is a `PageHistory.View` has places of its own: on `/decks/<id>` the
    edit (`?edit`) and an older version (`?version=2`), so Back leaves the edit or returns to the version looked at before, and a
    reload comes back to the same place. The other pages stay at the address they were opened with (`/play?deck=...`).
  - **The users' decks** (`/decks`, `/decks/<id>`; package `decks`, tables `decks` and `deck_versions`): a deck is what is written about it
    (`StoredDeck`: name, author, description, tags, shared, the bots' plan) and its cards at every save (`StoredDeckVersion`, card ids
    with counts). A version's cards change only during the edit that began it; restoring an old one saves it again as the newest. A deck is private until its owner shares it
    with every user; others then look at it, copy and play it, and only the owner changes it (`DeckServiceTest`). The bundled lists stay files,
    shown read-only; `DeckShelf` puts all three kinds together for the seats of `/play`, `/replay` and `/strategy`.
    At the table and in the models' notes an own deck is called `<name> (<login>)`, so its notes are apart from a bundled deck's; a copy and a
    renamed deck take the notes along.
    **Deleting** puts a deck in the platform's trash; "Trash" on `/decks` (`ui.decks.TrashDialog`) lists the user's own deleted decks, each to be restored or, asked once more, deleted for good
    (`DeckService.thrown`, `remove`). `DeckTrash` (the platform's one `TrashPolicy`) says what goes with a deck: its versions, links, tests and conversations, and with a custom card. The reference of each of them to
    its deck must be nullable (`V9__purge_versions.sql`): the cleanup clears references before it deletes. The trash is not emptied by age; the platform has nothing for that.
    **Import**: pasted text, text files or a ZIP of them, several decks in each (`DeckImport`, `DeckList.readAll`), with a preview before
    anything is kept. A line that names no card is shown with the nearest names to choose from; left alone, it is kept with the deck as an unknown
    card (such a deck can be looked at and exported, not played). An official card without a script is no unknown one: `sets.txt` has the name, type and group of every card of the
    CSVs (`CardSets.Official`, `CardNames.official`), so it is counted, checked, kept and exported like the others, and the page says "no script yet: it can't be played" (`Cards.unscripted`);
    only the search doesn't find it. A **link of VDB** that carries its deck ("Deck-in-URL": the cards by id after the `#`) is read without asking the site (`DeckLink`); a link that
    only says where a deck is gets an explanation instead (`docs/webapp-roadmap.md` says why). **Export** is VDB's text. Card names are matched without accents, punctuation
    and the article, and by the CSVs' other names (`also.txt`); legality is `DeckRules` (Rulebook p. 3, `banned.txt`). `DeckListTest` holds
    both files to the CSVs.
  - **The deck editor and the collection.** "Edit the cards" on an own deck puts `ui.decks.CardFinder` (every card, with a search by name, text,
    type, clan, Discipline and level, group, title, capacity, cost, set and keyword: the engine's `CardSearch`) beside the deck; Enter adds the
    first card found. Every change is saved at once (`DeckService.edit`): the first one of an edit begins a version, the next ones change it, so an
    edit is one version, and none when it ends where it began. A version with a name, or a newer one from another window, is left alone and the edit
    goes on in a new version. Undo and redo last as long as the edit. A version's page says what changed since the one before.
    `/collection` holds the cards the user owns (`StoredCollection`), counted in the same finder, imported (a list, such as VDB's inventory
    export, that replaces or adds) or added a deck or precon at a time. Decks share the collection's copies, except that a deck marked "Built
    with my cards" keeps its own: `Holdings` counts what is free for a deck, and the deck pages say what is missing. Without a collection
    nothing is said about it.
    **On a narrow window** (up to 900 px) the parts of these two pages (finding cards, the deck, the tabs beside it) are tabs under the title (`ui.decks.Parts`). All parts are always
    there and the style sheet shows one, so turning a tablet loses nothing. The deck list leaves out columns by the window's width (`ui.PageWidth`) and on a phone (640 px) writes them under the name.
    `/replay` and `/strategy` have a layout of their own up to 900 px, and on a phone on its side (`ui.Panels`, the class `compact-page`): the page doesn't scroll, the table or the text has the room, the controls stay under it (on its side, the
    strategy's stand beside it), and the rest (the choice of a game or a deck, the look of the table, the log, the model's work) opens over it, one at a time. The same components are there on every window and the style sheet shows them, so
    turning the phone while a replay plays changes nothing on the server; what only a small window has (a slider, the turns, the speed) has the class `compact-only`. `vtes-table.js` has the same condition as the style sheet: there the seats
    lie one by one (*Seat by seat* turns that off), a finger moves the table, two make it larger, a tap on a card or a graveyard opens it. The canvas of `/play` takes fingers as well (one scrolls the page as long as the table isn't enlarged,
    a hand card is dragged to play it), but the page around it has no phone layout.
    The sets with the rarity of each card in them, the names of all cards and the precons (`CardSets`) are in `sets.txt`, written from the CSVs by `scripts/sets.py`: run it after a
    CSV refresh (`CardSearchTest` compares them).
  - **The numbers of a deck** (the *Analysis* tab beside a deck, `ui.decks.AnalysisPanel`; counted anew on every edit, about 1 ms a deck).
    They come from `bots.DeckAnalysis.of(deck, registry)`, plain records with no game played, so that suggestions and the assistant read the same ones:
    the crypt (capacities, clans, sects, titles and their votes), the library by type with its costs, each Discipline's cards against the vampires who
    have it, the other requirements, every card with who can play it, what the cards are for, and the exact chances for the first four of the
    crypt (Rulebook p. 14) and the starting hand of 7 (p. 7).
    `CryptFit` says **who can play a card**, from the compiled script as the engine reads it: any one mode is enough, with its Disciplines, the
    clan, the Path (a Sabbat vampire with none printed can take one) and what `requires` and `when ... if` say of the minion. A condition on the game (a range, a locked
    minion, Gehenna events) is no question to the crypt and passes; whom the card can be put on is not looked at. A card nobody can play as printed is looked at again with
    what the deck's own cards give (a Master: Discipline card, a title, a clan or sect, an ally that plays it) and with becoming Anarch (p. 24), so there are four
    answers besides "anyone": some or few (a quarter of the crypt at most), nobody as printed but with help, nobody, and not judged (a requirement such as "no title"
    or "2 of them" that can't be followed further). `DeckAnalysisTest` plays random and bundled decks and holds every card the engine
    offers to a vampire as printed against it.
    `CardRoles` says **what a card is for** (pool, bleed, stealth, votes, intercept, wakes, bounce ...) from the primitives its script calls, never from its text.
    The tabs beside a deck are `ui.decks.DeckTabs`: one is added with a name, a component and what to do when the deck changes, which is done only
    while the tab is in front. Pointing at a card never changes the tab; clicking one opens *Card*.
  - **The tests of a deck** (the *Test* tab, `ui.decks.TrialPanel` and `TrialResult`): the bots play the deck against the precons, the tournament
    decks or the user's own decks, alone or against another version of it (`bots.DeckTrial`, → Bots: deck trials). `trials.Trials` plays them in the background, on half of the
    machine's cores at the lowest priority (`-Dvtes.trial-threads=N`), shared by all users a game each in turn; a user's tests go one after the
    other, at most 5 open. While it is open a test is a run of the platform (`Runs`), so `RunCorner` shows it on every page with Open and Stop, and deleting the deck stops
    it. The platform's `Jobs` are about model requests, and it has neither a queue nor a place for such results, so those are the app's own. A stopped test keeps the games it
    has, and so does one the app is shut down in; one it was killed in is dropped at the next start.
    A `StoredTrial` (table `deck_trials`) belongs to who ran it and to the deck: others who see a shared deck don't see it, it is hidden with a deck in the trash and purged with
    it. It names the version it played, which is not changed any more (an edit begins the next one), and holds the fingerprint of its cards, by which the page says that it is not of
    the cards shown. Bundled decks can be tested too.
    A test can also be of a change nobody has saved (`Trials.Request.proposed`, "Test this swap"): the changed list against the version it is of, at the same
    tables. No version is made; the test keeps what was changed in words (`StoredTrial.proposal`).
  - **The saved games of a deck** (the *Games* tab, `ui.decks.GamesPanel`; package `statistics`): what happened in the games saved on `/play` in which the deck sat, of every version
    or of one: victory points with their spread, wins, ousts, who played it, its place at the table, the decks it met, its pool by round, and its cards seen, played and held against what chance would give.
    Every figure has its number of games beside it, a row of fewer than three is faint, under 10 games the page says that they are too few, and the pool is a table instead of a chart. Victory points and
    wins are counted as in the bots' tournaments (½ for being in at the limit, a win is two or more and more than anyone else).
    *Which games*: every user can replay every save, so all saves count, for a deck the user may see; a deck they may not see is "A deck not shared with you" (`PlayedGames`). A save with an `origin` line
    names its deck. Without one, a bundled deck is found by its name, a user's by its name at the table and the cards of one of its versions, or, renamed, by its owner and those cards as long as no other deck
    of the owner has them too. What stays in doubt is left out and counted, and so is a game saved in the middle, one that no longer replays (shown with the reason), a game saved twice, and for the other
    decks a game that ended when its person was ousted.
    *How*: `GameFactsReader` plays a save through once, without bots, in the background (two threads of the lowest priority) and `GameFacts` are kept as `game-facts/<save>.json` in the data folder, by a key
    of the save's content, the card scripts and the engine. The page shows the progress and what it has so far, and leaving it stops the work (`PlayedGamesTest`).
  - **Tournaments** (`tournaments.Tournaments`, `ui.tournaments`; `docs/draft.md`, Tournaments): played in the background one at a time, on the threads of the tests of decks. A game of one is a `LiveGame.timed`: it ends with a turn
    (`SavedGame.turns`, a line `turns` in the save), and goes on to its end when the person is out, so its result is that of the table. `Tournaments.Seat` is the person's place at it while their page is open
    (`/play?tournament=<uuid>`); the game is kept with every turn. A bots' game that is given up begins again from its seed, one with a model or an ousted person goes on from its save (`TournamentsTest`).
    Several people come by a link (`Signups`, `tournament_people`, V20; `docs/draft.md`, With several people): each table with one of them is held by `tables.Tables`, which tells the tournament when a game is over or somebody has left; `Tournaments.advance` finds from what is kept what is to be
    done next, under a lock of the tournament, and does nothing twice (`SharedTournamentsTest`). Pages and drafts are told with that lock released.
  - **Decks shared by link** (`decks.LinkService`, table `deck_links`; "Links" on an own deck, `ui.decks.LinksDialog`): `/linked/<token>` shows one deck, as it is now, to whoever has the link. It is the
    only page without a login, so it is a servlet of its own (`ui.main.LinkedDeckServlet`, `LinkedDeckPage`), not a Vaadin page: plain HTML without a script, no session for a visitor, and no work but
    counting the deck. It has the cards, the main numbers of `DeckAnalysis`, and the list as text (`/deck.txt`); a signed-in user also gets the card images, from `/card-image/` by its own rules, and a copy of the deck
    (`POST /copy`, with a key of the session against forged requests). **A visitor gets no images**: the art is served to signed-in users only.
    The owner chooses when making a link: until when it works, whether it names them (by login) as the author, whether it has the description, and which of their own custom cards it shows with name
    and text. Every other custom card (not chosen, added later, somebody else's) is a number, and so is one in the trash. The deck's author field, its tags and the bots' plan are never shown.
    The token is 192 random bits. It is stored as it is, so that the owner can copy the link again: who can read the table can read the decks. A token that is wrong, revoked or expired and a deck that is in the trash or purged
    give the same 404. Restored from the trash, a deck has its links again; purged, they go with it (`DeckTrash`). The answers forbid caching, search engines and the referrer, by which the address would get out;
    a failure is logged without the address (`LinkedDeckServletTest`).
  - **The suggestions for a deck** (the *Suggestions* tab, `ui.decks.SuggestionPanel`; about 20 ms a deck, on every edit while the tab is in front).
    They come from `bots.DeckAdvisor.suggest(deck, free)`, plain records (`Suggestions`) with the reason of each in words, so that the assistant reads the same ones.
    All of it is a comparison with other decks and is said so; the words "better" and "worse" belong to a test alone.
    - *The archive.* `suggestions.WinningDeckArchive` keeps KRCG's copy of the VEKN's tournament winning deck archive (`static.krcg.org/data/twda.json`, about 30 MB)
      as `twda.json` in the data folder, never bundled or committed; an administrator downloads it on the home page. A file that breaks off, is no JSON or has
      under 100 decks leaves the one before in place. `bots.WinningDecks` reads it as a stream in about 0.15 s, when a page first asks: 4,736 decks take about 1.5 MB, a card
      and its count in one `int`, with the deck's name, event and date (no player). An entry that reads otherwise than expected is passed over, a card without a script left out.
      The site puts its files under the Dark Pack agreement and names Paradox Interactive's copyright; `AdminPanel.credit` writes both on the page wherever the archive speaks.
    - *Alike decks.* `Likeness` of two crypts: half of it is the part that is the same cards, a quarter the clans, a quarter the Disciplines (a superior one counts twice).
      The decks with 0.45 or more are alike, up to 40 of them; the library has a say in which come first, since one crypt is played in several ways. When the libraries have little in
      common all the same (under 22%), the page says that the deck plays the crypt in another way. The deck itself (nine tenths of both parts the same) doesn't count.
      With fewer than 8 alike decks the gaps are measured against the whole archive, and nothing is said of what is played together; without an
      archive against the tournament decks of `data/decks`.
    - *Gaps.* For each purpose (`CardRoles`), each type and each Discipline of the crypt that no card uses: how many cards the deck has, against the middle half of the
      others at the deck's library size. Little is under their lower quarter, by 2 cards at least (5 for a type), and only of what they have at least 3 of. Types
      are compared with alike decks only, and those can have too much too. A card nobody in the crypt can play is a gap of its own. What fills a gap: cards the others play
      (a tenth of them at least) and more than a quarter of the crypt can play as printed, the most played first.
    - *Played together:* cards in at least a quarter of the alike decks that this one doesn't have, crypt cards too. The reverse are the cards that none of them
      plays, the rarest in the archive first.
    - Never a banned card, one that nobody can play, a vampire who breaks the group rule, or more than 90 library cards: a swap has a card to go out,
      chosen for a start (what nobody can play, then what the others play least, not the cards for a gap or the many copies a deck is built on). "Only cards I have free" keeps to `Holdings`.
    - *Apply* is a step of the edit, which it begins on a viewer. *Test this swap* plays 200 to 2000 pairs of games against the precons.
  - **The assistant of the deck pages** (the *Assistant* tab, `ui.decks.AssistantPanel`; package `assistant`): a conversation with a model about the deck
    as it is, and the full review (`docs/llm-deck-evaluator-prompt.md`). `Assistant` holds the work under way, `AssistantTools` what the model can do, `Briefing` what it is told, `TalkService` what is kept.
    - *It proposes, the person changes.* `propose_change` checks the cards, the copies and the deck's legality, and shows cards in and out with Apply and Discard. A change that
      makes the deck illegal goes back to the model, unless the person wants exactly that; then the page says what is illegal. The app adds what the model may leave out: cards nobody can play, copies
      not free in the collection, and the result of the test of that very change, or "Not tested". Apply is a step of the page's edit, with Undo, and is checked again against the cards of that moment.
    - *The deck is read at every call*, as the user (`InRequestScope` on the tools' threads), so rights are those of the page; when it has changed during an answer, the tool says so first.
      Tools reach that deck, the card data and the user's collection, nothing else; of another user's shared deck only the version and the description its page shows.
    - *A long conversation doesn't make a long prompt.* Each question is a new conversation for the model: one message with the last questions and answers (16,000 characters of them), the
      latest proposals with what became of them, the latest tests, what changed in the deck since the last answer, the deck, the question. What the tools returned is not kept between questions; the model looks it up
      again. The page keeps everything and draws a line where the model's memory begins. Within an answer, a platform AI with a small context drops the oldest results of its tools first (`PlatformModels`).
    - *Data and instruction* are kept apart by "| " before each line somebody wrote (name, description, notes, earlier messages), so no text can pass for the question; and by
      the tools, which can do no harm whatever the text asks for. Answers are Markdown shown by `SafeMarkdown`: HTML as text, links and images as words, so nothing is fetched or clicked.
    - *Budgets:* 4,000 test games a conversation (shown on the page), 30 calls an answer; the same call a third time is refused, and a model that goes on calling is ended.
      A test runs through `Trials` like the page's own, so it is on the *Test* tab too; when the answer ends or is stopped, its test ends.
    - *Who answers:* an AI of the platform, found again among the user's at every question, or Claude (`claude -p`, `ClaudeCli.Config.ASSISTANT`) for administrators, checked by `Assistant` itself (`ClaudeAccess`). Failures are told in words (`Assistant.words`).
    - *It runs on* when the page is left: a run of the platform (`Runs`), Stop on every page, one question a deck and three works a user at a time. Conversations and reviews are rows of `deck_talks` that belong to
      the user and the deck, deleted with it.
  - **The model that writes a card's script** (`CardWriter`, `CardWriterTools`; the *Assistant* tab of a card's page) is made like the assistant: it proposes a script that compiles, the person uses it or not. Its tools, limits and what it was
    measured to be worth: `docs/custom-cards.md` → A model that writes the script. Both pages choose who answers with `ui.AnswererPicker`.
  - **The strategy page** (`/strategy`, `ui.strategy.StrategyView`): has a model work out the strategy it plays a deck by
    (`DeckStudy`, `docs/llm-player-prompt.md` → Working out a strategy), on a thread of its own, with every tool call shown as it is made. The
    result is a draft in the editor until it is kept (`DeckNotes.keep`); the lessons of the deck's games are on a tab beside it. Claude's
    and the local models' strategies are apart. Leaving the page or *Stop* closes the model's client.
  - **Tests of products** (`producttests.ProductTests`, `ui.decks.ProductTestView`; `docs/draft.md`, Testing a product): bots draft, build and play in the background, one test at a time on the same threads. The play is `bots.draft.ProductRuns`
    without anything of the app; a run is a line in a compressed file, its games are played again when one is opened (`replay?game=<test>/d<draft>-r<round>-t<table>`) and must come to the kept result.
  - **Drafts** (`drafts.Drafts`, `ui.decks.DraftView`; `docs/draft.md`, The draft): a person picks, the computer players (`bots.draft.DraftBots`) answer in the same call, and what was picked is kept before the page is told. The page gets a `Seen`, never the
    others' cards. The clock of a pick runs on a thread of its own while a page follows the draft. The games are `Tournaments` with a sheet that names the draft and its recursions; one round at one table is a single game (`DraftsTest`); the host can begin one that all people of the draft play together (`Drafts.play` with the times of the tables).
    Several users can draft together (`draft_people`, V18; `docs/draft.md`, Several people in one draft): one lock for each draft, kept before anybody is told, each page told only of its user's seat (`SharedDraftsTest`). What a page does when another user changed
    something goes through `ui.PageTask`; the platform's `VaadinSessionScope` has it done as the page's own user whatever thread Vaadin runs it on.
  - **Resuming a saved game** (`LiveGame.resume`): an unfinished game, a person's or an automatic one, is carried on in `/play` (Resume,
    or "Carry on playing" in `/replay`, which opens `/play?resume=<id>`). The game is played again from its answers;
    each bot is asked its old questions again and its answer thrown away, the saved one given, so that what it
    remembers (a block already attempted, its random numbers) is as it was (a model isn't asked again: `LlmAgent.skip` gives it back its reasons and summaries from the kept chat), and the game goes on as if it had never
    stopped (`LiveGameTest`: the resumed game and the original stay the same, answer for answer). It then stops at the
    question the person was looking at, and saves to the same file. A save from before the bots were written down gets
    rule bots.
  - **Several people in one game** (`LiveGame`, `SeveralPeopleTest`; the table around it, its rests and clocks: `docs/shared-table.md`). `LiveGame.prepare`, `timed` and `restore` take the people as seat → login. The engine asks one seat at a time, so there is one open question;
    what is each person's own is their waiting play of a later phase, notice, wait of the windows (`graceMs(seat, ms)`) and the numbers of their questions (a common count would tell how often the others were asked). `answer(seat, seq, option)` changes nothing unless that seat
    is asked that question. `frame(seat)` is all that may be sent to a person; `log()`, `answers()`, `warning()`, `game()` and `toSave` are the server's. `GameRunner` takes `answer`, `leave` and `graceMs` with the seat from any thread and does one after the other.
    **What a seat may know**: the table is drawn for it (`TableSnapshot.of`); the log is the engine's *as that seat reads it* (`Game.log(seat, from)`: a line about a card that only some saw, one looked at, one that goes from hiding to a crypt or an uncontrolled region or is drawn from
    another library, names it to those only; `Game.log()` has it all, for a replay); an option about a card the person can't see has its place for its id, not the card's number; a play of a later phase with a card that is not drawn yet is not offered; a part of a custom card that could
    not be run is named only to those who have the card in sight; a frame names whom the game waits for only when all can see that it is theirs to decide. For one person with bots the log and the options are made the same way, but they are told which model thinks.
    **Leaving** (`leave(seat, bot)`): a scripted bot takes the seat, led through the game so far on a second copy so that it remembers what it would, plays to the deck's plan and answers the open question if it was that seat's. The save has a line `left` with the seat, the
    number of answers by then and the bot; carried on, the bot follows from the start and takes over at that answer. In a game that is no tournament's the last person still in it can't leave.
    **Saves**: `SavedGame.humans` are the seats of the people (the line `human`: `2`, `0,3`, `-1` for none, so a game of one person is written as ever), `people()` those who didn't leave. A game of several that is not over is *withheld* (`SavedGame.withheld`): its replay is refused to
    everybody (`ReplayService`), it is not in the list of `/replay` and not in the numbers of a deck's games.
    **Together** (`together()`, for `SharedGame`): not only who is asked can choose. `settle` finds, on a copy in which all pass, the windows up to the next thing that happens (`ahead`), and each person has the prompt of theirs at once; what they choose is given when the game comes to that
    question, if it is still the same one. A decision that is there only because of a card in the hand counts as a window. `skip` and `mute` have questions passed that a person doesn't want.
    **Hidden cards somebody may look at** (`Game.looks`, `Game.Look`): the engine writes down for a seat what it was shown (a hand, the top of a library or crypt, cards of an uncontrolled region), with a line in the log that names the cards for that seat only; a hand that lies open and a
    top card one may always see are on the table or in `Frame.sights` as long as they are. `Frame.looks` has them for the page (`LooksPanel`: shown once by itself, and again with *Cards you saw*). A save doesn't have them: they come again as it is replayed.
  - **Resources by index, not by scanning.** Each set of files has a list, one file per line, and the loaders read each
    file by name, the same in a folder, a jar or a WAR in any container: `cards/index.txt`, written by the vtes-scripts
    build (`CardScriptSources` walks the folder only when the index is missing, an IDE build), and
    `data/decks/index.txt`, committed with the deck lists and bundled with them as `decks/` (a test fails when a deck file
    has no line or a line no file). A folder named by `vtes.decks` replaces the bundled decks and is read by its own
    `index.txt` the same way (`jetty:run` points it at `data/decks`); a missing folder falls back to the bundled ones.
  - Not yet: refreshing images after errata (the download fetches only missing ones), the simultaneous
    windows for several people.

## Card scripting (Design)
- Card behaviour lives in an **external DSL** (ANTLR 4, `antlr4-maven-plugin`) and is compiled to engine
  effect objects by visitors. Reasons: LLM-drafted scripts can be parsed, type-checked and scenario-tested
  automatically; static analysis can extract windows, targets and effects for coverage reports and bot move
  generation; scripts are sandboxed and portable; and they stay close to card text, so players can review them.
- **The script is the card.** Its data (type, text, costs, clan, disciplines; capacity, sect, title for vampires; life,
  strength for allies) is in a `traits` block, so the engine reads one source. The VEKN CSVs are only imported
  (`ImportCards`), and a test reports drift between scripts and CSV after a refresh. The checks of behaviour against
  wording read the script's own `text`.
- `native "id"` is the escape hatch to a registered Java class, for cards the DSL can't express (aim for about 5%).
  Each native card is a sign the DSL is missing a primitive.
- Card scripts are compiled at build time, so a broken script fails the build.
- **The language is explained once.** What a word means is a sentence of the catalog; the app's help, the IDE plugin's word list and the reference of the manual (`manual/`, for people who design cards) are
  made from it, and tests fail when a copy in the repository is older. The manual's examples are compiled and tried by a test (`docs/dsl.md` → The manual).
- **Built** (`vtes-dsl`, language reference in `docs/dsl.md`). The primitives came from scripting the 62 Milestone 1 cards
  (both V5 precons) plus Rötschreck, instead of a made-up 50-card sample. Decisions:
  - **Every primitive is a plain call** checked against a catalog (`catalog/Catalog.java`: primitives, properties, timings,
    constants, with doc strings). The grammar holds only structure (members, statements, expressions), so a new primitive
    needs no grammar change. The catalog is the list of things the engine must implement.
  - **Compiled to an IR**, not to engine objects: `Ir.CardProgram` records with every name resolved and every expression
    typed. The engine (not written yet) interprets the IR. That keeps `vtes-dsl` free of engine code and lets bots and
    coverage tools read the same IR.
  - **Statement order is sentence order** (ENGINE-CONV-002): separate statements are separate steps; `together { }` is an
    "and" group. A lock that is a cost goes in `cost { }`, a lock that is a step in `effect { }`.
  - **Scripts are checked against their own text**: the mode markers (`[pre]` / `[PRE]` / `[REACTION]`), keyword tags
    from the first line ("Infernal." anywhere in it), "Do not replace until", the `disciplines` trait, no rules on a card
    whose text has some (a `requires`, a `limit` or a `target` alone is no rule: the importer writes `requires` from
    "Requires a ..."), a political action with neither `passes` nor `terms`, a `stealth(+1)` on a political act that is
    +1 stealth already (Rulebook p. 22; an action card says its own), and cited rulings (they must be the card's or its
    groups'). Separately, drift from the CSV is reported.
  - **Names are bound by context**: the card type and the `when` window decide what `this`, `action`, `referendum`,
    `combat`, `opponent`, `blocker`, `damage` mean; using one that is not bound is a compile error.
  - **Versions**: each card program carries a hash of its script, and the script set one over all cards, for the game log.
- Still open: the default window of each card type (the IR leaves `when` null, so the engine decides), and how the
  engine applies modifiers written in an `effect` (they last the current action by default).

- **One file per card**, in the `vtes-scripts` module (`cards/library/`, `cards/crypt/` on the classpath, named
  `<id>-<slug>.vtes`, enforced by the compiler), not per
  deck: a card is scripted once but can be in many decks, and deck lists already live in `data/decks/`. Each card gets
  its own diff and history, matching its own version hash; coverage is whether the file exists. Vanilla vampires get
  a script with only their traits, so "looked at, nothing to do" is recorded, not inferred; a script with no rules on a
  card whose text has some is an error.

Rötschreck in the language (`vtes-scripts/.../cards/library/101654-rotschreck.vtes`):
```
card 101654 "Rötschreck" {
  tags out_of_turn, frenzy
  when strike_declared
  target v: vampire where combat.involves(v)
    and combat.strike_of(combat.opponent_of(v)).declared_aggravated
    and combat.strike_of(combat.opponent_of(v)).effective_at_range
  effect {
    put_on(self, v)
    end_combat(abort: true, replaceable: true)
    on combat_ends { together { lock(v); send_to_torpor(v) } }
  }
  static { does_not_unlock(bearer) }
  on unlock_phase(bearer.controller) { burn(self) }
}
```

### ENGINE-CONV-018: a card with stealth and something else is usable only when the stealth is needed (Convention)
Stealth "can be added during an action only when needed", and intercept likewise (Rulebook p. 26). The rulebook doesn't say
what happens to a card that gives stealth **and** something else. Bonding [DOM] ("+1 stealth and +1 bleed") has a ruling:
it "cannot be used if you do not need the stealth at the time you play it" (TOM 19951109). The engine applies that to every
such card: a card whose effects add stealth (or intercept) is offered only when that is needed, and then all of it
applies, the bleed included. Only the Bonding case is ruled; the rest is by analogy. A card that says "even if not
needed" (`stealth(+1, even_if_not_needed: true)`) is offered any time. A card that lowers the opponent's stealth or
intercept (Perfect Paragon [PRE]) is not adding any, so it is usable at any time before resolution (LSJ 20020612).
During a block attempt the blocker's Methuselah may also play the reactions of their other minions that give another minion
intercept (Organized Resistance, Babble [dem], Netwar [dem], Tourette's Voice [mel]; the rulebook's example with Ayelech, p. 28 of the
PDF), and then only the blocker can be chosen for it (`Prims.interceptFor`, `onlyBlocker`). Each minion may play its own copy, and the
intercept adds up. Not yet: a third Methuselah giving the blocker intercept (Tourette's Voice [MEL] "give a minion").

### ENGINE-CONV-020: a master card's cost is paid as its effect resolves (Convention)
Villein: "Pay the cost (if any) at the same time you gain pool from it, you do not get ousted in between" (LSJ 20020620).
The engine applies that to every master card: its pool cost and its effect are one batch, so a Methuselah who pays their
last pool for a master card is ousted only if they still have none once the effect has resolved. Only Villein is ruled.

### ENGINE-CONV-021: the blocker of a leave torpor action locks (Convention)
A successful block has two simultaneous consequences: the blocker locks and combat begins (Rulebook p. 26). Leave torpor
says only that "there is no combat" and that the blocking vampire may diablerise instead (p. 23); it says nothing of
the lock. The engine reads "instead" as replacing the combat only, so the blocker still locks, whether it diablerises or
not. No ruling found.

### ENGINE-CONV-022: a static's own condition reads values without statics (Convention)
A static that depends on a value other statics change (Fueled by Heart's Blood counting vampires by capacity while
Wormwood caps capacity) would read itself in a loop. The engine evaluates the conditions and amounts of statics with no
statics applied, the layer below them, as linked attributes do (ENGINE-CONV-004). The rules give no dependency order.

### ENGINE-CONV-023: the other Methuselahs' phase abilities come after the turn player's (Convention)
Sequencing applies at every stage (Rulebook p. 8), so another Methuselah may use an ability "during your unlock phase"
(Keith Moody: "your prey can burn the Edge ...") whenever they get the impulse. Until phase-level impulse windows are
built (see Effects with no timing), the engine asks the other Methuselahs, clockwise, once the turn player is done with
the phase (`OthersInPhase`), and the phase ends after them. It's the order sequencing gives when the turn player plays
first and then passes; what it leaves out is the impulse going back to the turn player after another Methuselah's use.

### ENGINE-CONV-024: a title contest ends at once when a rival goes without yielding (Convention)
"If all other vampires contesting a title with your vampire have yielded the contest, then your vampire acquires the
title during your next unlock phase" (Rulebook p. 18). The rulebook says nothing of a rival that stops claiming the
title another way: burned (Arika with her Praxis Seizure, the Soul Gem bringing the next one), its title card burned,
sent out of play. The engine waits for the next unlock phase only after a yield (and after a rival gains another title,
which yields the contested one, p. 39); otherwise the contest ends at once, since there is nothing left to contest. No
ruling found.

### ENGINE-CONV-025: a fizzled action's cost (Convention)
The rulings say that an action that fizzles because of its target or its requirements "is considered successful" and
"cost, if any, is paid" (G00078, G00079). The one ruling that lists a cost that "can't be paid in full" among the reasons
to fizzle (G00077, ANK 20220218) doesn't say what is paid then. The engine pays **nothing** in that case: a cost is paid
in full or not at all, as only a vampire with enough blood, or a Methuselah with enough pool, can play a card with that
cost (Rulebook p. 8). In every other fizzle the whole cost is paid.

### ENGINE-CONV-026: when the "being ousted" window opens (Convention)
"Give pool to a Methuselah with no pool to keep them in the game" (Life Boon) has to come before the oust, and the
rulebook says only that a Methuselah who runs out of pool is ousted (p. 37), with no window. The engine holds the oust back
only when another Methuselah could play such a card, and opens the window at the next step boundary (after the effect
or the batch that emptied the pool), offering it under sequencing from the turn player, the impulse going back to the
first after any card. Then every Methuselah still at 0 pool or less is ousted at once, as one batch (p. 38), whether the
pools emptied together or not while the window waited. With nobody holding such a card, ousts are immediate as before.
No ruling covers the order.

### ENGINE-CONV-027: "X fewer blood or pool" comes off both costs (Convention)
Erebus ("Wraiths (allies and retainers) cost Erebus 1 fewer blood or pool") and Kuyén ("-1 blood or pool") have no ruling on a
card that costs both blood and pool. The engine reads "blood or pool" as whichever costs the card has, so the reduction
comes off each: a wraith costing 3 pool and 1 blood costs Erebus 2 pool and no blood. A cost never goes below 0. A card
that names one (Grimgroth: "2 fewer pool", `kind_cost(..., of: "pool")`) reduces only that one, so a mage's blood cost
stays. No ruling found.

### ENGINE-CONV-028: a contested card that was on a minion (Convention)
A contested card is out of play (Rulebook p. 17), and the rulebook doesn't say where a card that was on a minion (equipment,
Secure Haven) goes when it wins its contest. The engine puts it back on that minion if it is still in play and still
controlled by the card's controller, in torpor too (a Secure Haven is not burned when its vampire goes to torpor while
contested, RTR 19960124); otherwise it is burned, as a card whose bearer leaves play is. No ruling covers the second case.

### ENGINE-CONV-030: an out-of-turn master card played on your own turn (Convention)
"You cannot play an out-of-turn master card on your own turn", and playing one uses "a master phase action from your
next master phase"; "you cannot play a second out-of-turn master card before your next master phase" (Rulebook p. 9).
Emergency Preparations lifts the first rule only ("you may play this card during your minion phase"), and no ruling says
what it costs then. The engine keeps the other two: played in your minion phase it uses a master phase action of your next
master phase, and it is your one out-of-turn master card until then (so not offered if you played one since your last
turn, and none can follow it). No ruling found.

### ENGINE-CONV-029: Ravnos Carnival's counters announced with a blocked action (Convention)
"How many counters are used from the Carnival must be announced as part of the terms of the action" (RTR 20111202), and an
action card's cost is paid only if the action succeeds (Rulebook p. 25). No ruling says what happens to the counters when
the action is blocked. The engine burns them as they are announced (they are the cost of the Carnival's ability, paid as it
is used, like The Shard's lock), so a blocked action loses them though its blood cost is not paid. An action cancelled as
it is played announces none: the announcement comes after the "as played" window.

### ENGINE-CONV-031: Ritual of the Bitter Rose comes before the diablerie takes the blood (Convention)
"Only usable when a vampire is being burned either by diablerie or while in combat with this vampire. Each ready vampire you
control gains blood equal to the amount of blood on the burning vampire" (Ritual of the Bitter Rose). The ruling says it "can
be played after a diablerie, before the blood hunt" (ANK 20201228), but by then the diablerist has taken the victim's blood
(Rulebook p. 34), so "the blood on the burning vampire" would always be 0. The engine follows the user's reading: the card is
played **as the diablerie begins, before the diablerist takes the blood** (`diablerie_begins`, a window of the diablerist's
controller), so every ready vampire of that Methuselah gains the victim's blood, and then the diablerist takes it as usual.

### ENGINE-CONV-032: a card won at an auction with nowhere to go (Convention)
"If an equipment, retainer or location on a minion changes controller, the new controller chooses a new target they control
for them" (Malkavian Time Auction, LSJ 20030606). No ruling covers a new controller with no ready minion that may hold the
card. The engine burns it, as a card on a minion is burned when its bearer leaves play. No ruling found.

### ENGINE-CONV-033: rules carried by counters (Convention)
Vampiric Disease puts a disease counter on a vampire, and the counter carries the rules ("a vampire with a disease counter
cannot gain blood by hunting", the spread in combat, the blood at each unlock), while the master card itself would go to the
ash heap. The engine keeps the card in play as the holder of those rules: one copy for every disease counter, a second copy
played going to the ash heap once its counter is placed. A rule then depends on that card staying in play (its controller
ousted removes it). No ruling covers it.

### ENGINE-CONV-037: Choir burns as the influence phase ends (Convention)
Choir: "Burn this card during your influence phase", and Hanging Fermata: "Only usable during your influence phase ... No
cards named Choir are burned during this influence phase". Neither says when in the phase, and no ruling does. The
engine burns Choir as its controller's influence phase ends (`influence_phase_ends`), so a Hanging Fermata played at any
time in that phase keeps it, its counter cleared for the next phase.

### ENGINE-CONV-039: who answers the burning of an incapacitated imbued (Convention)
The imbued appendix: after an incapacitated imbued is burned by an action, "each ready imbued may burn 1 conviction to inflict 1
unpreventable damage on the acting minion". It doesn't say whose imbued. The engine reads "each" as every ready imbued at the
table, the acting minion's controller's included, asked Methuselah by Methuselah from the acting one clockwise, each imbued once.
No ruling found.

### ENGINE-CONV-038: a card that replaces itself under Visit from the Capuchin (Convention)
"If an effect prevents replacement (Visit from the Capuchin), then there is no opportunity to use the card's replacement
text" (Roll, LSJ 20080723), but a later ruling on the Capuchin says that with another replacement effect (Steely
Tenacity, a card of the same group, G00089) "you choose which applies" (ANK 20200905). The engine follows the later
ruling: both "instead" effects are offered, and the drawing Methuselah picks one (Roll back to hand, or a counter burned
from the Capuchin).

### ENGINE-CONV-040: Parijat's library cost for a block card that is cancelled (Convention)
While Parijat, the Dark Oracle is ready, a minion burns the top card of its library to attempt to block a wraith or zombie
ally. Two rulings disagree on a card that declares the block (Eagle's Sight) and is cancelled as it is played: the cancel
group says its cost "must be burned, even if Eagle's Sight was canceled" (G00155, ANK 20260216), and a later ruling on
Parijat says the cost "is paid if the card is not cancelled and after the replacement card has been drawn"
(ANK 20260317). The engine follows the later ruling: the card is burned as the block is attempted, after the card's
replacement, so a cancelled block card burns nothing.

### ENGINE-CONV-036: what "stun" means (Convention)
Mind Numb (Ancient Hearts) says "Stun an unlocked vampire", and neither the V5 rulebook nor the rulings define stun. The
engine reads it as: the vampire locks and does not unlock as normal in its controller's next unlock phase (`lock` and
`lasting next_unlock { does_not_unlock }`), as On the Qui Vive's ally. Needs a source.

### ENGINE-CONV-035: damage outside combat has no prevention step (Convention)
Damage dealt outside combat (Charnas the Imp's 1 damage to its employer in their unlock phase) is resolved at once: the
mend step, then torpor or burning (Rulebook pp. 31-32). The rulebook describes prevention only in combat's damage
resolution, and no card the engine runs prevents damage outside combat, so there is no window for it. A card that does
(an ability "prevent 1 damage" with no combat timing) will need that window. No ruling found.

### ENGINE-CONV-034: "does not gain any blood from the hunt" after the hunt (Convention)
Masquerade Endangered is put "on a vampire who successfully hunts", so it is played once the hunt has succeeded, and "this
vampire does not gain any blood from the hunt": the engine burns the blood the hunt gained (`action.hunt_gain`) as the
card is played. The hunt stays a successful one for what has already read it. No ruling covers the order.

### ENGINE-CONV-019: the Edge of an ousted Methuselah (Convention)
The rulebook says the cards an ousted Methuselah controls are removed (p. 37), but the Edge is not a card and nothing says
what happens to it. The engine returns it to the central area, uncontrolled, as when it is burned for a vote (p. 28).

### ENGINE-CONV-008: "each" is simultaneous (Convention)
`for each` in a script acts on every match at once, as one event batch ("each Methuselah burns 1 pool for each point",
Kine Resources Contested). So ousts it causes are simultaneous (the VP-without-6-pool rule, Rulebook p. 37, applies). The
rulebook doesn't define "each" as simultaneous; a card that means "one after another" needs an explicit sequence.

### ENGINE-CONV-009: Enchant Kindred's target is hidden (Convention)
Govern the Unaligned [DOM] has a ruling that the target vampire is not revealed (LSJ 20010108), so it is chosen as the
action is announced and kept hidden. Enchant Kindred [PRE] has the same text shape ("+1 stealth action. Add 2 blood to a
younger vampire in your uncontrolled region.") and no ruling. The engine treats it the same way, by analogy.

### Bleeding any Methuselah: Kindred Spirits (101055)
"[dem] (D) Bleed any Methuselah. Gain 1 pool if the bleed is successful (for 1 or more)." No rulings. The rulebook already covers it, so it needs only
a target choice on the action (`act bleed directed at m: methuselah where m != you`):
- A bleed's default target is your prey, but "some cards or effects may allow or force you to bleed a Methuselah other than your prey. You can never bleed
  yourself" (Rulebook p. 20). So **the bleed module reads `action.target`, never "prey"**.
- Directed, so **only the targeted Methuselah may block** (p. 25), and they get the impulse first (p. 8). Your prey and predator can't block it.
- The Edge goes to the acting minion's controller on any successful bleed, whoever the target is (p. 20). "(for 1 or more)" restates that a bleed for 0
  is not successful (FAQ p. 46), so `action.bleed_successful` is exactly the rulebook's successful bleed. The card's own effect runs after the bleed resolved.
- Cards that say "bleeding you" (Deflection) match any target. A card that says "your prey" needs `action.target == you.prey`, never a hidden default.

### A vampire treated as an ally: The Grandest Trick (100849)
Kiasyd action modifier, "Only usable when an action is announced" (group G00052). "Vampires cannot block this minion. This acting vampire is treated as a
mortal ally for the duration of the action… Only usable on an action that doesn't cost blood or require a vampire, clan or Discipline." Its 2 blood are paid
as it is played, while it is still a vampire. Script: `when action_announced`, `requires` on the action's cost and requirements (`costs_blood`,
`requires_vampire`, `requires_clan`, `requires_discipline`; basic hunt, political action, rescue and diablerie need a vampire, Rulebook pp. 20–23),
then two steps: `cannot_be_blocked(this, by: vampires)` and `treated_as_ally(this)` (lasting the action). So only allies may block it.
- **Built** (`CardInstance.asAllyAction`, `Game.asAlly`): for the action it was played in, `is_vampire` is false and `is_ally` true, the vampire
  has no Disciplines of its own (`Game.has`; an "as if" grant still applies) and no starting life. The action's `costs_blood`, `requires_vampire`,
  `requires_clan` and `requires_discipline` are read from its card, or for a basic action from its kind.
- Rulings: as an ally he has **no starting life** (Vagabond Mystic can't restore any, LSJ 20011214-1); an **"as if" grant** (Ian Forestal, Mata Hari)
  still lets him play Discipline cards, as an ally playing as a vampire would, paying blood costs in life (LSJ 20070301); **Left for Dead** works on him (LSJ 20100527).
- Combat: he takes damage as an ally (aggravated counts as normal, 1 life per point) and is **burned at 0 life**, never sent to torpor, so no diablerie.

### ENGINE-CONV-010: what a vampire keeps while treated as an ally (Convention)
The card lists examples ("etc.") and the rulebook only defines the opposite case: an ally playing a card "as a vampire" is a vampire only for that card's
own effects, not for effects of cards in play (Rulebook p. 11). The Grandest Trick is a state of the minion for the whole action, so **every effect sees an
ally**. The engine:
- **pauses** the attributes only vampires have (capacity, clan, sect, title, Disciplines) and the effects of cards on it that need a vampire (title votes,
  "this vampire gets…"), as in ENGINE-CONV-007. Cards and counters stay on it, and everything resumes when the action ends.
- treats its blood counters as life (no capacity, so nothing drains). When it is a vampire again, blood above capacity drains as usual.
- doesn't let "vampire" targets or conditions (younger vampire, capacity checks) match it during the action.

### Rulings storage (Design)
- Upstream `data/rulings/*.yaml` is read-only and never edited; it is refreshed by script.
- Our annotations: `vtes-engine/src/test/resources/rulings-coverage.yaml`, one entry per ruling, linked by the card
  (or the group, for a group ruling: annotated once for all its cards) and a hash of the ruling text, because upstream
  has no stable ruling IDs; a reference tag is kept for people. A changed text shows up as stale. `status`: `tested`
  (`scenarios`: test methods, which must exist and not be disabled), `convention` (`convention`: an ENGINE-CONV of this
  document), `not-testable` (`why`, and `needs`: the card ids it waits for; once all are scripted the check asks for the
  scenario), `todo` (`why`: what it waits for, usually a kernel piece). `RulingCoverageTest` checks it, in place of the
  JSON Schema first planned, and fails on any ruling of a scripted card (its own or its groups') with no annotation;
  Monocle of Clarity, left unported on purpose, is covered too, its rulings saying why. Scenarios written for rulings no other scenario covers are in `RulingsTest` (Milestone 1) and
  `DeckRulingsTest` (Milestones 2 and 3), `GangrelDecksTest` (Milestone 5), `MagebabesRulingsTest` and
  `CaineRulingsTest` (Milestone 6).
- Judge answers from the escape hatch use the same pattern: situation key → answer + scenario.

## Bots (Design)
There are two different goals. **Playing against bots** needs few games and smart, political behaviour.
**Deck simulation** needs thousands of games and has to be fast and reproducible.

| Approach | Strengths | Weaknesses |
|---|---|---|
| LLM | understands any card from its text, politics and deals, explains its choices, legal moves only (the engine offers them) | too slow and costly for volume, sloppy at pool and combat math, not reproducible |
| Evaluation function with tuned weights + search (ISMCTS) | fast, deterministic, good at tactics, feasible | hand-written features, weak at diplomacy |
| Learned network (AlphaZero-style) | highest potential | 5 players, hidden info, huge action space, 4212 cards; needs millions of games; training can stay in Java (DJL on PyTorch, or DL4J) |

Plan (layers, mixed per decision through the agent interface):
1. **Scripted core:** an evaluation function (pool, VP, minions, blood, predator threat, prey state…) with weights
   tuned by self-play (for example CMA-ES), plus shallow search over copied states, with hidden cards sampled.
   This bot handles the bulk simulation and tactics, and is needed early to test the engine.
2. **LLM as strategist/diplomat** at rare decisions with high stakes: overall plan, who to target or help, votes,
   deals. Roughly 10–30 calls per game. LLM-only bots are just a mode for the full experience.
   The deck's own strategy (its combo, what to hold, when to bleed or vote) is not an LLM call during a game: it is a
   **deck plan** written once (below, "Built: deck plans"), which replaced the planned plain-text deck strategy notes.
   **Built (2026-12-21):** the LLM-only seat, `LlmAgent`: every question but the routine ones goes to the model, which reads the
   table, counts its own deck (`PlayerView.unseen`, exact draw chances) and answers through tools; a rule bot stands behind it.
   The tools, the prompt, the clients (`claude -p`; the platform's AIs, with a prompt cache for each game, seat and deck) and how
   it was wired are in `docs/llm-player-prompt.md`.
3. **Later, a learned value network** replacing the hand-written evaluation function, trained on the logs of games played by layers 1 and 2.

**Training data comes from game logs only.** The engine is deterministic, so seed + answers replays every state.
- Value targets: label each state with the final outcome (Monte Carlo), or chain backwards from the end with
  TD(λ) to reduce variance over the long horizon. The value is a **vector per seat**, not a scalar (5 players).
- The log must also contain: (1) the legal options and the **search visit counts** for each bot decision
  (AlphaZero-style policy targets, because imitating the chosen moves only copies the bot that played);
  (2) the **engine and card-script version**, because replay breaks after script changes; alternatively, also store the extracted
  features per state; (3) the per-player views, so training uses the information the player had. The
  full state is for a value network used only during training.
- Training is an iterative loop (generate → train → play with the new network → generate), not a single fixed dataset.

Training stays in Java. Self-play generates data at the engine's speed, so keeping training in the same JVM avoids a
Java↔Python bridge. Weight tuning uses CMA-ES (`CMAESOptimizer` in Apache Commons Math). Networks use DJL, which
trains through the native PyTorch engine (libtorch, GPU included), with DL4J as an alternative. Card text
embeddings are precomputed once into a data file by any tool. Python is worth adding only for large models or to reuse
research code (for example OpenSpiel).

**Auction valuation** (Extremis Boon, Malkavian Time Auction; procedure ENGINE-CONV-003). A shared `AuctionValuator`: for each outcome (I win at
price p / player X wins), copy the state, apply the result, and score it with the evaluation function from the bidder's seat, averaged over sampled hidden cards. Convert the score difference
to pool via the **marginal value of pool** (score with +1 pool minus current score, in the same position). Cap bids by the pool needed to survive the predator's likely next bleed.
- Seating sign (Extremis): saving **your prey** is negative (you lose their VP and the 6 pool, so don't bid); your predator: may be positive (keeps them off your
  grand-prey); further away: a pool-steal target (2 per master phase action / 6 buy-back) plus denying someone else the VP.
- Payment rule changes the strategy: Extremis is open ascending, winner pays, losers pay nothing (LSJ 20031121), so bid up to value. Time Auction: **the top two
  both pay** (card text), the seller doesn't bid (LSJ 20030604), so bid well below value. The LLM layer adds table talk and bidding just to drain rivals.
- Humans: optional "estimated worth" hint in assisted mode only, never in table-realistic mode.

**Optional effects and human mistakes.** The engine is always rules-correct. Mistakes live in the agents.
- Required effects apply automatically. **Optional effects ("may", "can") are decisions.** Example: "If you have the Edge, you **may** gain 1 pool"
  (Rulebook, unlock phase). Unlock-phase effects are also ordered by the player. How to ask is a per-player setting: **assisted** (prompt or auto-yes, with
  configurable stops like MTG Arena) or **table-realistic** (no reminder; the option stays available while its window is open and is lost once the game moves
  past). VEKN's handling of forgotten optional effects needs checking in the judges' guide before it is called official.
- **Acting implies passing (no modal popups):** phases don't advance on their own. Optional effects are shown as available actions, without blocking the player.
  An action that belongs to a later phase (e.g. playing a master card while in the unlock phase) **moves the game forward**: the player passes all windows in between and their
  unused optional effects are forfeited (e.g. the Edge pool), as at a real table. During the fast-forward:
  (1) every skipped window is still offered to the other players (e.g. "during any Methuselah's unlock phase" discards, Life Boon's steal during the target's unlock phase);
  this is instant unless a player has a stop there; (2) **stops are player settings, never detected from legal moves**, otherwise a pause would reveal that someone holds
  a reaction (the classic online-mahjong tell: the client pauses only when someone can call a tile). The same applies to **bot response times**: a bot asked in a window uses
  uniform or randomized thinking time whether or not it has a legal play; (3) required effects resolve automatically in default order, and the player is asked only when order matters. There are explicit controls too:
  next phase, end turn, pass until something affects me.
- **Bot mistake layer** (in `BotProfile`) wraps the decision policy: forgotten optional triggers (probability p per category, e.g. Edge
  pool, roughly 90% by the user's table experience), missed reaction windows (weighted by complexity), miscalculation (noise in the evaluation function's view), forgotten
  hidden state (a noisy view of hand size and replacement debts). Only **omissions and misjudgements**, never illegal plays.
- Deck simulation reports **theoretical** (perfect bots) and **practical** (human-like error rates) strength. Decks that rely on easily missed triggers
  or fiddly timing score lower in practice. Error rates can later be calibrated from human game logs.

**Built: `RuleBot`** (`vtes-bots`), the start of layer 1 without its search: it scores each legal option with fixed rules
of thumb (leave and rescue torpor, hunt when low, bleed and play action cards; block bleeds and political actions aimed
at it; play every modifier and reaction offered; vote for its own referendums; influence while pool lasts; put events in play as its discard phase action; never press),
ties broken by its seeded random, and sees only its `PlayerView` (which now shows the public action and card scripts).
`BotGamesTest` plays 20 precon games to the end (all end with an oust, in 11 to 20 turns). **Declining is the agent's
part:** a minion may attempt to block as often as its Methuselah wishes (p. 25), so an agent that always tries again
loops forever; the bot attempts once per minion and action.

**Built: `SearchBot`**, layer 1's shallow search. At minion phase actions, master cards and blocks it tries every option
on a few **samples** of the game (`PlayerView.sample` → `Game.sample(seat, seed)`: a copy where what the seat can't see is
dealt again at random: its own library and crypt reshuffled, each other Methuselah's hand and library pooled and dealt
back, their uncontrolled region and crypt likewise with the blood and the cards on them staying in place; no log or
answers copied). An option that a copy doesn't have (`NotPossible`) counts nothing on that copy, and with none left the RuleBot decides. It plays
each on with `RuleBot`s for every seat to the end of the next turn, and keeps the option with the best mean
`Evaluation` (hand-set weights: victory points, pool, ready minions and their blood, minions in torpor, blood in the
uncontrolled region; its own value minus the mean of the others'). Every option is played on the same samples. Other
decisions go to its RuleBot, which also keeps what both remember (a block already attempted this action is never searched
again). With 2 samples it beats RuleBot 9 games to 3 over 12 precon games (`BotGamesTest.searchBeatsRules`), a game
taking well under a second. Not yet: the known-facts log (a revealed card can be dealt elsewhere in a sample), tuned
weights (CMA-ES), deeper search (ISMCTS).

**Built: deck trials** (`DeckTrial`, its results `TrialReport`; plain Java, used by the app's *Test* tab). They measure a deck where the
tournament harness measures a bot: the same bot in all five seats (RuleBot, or SearchBot looking ahead), each deck with its plan, 12
rounds scored as a tournament round. The deck goes round the seats, and the four others are drawn from the field by the seed, never two that would
contest a star vampire while the field has others. A round is five turns, whoever is still in.
- **Two versions play the same games:** the same seat, opponents, bots' seeds and order of every deck. Each card of a list has a key drawn
  from the seed, so two versions lie in the same order but for the cards that differ, whatever their number. The difference is that of the pairs, with its own error; a deck
  against itself gives exactly 0. Measured over 400 pairs: with one card changed about two thirds of the games go the same way and a difference of 0.2 victory
  points shows in 100 to 150 pairs, with 4 cards in 200 to 400, with 12 in 360 to 620; two trials apart would need 540 to 1370.
- **What is reported** is of the games up to the first unfinished one, so a trial says the same whatever the threads, and a stopped one says what a shorter
  one would. A game that throws is counted and named, and is in no number.
- **Speed:** 14 to 20 five-seat rule bot games a second on 5 threads, 1 to 2 with the lookahead bot. Reading the standing effects
  (`Statics`) is the engine's hot spot: `Statics.possible` passes over the cards whose script never gives the effect asked for.
  It looks at the cards in play, those on them, and those on these (Forger's Hammer or Blood Tempering on a minion's weapon), as `Abilities.inPlay` does for abilities and triggers.

**Built: tournaments** (`bots.event`, → `docs/draft.md`, Tournaments): 5 to 20 players in rounds and a final by the VEKN's rules, with archon's seating. `EventTest` holds the seating's score against archon's own
numbers and the scores against the examples of the rules; `EventGamesTest` plays one of ten rule bots, and measures by hand (`-Devent=20`). A game that the engine or a card's text breaks off counts as it stood, like one at
the time limit: a decision of the app, the rules have a judge for it.

**Built: the tournament harness** (`Tournament`, run by hand through `TournamentTest`, see its class comment). It
measures a candidate bot against a baseline: each game seats the candidate in one seat and the baseline in the others,
the candidate's seat and the decks' seats rotating so every deck meets every other from every seat. The winner is the
Methuselah with the most victory points, even if ousted, and a tie has no winner (Rulebook p. 37); a game stopped by the
turn limit is scored on the victory points so far. The score counts a win as 1 and a tie of k as 1/k, so an equal bot
scores 1/players; it is reported with its 95% interval, per deck, with the candidate's decisions counted by question
kind (which rules are used at all), and with the seed of any game the engine failed in. Games are seeded and run in
parallel: 1000 two-seat rule bot games take about 5 s. Measured (2026-11-26): two identical rule bots score 47–50% at 2
seats over 1000 games and 24% at 4 over 600, so differences of a few points need about 1000 games.
- **The first rule bot is frozen** as `RuleBotV1` (test sources), the baseline later versions are measured against.
- **What changed in `RuleBot`**, each measured: whether a card hurts its target is read from its script (`CardSense`:
  the primitives it calls), not a list of names; questions the first version declined by default are answered (cancels
  as a card is played, Learjet's extra draw, the Enkil Cog's action, The Shard's reduction, Agaitas's library, the
  "as enters play" and other Methuselahs' phase abilities); cards none of its vampires can play are discarded first.
  Those were neutral (49.5% over 1000 games). The gain came from its numbers, now a `Params` record: keeping 8 pool
  instead of 5, stopping transfers at 3 minions instead of 5, and hunting only at 0 blood. Against the first version it
  scores **60% at 2 seats (1000 games) and 32% at 4 (2000 games; equal is 25%)**; every other single change measured
  (bleeding before action cards, politics, diablerie) was neutral or worse. SearchBot, whose rollouts now use it, still
  beats it 60% (240 games).
- **Locations that feed the uncontrolled region** (seen in replays, 2026-11-27): the bot scored any master phase ability
  20 and an influence phase ability like passing, so it stored blood on Wasserschloss Anif with no uncontrolled vampire
  to release it to (86 of 387 uses over 200 precon games) and used Arcane Library after it had stopped transferring at
  3 minions (108 of its uses), the blood left in the uncontrolled region. It now reads the ability's script
  (`CardSense.abilityCalls`): storing blood on a card (`move_blood_to_card`) only with an uncontrolled vampire to take it,
  and blood for an uncontrolled vampire (`add_blood`, `move_counters` in the influence phase) first, but only while it
  still brings minions in. Neutral on strength: the Tremere precon wins 71.3% against 72.8% before (1000 games each).
- **A card's trigger that burns the card itself** ("burn this card if ...": Maleficia, Secure Haven, Repulsion,
  Rötschreck) is not counted as hurting its target (2026-11-28). Only Secure Haven's reading changed (it had counted as
  hostile), and the scores of the two decks that hold it stayed the same, game for game (Nephando events V5 54.6%,
  Unnamed with snakes 26.8%, 1000 games each): its target is a vampire choice, which the bot doesn't score that way.
- **It found an engine bug**: an ability action (Restricted Vitae's special hunt) was offered when its only target was
  another Methuselah's vampire under Secure Haven, and then had no target to choose (Engine kernel, "Found by the
  Milestone 2 and 3 rulings").
- Next: a richer evaluation tuned by CMA-ES on this harness, and searching more decision kinds.

**Built: the lookahead** (`SearchBot.Config`: a second horizon). The decisions inside an action (block attempts,
votes, strikes, maneuvers, presses and prevention, modifiers and reactions, the targets and choices of cards, `may`
and `either`, diablerie) are searched like the turn's, on the same samples, but each option is played on only **until
that action is over** (no action any more, another action, or another turn; `ActionState.id` tells), then scored. A vote
is so resolved both ways, a block played through its combat, a modifier through the bleed. The rest is the rule bot's.
It is cheap: 1000 two-seat games take about 10 s. Measured against the rule bot (2026-11-26):
- **56% at 2 seats with 2 samples (1000 games), 59% with 4 (600 games)**; at 4 seats 27–28% (600 games; equal is 25%),
  so most of the gain is lost there.
- Each kind of decision alone is neutral (49–51% over 800 games each: blocks, votes, combat, modifiers and reactions,
  targets, `may`/`either`, diablerie); the gain shows only with all of them searched, consistently within one action.
- Turn search and lookahead together are no better than the turn search alone at 2 seats (51%, 240 games) and cost
  twice the time; at 4 seats 32% against the turn search's 30% (300 games each, within the noise).
- Weighting the prey more in the score (`Evaluation.score(g, seat, prey)`, `Config.prey`: the prey's pool is the next
  victory point) changed nothing measurable at 4 seats (0.5 to 0.9: 28% each), so the score stays the mean of the others.
- So the evaluation, not the horizon, is what limits the search now, at 4 seats above all. The app seats it as the
  "Lookahead bot" (4 samples).

**Built: the evaluation as a weights vector, fitted and tuned** (`Evaluation`, `EvaluationFit`, `TuneTest`).
- **Features** (`Evaluation.Feature`, 15): victory points, pool, ready minions and their blood, minions in torpor and
  their blood, blood in the uncontrolled region and vampires there ready to come in, ousted, the Edge, unlocked minions,
  cards in play, hand, the predator's threat (its unlocked ready bleed over the pool, capped at 1) and how close the
  prey is to being ousted. The score is the seat's value minus the others' (their mean, or the prey weighted more).
  `Evaluation.FIRST` is the first hand-set one (the new features at 0) and stays the default.
- **Fitted** (`EvaluationFit`): a logistic regression of each seat's features minus the others', recorded at the start
  of every turn of rule bot games, on how its game ended (`Evaluation.FITTED`: 1500 games at each of 2 and 4 seats). It
  puts a victory point at 24 pool, as the hand-set one did; the ousted weight can't be fitted (no record after an oust
  at 2 seats), so it is set by hand. Searching with it was neutral.
- **Tuned by CMA-ES** (`CMAESOptimizer`, Commons Math, test scope): `TuneTest` moves the evaluation's weights
  (`-Dtune=look|turn`) or the rule bot's numbers (`-Dtune=rules`) to maximise the score over the harness against the
  untuned bot.
- **At 5 seats** (2026-11-26; `TournamentTest` and the tuner now default to 5 seats, the table that is played; these
  untimed games ran to 30 rounds, since 80 turns had left most search games unfinished). The search does not carry over from 2 seats:
  the turn search scores 18.5% against the rule bot (300 games, equal 20%), the lookahead 22.7% (500 games), and with
  search bots in every seat games stall (60% reached 80 turns). The rule bot's numbers are the lever: they are cheap to
  tune (500 five-seat games in about 16 s) and the search's rollouts use them. All of its scores are now `Params` (the
  block thresholds for bleeds, political and torpor actions, master cards, modifiers, crypt draws), and CMA-ES over
  them at 5 seats (150 evaluations of 500 games) gave `RuleBot.Params.DEFAULT`: against the earlier hand-tuned numbers
  (`Params.HAND`) **22.8% at 5 seats and 29.8% at 4** on seeds the tuner never saw (1000 games each; equal 20% and 25%).
- **Timed games, scored as a tournament round** (`Tournament.Scoring.TOURNAMENT`, `-Dtournament.rounds=N`,
  `-Dtune.rounds=N`). Tournament rounds have a time limit of at least two hours (VEKN Tournament Rules 3.1.1); at the
  limit each Methuselah still in the game gets 1/2 victory point, and withdrawing gives 1/2 instead of the rulebook's 1 (3.7.2), and a game win needs at least 2 victory points
  and more than anyone else (3.7.1). The rulebook knows no time limit: its winner is the most victory points, even 1
  (p. 37). The harness has no clock, so the turn limit, in rounds, stands for the time limit, and the game stops at the
  end of a turn rather than after the current action or phase (3.1.1). With the tuned rule bots at 5 seats, a limit of
  6 rounds leaves 9% of games won by anyone, 8 rounds 50%, 10 rounds 80%, 12 rounds 88% (1000 games each); the tuned
  numbers keep their edge under it (10 rounds: 18.9% against an equal 16.0%). A two-hour game reaches about 12 rounds at
  the user's table, so measurements and tuning now default to a limit of 12 rounds scored as a tournament round
  (`tournament.rounds=0` / `tune.rounds=0` for the untimed rulebook game to 30 rounds).
- **A tune's best is lucky.** CMA-ES keeps the best of many noisy scores: re-tuning the rule bot for 12 rounds scored
  20.4% on its 500 seeds and 15.8% on 1000 others, below the default's 17.6%, so it was not adopted. The tuner now
  plays the five best candidates and the start again on seeds it never used (`tune.recheck`, 1000 games each), and
  those scores decide.
- **Why the turn search loses at 5 seats** (12 rounds, 300 games against the rule bot, 2026-11-27): the lookahead
  scores 20.7% (equal 17.5%), the turn search 14.3% (16.7%). Searched one kind at a time, master cards (19.0%) and
  blocks (18.7%) are fine and minion actions lose (16.7%, equal 17.6%). Against what the rule bot would pick in the
  same places, the search hunts seven times as often, ends its minion phase early (the rule bot never does) and plays
  fewer action cards: a pool taken from the prey is worth 1/4 in a score against the mean of four others, a blood on
  its own vampire 1/2. Weighting the prey more changed nothing; `PREY_LOW` at 20 lifts it to 17% (even). At the end of
  a rollout that reaches the time limit, the score counts the tournament's 1/2 victory point and the game win
  (`Evaluation.of(..., timeUp)`, `Feature.GAME_WIN`); rollouts rarely get there, so it changed nothing measurable.
- **Tuning the minion-action search doesn't save it.** CMA-ES over its 16 weights against the rule bot (80 candidates of
  400 games, from the hand-set weights with `PREY_LOW` at 20) found weights that put victory points near 50 pool and
  `PREY_LOW` near 50, but on unseen seeds every one of the five best was even with the rule bot (16.6–17.7%, equal
  17.2%; the start 16.5%; 1000 games each). So the turn search of minion actions is left off.
- **The lookahead is the bot to use at 5 seats**: 23.1% against the rule bot (1000 games, 12 rounds, equal 17.4%; 53 s).
  Adding the turn search of master cards and blocks to it gave 22.9% at three times the cost, and with 2 samples
  21.6%. The app's "Lookahead bot" is it.

**Built: deck plans** (`DeckPlan`, `data/decks/plans/<deck>.yaml`). How a deck is meant to be played, written once by a
person or an LLM from the deck list (`data/decks/plans/PROMPT.md` is the prompt template; no LLM is called during a
game), read by `RuleBot` and, through it, by `SearchBot` (its own rule bot, and its own seat in its rollouts). A
Methuselah is named after their deck, so a bot finds its plan by the name of its seat (`DeckPlan.Library.forDeck`).
- **The format** (YAML; every part but `deck` optional):
  - `groups`: names for sets of cards (`Praxis Seizure: [Berlin, Cairo, Geneva]`), usable wherever a card is named.
  - `vampires`: roles. `combo` never blocks and gets transfers first; `acts` gets +10 on its actions and transfers
    after the combo's; `blocker` gets −40 on its actions and +20 on its blocks; `support` takes no action but hunting
    and leaving torpor, and never blocks. A copy of a vampire already in play gets transfers last (it can't come in).
  - `priorities`: the rule bot's numbers (`RuleBot.Params`) by phase: influence (`reserve`, `maxMinions`,
    `cryptMargin`), minion (`huntLow`, `bleed`, `actionCard`, `equip`, `political`, `diablerise`), master, discard,
    responses (the block thresholds, `modifier`).
  - `cards`: the score for playing a card outside a combo step (a bleed scores about 70; −1 never), unless the rules
    turn the play down anyway.
  - `reserve`: copies held for a combo. While the hand has no more than that many, the card is played only as a step
    and never discarded.
  - `targeting`: `methuselah: prey | weakest | strongest`, for cards that choose a Methuselah.
  - `style: bruise` (the user's advice for combat decks, 2026-11-28: keep the table until it is down to three, then beat
    predator and prey; a prey beaten too early stops playing and transfers pool back, a predator beaten too early gives
    the game to its own predator): combat cards in every combat window (the rule bot otherwise passes there), every
    block it may make, and no press to continue and no rush action while four or more are left. A combat is won, not
    pressed: a cross-table minion that blocked has no reason to go to torpor.
  - `search`: library cards (or groups) a tutor fetches, first first (Mistress Fanchon's search); one already in hand,
    in play or in the ash heap comes after the rest. Without it the rule bot fetches what the hand lacks (a reaction,
    an action modifier), equipment, or a referendum that burns pool when it can buy a vote lock. It takes such a search
    only when nothing better is offered (a score of 40, below a bleed): above a bleed whenever the hand lacked a piece,
    Magebabes lost (16.0% to 11.1-15.0%; Helicopter alone 14.5%), since Fanchon's search costs her +3 bleed. The bot had
    never taken it (an ability action on its own card scored -1); now 16.3% and 16.6% from seed 5001 (16.0%, 16.5%
    before), the 25th Anniversary deck's Sargon Fragment unchanged.
  - `combos`: each played `by` a vampire or a role, with `when` conditions and ordered `steps`. A step is a card (or
    group) played when its conditions hold for the minion playing it; it scores above every other option (an earlier
    step first, then the superior mode unless the step's `mode` names one). `x: blood-2` chooses a cost of X (Awe at
    the X that leaves 2 blood). Conditions: `has C` (on the vampire), `hand C`, `locked`, `unlocked`, `acting`,
    `blood`, `capacity`, `pool`, `prey_pool` with a comparison, each with an optional `not`. The order is in the
    conditions: each step says what must already be true, so a bot can't skip ahead or replay one.
- **Validation**: the loader checks the plan against its deck and the registry and reports every mistake at once.
  Only the deck's own cards and vampires may be named (a step only its library cards), the numbers must belong to their
  phase, and unknown parts, roles, conditions and modes are errors (`DeckPlanTest`).
- **Measured** with the tournament harness, the candidate always seated with the deck (`-Dtournament.deck=`), against
  the same bot without its plan on the same seeds (`rules/plan:rules` against `rules:rules`; 5 seats, 12 rounds scored
  as a tournament round, 1000 games each, 2026-11-27):
  - **Arika Turbo: 2.5% → 17.6%.** Without a plan the rule bot plays Awe at a random X, Daring the Dawn on any bleed
    (whose damage sends Arika to torpor) and Force of Will early, and influences several Arikas into a contest. With
    the plan it runs the loop: the Gem, Freak Drive to unlock, Praxis Seizure with Awe down to 2 blood, then Force of
    Will, Daring the Dawn and Conditioning. Distraction [cel] digs for a missing piece. Parts measured alone: only
    `maxMinions: 1`, 3.8%; the plan without its Force of Will reserve, 10.5%. Arika is `acts`, not `combo` too: as a piece that never blocks she scored 15.7%.
  - **Agaitas Takes a Learjet to the Slaughterhouse: 14.3% → 19.3%.** Its parts, each alone: Erlik and Erebus as `acts`
    21.5%, the Learjet reserve 15.6%, The Slaughterhouse at 60 15.2%, Egothha as `blocker` 14.7%, the Learjet step
    13.1%, Agaitas as `combo` 7.8%: a vampire that never blocks lets bleeds through, so Agaitas has no role.
  - The `combo` role lost in both decks: a minion that never blocks lets too much through. It stays in the format
    for a fragile piece, but neither plan uses it. A plan, and each part of it, is kept only when the harness says it helps. The first draft of the Agaitas plan, with every part
    that sounded right, scored 6.5%.
- Equal for these two decks is 18.3% and 16.3% (the share of games anyone won, over the seats). With its plan, Arika Turbo
  plays about evenly with the others at the table, and the Agaitas deck above them.
- **Plans for the other six decks** (2026-11-27), each part measured against the same bot without it (5 seats, 12
  rounds, 1000 games; a gain under 2 points rechecked on other seeds). First a sweep of single numbers at 500 games
  per deck: almost all were flat or worse. The big gains came from cards the rule bot plays against itself:

  | Deck | Without plan | With plan | What the plan says |
  |---|---|---|---|
  | v5-toreador | 14.1% | 23.7% | never Toreador Grand Ball (it locks a Toreador for good) |
  | 25th Anniversary (Stanislava) | 23.8% | 27.9% | political actions at 80; never Khobar Towers |
  | Nephando events V5 | 31.4% | 35.6% (39.0% with the ally engine below) | two minions |
  | Gangrel Anarch Toolbox | 47.0% | 52.7% | four minions; Smiling Jack and Constant Revolution first |
  | Only Barons | 33.5% / 31.0% | 35.2% / 35.4% | never Antediluvian Awakening (it costs its player pool too) |
  | v5-tremere | 17.8% / 16.4% | 18.5% / 17.8% | four minions |
| Clown Car | 26.9% | 37.3% | six minions: the swarm is the deck (2 minions 16.6%) |
| Unnamed with snakes | 15.9% | 22.0% | never Unleash Hell's Fury (an infernal vampire's action for one block) |
| Taste of the bitter rose | 15.8% | 19.9% | Govern the Unaligned at 90, above a bleed |
| Bedlam Asylum | 52.5% | 59.8% | nothing but the deck's name: copies of a vampire in play get transfers last |
| Deranged & Unchained | 2.9% | 7.6% | two minions, Lutz and Unmada act (its Derange and Dementia combo is beyond the rule bot) |
| Saulot for EC | 14.6% | 17.3% | nothing but the deck's name, as Bedlam's |
| unnamed | 9.3% | 23.0% | two minions; never Unleash Hell's Fury (24.3% against 8.9% on other seeds) |
| Polish Caine Murderhobos | 2.3% | 6.1% | the bruise style (5.0% against 3.5% on other seeds): the combat cards are the gain; the deck stays weak, with one or two vampires out |
| Magebabes | 10.2% | 16.0% | two minions, Mistress Fanchon acts (16.5% against 7.8% on other seeds); more politics, Helicopter and Rutor's Hand scored high lost |
| Carna with Guns | 19.7% / 18.8% | 21.8% / 22.1% | nothing but the deck's name (four Carnas) |
| fakir matador | 14.7% / 14.8% | 19.0% / 17.2% | nothing but the deck's name (two Fakirs, three Amavis); the bruise style 18.5% |

  The Nephando deck's ally engine came from a person's game (won on turn 41): Antonio d'Erlette's ability puts a
  Nephandus from the library into play for 4 transfers, and the rule bot had scored it like passing. Scored above the
  transfers (`put_ally_in_play` in the ability's script), the plan went from 36.8% to 39.0% (37.9% to 39.7% on other
  seeds, 1000 games each).
  What didn't help is in each plan's notes (Smiling Jack and Liquidation help the bot that plays them; Toreador's
  four minions helped only before the Grand Ball fix). The baselines are on the kernel of this date: the contests and
  the other fixes of "Found by the Milestone 5 rulings" moved them (Stanislava 15% to 24%), so earlier figures don't
  compare.
- **A plan that only names its deck already plays better** (2026-11-28): with a plan, a copy of a vampire already in
  play gets its transfers last (`RuleBot`, "transfer"), and decks with duplicates gain from that alone (Bedlam Asylum
  52.5% to 59.8%, Saulot for EC 14.6% to 17.3%, Deranged & Unchained 2.9% to 4.1%; 1000 games each). It belongs in the
  rule bot itself, but every earlier baseline would move. The rule bot now also scores an action in another Methuselah's
  minion phase (Madness Network) as one in its own, where it had taken any one at random (a full vampire hunting).
- **Bleeding with the table in mind** (`RuleBot.Tactic`, all on; 2026-11-28, from the user's play). Each is measured
  against the bot without any of them (5 seats, 12 rounds, 1000 games, the same seeds):
  - `HOLD`: a Methuselah can't play an out-of-turn master card on their own turn (Rulebook p. 9), so a bleed in the prey's
    minion phase, once the prey has passed (Madness Network, Enkil Cog), is safe from Archon Investigation, and the prey's
    minions have mostly acted. A minion that may act there holds its whole action in its own turn (unless it can unlock
    itself to act twice, Homunculus, or its reachable bleed ousts the prey now), doesn't block the prey's actions before
    that, bleeds in the prey's phase above all, and doesn't bleed in the others'. The Cog is never used on its own turn.
    Unnamed with snakes 18.4% to 19.9% (17.2% to 17.7% on other seeds), Saulot 17.4% to 17.9%, Agaitas 17.8% to 18.2%,
    Stanislava and Magebabes even, Deranged & Unchained 7.5% to 6.9% (10.1% to 10.6% on other seeds). Holding only the
    bleed lost (Deranged 7.6% to 5.6%): the vampire then hunted or blocked and was locked by the prey's turn.
  - `ARCHON`: a bleed modifier stops below 4 (Archon Investigation's threshold) against a Methuselah who may play it now,
    the prey, or anyone when the bot leads the table, unless the bleed ousts the target; `GEM`: not for a minion whose
    burning brings the next one (Soul Gem of Etrius), which an Archon only costs the bleed. The bot keeps Archon
    Investigation in hand against a predator it has seen bleed it for 3 or more. With four Archons in every other deck
    (`-Dtournament.add=100085x4`): Bedlam Asylum 52.0% to 57.6%, v5-tremere 18.0% to 20.3%, Arika Turbo 8.5% to 9.5%
    (the Gem's exemption changed nothing: her Conditioning is a combo step anyway), Unnamed and Clown Car even. With the
    decks as they are (four Archons in 16 decks): Bedlam 59.2% to 58.5%, v5-tremere 17.0% to 17.7%.
  - `BOUNCE`: a bleed modifier stops below the pool of any third Methuselah while the target has a ready unlocked
    Dominate or Auspex vampire (Deflection and the other redirects), since the bounce's player picks where it goes.
    `WALLS`: a bleed that picks its target (Kindred Spirits) avoids Methuselahs with ready unlocked minions that have
    intercept from a card. Neither changed a score measurably (Arika, v5-tremere, Unnamed, Bedlam, Clown Car): the cases
    are rare with these decks. They stay on as the sensible play.
  - `PlayerView.bleedAmount()` gives the bleed amount of the bleed in progress (public). `TournamentTest` turns tactics off
    by name (`rules/plan~hold~archon`).
- **Votes and terms** (`RuleBot.Tactic`, 2026-11-28, from the user's play). The rule bot had voted for its own
  referendums and against everyone else's, so a referendum it called passed only on its own votes, and it seldom called
  one. `PlayerView.referendum()` now shows the referendum as the table sees it: its card and caller, the allocation of its
  terms (as it is chosen, point by point), the Methuselahs the terms chose, and the votes cast; `visibleVotes(seat)` counts
  a Methuselah's ready vampires' votes and the Edge (political action cards in hand are hidden and not counted).
  - `VOTES`: another Methuselah's referendum is voted on by its terms. Burn points on itself cost it (2 each), on its prey
    help it (1), on its predator a little (1/2); pool moved to it helps, from it costs; the pool gain of Camarilla's Iron
    Fist helps the one chosen. It votes for when the sum is positive, against otherwise.
  - `DEAL`: the caller of a referendum that burns pool allocates to buy a vote lock (more votes than everyone else
    together). With a lock, all but 1 point to its prey and 1 to its predator; without, the 1 goes to the prey of the
    cross-table Methuselah whose votes would give it one (the fewest that do), so that Methuselah gains by voting for. With
    two left, that point lands on itself. Camarilla's Iron Fist's pool gain goes to that ally, else to itself (it had gone to the prey).
  - `POLITICS`: such a referendum is called above a bleed when the bot has, or can buy, a vote lock and neither its prey
    nor its predator (both may block a political action, p. 24) has a ready unlocked minion with intercept from a card.
  - Measured (5 seats, 12 rounds, 1000 games): v5-toreador (four Kine Resources Contested) 20.6% to 25.4% with all three
    (20.4% to 25.9% from seed 5001); without the deal 24.0%; with a table that doesn't vote by terms 21.9%, since the ally
    offered the point has to vote for. The 25th Anniversary (Stanislava), Magebabes, Deranged & Unchained and Only Barons
    decks stayed within a point. The rest of the table, old bots against new on every other deck, moved within the noise
    (Arika Turbo +2.1, five decks 1.5 to 2.4 points lower, none outside the 95% interval): a stronger Toreador seat
    takes a little from the others.
  - Not yet, from the user's advice: Parity Shift against the predator or cross-table when the pool matters more (it
    takes from the prey). Deals outside referendums are under Bargains, below.
- **Bargains** (`Bargains`, 2026-11-28, from the user's advice: "you can offer or ask for 'don't bleed me next turn' and it
  is respected; the rules don't enforce it, but you play with the same people"). The engine asks the questions, keeps
  the promises on public record (`Game.promises`, `PlayerView.promises()`) and logs a promise as broken the moment an
  action goes against it, but never stops one: keeping a word is the agent's part, like declining to block again. A
  game option, off by default (`Game.bargains(true)`; a saved game records it), so games saved before replay as they
  were; the app's new games and its bot replays have it on, and the tournament with `-Dtournament.bargains=true`.
  - **The truce**, the one bargain so far: at the start of the turn player's minion phase the turn player may offer
    their prey "I don't bleed you this turn, you don't block my actions this turn", and if they don't, the prey may
    offer it; the other side accepts or declines, once a turn. A bleed of the prey or a block attempt by the prey
    against the turn player's action breaks it (`Bargains.breach`), and a broken truce frees the other side.
    "I won't bleed you" leaves votes open, so either may offer it with the clause that the turn player calls no political action
    that costs the prey pool (`NO_POOL`), and a prey offered it without may accept only with it; the turn player accepts that or there
    is no truce. The clause is broken once a referendum's terms are known and cost the prey pool (`Bargains.costsPool`), passed or not.
    The rule bot never asks for it; it accepts it unless it holds a political action that burns or takes pool
    (`Bargains.burnsPool`: also Parity Shift, which allocates a Methuselah's pool to others), and then calls none.
  - **The rule bot** (`Tactic.BARGAIN`, `TRUCE_AS_PREY`, `THREAT`) wants the truce as the turn player when it holds
    undirected plays (political actions, equipment, allies, retainers, undirected action cards), the prey has an
    unlocked minion to block them and its bleed couldn't oust the prey; as the prey, when the turn player's unlocked
    minions bleed for 2 or more. Never with someone who broke a promise to it (a grudge), nor with the table's threat
    (the most victory points, then the most ready minions: the user's "a deck like Clown Car has to be killed early at
    any cost"). It keeps every promise: an option that breaks one is its last resort.
  - Measured (5 seats, 12 rounds, 1000 games, a table that bargains; the seat with all three against the seat without
    bargaining): v5-toreador 25.1% to 27.9% (26.0% to 28.0% on a second run), Nephando events V5 57.3% to 60.0% (56.7%
    to 59.4%), Clown Car 42.3% to 46.1% then 42.9% to 42.4%, Magebabes 13.6% to 14.6%, v5-tremere 20.6% to 18.3% then
    20.8% to 20.9%, Gangrel Anarch Toolbox 45.7% to 44.3% (47.5% to 46.0%), Only Barons and Arika Turbo even. Without the
    prey side: Toreador 26.7%, Nephando 57.9%, Gangrel 47.0%. With the other seats not refusing the threat a truce, Clown
    Car's seat scores 44.9% instead of 42.4%, Nephando's 60.7% instead of 59.4%.
  - **Pleas for a rescue** (`Bargains.PleaTask`, 2026-12-22, from the user's table practice: "you often beg to be rescued by
    cross table allies simply to keep up the pressure; politics can then ask you for votes for the next political card, and you can
    bargain back"). A game option of its own (`Game.pleas(true)`, saved as `pleas`; `-Dtournament.pleas=true`). At the
    start of the minion phase each cross-table Methuselah (neither prey nor predator of the turn player) with a vampire in
    torpor that the turn player could rescue (Rulebook p. 23: any ready vampire may) may beg for it: for nothing, for its votes on
    the turn player's next political action, whatever that is, or for them "unless it costs me pool". The turn player agrees,
    asks for the votes, or declines; asked, the other side agrees, adds the pool clause, or refuses.
    - The rescue is kept once it is *tried* in that minion phase, blocked or not; not tried though the vampire is still in torpor
      and a ready vampire could pay, it is broken as the phase ends. The votes are owed once the rescue *succeeded*, to the end of the
      rescuer's next turn.
    - The votes are settled as polling ends: votes for keep the promise, votes against or votes held back break it, who has none still
      owes them. A blood hunt isn't a political action. Terms cost a Methuselah pool (`Bargains.costsPool`) when they put burn
      points on it, choose it to lose pool, or single out nobody and the card's text burns pool; they end a promise with the clause.
    - **The rule bot** (`Tactic.PLEA`) begs for its largest vampire with the pool clause, or for nothing without votes; grants it with two
      unlocked minions, or with one when it holds a political action, asking for the votes; never to the threat or a promise
      breaker. It does a promised rescue before anything else, with the minion that bleeds for the least, and votes as it promised.
      It never blocks a rescue of its own vampire. A person or a model may want to: a predator can rescue a vampire with Fame
      only to send it to torpor again.
  - Not yet: other bargains ("never block me with that ally", offered before a block, bluffs included; votes sold for
    something else than a rescue; Parity Shift against a cross-table Methuselah), bargains asked of a person by name in the app (they get
    the truce as any question: an answer waits for them, an offer passes on the window's timer), and a rule bot that
    breaks its word when it pays and risks the grudge (a model's seat may, `LlmAgent.Config.traitor`, docs/llm-player-prompt.md, Traitors).
**Built: random decks** (`DeckGenerator` in `vtes-engine`, `RandomDecksTest` in `vtes-bots`). A deck from a pool of
cards, the scripted cards of a set (`DeckGenerator.pool(db, "Jyhad")`: the CSV's Set column, now on `Card.sets()`),
weighted by rarity (common 4, uncommon 2, rare and vampire 1, times the number after the letter: "U2" twice "U"). Legal by
the deck construction rules (Rulebook p. 3): 12 crypt cards from one group or two consecutive ones, 60 to 90 library cards.
Two modes: **random**, like the randomized Jyhad starters (no Jyhad decks exist to port), cards drawn by rarity alone, a
fuzzer where anything may meet anything; **coherent**, one or two clans in the crypt (by how many vampires each has),
no more than 4 copies of a vampire, a fifth of the library master cards, the rest cards the crypt can play (its clans and
sects, the Disciplines of some mode). The same pool, mode and seed give the same deck. `RandomDecksTest.fuzz` plays them
with rule bots at four seats (odd seeds coherent, even random) and reports any engine failure by seed and mode, which
replay it (`-Dfuzz.games`, `-Dfuzz.seats`, `-Dfuzz.set`). With the Jyhad crypt (111 vampires) and the 87 Jyhad library
cards scripted so far: 24 four-seat games and 300 five-seat games, every one to an oust, none failed (2026-11-29).

- Not yet: plans for the search bot measured (its rollouts read them); conditions on
  other Methuselahs' minions or on the current action's card; master-phase steps (a combo step needs a minion).

Engine requirements from day one, whatever the bot: legal move generation for every question; fast copies
of the state; per-player views; feature extraction from a view into a fixed format; deterministic replay.

## Who wrote and who verified the code (Design)
Taken over from the sibling project Joi. The point is cost: a cheaper model may write code, and the strongest one reads
it later, in batches, on the user's request. The longer the wait, the more later commits build on a mistake, so the user
verifies at the end of a feature. [verification.md](../verification.md) at the root has three parts: the list of
unverified commits, a table of verifications (date, the model id that verified, the reasoning level it ran at, the
commits it checked, notes on how) and a table of who wrote each commit, each row written in that commit by its author (who
alone knows it) and keyed by the commit's parent, since a commit cannot contain its own hash. A commit with no row (a
person's, a forgotten row) is unverified, so a gap never passes for a verified commit. The verifier is `claude-opus-5-5` or any newer Opus, at `medium` reasoning or higher, and it writes most
of the code: **a commit it writes is verified as it is written**, its "Written by" row saying so; only commits by other
models wait on the Unverified list. A verification runs only when the user asks; it reads the code around each diff,
fixes what it finds, and its own fix commits are verified with it. A verification row records that a model reviewed
the commits, not that they are correct. Verified history is never rebased or squashed. The rules are in `CLAUDE.md`.
The model id is not written into commit messages, nor `Co-Authored-By`.

## Timing (Rulebook, p. 8 and glossary)
**Sequencing / impulse** applies "at every stage":
- The acting Methuselah plays first and may chain several effects.
- When they are finished, the impulse passes in this order:
  - combat, or an action directed at a single Methuselah: the defending Methuselah first
  - action directed at a set of Methuselahs: those Methuselahs, clockwise
  - undirected action: prey first, then predator
  - then every other Methuselah clockwise, until everyone passes
- **Any card or effect played returns the impulse to the acting Methuselah**, not to the next player in line.

Design: each timing point is a `Window` with a priority policy. The default policy is impulse as described above.

### Simultaneous windows for people (Design, not built)
At a real table players don't wait for the impulse to reach them; they speak up, and sequencing only settles who goes
first when two want to play ("If two or more Methuselahs want to play a card or effect, the acting Methuselah plays
first", p. 8). The app does the same:
- **A window is open to everyone at once, on a timer** (a few seconds). Each player either submits one play or does
  nothing. If several submit, **only the first in impulse order is played**; the others are ignored, not queued. After
  it resolves a new window opens, with the acting Methuselah first again, so they can play one effect after another.
  A window in which nobody submits closes the step ("everyone passes"). A "done" button ends the window early once
  every player has pressed it.
- **It is the same game as impulse passing**, not a convention: under impulse a player is asked only once everyone
  ahead of them has passed, and here their play counts only if everyone ahead of them submitted nothing. They answer
  the same question ("what do I play if those ahead pass?"), only ahead of time; an ignored player decides again in the
  next window, knowing what happened, as when the impulse comes back round.
- **A submission is the whole play**: card, mode, targets, costs. Nothing changes before the winner is picked, so the
  winner is always legal and nothing is re-checked. Choices made while it resolves (`may`, `choose`) are asked of its
  player alone.
- **Ignored plays stay secret.** The card stays in hand and no one else learns it was offered; the game log has only the
  winner (the app may keep the rest privately for audit).
- **No tells:** the same timer in every window for every player, whether or not they can play (the engine skips
  questions whose only option is to pass, the app never does), and who has pressed "done" is not shown. Players' own
  stops shorten the many windows of an action (states A, B, C, after resolution, each combat step).
- **Timers are for the players nobody is waiting on.** The Methuselahs who may block (the target, or prey and predator)
  are asked "block?" and the game waits for their explicit decline, with no timer, as at a table; declining is a
  decision that sticks (p. 26), not a timeout. A block declared by a card (Eagle's Sight, Second Tradition) is still a
  submission and competes like any play. Timed windows cover everyone else's impulse: plays from Methuselahs the step
  doesn't wait on.
- **Holding the impulse.** At a table a player says early that they will want the impulse later ("I'll use the Enkil
  Cog before your minion phase ends"), so the others don't move on. The app gives a public **hold**: while a player
  holds, the window doesn't close when its timer runs out, until they play or release. It is announced, so it reveals
  no more than the table talk it copies; a hold is still limited (once per window, with its own longer timeout) so it
  can't stall the game.
- **Engine:** a window question to all seats, each with its legal plays; the answer is a map seat → play or pass, and the
  engine picks the winner by impulse order. Replay logs the map, so games stay deterministic. A bot fills its entry as
  "my play if everyone ahead passes", so its search stays sequential. Until this is built, the engine asks one seat at a
  time in impulse order, which is the same game.

### "As played" window (Rulebook, "Playing a card" + rulings)
Every played card has an "as played" time period. **Only** two kinds of effect are allowed in it: effects that cancel that
card "as it is played", and **wake effects**. Even drawing a replacement card comes after this window.
Rulings that narrow it:
- Cancellation must be immediate: no other effects (e.g. no The Barrens or Dreams of the Sphinx). Cards
  are not replaced during the window. [LSJ 20061207] (group G00058 Cancel)
- A wake can be used in the window, but a reaction to "unlock and attempt to block" cannot. [LSJ 20021011] (G00062)
- Wakes are usable in the window **except in combat, or when there is no action**. [ANK 20210817] (G00115 Wake)
- A cancel card that is allowed with no action doesn't extend that allowance to wakes. [PIB 20120808] (G00063)
- An opponent can play a reaction to wake as a card is played, before its effects apply. [ANK 20231028]
- A cancelled card still counts as played (same reaction/modifier can't be replayed, "once" limits apply). A cancelled
  limited effect doesn't use up its limit. A "do not replace until" clause is cancelled too. (G00058)

Design: the window has an **allow-list filter** (not a card-level rule): `cancels_as_played(target = this card)` ∪
`wake` (guard: an action is in progress and not in combat). It is nested: a wake played into the window has its
own "as played" window. The point of the wake exception is to let a locked minion wake and then play the cancel. Card
tags `wake` and `cancel_as_played` come from the DSL. Group membership (G00115 etc.) is a cross-check.

### Cancel effects (Rulebook p. 16 "Cancel a card" + groups G00058/62/63/155)
Default (Rulebook): a cancelled card has no effect but **still counts as played**. A cancelled action card: the minion
doesn't lock and may play it again. A cancelled non-action card: **its cost is paid as normal** (G00155 confirms this, including
additional and alternative costs, ANK 20260216). A cancelled strike card: the minion chooses another strike.
Only cards played from hand in the normal way can be cancelled (RTR 20001020).

**Cost and refund belong to the cancelling effect, not the cancelled card**: "and its cost is not paid", "+1 master
phase action", "acting minion does not lock" are all text on the cancel card. Primitive:
`cancel(play, cost_paid: bool, refund: MpaRefund?)`.

Cases that stretch the model:
- **Rewind Time** (101633): [tem] a reaction that cancels an action card. [TEM] "Usable even though there is no action":
  a *reaction* in another Methuselah's master phase that cancels a non-out-of-turn master card, cost not paid, +1 master phase action
  to them. Reactions normally need an action, so the mode has the tag `no_action` (built). And since wakes are
  **not** allowed when there is no action (ANK 20210817, PIB 20120808), a locked Temporis vampire can't wake to play it.
- **Power of All** (101428): anarch reaction. "Lock this anarch and one other … to cancel a library card", usable with
  no action, not on your own turn. This is "Lock X to do Y", so the lock is a cost: woken locked anarchs can't
  use it, and the cost is still paid if it is cancelled (G00155).
- **Hall of Hades' Court** (100878): [tem] action modifier *or* reaction depending on who plays it. It cancels a reaction by a
  younger vampire without Temporis. The card has two types; the type used is decided when it is played.
- **Combat cancels** (Bollix, Groundfighting, the [abo] reflexes): wakes are excluded in combat anyway.
- **Master-card cancels**, all with different refunds:
  - Sudden Reversal (out-of-turn master): cost not paid, no refund. A cancelled trifle grants no extra master phase action (LSJ 20090626).
  - Wash (out-of-turn trifle, predator/prey only): +1 master phase action immediately, or at their next master phase if the cancelled card was
    out-of-turn. That action is not a trifle bonus, so a later trifle still grants one (ANK 20170124). **A cancelled out-of-turn master doesn't
    use up a master phase action, but still blocks another out-of-turn master before that master phase** (LSJ 20070309-2).
  - Bleeding the Vine (lock it): cancels a non-out-of-turn master, no cost, +1 master phase action.
  - Rewind Time [TEM]: see above.
  - Cancels can be chained: a Sudden Reversal can itself be cancelled. Each cancel is a played card with its own "as played" window.

**Scenario: Sudden Reversal chain.** A plays master card X in their master phase. B plays Sudden Reversal (SR1) on X, C plays SR2 on SR1, D plays
SR3 on SR2…
- The "as played" windows form a **stack**: each SR opens a window that allows cancels of that SR. The innermost resolves first.
  Then the window below continues under the normal sequencing rule (an effect was used, so the impulse goes back to the acting
  Methuselah) until everyone passes. The outcome depends on whether the chain length is odd or even.
- The chain is limited by the out-of-turn rules, not by the card. A can't join (no out-of-turn masters on your own turn). Each other Methuselah can add
  at most one link (one out-of-turn master between their turns), so at most 4 SRs at a 5-player table. Wash or Rewind Time can't
  extend it: Wash targets predator/prey only and uses the same out-of-turn slot, and Rewind Time cancels only *non*-out-of-turn masters.
- Every SR player loses a master phase action in their next master phase **even if their SR was cancelled** (Rulebook p. 9). "Its cost is not
  paid" applies only to the card that actually ends up cancelled. Only A's X has a pool cost to avoid. If X survives, A pays it.
- Test it at lengths 1–4, plus a Wash on the original card mixed in, and check the three counters below.

Data model consequence: **master phase actions are three separate counters**, not one: (1) master phase actions available/used in the next
master phase, (2) "out-of-turn master played since my last turn" (the once-per-turn-cycle limit), (3) whether this master phase's trifle
bonus has been taken. The Wash ruling separates (1) and (2). Limits are counted on *uncancelled* plays only where
rulings say so (a cancelled limited effect doesn't use up its limit), but "played" counts regardless.

### Events and global rule changes (Rulebook pp. 13, 37 + rulings)
Events (40 cards): played as a discard phase action, at most one per phase, **each event only once per game across all players**, controlled by
the player who played it. Many say "do not replace until X", which leaves the hand short until a condition is met (a hand-size debt with a trigger).
Gehenna requirements ("requires N other Gehenna events") are checked only when the card is played (G00009).

Events change base rules, so **every base rule reads its parameters through queries that effects can modify**, never
through constants: hand size (Bitter and Sweet Story), replacement timing (Blood Weakens, Port Authority), whether a vampire can hunt
(Restricted Vitae), whether a player can gain pool (The Rising), combat rules (NSA Trio), costs (Narrow Minds, Torpid Blood), votes (Urban Jungle),
plus board-wide resets (The Fourth Cycle burns all Gehenna events), an event changing controller (Scourge of the Enochians),
and random burns (The Uncoiling).

**Fall of the Camarilla** (100695) defines a layered attribute model (and Fall of the Sabbat works the same way):
```
sect = printed/underlying
     → set-sect effects, most recent wins (timestamp order)
     → global rewrites (Fall: Camarilla ⇒ Independent), applied after set effects regardless of time
     → derived: title benefits active only if the sect matches; a contested title or a new title ⇒ immediately give it up
```
When the Fall leaves play, the underlying sect returns (LSJ 2008/2010, ANK 2019). Requirements are a **separate predicate**:
"is Camarilla" ≠ "may play cards requiring Camarilla" (impersonators like Vlad Tepes, LSJ 2005, ANK 2023).
Use the same base → set (timestamp) → rewrite → derived layering for every attribute that cards change (clan, sect, capacity,
disciplines, titles, card type).

**Linked attributes: Treaty of Laibach** (102018, "Requires both Follower of Set and Tremere"): each Follower of Set is
*considered to have* Thaumaturgy equal to its Serpentis level, and each Tremere Serpentis equal to its Thaumaturgy level. Ruling LSJ 20080205: this **sets** the
level, which can **lower** it (a Minister with higher Blood Sorcery than Serpentis is reduced). So it's a set-layer effect whose value is read
from another attribute.
- **ENGINE-CONV-004 (Convention):** linking effects read their source from the layer *below* all linking effects, never
  from each other. This avoids loops (a vampire with both clans: Thaumaturgy := Serpentis := Thaumaturgy). The rules have no dependency ordering.
- "Requires both clans" is a requirement on the **Methuselah's** controlled vampires. "Unique" is checked across the whole table.
- **Renames:** the CSV and old cards say Follower of Set and Thaumaturgy; V5 and recent rulings say Minister and Blood Sorcery. Use canonical
  clan and discipline IDs with alias names, shared by the card parser, the rulings parser and the DSL.
- Related: Tremere Convocation lets basic Thaumaturgy play *combat* cards as superior, which is a requirement grant limited to one card type.

### Requirement grants ("as if", 18 vampires)
Some vampires can play cards **as if** they met a clan, sect, title or discipline requirement. This is **not** an attribute change; it's a
separate `meets(requirement)` predicate plus a stored identity on the play.
- **Karl Schrekt** (201621, Tremere): "can play cards requiring a justicar as if he were a justicar". After a sect change (e.g. under
  Fall of the Camarilla) he **still counts as Camarilla for cards requiring a justicar** (LSJ 20050128), but **not** for cards requiring a
  "titled Camarilla vampire" such as Camarilla's Iron Fist (ANK 20250410).
- **Variations:** who gets the grant (the vampire only: Karl, Kemintiri, minion cards only, LSJ 20050721; or "you and X":
  Mata Hari, Lisandro, so master cards too); what it covers (clan, sect, title, discipline: Ian Forestal basic level of any; ally
  types: Petaniqua, Winterlich); an extra cost (Phagian: +1 blood); what other cards see (Kemintiri: other cards don't see her as a justicar during
  the referendum); how long it lasts (Vlad: for all effects of the card including lasting ones, so he can Archon himself, ANK 2019/2020);
  implied attributes (justicar ⇒ Camarilla, Kemintiri; Vlad's title ⇒ underlying sect); the player chooses how the requirement is met (Vlad as Prince of any
  city, PIB 2015); only usable when it's actually needed to play the card (Vlad gets no Powerbase: Madrid bonus as Sabbat, PIB 2015); must be
  controlled (Lisandro not Samedi in the crypt, PIB 2015); burn options still usable (LSJ 20050225); inactive titles (Vlad with
  a title in the wrong sect counts as untitled, ANK 2019).
- **Design:** a play made through a grant stores the identity it was made with (e.g. "Camarilla justicar", "Prince of
  <chosen city>"). **That card's own effects, including lasting ones, see the stored identity. All other cards see the real
  layered attributes.** Grant definitions in the DSL: `grant can_play_as(requirement, who: self|controller_and_self,
  card_kinds, extra_cost?, implies: [...])`.

### Allies playing cards "as a vampire" (Rulebook p. 11, groups G00011, G00111)
22 allies (G00011) can play cards requiring a basic Discipline "as a vampire": Ghouled Street Thug [pot], Rock Cat [pot], High Top [cel],
Alia [aus]/[obe], Herald of Topheth [dai]/[pot]/[pre], Grey Thorne and Vivienne Géroux "as an Anarch vampire", and so on. It is the same design as the
requirement grants above: **a stored identity on the play**, seen only by that card's effects.
- **Rulebook p. 11:** the ally is treated as a vampire "for all effects generated by the play of the card", including lasting ones ("for the remainder of
  combat"), but not for effects the card has from being in play ("the vampire with this card"). Its life is its blood (to pay costs, and blood gained or
  lost is life). It has **capacity 1** where the card asks for an older vampire or a capacity, unless its text gives one ("as a 2-capacity vampire").
  Life above capacity doesn't drain, aggravated damage burns life as normal, and **torpor burns it instead** (also G00011, LSJ 20060409, a reversal).
- **Sect:** an ally with no sect plays as **Independent** (G00111). "As an Anarch vampire" is the sect of the play only: Grey Thorne and Vivienne are not
  Anarch for An Anarch Manifesto (ANK 20230417), so the sect is part of the stored identity, never the ally's attribute.
- **What it can't do (G00011):** commit diablerie (Amaranth, RTR 19970630, LSJ 20080717). Last life spent on an action modifier: the action fails; on a
  strike: combat ends before strike resolution (ANK 20180928-1); on an action's cost: the action still resolves (LSJ 20080512).
- **Other cards' view:** acting "as a vampire" lets it take a directed action against Étienne Fauberge (LSJ 20030815) and call a referendum through
  Charming Lobby (RTR 20020501), but The Line can't be used by it (ANK 20200605) and Veil of Darkness doesn't affect it (LSJ 20050606).
- **DSL:** `static { play_as_vampire(this, [pot], capacity: 2) }`, one call per Discipline. Several calls combine ("and/or": a card requiring two of
  them can be played); `exclusive: true` for "X or Y" (see ENGINE-CONV-016); `sect:` for "as an Anarch vampire"; `card_type:` / `not_card_type:` for
  "combat cards" (Reanimated Corpse), "non-ally cards" (Nocturn), "non-action cards" (Spectral Servitor). The compiler rejects a superior level.
- **Not covered by the modifier yet:** Bima ("that Discipline" is the Master: Discipline card on him, LSJ 20071006: the discipline is read from that card
  while it's there), Ananasi Vampirephile ("once each turn", needs a limit on the grant), Shadow Court Satyr (plays the card put on him "as if played from
  your hand", any card, not only Discipline cards, LSJ 20080717). They need a discipline expression, a limit, and a stored card respectively.

### ENGINE-CONV-016: "X or Y" grants are exclusive (Convention)
Grey Thorne "may play cards that require Celerity or Potence … as an Anarch vampire" and **can't play a card requiring both** (ANK 20180731-1). Other
allies say "and/or" (Alia, Herald of Topheth, Vivienne). Samuel Haight and Talaq also say "or" but have no ruling. The engine reads every "or" the
way Grey Thorne's ruling does (one Discipline per card) and every "and/or" as allowing both, so the script writes the wording: `exclusive: true` on
"or" grants.

### Madness Network (101139): actions on other players' turns
"Unlocked Malkavians can take actions in any Methuselah's minion phase (follow normal sequencing rules). Any minion can burn this card as an
action that any unlocked Malkavian (in addition to the normally eligible blockers) can attempt to block." This applies to **all** Malkavians, not only
the controller's. Rulings: they don't need to be ready, so a Malkavian can leave torpor through it (RTR 1995); with no blood, only a hunt (LSJ 2006);
a non-Malkavian can't take over the action with Mask of a Thousand Faces (LSJ 1998); locked Malkavians can wake to block the burn action
(LSJ 2004).
- **The minion phase is an impulse window:** the turn player has the impulse first. When they pass, others clockwise may declare
  Malkavian actions. Any action returns the impulse to the turn player. The phase ends when all pass in a row. (Default: only the turn player
  is offered actions.)
- **ENGINE-CONV-005 (Convention): `turnPlayer` ≠ `actingMethuselah`.** The rulebook doesn't define "acting Methuselah". During
  a Network action by B on A's turn: acting Methuselah = B (impulse first, "directed" means B's prey, default blockers are B's predator
  and prey); turn player = A ("your turn" and "own turn" checks, so B *may* play out-of-turn masters, phase-scoped effects).
  Keep both fields separate in the state from day one.
- Who may act and who may block are queries that exceptions extend (acting from torpor, a must-hunt restriction, extra blockers for the burn action).
- **Same mechanism: Enkil Cog** (100645). An action modifier: "Unique. Requires a vampire with capacity 10 or more. Only usable after resolution of a successful
  bleed against your prey. Put this card on this vampire. +1 bleed. During any Methuselah's minion phase, this vampire can lock this card to
  take an action." Rulings: if the action is cancelled *as played*, the Cog stays locked and the minion may act again or give up the Cog's action.
  A cancel *after* playing (e.g. Tangle Atropos' Hand) uses it up (LSJ 20081213, ANK 20210124). "Can act the turn it is recruited" doesn't
  allow acting on an opponent's turn when recruited then (ANK 2020, G00118).
- **The Ankou** (200101): "If any vampire successfully hunts while the Ankou is ready and unlocked, the Ankou can burn that vampire as a (D) action
  that turn (even on another Methuselah's turn)." No rulings. A **triggered, limited** grant: a successful hunt creates a token "Ankou may take
  the action burn <that vampire> until end of turn", usable when its controller has the impulse in the minion-phase window. Directed at the hunter's controller,
  and the acting Methuselah is the Ankou's controller (ENGINE-CONV-005).
- Generalization: **off-turn action grants**, each with a scope (all Malkavians vs one vampire), a cost/trigger (none, lock the Cog, a successful hunt),
  a lifetime (permanent vs until end of turn), an optional fixed target, and their own rulings on what happens when cancelled. Each grant is just another source of "may declare an action now" in the minion-phase window.

### Effects with no timing, and impulse outside actions: Warsaw Station, Heidelberg Castle
Sequencing applies "at every stage" (Rulebook p. 8), not only inside actions. The kernel today gives other Methuselahs the
impulse only inside actions, combat and polling, and asks the turn player alone at phase level. Two locations need more:
- **Warsaw Station** (102149, Nosferatu, unique location): "You can lock this card as a Nosferatu announces an undirected action; after action
  resolution, if that action was successful, unlock the acting Nosferatu. You can burn this card (even if it is locked) to move a Nosferatu in
  torpor to the ready region."
  - The lock is an "as the action is announced" ability (the window Creepshow Casino uses). Its unlock is a **delayed effect owned by the
    action, not the card**: it applies after resolution and after the referendum, if any; it still applies if Warsaw Station has left play
    (ANK 20250120); and only if the acting vampire is still a Nosferatu then (LSJ 20090216, ANK 20180922).
  - The burn has **no timing**, so it can be used whenever its controller has the impulse: in any phase, during anyone's action and in
    combat (as The Barrens, "at any time (including in combat)", FAQ p. 47), but not in an "as played" window (only cancels and wakes go
    there). Rulings: burned after a diablerise action against the Nosferatu is announced, the action still succeeds if unblocked but no
    diablerie happens (ANK 20220218, ANK 20181107; `Torpor` already checks the victim is still in torpor at resolution); burned during an
    action to bring back a vampire sent to torpor in that action, the action ends and can't be continued (Ambulance; ANK 20220218,
    LSJ 20090325-2). It moves the vampire from torpor without the leave torpor action, so no block and no diablerie chance.
  - DSL: a timing `any_time` for abilities, offered in every impulse window to its controller (in sequencing order), never in an "as played"
    window. "Any time" still means holding the impulse: there is none between another copy being played and the contest (p. 17; see Unique
    cards and contests), so the burn can't be used to dodge a contest. Carver's hostage counters ("cannot be moved to the ready region") would stop it.
- **Heidelberg Castle, Germany** (100908, unique location): "Lock to move blood, equipment and/or retainers between any two ready vampires you
  control. Cannot be used during an action."
  - Usable whenever its controller has the impulse **outside an action**: any phase of any Methuselah's turn, between two actions of the
    minion phase. So the phases themselves need impulse windows for **every** Methuselah: the turn player first, then the others clockwise,
    the impulse going back to the turn player after anything is used, the step ending when all pass in a row (p. 8). This is the same window
    Madness Network needs for its off-turn actions (above).
  - "During an action" lasts until the action is over: not after resolution while its damage is still to come (Force of Will, Daring the
    Dawn; ANK 20171124), not between two combats of one action (Siren's Lure, ANK 20170918-2), not between a diablerie (or Abactor) and its blood
    hunt, which is part of the action's resolution (LSJ 20090722-2, LSJ 20030618, LSJ 20100112, PIB 20121028).
  - It can't be used "in response": an effect resolves at once, so there is nothing to answer except while holding the impulse
    (LSJ 20010110, LSJ 20050111). The engine needs nothing special for that: a window is only ever offered with the impulse.
  - It can't put a card on a vampire that may not have it (Enkidu and equipment, LSJ 19980831): moving a card checks the same holding rules
    as equipping (`holding_limit`).
- **The cost for play:** a phase-level window for each non-turn Methuselah at every stage would ask a lot of questions. The engine skips
  questions whose only option is to pass, so they appear only for a player who holds such a card, and the app's stops and the simultaneous
  windows (Timing, above) hide that from the table.

### Seating, turn order and direction
Three separate things, never one list:
1. **Seating ring** (physical, fixed): predator is to the right, prey to the left. Ousting closes up the ring.
2. **Direction of play** (a flag): **Reversal of Fortunes** (101629, political action): "direction of play is reversed. Prey is still
   to the left, however." It has no rulings. Can be toggled again.
3. **Next turn** = `nextTurn(turnPlayer)`, by default following the direction, but overridable: **Last Stand** (101074): when another
   Methuselah is ousted, the turn ends after the current action, **the ousted player's predator takes the next turn**, and there is no discard phase (the new
   turn starts immediately, so e.g. The Unmasking is not replaced). The minion phase ends (LSJ 20090731).

**ENGINE-CONV-006 (Convention):** what reversal flips. Only `nextTurn` follows the direction (built: `Game.reversed`, read by
`TurnTask` as the turn ends, so the predator takes the next turn). **"Clockwise" in the rules and in
card text means the physical seating direction and does not flip**: impulse order, polling, Igoli's Loyalty "starting with your prey and
going clockwise", Nod, Malkavian Time Auction "starting to your left", The Admonitions "passes counter-clockwise". Predator/prey never
change. Needs a source; no rulings exist for Reversal of Fortunes.

### Unique cards and contests (Rulebook p. 17, contested titles p. 18)
- Uniqueness is an **attribute**, not a card type. It defaults to true for crypt cards and for library cards marked "Unique", and card text can override it.
  The rulebook says "all crypt cards represent unique minions", but 8 crypt cards say "Non-unique": The Horde (Baali), Grotesque and Tupdog
  (Gargoyles), Aabbt Kindred, Fida'i, Valkyrie, Hermana Hambrienta Mayor/Menor. Vampires made from other cards follow their own rules: one made from
  a Master: Discipline placeholder is non-unique and the placeholder's text doesn't apply (LSJ 20071001). Spell of Life mummies are unique **by name**,
  so they contest unique minions with the same name, but not non-unique vampires; two mummies made from the same non-unique vampire contest each other
  (LSJ 20070928). Copies of a non-unique vampire each have their own circle of one (LSJ 20020609, G00003).
  The contest check compares the **name in play** (an attribute) among unique cards only.
- A second copy of a unique card entering play starts a **contest**: all copies go face down and **out of play**.
  Each contesting player pays 1 pool during each of their unlock phases or yields (the yielded card is burned, with everything on it). When the others have all yielded,
  the remaining card unlocks and turns face up during its controller's next unlock phase. Titles contest separately (1 blood per unlock phase, vampires in torpor must
  yield). Advanced and base versions of a vampire contest each other.
- **No impulse before the contest.** The second copy "is immediately contested" as it is brought into play (p. 17), so
  the copy already in play can't be used "in response" to save its effect: Dreams of the Sphinx can't be locked as another copy
  is played (RBK 2-card-types), and Warsaw Station can't be burned then either. While the new copy is played, only its "as
  played" window is open (cancels and wakes, see Timing): a cancel of the new copy (Sudden Reversal, or Wash from its
  player's predator or prey, on the second Warsaw Station) keeps the first in play untouched, and that is the only answer; otherwise the card enters play and the contest starts within the same event,
  with no window in between. So the entering-play pipeline (below) runs the contest check with no sequencing before it.
- **No voluntary self-contest:** if an effect would force you to contest your own card, the incoming copy is burned.
- Contest decisions happen in the unlock phase, *after* "start of unlock phase" expiries (Malkavian Dementia ends before unlocking or deciding contests).

**Anarch Convert** (200076, Caitiff, group ANY, capacity 1): "As the convert enters play, you can remove him from the game to make a non-titled vampire you
control Anarch and either gain 1 pool or draw 1 card from your crypt." Rulings:
- The "as enters play" ability **can be used before he enters a contest** with another copy in play, and that is not self-contesting
  (LSJ 20080526, RTR 2018, ANK 2021). About 6 other vampires have the same ruling (also "before, not after").
  **Erlik** (200434) is one: his "as he enters play" distribution of up to 5 blood can be used before he enters a contest with another Erlik
  in play, not after (LSJ 20080526, LSJ 20100902, ANK 20180626-1). So the contest doesn't stop an "as enters play" ability: it runs first, and
  the copy then goes face down with whatever blood it kept. When contests are built, his scenario checks that order.
- Can convert a vampire that is already Anarch, if it's untitled (PIB 2012).
- Hackerspace adds its counter when he enters play, *before* his ability is used, and a second counter if he makes a vampire Anarch (ANK 20210410).

**Advanced vampires and merging** (Rulebook p. 36–37, "Advanced"/merge; groups p. 6):
- Groups restrict **deck building only**: "This does not restrict a Methuselah from stealing vampires from other groups through play." So a merge
  pairs versions **by name, regardless of group**. Example: Theo Bell and Tegyrius, Vizier each have a base G2, an advanced G2, and a *base G6*. The advanced
  G2 can merge with the G6 base if you somehow control it (e.g. a permanently stolen vampire) and hold the other version in your uncontrolled region.
- Merge: if you control one version and the other is in your uncontrolled region, pay 4 transfers + 1 pool to move it onto the controlled one. Counters and cards on
  the incoming card are burned. The pair is a **single vampire** until burned (even if moved to the uncontrolled region), and effects that targeted it now target
  the merged version. The base card's *text* still applies but the rest of it (capacity, disciplines…) is ignored. The advanced card applies in full and wins
  conflicts (e.g. sect). Merged-icon effects apply only when merged. Merged or not, it contests other copies with the same name.
- Confirmed: Theo Bell (G6) "can be merged with Theo Bell (G2 ADV) if you get to control one (eg. Graverobbing)" (ANK 20220805).
  Order: control effects apply before the option to merge (Tariq's capacity drops as soon as he becomes controlled, before a merge, ANK 20190522).
- **Merging under temporary control** (Derived from the rulebook, no ruling): legal, because temporary control counts as "control", and the influence phase
  is still inside "until end of turn" or "until next unlock phase". The incoming card is always the merger's own (it comes from their uncontrolled
  region). The control effect carries over to the merged vampire ("effects that targeted the vampire now target the merged version"). When control ends,
  **the whole merged vampire returns**, so the other player keeps the merger's advanced card until it is burned. If the merger is ousted while holding it,
  both cards are removed from the game (G00001). When burned, each card goes to its owner's ash heap. Scenario test candidate. Mark it as derived, so a future
  ruling can override it.
- Data model: a vampire in play is a **stack of 1–2 cards**, possibly with **different owners** (stolen base + own advanced). When burned, each
  card goes to its own owner's ash heap. Identity for contest and merge = the canonical name; the card ID is only for printing and art.

**Capacity outside play.** Capacity-changing effects apply only in play. In the uncontrolled region, continuous effects from cards on the vampire are **paused** (Banishment:
PIB 20140122, TOM 19951209), and when it's controlled again they resume **without draining** the extra blood. **Exception:** *permanent modifications* change the
underlying value and apply everywhere (Dual Form [PRO]: the reduction is permanent even after Dual Form is burned and applies in the uncontrolled region, LSJ 20051103). The Becoming is
capacity 1 in the uncontrolled region (LSJ 20090625). So attribute evaluation depends on the zone, and the base layer has to distinguish "printed" from "permanently modified".

So **entering play is a pipeline with a fixed order**: `EnterPlay(card)` → **recompute attributes, drain excess blood** (Wormwood: before the contest and
before "as played/as enters play" effects, LSJ 20100902; Hermana Hambrienta drains before her own ability, LSJ 20051126; Tariq's capacity drops on becoming controlled,
before a merge, ANK 20190522) → "when enters play" triggers (Hackerspace) → **"as enters play" window** (abilities may remove the card itself) →
uniqueness/contest check (skipped if the card has left) → in play. A contested card
is a separate state ("contested, face down, out of play"): it is not in play for effects, but it keeps its cards and counters for when the contest is resolved.

### Monocle of Clarity (101240): open-ended natural-language questions
**Not ported (decided 2026-11-30):** with the Jyhad library, the user chose to leave it out; the rest of this section is
the design it would need, kept for later.
"During your unlock phase, if bearer is ready, you can ask any Methuselah a yes-or-no question pertaining to the game. He or she must answer
truthfully. If the question pertains to the future, the answer is not binding." Rulings: the answer is to the best of the player's knowledge; **the players must agree on the
meaning of the question's terms** (LSJ 20030908); answers about unverifiable things (deck contents) may be inexact and no judge check is allowed; the use must be
announced; compound questions are fine if the whole question is yes/no (LSJ 20021212).
- **Bot answers:** the question is translated (by an LLM or a UI picker) into a **structured query over the answering player's view**, using the DSL expression language.
  The asker confirms the parsed query (the "agree on terms" ruling) before it is evaluated, so the bot's answer is truthful by construction.
  Future questions: answered from the bot's current plan, not binding.
- **Bot questions:** structured templates ("hold a card that cancels X?", "a card of type Y?").
- **Human ↔ human:** free text, recorded only. This is the one part that genuinely can't be tested, so it goes through `RulingNeeded`/judge if disputed.
- **Knowledge impact:** answers are information. Each player view has a **known-facts log** (answers, revealed hands, looked-at libraries,
  cards shown when played). Hidden-card sampling for bot search (ISMCTS) must respect these facts.

### Blood hunt and Lay Low (Rulebook p. 35)
"When a vampire commits diablerie, a referendum is automatically and immediately conducted… This referendum is not an action, so it cannot
be blocked, and action modifiers and reaction cards cannot be played."
- A referendum with **no action around it**, often nested inside another action or a combat. Polling has no defined order for any referendum, so it
  uses ENGINE-CONV-001 like every other polling step. Its starting player is the **turn player** (no acting Methuselah; action modifiers and reactions
  are banned, so few other windows need ordering). No card called it, so every Methuselah may discard a political action card
  for 1 vote. Urban Jungle: +2 votes against.
- **Lay Low** (101075, Action Modifier/Combat, anarch): "Only usable when a blood hunt referendum passes and would burn this anarch. Move this
  anarch to the uncontrolled region (breaking any temporary control effects). Any cards and counters on this vampire remain with him." It is an action
  modifier played where action modifiers are forbidden, so it's a **replacement on the burn** that ignores the card-type window rules. Rulings:
  **it returns by the normal influence rule** (Rulebook p. 35: *any time* during the influence phase, blood ≥ capacity → may move to ready, excess drains;
  normal transfers apply, and its kept blood counts, so after a diablerie it often needs 0–1 transfers; capacity = its uncontrolled capacity, with paused effects excluded and permanent
  changes included). The 1995 ruling's wording "at the end of its Methuselah's influence phase" is older; follow the V5 rulebook; **it remembers every effect applied to it** (like a contested card, titles included);
  "rest of the game" effects pick up again when it comes back; "breaking temporary control" means it goes to the **last permanent controller's** uncontrolled region. If that's
  not the owner, it stays controlled by them in *their* uncontrolled region, is removed if they are ousted, and is kept if the owner is ousted (ANK 2020/2021).
- **ENGINE-CONV-007 (Convention): a card keeps its identity when it changes zone.** It isn't a new object as in MTG. Going to the ash heap or
  removed from the game → effects on it end. Going to the uncontrolled region via Lay Low, or into a contest → effects are **paused**, not ended, and resume when it returns.

### Abandoning the Flesh (100005): a reaction from torpor that cancels a diablerie
"Combat/Reaction. Only usable if this vampire would be burned. Usable by a vampire in torpor. [dem] Instead, remove this vampire from the game
(diablerie, if any, is canceled) and put this card in play. You can lock this card during a bleed action to give an acting vampire with
Dementation [dem] +1 bleed. A Methuselah can have only one Abandoning the Flesh." No deck has it yet. Rulings: not playable when the vampire is
burned by a blood hunt (LSJ 20070417); removed from the game, not burned, so no Soul Gem of Etrius (LSJ 20021010).
- **A reaction from torpor.** A vampire in torpor cannot play reactions (Rulebook p. 34); the card's "usable by a vampire in torpor" lifts that for
  itself only, so "who may play reactions" is a query a card can extend (like the locked-minion cards, `this.locked`), never a zone check.
- **A replacement on the burn, with a window before it.** "Would be burned" must be asked before the burn, and "instead" replaces it with a
  removal: the Lay Low pattern (a burn event in the pipeline that replacements can catch), from any source of burning (aggravated damage in
  combat, diablerie, a card's "burn this vampire").
- **"Diablerie is canceled", although nothing can interrupt diablerie** (p. 34: "effects may be played either before or after"). So the
  burn the diablerie will cause has to be known **before step 1**: the window for "would be burned" opens as the diablerie begins, and if it is
  used, none of the diablerie happens: no blood moves, no equipment is taken, the victim is not burned, and there is no blood hunt, since no
  diablerie was committed (derived from "canceled", no ruling says so about the blood hunt). Today `Torpor.Diablerie` moves the blood first,
  so it needs that window first when the card comes.
- **Who plays it in which role.** Against a diablerise action the victim's controller is not acting, so a reaction is the normal kind of card.
  In a **blocked leave torpor** the victim is the acting vampire, and the acting Methuselah normally plays only action modifiers (p. 25); the
  card's own window ("would be burned") is what makes it playable, so the reaction type is not checked against the role there (open: no
  ruling found). In combat, burned by aggravated damage, it is played as a combat card.
- The blood hunt ruling stands alone: the diablerist is ready and the card's text would fit, so the engine keeps it as a per-card exception
  (`requires` against the cause of the burn), not a general rule about blood hunts.

### Cloak of Blood (100360): a diablerie with extras, and its blood hunt
"Requires a vampire with capacity above 5 who can commit diablerie. (D) Diablerize a vampire in torpor, and this vampire may gain one level of a
Discipline the victim had. In the resulting blood hunt referendum, this vampire gets an additional 2 votes." No rulings, no deck yet.
- **"Who can commit diablerie" is a query**, not "is a ready vampire": cards that forbid it (Cursed, p. 41: "cannot commit diablerie"; an ally
  playing as a vampire, G00011) remove the action from legal moves. The same query decides the blocker's chance in a blocked leave torpor.
- **Always directed** ("(D)"), unlike the basic diablerise action, which is directed only at another Methuselah's vampire (p. 23). Aimed at
  your own vampire in torpor it is directed at your own card, so blocked by prey and predator (p. 24), and its stealth is 0.
- **"The resulting blood hunt"**: the diablerie remembers the action that caused it, so a `lasting referendum` from the action card can find
  that blood hunt (+2 votes for the diablerist, counted only if it is ready, p. 28). If the diablerie is cancelled (Abandoning the Flesh) there
  is no blood hunt and no Discipline.
- **A Discipline gained**: one level of a Discipline the victim had, read **as the diablerie happens** (the victim is burned at once, so its
  last layered Disciplines). One level: basic if the diablerist had none, superior if it had basic. It is a permanent change of the base layer
  (like Dual Form's reduction), not an effect that ends when the card goes to the ash heap.

### Carver's Meat Packing and Storage (100303): hostage counters
"Unique location. After a vampire with capacity 3 or less goes to torpor, put 1 hostage counter on them. Vampires with any hostage counters
cannot be moved to the ready region or be diablerized. Lock during your master phase to add X blood to a ready vampire you control, where X is the
number of vampires with any hostage counters. During any unlock phase, any ready vampire can burn 2 blood to burn any vampire's hostage counters.
After this card leaves play, burn all the hostage counters." Ruling: burning the counters can be done only once each turn (ANK 20200729,
"During X, do Y", Rulebook p. 16).
- **Typed counters.** A hostage counter is not blood. `CardInstance.counters` is one number today (blood, life, or a card's counters), so the
  first card that puts a second kind of counter on a vampire needs counters by kind. The X of the lock counts vampires, not counters.
- **A trigger on going to torpor**, at any table seat, on the capacity as the vampire goes (layered). Milestone 1 has 3-capacity vampires
  (Rosalina Cortez).
- **Prohibitions read by legal-move generation**: with a hostage counter, no leave torpor, no rescue, no diablerise, and no other move to the ready
  region (a card's effect); and the blocker of a leave torpor gets no diablerie chance (it can't happen anyway: no leave torpor). If the counter
  arrives after such an action was announced, the move or the diablerie simply doesn't happen at resolution (`Torpor` already rechecks the zone).
- **An ability of a location used by anyone's vampire, in anyone's unlock phase**: `by` any ready vampire, cost 2 blood, `limit 1 per turn`
  counted for the card. The card's controller doesn't choose who uses it.
- **"After this card leaves play"**: a trigger on the card itself leaving (burned, contested, its controller ousted), clearing every vampire's
  hostage counters.

### Replacement draws and committed hidden cards
- **The replacement count depends on how the play resolves.** Concealed Weapon (100392) takes two cards from hand (itself + the weapon). Infernal Pursuit rulings: "If
  canceled as it is played, its effect is not applied and **only one card is drawn as a replacement**". A later cancelled combat card draws an extra
  replacement (ANK 20191211). No card is replaced during the "as played" window (G00058). So the replacement count is computed **after** that window closes, from the
  cards that actually left the hand. A cancelled card's "do not replace until" clause, or alternate replacement (Steely
  Tenacity), is cancelled too, and the card is replaced normally, at once (G00058, LSJ 20080630, LSJ 20011023). So the
  delay is decided only after the window, and `PlayTask` and `ActionTask` do so.
- **Committed hidden cards** (Gift of Proteus, Blessing of the Beast, Persistent Echo, Charming Lobby): the **count** is announced when the card is played,
  and those cards must be in hand before the replacement draw (PIB 20150428). Charming Lobby: kept aside face down, not shown. At resolution they are placed (if
  fewer remain, e.g. after Form of Mist, all of them are). If the play is cancelled or fails, they stay in hand. → A **committed sub-zone of the hand** (still in hand, hidden,
  can't be used for anything else). Opponents learn the count only, which goes into their known-facts log.
- **Stored face down** (Storage Annex, Mokolé Blood, Shilmulo Tarot, Aaron Fletcher…): out of play, visible only to the controller. On a contested copy
  they are placed *before* the contest (ANK 2022). If the host card is stolen, its stored cards go with it (the new controller may take them), but they still return to the
  owner's ash heap or library (LSJ 2000, PIB 2012).

### Replacement obligations (delays, Capuchin, alternatives)
Rulebook p. 16: "The number of cards in your hand should always match your hand size (cards that are replaced later reduce your hand size…)".
- **Delays ("do not replace until X")**, mostly on Gehenna events. Release conditions: a Methuselah ousted (Absimiliard's Army), your prey ousted (The Rising), diablerie
  (Blood Weakens, Slow Withering, Fueled by Heart's Blood), a titled vampire to torpor (New Inquisition), a successful hunt (Restricted Vitae), a vampire leaving torpor (Torpid
  Blood), your next discard/unlock phase, "as long as this card is in play" (the Falls, Dragonbound, Veil of Darkness, The Uncoiling). Timing-tied: Blood Weakens (discipline cards during
  an action → until the end of the action or until the hand is empty), Nightmares upon Nightmares (discards → until the master phase), Port Authority (discard-phase discards → next unlock).
- **When the condition is met, the card is replaced before any other effect** (New Inquisition before Fame's pool loss, LSJ 20100527; Port Authority before unlocking,
  ANK 20200629). **Delays stack and the longest wins** (Meddling of Semsith, LSJ 20070320). Unreplaced cards count against hand size (ANK 2018/2023).
- **Visit from the Capuchin** (102126): "+1 hand size for each counter… Each time you would replace a card other than this card, **instead** burn 1 counter." It replaces the
  replacement draw. If another effect offers an alternative (Steely Tenacity), **the player chooses** which applies (ANK 20200905). The same choice applies to Agaitas'
  source change.
- Model: each played card creates an **obligation** `{card, release: immediate | until(condition…) (longest wins), allowedSource}`. Hand size = base + modifiers −
  open obligations. On release: a `ReplacementDraw` through the pipeline, with "instead" effects (Capuchin) and alternatives (Steely Tenacity, Agaitas only if immediate)
  as competing replacements, **chosen by the drawing player**. Released obligations resolve before other effects of the releasing event.
- Related: Veil of Darkness reveals the top card "before drawing to replace", so it has to fit into the same pipeline before the draw.

### Drawing from another library: Agaitas + Learjet (Harbinger mill)
- **Agaitas, The Scholar of Antiquities** (200019): "When you play a card, you may draw its replacement from your prey's library instead of your own. Put the card
  drawn face-up in front of you. It is still considered to be in your hand." **Learjet** (101080): "Each time you draw to replace a card this minion played as
  an acting minion, you may draw an additional card (discard afterward)."
- Combo: additional draws (Learjet, Infernal Pursuit, Aura Reading) are **not** subject to Agaitas (LSJ 20011202), so the extra card comes from your own library. But the
  Learjet draw is optional and is decided after seeing the normal replacement (LSJ 20050224). Then discarding the prey's card sends it to the **prey's** ash heap (owner rule),
  milling one card per action.
- Rulings: a delayed replacement prevents Agaitas (Meddling of Semsith, Bum's Rush; LSJ 20020718), while Learjet's extra card comes when the delayed replacement is drawn
  (PIB 20110718). If Agaitas is burned, the prey's cards already in front of you stay playable, but there are no new draws from the prey (LSJ 20100304). Concealed Weapon may pick a weapon
  from them (LSJ 20050913).
- An empty library doesn't oust (Rulebook p. 16: you stop drawing and keep playing). A Methuselah who has run out of library cards may **withdraw** (glossary), which brings in
  fractional VPs. Milling pressures the prey but doesn't win on its own.
- Kernel: **typed draw events**: `ReplacementDraw(playedCard, timing: immediate|delayed, sourceLibrary)` (the source can be changed by effects like Agaitas)
  vs `AdditionalDraw(sourceEffect)` (the source can't be changed). The replacement count follows the "computed after the as-played window" rule above.
- **Open (no ruling):** what happens to prey-owned cards in your hand when the prey is ousted. The rulebook covers only cards in play, so the engine raises `RulingNeeded`.

### Ownership vs control (Rulebook pp. 15–16)
"Your cards can become controlled by other Methuselahs but are never owned by them." Burned cards go to the **owner's** ash
heap. Drawn cards go to the owner's hand or uncontrolled region. When a player is ousted, their cards controlled by others stay in play, and others' cards
they control are removed and returned at game end. Temporary control (group G00001) reverts. 17 card texts mention the owner.
Design: `owner` is final (set at deck load). **`controller` is derived on read**, in this order: active control-change effect →
for a minion card on a minion, that minion's controller → for a master card in play, the player who played it → owner. Control changes are
continuous effects (temporary ones expire with their scope, permanent ones never do), so there is no manual swap-back. **Destination**
zones (ash heap, library, crypt, hand when a card "returns") always use the card's owner (RTR 19970425). But a **hand belongs to whoever holds it** and may contain
cards owned by others (Agaitas, below). **Visibility is per card**, not per zone (face-up cards in a hand are public).

Temporary control and ousting (G00001 rulings):
- Ousted while temporarily controlling a minion → **the minion is removed from the game**, not returned (ANK 20181110, a reversal of
  earlier rulings that returned it).
- Control ends and the minion would return to an ousted Methuselah → removed from the game (ANK 20181110).
- On normal expiry it returns to the **previous controller** (not necessarily the owner), even in torpor (LSJ 20010119).
- "Removed from the game", not burned: no "when burned" triggers. Cards and counters *on* it are burned (Rulebook p. 15), so its
  equipment goes to its owner's ash heap.
- **Order trap:** the oust must (1) record everything the ousted player controls, (2) remove those cards, (3) only then end the ousted
  player's effects. Ending the effects first would let the minion fall back to a previous controller, which is the overruled ruling.
- Control effects **stack** (e.g. Malkavian Dementia on a minion already under Puppet Master) and fall back one layer at a time. A layer that
  points to an ousted player means removal. The pre-2018 behaviour is a rule-set version option.

### Boons and ousting (Rulebook p. 37 + card rulings)
Rulebook: at 0 pool a Methuselah is ousted. Their controlled cards leave the game, their predator gains 1 VP and 6 pool,
and seating closes up. If a Methuselah and their prey are ousted at the same time: VP but no 6 pool. **An ousted player can still win** on VPs,
so player state persists after ousting.

Boons (tag `boon`) turn ousting and other key moments into replaceable events, followed by a **lasting relationship between two
Methuselahs** (a card in play, controlled by the booner, that references the other player):
- **Life Boon** (101103): out-of-turn. Give pool to a Methuselah with no pool to keep them in the game. The booner steals 1 pool in each of their
  unlock phases, and **gains any VP the target would gain**, until the booner is being ousted or has gained 1 VP. Rulings:
  - If they went negative or owe more than they have, the booner must give enough to cover it (RTR 1997, ANK 20230817).
  - Several Life Boons **reserve a series of VPs** (a queue), not one shared VP (RTR 19951017).
  - Half VPs are redirected too, and the card is burned only after a full 1 VP (RTR 19991206). **VP must be rational, not int.**
  - Target ousts its prey at the same moment it is ousted → the booner gets the VP, the target gets 6 pool (LSJ 20021029).
  - If you Life Boon your predator, you don't get the VP when they oust you (reversal: RTR 20000501).
- **Extremis Boon** (100676): played by the *player being ousted*, out-of-turn. **An auction**: other Methuselahs bid pool. The opening bid must
  keep the target in the game (ANK 20190827). The high bidder's pool goes to the target, losing bidders pay nothing (LSJ 20031121). Then the
  high bidder may steal up to 2 pool as a master phase action, and the target can buy the card off for 6 pool.
  The rules don't define a bidding procedure → **ENGINE-CONV-003** (built for the Jyhad auctions, `AuctionTask`: open
  ascending bids in seating order, closed when everyone but the high bidder passes in a row; a bid must be higher, so no ties). Same driver as polling. Supported by
  Malkavian Time Auction: "Bidding continues until noone wants to bid. You do not participate in the bid." (LSJ 20030604).
- **Major Boon** (101145): replaces who burns pool for a successful bleed. Can't be chained: the loss comes from a card effect, not a bleed (RTR
  19970630). Several in play can't all be burned on one bleed (LSJ 19990218). After it, only "when the bleed would be successful"
  modifiers and reactions are allowed (a narrowed window).
- **Minor Boon**: replaces "going into torpor" (combat still ends). **Lesser Boon**: replaces "would successfully block" with
  "resolves as if unblocked".
- **Blood Trade** (event): burns all boons and stops new ones being put in play (a global ban on a tag). **Sean Rycek**:
  burns a boon as a (D) action.

Kernel consequences:
- **Ousting is a pipeline event**: `propose Oust(M)` → "being ousted" window (Life and Extremis Boon) → replacement (stays in
  the game, with pool topped up to cover a negative total) → apply (cards leave, VP and pool awarded, seating closes up). When several players are ousted
  at once, the outs are processed together for the VP/pool rule.
- **VPs are award events** (`AwardVP(M, q)` with q rational), so boons can redirect them as replacements, applied in queue order.
- An auction is a sub-protocol like polling: a window type with its own driver.

## Action flow (Rulebook, p. 26)
After the action is announced:
- **A. No current block attempt.** Sequencing applies. Players can play effects, and eligible
  Methuselahs can declare a block attempt (go to B). **A Methuselah who passes can't declare a
  block for the rest of the action unless the target changes** (a sticky pass). When everyone passes, go to C.
- **B. Ongoing block attempt.** Sequencing applies. The target can't be changed. The blocker's
  Methuselah may use effects that force the current blocker to attempt the block. When everyone
  passes, the attempt resolves: success means the action is blocked, otherwise go back to A.
- **C. Blocks declined by all.** Sequencing applies. A target change goes back to A. When everyone passes, the action succeeds and resolves.

**Who may block** is one query made of separate restrictions, so an effect can lift just one of them. Example: **Eagle's Sight** [AUS] (100598):
"This vampire attempts to block the current action, ignoring the normal prey, predator or target restrictions." Rulings: it lifts
**only** the seating/target restriction. Every other restriction still applies (Blood Bond, Day Operation, Seduction, **and an earlier decision
not to block**, which is the sticky pass from state A) (RTR 1995/2002). It covers one block attempt only. If the action later continues as if
unblocked (Form of Mist), another one is needed (LSJ 20030227). Playing it *is* the block declaration (A → B). Its cost stays paid if
it is cancelled (G00155).

Resolution: the action's cost is paid only on success. Action modifier and reaction costs are
always paid when the card is played. When an action is blocked, the action card is burned, and two
things happen at the same time: the blocker locks and combat begins. If an effect ends the action
first, neither happens.

## Referendum (Rulebook, pp. 27–28)
Steps:
1. Choose the terms. They are chosen only after the political action succeeds.
2. Polling. First comes a sub-step for cards usable "before votes and ballots are cast". Then
   everyone casts **in any order, called out freely**. The step ends when all Methuselahs are
   finished. The book's optional time limit is 15 s after the last vote or ballot cast.
3. Resolve: passes if votes for > votes against. **Ties fail.**

Vote rules:
- A cast vote or ballot **can't be changed**.
- All votes and ballots from one source (a vampire, a card) must be cast the same way.
- Gaining a vote and casting it are separate steps. Votes you have don't have to be cast.
- Political action cards give at most 1 vote per Methuselah. The card that called the referendum
  is its caller's 1 vote, so the caller may not discard another; the others may discard one each (FAQ p. 46). When no
  card called the referendum (a blood hunt), every Methuselah may discard one.
- Titles (only while the vampire is ready, locked or unlocked doesn't matter): primogen 1,
  prince/baron 2, justicar 3, Inner Circle 4. Other titles are given on the card text (p. 40).
- The Edge: burn it for 1 vote.
- Other cards follow the normal play rules. Only the acting minion can play action modifiers.
  Reactions can be played only by ready, unlocked minions of other Methuselahs.
- You may vote against your own referendum.

**Polling has no impulse.** It is the one step where the rulebook deliberately leaves the order undefined.

### ENGINE-CONV-001: polling driver (Convention)
One state machine runs underneath both modes:
```
Polling:
  done = {}
  on cast/gain by any M: done = {}    # any activity reopens the step for everyone
  on finish by M:        done += M
  close when done == all players      # real-time mode: also close after a 15 s idle timeout
```
- **Starting player:** the acting Methuselah for a political action, the turn player for a referendum with no action (blood hunt).
- **Turn-based mode** (bots, offline, search): the impulse order of an undirected action, with
  casts returning the impulse to the acting Methuselah. This always terminates, because every
  non-pass consumes a finite resource. If nobody casts, the result is 0–0, which fails.
- **Real-time mode** (online humans): free submission, closed when everyone is done or by the timeout.
- Known gap: free order allows players to wait each other out over who commits first. Turn-based
  mode replaces that with a fixed order, so bluffing behaviour differs between the two modes.

## ENGINE-CONV-002: card-text structure (Convention, needs a source)
Community convention, not found in the V5 rulebook or as a general ruling in `data/rulings`. Effects joined
by **"and" in one sentence are simultaneous and grouped**. **Separate sentences resolve in order**, each in the scope
that exists at that moment. Official evidence that sentence structure matters (Rulebook glossary, "Lock X to do Y"): **"Lock X to do Y" effects
cannot be used by locked minions under a wake effect; "Lock X. Do Y" effects can.** So the DSL has to keep a
lock that is a *cost* ("to") separate from a lock that is a *step* (a separate sentence).
Rulings that agree with it:
- Deep Song (ANK 20200702): "lock and enter combat" are simultaneous, and both are lost if the action ends first.
- Blocked action (Rulebook p. 26): lock + enter combat are "two simultaneous consequences", and both are lost if
  the action ends first.
- Rötschreck: "Combat ends." resolves first. Then "locked and sent to torpor" happens outside combat, both or neither.
**This is vague, and sentence structure is only a hint.** Other cards can step in between a card's steps.
Example: Rötschreck's "Combat ends." can be replaced by Telepathic Tracking ([AUS] "combat would end. Instead,
start a new round"), or followed by after-combat effects that start a new combat (Pocket Out of Time [TEM], Fast
Reaction, Hidden Lurker). Its ruling patches this per card (if combat continues or a new one begins, no lock or torpor).
Engine model:
1. Each step is a full event through the pipeline, so replacements apply to it.
2. A step boundary opens the step event's "after" windows and triggers before the next step runs.
3. Later steps declare the conditions they assume (e.g. `if not in_combat(v)`) and are re-checked after any interruption,
   and skipped if those conditions no longer hold.
4. A script with no declared conditions, interrupted at a step boundary → `RulingNeeded`, not a general rule.

DSL mapping: `seq { … }` for sentences, `together { a; b }` for "and" groups (atomic: one event batch,
all-or-nothing if the scope ends first). LLM card translation must keep sentence boundaries, and a check flags
scripts whose structure differs from the text. Also open: what happens when only one part of an "and" group is
impossible (e.g. the vampire is already locked). Needs a source ruling (likely LSJ newsgroup era).

## Limited effects, and when order matters (Rulebook pp. 9, 20, 31, 43, 49)
**"(limited)" is a rule about playing, not a cap on the total.** Rulebook p. 20: during a bleed, an action modifier can't be played to increase the bleed
"if the bleed amount is already being increased by another action modifier card (unless any of them does not count against that limit)". P. 31: a
minion can't use more than one card or effect (a source) to gain additional strikes per round. Glossary p. 43 restates both; "(limited)" on 76 cards is
only a reminder. So the engine checks, **when the card would be played**, whether another limited source is **currently** increasing the bleed (or has
given additional strikes this round), and never clamps the resulting amount. The total can go above what one limited card gives, and that is legal:
- **Foreshadowing Destruction** (100765) [DOM]: "+3 bleed if the target Methuselah has 9 or fewer pool (limited)". The condition reads **the current
  target**, live. Played against a target with 10 or more pool it doesn't increase the bleed, so it doesn't count against the limit, and another limited
  +bleed can be played before or after it (PIB 20110817, FAQ p. 49; the October 2019 newsletter: the limit "does not care about the order"). **A bounce
  changes it**: redirected from an 8-pool target to a 12-pool one (Deflection and the other target changers, G00106), the +3 is gone, it stops counting, and
  another limited modifier can be played (ANK 20211019-2, Ankha's answer in the VEKN forum thread). The opposite bounce, from 10+ to 9 or less, is the strange case: see ENGINE-CONV-014.
- **"Does not count against the limit"** (Command of the Beast [DOM], Leverage, Power of One [pot], Divine Image [SER], Quickness [CEL], Hell-for-Leather
  [cel], Battle Frenzy): the bonus never counts, and "a limited bleed modifier can be played before or after" (LSJ 20100218, RTR 20180511-2; for additional
  strikes LSJ 20001206, ANK 20211124). Command of the Beast is limited at [dom] and not at [DOM], so **"counts against the limit" belongs to each effect**,
  not to the card.
- **Additional strikes**: Lightning Reflexes (101107) "[cel] Additional strike (limited). [CEL] Burn X blood to get X additional strikes (limited)":
  one source giving X strikes is one use of the limit. A non-limited source (Quickness [CEL]) adds strikes on top of it. A card whose effect includes a
  limited additional strike **can't be played at all** once the limit is used, even for its other part: Dust Up [cel] can't be played just for the dodge
  (ANK 20220204).
- **A cancelled limited effect doesn't use the limit** (LSJ 20030224, Asguresh LSJ 20100206). The limit belongs to the **action**, not the minion: a vampire
  taking over with Mask of a Thousand Faces can't add a second limited bleed (ANK 20190117-1).
- **Leverage** (101098), no Discipline: "Burn the Edge to get +1 bleed {that does not count against the limit}. You cannot gain the Edge this action. If you
  would get the Edge, it is burned instead." Three engine points. (1) **The Edge is a cost**, like pool or blood: only the Methuselah holding it can play
  Leverage (Rulebook p. 8: costs are paid only with your own resources, and you must control the Edge to burn it for a cost), and it is paid even if Leverage is cancelled (G00155). (2) The unlimited wording is
  **errata** (the `{…}` braces in the CSV). The printed card was an ordinary limited modifier, so the script follows the current text. (3) **A replacement on
  the Edge for the rest of the action**: the successful bleed would give the acting Methuselah the Edge (p. 20); instead it is burned, back to uncontrolled.
  So "gain the Edge" is an event in the pipeline that replacements can catch, not a direct state write. A limited modifier can go before or after it
  (LSJ 20100218, RTR 20180511-2).
- **Spying Mission** (101857) [OBF] "can be recursed": "Only usable if a bleed would be successful. Instead, the bleed burns no pool, is unsuccessful, and
  this card is put on this vampire. The next time this vampire is about to successfully bleed the same Methuselah, burn this card and this vampire gets
  +2 bleed." Missions already on the vampire burn only when the bleed is **about to be successful**. Played in the "would be successful" window, under
  normal sequencing with the acting Methuselah first, a new [OBF] Spying Mission turns the bleed unsuccessful, so the old ones don't trigger and **the stack
  grows by one each turn**. When the player finally lets a bleed through, they all burn at once, +2 each (ANK 20200609). After they burn, nothing more can be
  played until the action resolves (LSJ 19980105): no target change, no Archon Investigation, no reaction. Spying Mission is a card in play, not an
  action modifier played to increase the bleed, so its +2 doesn't count against the limit. A bleed reduced to 0 is not "about to be successful", so no
  Spying Mission (PIB 20150612). Kernel: the "would be successful" window comes **before** the "about to be successful" trigger point, and a replacement
  played in the window prevents the trigger.
- Model: each bonus effect records `countsAgainstLimit` and which limit it belongs to (the bleed of this action, or this minion's additional strikes this
  round). It counts only **while it is actually increasing the amount** (live, uncancelled). Legality of a limited play = no counting bonus in place at that
  moment, and the check runs **only when a card is played**, never on the total afterwards. DSL: the `limited` tag is checked against the whole card text
  today. Command of the Beast is limited at [dom] and not at [DOM], so the marker has to move to the effect (`bleed(+1, limited: true)` or the reverse) with
  the first such card.

### ENGINE-CONV-014: a limited bonus that switches on later (Convention)
Foreshadowing Destruction [DOM] played against a 10+ pool target, then a limited +1 bleed (legal: the first isn't increasing anything), then a bounce to a
target with 9 or less pool. The engine **re-reads the condition against the new target, so the +3 switches on**, and the bleed now carries two limited
bonuses. That's legal, because the limit is checked only when a card is played. No rules director has ruled on this direction. In the VEKN thread
(ANK 20211019-2) only a player answers "yes", citing PIB 20110817 and the 2019 newsletter. It follows from "the target" being read live, which the switch-off
ruling confirms. A future ruling may override it.

**Order matters differently for trifles.** Limited bonuses can be played in either order (the rulings above). A trifle can't: "When a Methuselah
successfully plays a trifle, they gain an additional master phase action … only one … in a given master phase; any subsequent trifles act like regular
master cards" (p. 9). The bonus comes only from the first trifle, and playing any master card needs a master phase action still in hand. So to get the bonus
a player **must play the trifle before spending their last master phase action**; played last, it is just a master card. The engine does nothing special
(the three master-phase counters already capture it: actions left, out-of-turn master since your last turn, trifle bonus taken). But **legal-move
generation and bots** have to treat the order of master cards as a real choice, because the same set of cards played in another order gives a different
result. Assisted mode can warn "play the trifle first". An out-of-turn trifle gives the action in the next master phase (p. 9), and a cancelled trifle
gives none (LSJ 20090626).

## Strikes chosen early and setting the range (Rulebook pp. 29–30, group G00127)
**Abilities that come with a strike choose it.** "If a minion uses the maneuver from a strike card or a weapon, they are effectively choosing their
strike as well", so no other strike card or weapon can be used to maneuver that round (p. 29), and the minion "cannot choose any other strike for their
initial strike of the round" (p. 30); additional strikes are free. The .44 Magnum FAQ (p. 47): if the strike then can't be used (Immortal Grapple), the
minion doesn't strike at all. The other way round, the optional maneuver can't be used if the strike can't (G00024, LSJ 20021028). Sniper Rifle says
the same of its range setting ("their initial strike that round must be with this weapon"), and is committed only when the rifle set the range
(RTR 20020501). In the DSL such an ability sits **inside the `strike` block** (`Ir.Strike.abilities`), in the `maneuver` or `before_range` window,
and the engine records "initial strike committed to S" for the round when it is used. A card that later allows not striking still applies (LSJ 20071017).

**The commitment is a record**, one per minion per round: `{minion, strike source, reason (maneuver | range), time}`. When strikes are chosen, a
committed minion's only legal initial strike is that one, and **if it can't be used or paid for, the minion gets no strike** (not a hand strike instead).
Ways out and ways it fails:
- **Additional strikes** are free (p. 30).
- **Strike costs** (`strike_cost`): Lucian, the Perfect ("Strikes against Lucian cost an additional blood or life"), Dam the Heart's River [QUI].
  Paid when the strike is chosen, so a committed minion must pay. Lucian's tax covers strikes against him, not strikes aimed at cards on him
  (LSJ 20090528-2), and includes strikes whose damage comes after combat (LSJ 20031118).
- **"May choose not to strike"** (`may_decline_strike`): Lucian, Dam the Heart's River [QUI]. A minion locked into a strike by a maneuver can't
  decline against Lucian (LSJ 20090528-2-2), but may when such a card was played after the Sniper Rifle set the range (LSJ 20071017).
- **"Burn 1 blood now or cannot strike this round"** (Skin Trap [VIC], before range): a decision when it resolves. A committed minion who doesn't pay
  (or can't: an ally) has no strike.
- **The strike becomes unusable**: Immortal Grapple (no strike, TOM 19951217 and the .44 Magnum FAQ); Evil Eye on a strike card ("cannot choose another
  strike", overriding the default that a cancelled strike card lets the minion choose again, p. 16); the weapon leaves play before strikes resolve.
- **Nothing switches a commitment to another strike.** Blood of the Cobra [QUI] plays another strike card, but is a strike card itself, so a committed
  minion can't play it.

**Setting the range** (G00127: 22 cards, including Squirrel Balance, Asanbonsam Ghoul, Neutral Guard, Storm Sewers, Cold Aura, Cailean, Sniper Rifle).
Once a round's range is set, no other effect can reset it and the determine range step is skipped, but other pre-range effects can still be played
(RTR 19970630, ANK 20180720). **The first effect to set it wins** (PIB 20120214). Per round, the order in which setters get the chance:
1. Effects that fixed the range before combat began, as the combat's own triggers, in sequencing order, so the acting side first: Squirrel Balance
   ("if blocked, range in the first round … is set to long", played as the action is announced) before Asanbonsam Ghoul ("if it blocks"), as in the
   ruling's example.
2. Effects that set the range of **each** round (Neutral Guard [obe], Storm Sewers), at the start of the round. The ruling's example puts Neutral Guard
   after both of the above.
3. The `before_range` window, under sequencing: the acting minion first (p. 29), then the opposing minion, and back to the acting one after any
   effect, until both pass. The first range setter played there wins, and the rest become unusable for that round.

State: each combat round holds `range` plus `rangeSetBy` (the effect, for the log and for Sniper Rifle's commitment). `set_range` on a round whose
range is set does nothing, and a card or ability whose use would set it is not offered as a legal play.

### ENGINE-CONV-011: two "each round" range setters (Convention)
The rulings order one-time setters against Neutral Guard, but not two effects that both set every round (Neutral Guard and Storm Sewers on the same
action, each choosing a different range). The engine applies them in the order they came into effect (the earlier wins), like the other first-resolved
cases. It's a choice: a `RulingNeeded` would come up every round of such a combat.

### ENGINE-CONV-012: what breaks a strike commitment (Convention)
1. **Only options that arrive after the commitment release it.** A `may_decline_strike` effect lets a committed minion decline only if it came into
   effect after the commitment's time. That reconciles LSJ 20090528-2-2 (Lucian is in play before the maneuver, so no release) with LSJ 20071017
   (Dam the Heart's River played after the Sniper Rifle, so release). The 2007 ruling also names Lucian among the cards "played after", which doesn't
   fit a vampire already in combat. The engine follows the later 2009 ruling for him. A strike cost added after the
   commitment (Imprison, Dam the Heart's River [QUI]) releases it the same way (G00152).
2. **A committed minion that can't use or pay for its strike gets no strike**, as with Immortal Grapple (TOM 19951217, FAQ p. 47). No ruling covers
   an unpayable extra cost (a vampire with no blood against Lucian, an ally under Skin Trap), and none covers a weapon leaving play after the commitment.
   Both go the same way.

### Sniper Rifle when the combat changes: new combat or swapped combatant
The rifle sets the range only for "the resulting combat" of the bearer's own block. The question is whether the combat is still that one.
- **A new combat: no rifle.** Psyche! (LSJ 20010814), Coordinate Attacks [san] (another combat after the round). A **Slave** "cancel[s] the combat" and
  enters combat with the blocker instead (Rulebook p. 41, glossary), so that is also a new combat (ANK 20200115). **Siren's Lure** [mel]: the block
  attempt fails, so the bearer never blocks, and the combat after action resolution is queued by the card, against the lurer (LSJ 20021121, ANK 20250614).
  `combat.from_block_by(m)` is false in all of these: it describes how the combat began, not who is in it.
- **A swapped combatant, same combat: Free Fight** [san] (100789, "becomes the combatant instead (and combat continues)"). No ruling; this is our reading.
  - The bearer blocked a Blood Brother and the Blood Brothers swap: only the bearer's opponent changes, so the rifle still works. The acting side goes
    first before range (p. 29), so the swap can come before the rifle. Free Fight is still playable after the rifle set the range (other pre-range effects
    stay playable, RTR 19970630); the new opponent fights at long range and the bearer stays committed to the rifle strike.
  - The bearer is a Blood Brother blocker and is swapped out: the new combatant didn't block, so no rifle. A range already set stays set (nothing resets
    it), and the commitment leaves with the bearer: the new combatant chooses its strike freely. A rifle moved to the new combatant by Clockwerx [san]
    wasn't on the blocker when it blocked (as Disguised Weapon, LSJ 20021028).
- **Rule:** an ability inside a strike belongs to a minion who is a combatant. `from_block_by` and `blocker_had` stay true after the blocker is swapped
  out, so the rifle's script checks `combat.involves(bearer)` as well.

## Combat (Rulebook pp. 28-34, Design)
What `CombatTask` does, and the traps it has to keep, built or not:
- **Resolution order.** Combat-ends strikes resolve before everything, even first strike, and end combat before other
  strikes resolve (p. 33). Then strikes with first strike, with their own damage resolution, so a minion sent to torpor
  or burned by one never strikes (p. 34). Then the rest, simultaneously: effects first (steal blood moves counters before
  the mend step, excess drains), then damage resolution (p. 31).
- **Range.** A strike is effective at close range only, unless it is ranged ("R" damage), a dodge or a combat-ends strike
  (p. 30). A card that says "only usable at close range" (`range close` on its strikes) is close range only even for
  its dodge: Anesthetic Touch [aus].
- **Anesthetic Touch** (100066, scripted ahead of its deck for these cases): "[obe] Strike: hand strike. Combat ends
  immediately after the resolution of this strike." It is **not** a combat-ends strike: just a hand strike that resolves
  with the others (LSJ 20011210-1); combat ends after strike resolution, so its damage is still prevented and mended
  (LSJ 20011210-3); a dodge does not stop combat from ending (LSJ 20011210-2); [OBE] adds first strike. In the language:
  `hand_strike()` and `end_combat(after_resolution: true)`; the engine sets "ends after this resolution" even when the
  strike is dodged. With first strike ([OBE]) it resolves first, its damage is resolved, and combat ends **before the
  opposing strike resolves**; but a dodge still protects from it (a dodge works even against first strike, p. 33) and a
  combat-ends strike (Majesty) still resolves before it. `CombatTest` covers each case, with a test-only vampire with
  superior Obeah (`Scenario.TEST_CARDS`): every real Obeah vampire has text needing triggers.
- **Dodge** protects the dodging minion from the effects of the opposing strike (p. 33), not from a combat-ends strike,
  and not from "combat ends after resolution".
- **Strike commitments.** A maneuver that comes with a strike (.44 Magnum) commits the minion to that strike as its
  initial strike of the round; if it can't be used, no strike (pp. 29-30, FAQ p. 47). Minions that cannot strike cannot
  use such a maneuver (G00093, LSJ 20001126).
- **What comes with a strike is lost with it.** Thrown Sewer Lid [POT]'s optional press (and any extra a strike gives)
  arrives only when the strike resolves; a strike that doesn't resolve (its minion torpored by a first strike, combat ended
  first, the strike unusable) gives nothing. The engine gets this for free: extras are part of the strike's effect.
  Whether a dodge also takes the extra away needs a ruling before such a card is scripted.
- **Optional presses** last the current round only (G00096). A press to continue can be cancelled by an opposing press
  (p. 32); "only usable to continue combat" presses (Apportation [tha]) can't cancel.
- **Additional strikes** (built for Hell-for-Leather): announced after the first pair, the acting minion first, at
  the same range, one source of them per round per minion ("limited", p. 31). The engine offers the announcing
  alternately, the acting minion first, until both pass, then a choose-and-resolve pair in which only minions with
  additional strikes left strike, then the announcing again, until none are left; a card with a limited additional
  strike is not playable once its minion has used a limited source this round, even for its other part (Dust Up,
  ANK 20220204). A minion can (uselessly) gain additional
  strikes even if it cannot strike (G00093, LSJ 19970814-2); a minion under "cannot play additional strikes" can't play
  such a card even for its other effect (G00137, Acrobatics, LSJ 20011214-5). For additional strikes the strike commitment
  doesn't apply (p. 30).
- **Torpor is decided once.** Wounded and "goes to torpor" are settled at the mend step, after all that damage, and the
  vampire moves then (p. 31); it is an event at that moment, not a state re-checked later. A "should go into torpor" card
  (Undead Persistence [for]) is usable only at that moment, as a replacement of the move.
- **Undead Persistence** (102060, built for Milestone 11; the new combat case is not) needs its own handling: instead of going to torpor the vampire gets an
  optional press and goes to torpor only after combat, still wounded (so aggravated damage can burn it as normal, p. 32);
  "if three rounds of combat pass with no cards played, combat ends" (a counter of rounds without cards); it can't be used
  twice in one combat, since the vampire is no longer going to torpor (LSJ 20030214); if a new combat starts at the end of
  combat, the torpor waits until after it, but the new combat ends at once with the vampire not ready unless another
  Undead Persistence is played (LSJ 20030214, ANK 20190624).
- **The end of combat has stages** (built in part: Telepathic Tracking's new round and Psyche!'s queued combat; not "at
  the end of combat" effects; the order is from the rulings): "combat would end" replacements
  (Telepathic Tracking [AUS]: start a new round instead) → "about to end" (Psyche! [CEL]: queue a combat with the opposing
  minion; can interrupt an effect that ends combat) → combat ends → "at the end of combat" effects (Psyche! may go before
  or after them, LSJ 20021113, ANK 20191219) → after combat. **Psyche! loses "end combat and then do something after"
  effects, continuing the action as if unblocked included (Form of Mist), except unlock effects** (LSJ 19980109,
  RTR 20020501). Only one combat can be queued (RTR 20020501), and "would end" replacements can't be played after a
  Psyche! (ANK 20191219). The queued combat is still part of the action, which can still be continued (LSJ 20021213).
  Cards replaced only after combat (Lucky Blow) are replaced before the queued combat (LSJ 20001122). So "continue the
  action as if unblocked" is a pending after-combat effect that a queued combat cancels, and the action holds one
  queued-combat slot (see also Illusions of the Kindred).

## Damage pipeline and provenance
Environmental damage (Rulebook glossary): "Any damage not inflicted by a minion either as a strike, or by an explicit effect ('this minion inflicts…')". It can have no source
or a non-minion source (a retainer) and can't be dodged. Allies and retainers treat aggravated damage as normal (1 life per point).
**Nephandus** (101272): "Each strike or damaging effect made by the opposing minion against Nephandus in combat inflicts 1 less damage." Rulings: **not reduced for
environmental damage** (PIB 20111017, LSJ 20010626); **does** reduce unpreventable damage (LSJ 20100519), so it's an amount reduction, not prevention; it applies outside or after
combat if the damage came from a strike (Catatonic Fear, LSJ 20080630); Aim bonus damage is not reduced separately (once per strike, LSJ 20091123); a weapon wielded by the opposing minion
is reduced; ally life can go above its starting life (ANK 20171109).
- Every damage event records its **provenance**: source minion (or none), kind (strike | explicit effect | environmental), originating combat (kept after combat),
  weapon, and the strike it belongs to.
- **Strike resolution comes before damage resolution** (Rulebook p. 33, "Steal Blood"): strikes resolve simultaneously. **Stealing moves blood or life counters and is
  not damage** (no prevention). It happens **before the mend step**, so stolen blood can mend damage from the same round, and excess over capacity drains immediately. An ally
  at 0 life is burned (the rulebook's Chrysanthemum vs Underbridge Stray example). Theft of Vitae on both sides resolves simultaneously as a net amount. Damage *caused by* stealing (Tunnel
  Runner) is environmental, happens at the same time as strike damage, and one prevention card can cover both (ANK 20200517). Order inside a strike pair: **counter moves
  (steal) → drain excess / burn at 0 life → damage resolution (prevent → mend)** (Rulebook p. 31: "Damage resolution has two steps: prevent damage and mend damage").
- Stage order of a damage event: **declared** (Rötschreck reads this) → **per-strike bonuses** (Aim, +damage) → **reductions keyed on provenance** (Nephandus; once per strike;
  applies to unpreventable damage) → **prevention** (skipped for unpreventable damage) → **immunity** → **apply** (aggravated vs normal by target type).

## Reference hard card: Rötschreck (101654)
The worst offender. Its 10 rulings (7 more mention it) define kernel primitives the DSL must express:
- **Pending strikes as objects** that cards can inspect. Separate windows after each strike declaration (it can be
  played before or after the opponent declares).
- **Events visible at each pipeline stage.** It looks at the *declared* aggravated damage: it still works if the opponent's strike
  is dodge or combat-ends (LSJ 20011005, ANK 20211102: a vampire that chose Majesty is still Rötschrecked, and Majesty never
  resolves), or if the aggravated damage is treated as normal. Derived, no ruling names it: a vampire that chose Anesthetic
  Touch is Rötschrecked the same way, since no strike resolves (LSJ 19990217), so "combat ends after this strike's resolution"
  never applies, and [OBE]'s first strike doesn't help: it orders resolution, and Rötschreck comes before resolution starts. So a dry run of the full pipeline is wrong here.
- Strike typed fields: source (strike vs non-strike: no from non-strike effects, ANK 2022 reversal), range
  validity, damage profile.
- **Combat abort:** the combat scope closes, pending strikes are dropped, no damage prevention, no second Rötschreck.
- **Effects run in sequence, each in its own scope.** Lock and torpor happen *after* combat ends, with both minions still ready, so
  "when going to torpor" cards don't apply.
- **Checking a step's result:** if combat continues or a new one begins, there is no lock or torpor, but the unlock restriction stays.
- **A continuous effect tied to the card in play** ("does not unlock as normal" ends when the card leaves play).
- **A delayed trigger** for an owner's phase (burn itself during the vampire's next unlock phase).
- **Card tags** that targeting can filter on (`frenzy`, see Sire's Index Finger immunity).
- Who may play it (Rulebook pp. 8–9, out-of-turn masters): **any Methuselah except the one whose turn it is**. It uses a
  master phase action from their next master phase, even if it's cancelled. Only one out-of-turn master between two of their own turns.
  The player controls the card even when it's on someone else's vampire. So you cannot Rötschreck your own vampire on your own turn.
- Its text structure matches ENGINE-CONV-002: "Combat ends." then "locked and sent to torpor" (a group joined by "and").

Use it as the first acceptance test for the DSL: if Rötschreck is clean, the primitives are right. **Its scenarios need an
opposing strike declared aggravated and usable at the range**, and the precons have none: Flamethrower (100742, "Strike: 2R
aggravated damage", ranged) is scripted ahead of its deck for them (`NastyInteractionsTest`).

## Milestone 1: two precons (V5 Toreador vs V5 Tremere)
First vertical slice: script exactly the cards in `data/decks/v5-toreador.txt` and `data/decks/v5-tremere.txt` (12 crypt + 77 library each, no shared cards,
62 distinct cards, ~84 rulings) plus the base actions. They complement each other: politics (Kine Resources Contested, Parity Shift, vote modifiers, princes, Toreador Justicar) vs
stealth/intercept bleed (Govern, Bonding, Deflection, Eyes of Argus); combat (Majesty, Resist Earth's Grasp, Theft of Vitae, Apportation, guns/Kevlar); a locked-minion reaction
(Second Tradition) and a wake card (On the Qui Vive); a delayed replacement (Mirror Walk); two-type cards; trifles and locations; Consanguineous Boon (a **political action** with the Boon keyword, never put in play, so no boon relationship; it only tests the keyword); library search
+ equip (Magic of the Smith); 2× crypt copies (no self-contest); simultaneous ousts (Kine Resources Contested). Not covered: cancels as played, out-of-turn masters, combat aborts → next pair.
Playable head to head (each player is the other's predator and prey) or with copies at 4–5 players. Done when: full games run to the end between scripted bots and every ruling
on these 62 cards is a scenario or tagged not-testable. Precon lists come from CSV set codes like `V5:PTo1` (the `P<deck><count>` part).
**Done (2026-11-26):** RuleBot and SearchBot play the precons to an oust (`BotGamesTest`), and the 73 rulings are 47
tested and 26 not testable with these cards (`RulingCoverageTest`). Played 2-player only so far; the 10 disabled
scenarios of `NastyInteractionsTest` wait for later milestones' kernel pieces.

## Milestones 2–4: user's tournament decks (`scripts/deck_coverage.py`)
- **Milestone 2: "Agaitas Takes a Learjet to the Slaughterhouse" vs "Only Barons"**: 56 new cards beyond Milestone 1, none shared between the two, 119 rulings.
  Adds: Agaitas + Learjet (drawing from prey's library), Enkil Cog (off-turn action), Anarch Convert (as-enters-play vs contest), Archon Investigation (out-of-turn master),
  Bollix (cancel as played), Concealed Weapon (two-card play), Gehenna events with delayed replacement (Nightmares, Unmasking, Restricted Vitae, Torpid Blood…), Carlton
  Van Wyk (diablerie), Constant Revolution (random), wake reactions (Organized Resistance).
- **Milestone 3: "Nephando events V5"** (tournament finalist): only **19 more cards**, but a heavy rules load: Fall of the Camarilla (global sect rewrite), Blood Trade,
  Wormwood, Thirst, Recalled to the Founder, Scourge of the Enochians (event controller passes), Visit from the Capuchin, Direct Intervention, Delaying Tactics.
- **Milestone 4: "Arika Turbo"** (2008 CCQ, Brisbane; 15× Arika, 13 new cards, 24 rulings). One combo, repeated each turn: Soul Gem of Etrius on Arika,
  Freak Drive [for] to unlock, Praxis Seizure (Ventrue prince ⇒ +1 capacity, 12), Awe [pre] to **burn her blood** (its cost is X blood; the votes are a side effect, so X is chosen to leave her 2 blood, exactly the cost of Force of Will and Conditioning, not to win the vote),
  then Force of Will [FOR] as a **locked** vampire (+2 bleed, the action's own, not a modifier) with Daring the Dawn [for] (unblockable by vampires) and
  Conditioning [DOM] (+3, limited): bleed 1 + 2 (Arika) + 2 + 3 = 8. After resolution she takes 1 + 2 unpreventable aggravated damage with no blood left, so
  she is burned (wounded by the first point, no blood to prevent destruction from the rest; Rulebook p. 32). With 2 blood she would go to torpor
  instead, as in the Tamoszius example. The Gem then brings the next Arika (11 < 12, ENGINE-CONV-017) in ready with 11 blood, and the loop starts again.
  Needs: an action usable only by a locked minion (who may act is a query, as with Madness Network); variable blood costs (Awe X); "after action resolution"
  effects ordered by the acting player (Freak Drive before or after the damage, LSJ ruling on Force of Will); damage after resolution even if blocked or
  ended (ANK 20220331); Praxis Seizure's title as a card with a derived capacity bonus; Distraction (draw 5, discard down). **First scenario test:** the
  full loop, plus the variant with a contested Praxis title (no +1, so the next Arika goes to the uncontrolled region and the Gem burns).
- **Scripted (2026-11-26): every card of Milestones 2 and 3** (75 cards: 59 library, 16 crypt, 7 of them vanilla), compiled
  and checked against their text, so the three decks are complete as scripts. The engine runs none of their new parts yet:
  each new primitive, property, timing and statement form is in the catalog with its doc, and `Prims` and the ability check
  turn away what the kernel doesn't run (a `may`/`either` decided by another Methuselah, a phase of any Methuselah), so
  such cards are not offered, never guessed at. What the language gained for them: `may by` / `either by` ("that Methuselah
  can ..."), phases of every Methuselah (`unlock_phase(any: true)`, binding `turn_player`), hand, ash heap and library
  zones (`top`, `top_cards`, `select`, `count`), card counters, `limit ... per name`, the `X` of a variable cost, cancels
  (`as_played`, `cancel`), replacements of replacement draws (`replacing` with `instead()`, `replacement_source`,
  `extra_replacement_draw`), global rewrites (`sect_rewrite`, `capacity_cap`), and the Gehenna events' release points
  (`diablerie`, `successful_hunt`, `leaves_torpor`, `leaves_play`, the last also for "Do not replace as long as this card
  is in play"). Two cards' wording is marked by tags the kernel will read: Illegalism's "more than one Discipline can be used"
  (`combine_modes`), Organized Resistance's "usable by a locked baron" (`usable_locked`: locked or not; read since
  the tournament harness work, `DeckRulingsTest.organizedResistanceByALockedBaron`). Milestone 4
  (Arika Turbo) came after (below). `Deck.parse(name, lines, registry)` reads VDB text exports as well as the precon
  lists, resolving the CSV names against the scripts (a crypt name by its group and "(ADV)" when several scripts share it)
  and naming the cards it can't resolve, so the app offers the three decks and `BotGamesTest.theNewDecksPlay` plays them
  (rule bots, every game to an oust).
- **Run (2026-11-26):** the kernel runs every card of the three decks (by the static check, `RunnableCardsTest`); the
  pieces it gained are under Engine kernel, the last nine cards' with `KernelPiecesTest`.
- **Milestone 4 scripted and run (2026-11-26):** the 13 new cards (Arika, Awe, Conditioning, Daring the Dawn,
  Distraction, Elder Impersonation, Force of Will, Forgotten Labyrinth, the three Praxis Seizures, Seduction, Soul Gem
  of Etrius; Freak Drive and Majesty were scripted already), with the kernel pieces under Engine kernel.
  `ArikaTurboTest` plays the loop: Praxis Seizure passes **24 to 0** (Awe [PRE] at X = 9 for 19, her Inner Circle 4, the
  card 1; the deck's notes say 22, counting her as a prince already, but she becomes one only once it passes), Force of
  Will bleeds for 8, she burns, and the next Arika comes in with 11 blood and the Gem and may go again that turn; plus the
  contested Praxis (the Gem fails) and Wormwood (it fails too). RuleBots play the deck (`BotGamesTest.theNewDecksPlay`)
  but rarely line up the whole combo: it needs a plan over several cards, the job of a deck plan (Bots → Built: deck
  plans), with which the rule bot runs the loop.
  Its 23 rulings are annotated in `rulings-coverage.yaml` with Milestone 1's (`RulingCoverageTest`: 96 rulings, 65
  tested, 31 not testable with the cards scripted). The gaps found while running it are closed: contested titles, the
  order of after-resolution effects, the order of unlock-phase triggers, fizzled actions (Engine kernel).
- **Milestones 2 and 3 annotated (2026-11-26):** their 130 rulings (`DeckRulingsTest` for the ones no other scenario
  covered), so `RulingCoverageTest` now covers all four milestones: 226 rulings, 138 tested, 77 not testable with the
  cards scripted, 11 to do. The fixes they found are under Engine kernel ("Found by the Milestone 2 and 3 rulings").
  The ones left then (contests, Illegalism's several Disciplines, Concealed Weapon, The Shard before the cost is paid)
  are done since (Engine kernel, "Found by the Milestone 5 rulings and the last open ones").
- **Milestone 5: "25th Anniversary (Stanislava)" (the 2019 precon) and "Gangrel Anarch Toolbox"** (2026-11-27): 71 new
  cards, scripted against their text and all run by the kernel (`RunnableCardsTest`), with the pieces under Engine kernel
  ("For the Milestone 5 decks"). Adds retainers, the first boon in play (Life Boon), Form of Mist's continuation, abilities
  that call a referendum, Heidelberg Castle. Their 75 rulings are annotated, with the 4 earlier annotations that waited
  for their cards (`RulingCoverageTest`: 301 rulings, 175 tested, 91 not testable with the cards scripted, 35 to do; since then 206
  tested and 4 to do, which no scripted card can bring about). Camarilla
  Vitae Slave requires a Lasombra (the CSV and KRCG agree), so the precon's Gangrel can't employ it. Rule bots play both decks to an oust
  (`BotGamesTest.theNewDecksPlay`).
- **Milestone 6: "Magebabes" and "Polish Caine Murderhobos"** (2026-11-27): 48 new cards, scripted and all run by the
  kernel (`RunnableCardsTest.milestoneSixDecksRunCompletely`), with the pieces under Engine kernel ("For the
  Milestone 6 decks"). Adds temporary control (Puppet Master), the end of a round, the after-combat window, the
  "before votes" sub-step, Sabbat Paths, allies as an engine (Antonio d'Erlette's mages). Their rulings are annotated
  (`RulingCoverageTest`: 361 rulings, 245 tested, 107 not testable with the cards scripted, 9 to do: the Puppet Master
  steals during an action or combat, and the earlier ones no scripted card can bring about).
- **Milestone 7: "Clown Car"** (2026-11-27): 23 new cards, scripted and all run by the kernel (`RunnableCardsTest`), with the
  pieces under Engine kernel ("For the Milestone 7 deck"). Adds counters by kind, stored cards, a card that becomes an ally,
  cancels by cards in play, Ravnos Carnival's cost help. Its rulings are annotated (`RulingCoverageTest`: 377 rulings, 256
  tested, 112 not testable with the cards scripted, 9 to do). Rule bots play the deck to an oust
  (`BotGamesTest.theNewDecksPlay`). Its deck plan only lets the swarm grow (six minions): 26.9% to 37.3% over 1000 games.
- **Milestone 8: "Unnamed with snakes" and "Taste of the bitter rose"** (2026-11-27): 35 new cards, scripted and all
  run by the kernel (`RunnableCardsTest`), with the pieces under Engine kernel ("For the Milestone 8 decks"). Adds infernal
  minions, counters owned by a Methuselah, the "would be successful" window of a bleed (Spying Mission), a card that blocks
  as a vampire (Unleash Hell's Fury), Lay Low and diablerie in combat. Their rulings are annotated (`RulingCoverageTest`:
  425 rulings, 290 tested, 1 by convention, 125 not testable with the cards scripted, 9 to do: the earlier ones no
  scripted card can bring about, and taking control during an action). Rule bots play both decks to an oust (`BotGamesTest.theNewDecksPlay`).
- **Milestone 9: "Bedlam Asylum", "Deranged & Unchained" and "Saulot for EC", and Rötschreck in "Unnamed with snakes"**
  (2026-11-28): 46 new cards, scripted and all run by the kernel (`RunnableCardsTest`), with the pieces under Engine kernel
  ("For the Milestone 9 decks"). Adds Rötschreck's combat abort, Madness Network's off-turn actions, the Sudden Reversal
  chain, Leverage's Edge, temporary control until the next unlock phase or the end of the next action, Derange's clan and
  sect, scarce. Their rulings are annotated (`RulingCoverageTest`: 487 rulings, 330 tested, 1 by convention, 143 not
  testable with the cards scripted, 13 to do). Rule bots play the three decks to an oust (`BotGamesTest.theNewDecksPlay`).
- **Milestone 10: "unnamed"** (2026-11-28, brought as the example of "not a Discipline"): 14 new cards, scripted and all
  run by the kernel (`RunnableCardsTest`), with the pieces under Engine kernel ("For the Milestone 10 deck"). Maleficia as
  a level that is not a Discipline, a block made to fail after it succeeded, abilities of another minion during the action
  (The Horde), allies playing as a vampire. Its rulings are annotated (`RulingCoverageTest`: 510 rulings, 340 tested, 1 by
  convention, 155 not testable with the cards scripted, 14 to do). Rule bots play the deck to an oust
  (`BotGamesTest.theNewDecksPlay`). It shares The unnamed (unique) with "Unnamed with snakes", so the tournament harness
  never seats the two together (`Tournament.apart`: a seat whose deck shares a unique vampire with one already seated gets
  the next deck that shares none), as the two would contest it all game.
- **Milestone 11: "Carna with Guns" and "fakir matador"** (2026-11-28): 32 new cards (12 crypt, 4 of them vanilla; 20
  library), scripted and all run by the kernel (`RunnableCardsTest.milestoneElevenDecksRunCompletely`), with the pieces
  under Engine kernel ("For the Milestone 11 decks"). A Tremere intercept and bounce deck with Carna's retainers and guns,
  and an Akunanse combat deck (Deep Song, Carrion Crows, Target Vitals, Undead Persistence) around Fakir al Sidi. Adds
  aims, a referendum made to fail, the combat-would-end window (Telepathic Tracking), Undead Persistence, cards played
  from The Erciyes Fragments, triggers as a card is played. Their rulings are annotated, with 8 earlier ones that waited for
  these cards (`RulingCoverageTest`: 542 rulings, 366 tested, 2 by convention, 158 not testable with the cards scripted, 16
  to do). Rule bots play both decks to an oust (`BotGamesTest.theNewDecksPlay`). Their plans only name the deck, which
  gives copies of a vampire in play their transfers last: Carna 19.7% to 21.8%, fakir 14.7% to 19.0% (1000 games each).
- **Porting by set: the Jyhad crypt** (2026-11-29). Jyhad's starters were random, so there are no Jyhad decks to port; a set
  is ported card by card instead, and played through random decks (Bots, "Built: random decks"). First its crypt: all 111
  vampires (57 with rules, 54 vanilla), scripted and run by the kernel (`JyhadCryptTest.everyJyhadVampireRuns`), with the
  pieces under Engine kernel ("For the Jyhad crypt"). Their rulings are annotated (`RulingCoverageTest` now covers the Jyhad
  crypt beside the decks: 560 rulings, 376 tested, 2 by convention, 165 not testable with the cards scripted, 17 to do).
  Then its library (`JyhadLibraryTest`), card by card, the cards like ones already scripted first (hunting grounds, Praxis
  Seizures, justicars, Discipline cards, guns, strikes, dodges, maneuvers and presses, bleeds, allies and retainers, then locations, investments, Powerbases and the other masters, then referendums and masters that steal, burn or bind):
  323 of the 326 are scripted and run, and 300 five-seat fuzzer games with them run without a failure, all 300 to an oust
  (2026-11-30). Left: only the 3 that won't be (the two ante cards and Monocle of Clarity, batch 13 above).
- **The VTES set** (1995, 2026-11-30): Jyhad reprinted under the new name (its 111 vampires and 320 of its library cards),
  with 5 cards of its own: Elder Intervention, Justicar Retribution, Protected Resources and Shadow of the Beast are
  scripted and run (`VtesSetTest`, Engine kernel "For the VTES set"), and Cunctator Motion is an ante card, not ported.
  So every VTES card runs but the ante cards and Monocle of Clarity; their 5 rulings are annotated (`RulingCoverageTest`
  reads the four cards beside the Jyhad crypt). 300 five-seat fuzzer games from the VTES set's cards (`-Dfuzz.set=VTES`)
  run without a failure, all to an oust.
- **Dark Sovereigns** (1995, 2026-11-30): the crypt first, all 51 vampires (45 new: the Giovanni, the Ravnos, the Camarilla
  princes and Inner Circle) scripted and run (`DarkSovereignsTest`, Engine kernel "For the Dark Sovereigns crypt"), their
  rulings annotated (`RulingCoverageTest` reads the DS crypt). Then its library, in batches: 120 of its 122 cards run
  (with the 20 Jyhad reprints), Madness of the Bard (a rhyme the table enforces) and Playing for Keeps (ante) not ported.
- **Ancient Hearts** (1996, 2026-11-30): the crypt, all 55 vampires (the Assamites, the Followers of Set, the Camarilla of
  the Middle East, the 1996 promos with them), and the library, 123 of its 124 cards, scripted and run (`AncientHeartsTest`,
  Engine kernel "For Ancient Hearts"), Illusions of the Kindred since. Their rulings are annotated (`RulingCoverageTest`
  reads the set). 300 five-seat fuzzer games from its cards (`-Dfuzz.set=AH`) run without a failure, all to an oust, once
  two kernel bugs they found were fixed: a property read on the prey of the last Methuselah left, and an action ended as
  it resolved (its acting Methuselah ousted).
- **Sabbat** (1996, 2026-11-30): the crypt, all 110 vampires (the Sabbat clans, the Panders, the prisci, bishops,
  archbishops and cardinals), and the library, all 300 cards, scripted and run (`SabbatTest`, Engine kernel "For Sabbat").
  Their rulings are annotated (`RulingCoverageTest` reads the set), most as to do: a scenario each is still owed.
  Scenarios since (`SabbatRulingsTest`, 2026-12-01) found two bugs: a card of two types costs as the type it is played
  as (`CardPlays.playedAs`: its mode's type, else combat when its minion is in combat), so Rex, The Necronomist's +1 on
  combat cards left Plasmic Form [vic] played as an action modifier alone (PIB 20150924-2); and stealth or intercept
  inside an `either` counts for "only when needed", so Angelica, The Canonicus's "discard X master cards for +X
  intercept" is offered while a block is attempted (it had been offered only when nothing was needed). Later ones
  found more: the basic hunt is a successful hunt only if it gains blood (Foul Blood's -1 hunt made a hunt for nothing
  successful, LSJ 20050720-2); a second Jimmy Dunn is offered in the influence phase while you control one, since it
  burns the first instead of contesting (RTR 20180303); Powerbase: New York's steal is only for other Methuselahs'
  vampires; Shadow of the Wolf's +1 strength on its additional strike (`if combat.additional` in a `lasting round`) had
  been left out of the script.
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=Sabbat`) run without a failure, 299 to an oust. **The Sabbat War
  precons** (2000; there are no Sabbat precons) are deck files, `data/decks/sw-*.txt` (Brujah antitribu, Lasombra,
  Tzimisce, Ventrue antitribu, from the CSV's `SW:P?` codes, 12 crypt and 77 library cards each); their 25 cards not yet
  scripted are, and rule bots play the four decks (`BotGamesTest.theNewDecksPlay`).
- **Sabbat War** (2000, 2026-11-30): the rest of the set, 18 vampires and 29 library cards, scripted and run
  (`SabbatWarTest`, Engine kernel "For Sabbat War"), so all 437 of its cards run. Their rulings are annotated
  (`RulingCoverageTest` reads the set), 16 tested since (`SabbatWarRulingsTest`, 2026-12-01: Blanket of Night [OBT] and
  Hidden Lurker only by the acting minion's controller (LSJ 19990425), Hidden Lurker not against a blocker going to
  torpor (LSJ 20100604-1); a card in play that requires Fortitude can't prevent damage Fortitude cards can't prevent,
  Ablative Skin against Soul Burn (LSJ 19990216); Bauble's burn needs its chosen equipment still in play (RTR 20080808);
  Sabbat Priests add up on one vampire, a blocker with too little blood burning what it has). 300 five-seat fuzzer games from its cards (`-Dfuzz.set=SW`) run without a
  failure, all to an oust.
- **Final Nights** (2001, 2026-11-30): the crypt (106 vampires: the Assamites, the Followers of Set, the Giovanni and the
  Ravnos again, the Mummies) and the library, scripted and run (`FinalNightsTest`, Engine kernel "For Final Nights"), so all
  all 385 of its cards run (Illusions of the Kindred since). Their 81 new rulings are annotated (`RulingCoverageTest` reads the set):
  36 tested since (`FinalNightsRulingsTest`), 1 not testable. 300 five-seat fuzzer games from its cards (`-Dfuzz.set=FN`) run without a
  failure, 298 to an oust, once a loop they found was fixed: Canopic Jar and Baleful Doll equipped themselves again in their
  own equip effect. The engine now also fails a game whose task stack passes 10,000 tasks (`Game.next`), which such a loop
  had grown for half an hour under the step limit, and `-Dfuzz.verbose=true` prints each seed as it runs.
- **Vanilla vampires** (2026-11-30): every vampire of any set whose text is only its sect and title ("Camarilla.",
  "Sabbat bishop.", "Laibon magaji."), 289 of them, imported as scripts with only their traits, ahead of their sets: they
  need nothing of the kernel, and their sets' ports then start with them done.
- **Bloodlines** (2001, 2026-12-01): the crypt (58 vampires: the Gargoyles and their slaves, the Blood Brothers and their
  circles, the Kiasyd, the Salubri, the Harbingers of Skulls, the Daughters of Cacophony, the True Brujah, the Samedi) and
  the library (121 cards), with the December 2001 promos, scripted and run (`BloodlinesTest`, Engine kernel "For
  Bloodlines"), so all 196 of its cards run. Their 117 rulings
  are annotated, with four earlier annotations whose cards are now scripted (Poker, Unwholesome Bond, the slaves, the
  circles): 70 tested since (`BloodlinesRulingsTest`), 7 not testable with the cards scripted. 300 five-seat fuzzer games from its cards (`-Dfuzz.set=BL`) run without a failure, 295 to an oust, once
  what they found was fixed: a combat count read for a minion not in the combat (now 0), and a location's stealth ability
  (Paris Opera House) with no minion named (a stealth, bleed or intercept with none now goes to the acting minion).
- **Camarilla Edition** (2002, 2026-12-01): the crypt (63 new vampires beside the reprints: the Camarilla princes,
  primogen and justicars of 2002) and 14 new library cards, with the 2002 promos, scripted and run
  (`CamarillaEditionTest`, Engine kernel "For Camarilla Edition"), so 547 of its cards run; Will of the Council waits and
  Monocle of Clarity is not ported. Their 169 new rulings are annotated: 115 tested (`CamarillaEditionRulingsTest`), 12 not
  testable with the cards scripted, 42 to do. 300 five-seat fuzzer games from its
  cards (`-Dfuzz.set=CE`) run without a failure; 190 end with an oust and the rest reach the 80-turn limit (its random
  decks are slow: Blood Dolls and low bleeds).
- **Anarchs** (2003, 2026-12-01): the crypt (42 new vampires: the anarch barons and gangs, the advanced vampires that
  merge) and 66 new library cards, with the promos of November 2002 to March 2003, scripted and run (`AnarchsTest`,
  Engine kernel "For Anarchs"), so 262 of its cards run. Merging advanced
  vampires is built with it. Their 52 new rulings and Derange's last are annotated: 46 tested
  (`AnarchsRulingsTest`), 7 not testable with the cards scripted. 300 five-seat fuzzer games from its cards
  (`-Dfuzz.set=Anarchs`) run without a failure, 266 to an oust.
- **Black Hand** (2003, 2026-12-13): the crypt (40 new vampires: the Black Hand, its Seraphs, the merged Goratrix and
  Sela) and 89 new library cards, with the November 2003 promo, scripted and run (`BlackHandTest`, Engine kernel "For
  Black Hand"), so all 286 of its cards run. Their 54 rulings are annotated: 40 tested since
  (`BlackHandRulingsTest`), 4 not testable with the cards scripted, the rest to do. 300 five-seat fuzzer games from its cards (`-Dfuzz.set=BH`) run without a failure; 112 end
  with an oust and the rest reach the turn limit.
- **Gehenna** (2004, 2026-12-13): the crypt (43 new vampires) and 80 new library cards, with the promos of early 2004
  (Hannibal, Anthelios, The Red Star, Prophecies of Gehenna), scripted and run (`GehennaTest`, Engine kernel "For Gehenna"),
  so all 156 of its cards run. Their 81 rulings are annotated, a scenario owed for most, with 5 earlier ones that waited for
  its cards: 78 of the 86 owed are tested since (`GehennaRulingsTest`), 4 not testable with the cards scripted, 4 to do. 300
  five-seat fuzzer games from its cards (`-Dfuzz.set=Gehenna`) run without a failure, 269 to an oust.
- **Tenth Anniversary** (2004, 2026-12-13): reprints but for nine cards (Barbaro Lucchese, Echo and seven library cards),
  counting the promos of late 2004 and January 2005, scripted and run (`TenthAnniversaryTest`,
  Engine kernel "For Tenth Anniversary"), so all 194 of its cards run. Its 15 rulings not annotated before are: 4 tested,
  11 to do. 300 five-seat fuzzer games from its cards (`-Dfuzz.set=Tenth`) run without a failure, 271 to an oust.
- **Kindred Most Wanted** (2005, 2026-12-14): the crypt (44 new vampires, the Red List among them) and 99 new library
  cards (the trophies, Red List and its answers), scripted and run (`KindredMostWantedTest`, Engine kernel "For Kindred
  Most Wanted"), so all 314 of its cards run. The Red List and trophies are built with it. Its 124 rulings (119 of its
  own, 5 earlier ones that waited for its cards) are annotated: 107 tested since (`KindredMostWantedRulingsTest`), 17 not
  testable with the cards scripted. 300 five-seat fuzzer games from its
  cards (`-Dfuzz.set=KMW`) run without a failure, 117 to an oust, once a property read on a card that names none (a
  mark never set) was made nothing, as any other unbound name (`-Dfuzz.from=N` replays one seed).
- **Legacies of Blood** (2005, 2026-12-14): the crypt (78 new vampires, the Laibon clans) and 134 new library cards, with
  the promos of 2005, scripted and run (`LegaciesOfBloodTest`, Engine kernel "For Legacies of Blood"), so all 468 of its
  cards run. Its 103 rulings and 18 earlier ones that waited for its cards are annotated: 113 tested
  (`LegaciesOfBloodRulingsTest`), 7 not testable with the cards scripted, the rest to do.
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=LoB`) run without a failure, 87 to an oust, once what they found
  was fixed: the opponent of a minion not in the combat, a target gone before it was chosen, and Kerrie's strikes, which
  had struck with the weapon again from inside its own strike.
- **Nights of Reckoning** (2006, 2026-12-17): the hunters, 20 imbued and Victor Pelletier, with their powers and conviction
  cards and the set's other library cards, with the promos of early 2006, scripted and run (`NightsOfReckoningTest`, Engine
  kernel "For Nights of Reckoning"), so all 63 of its cards run. Its 38 rulings are tested (`NightsOfReckoningRulingsTest`).
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=NoR`) run without a failure, 298 to an oust.
- **Third Edition** (2006, 2026-12-18): the Sabbat's return, 76 new vampires and 35 new library cards among its reprints,
  with the promos of 2006 after Nights of Reckoning, scripted and run (`ThirdEditionTest`, Engine kernel "For Third
  Edition"), so all 544 of its cards run. Its 33 rulings are tested (`ThirdEditionRulingsTest`).
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=Third`) run without a failure, 99 to an oust (the rest reach the
  turn limit).
- **Sword of Caine** (2007, 2026-12-18): the Black Hand's return, 20 new vampires and 39 new library cards among its
  reprints, with the promo of January 2007, scripted and run (`SwordOfCaineTest`, Engine kernel "For Sword of Caine"), so
  all 59 of its new cards run. Its 23 rulings and one earlier one that waited for Nocturn are tested
  (`SwordOfCaineRulingsTest`).
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=SoC`) run without a failure, 294 to an oust.
- **Lords of the Night** (2007, 2026-12-18): 48 new vampires (the Assamites, Followers of Set, Giovanni and Ravnos
  again, their Laibon-era elders) and 102 new library cards among its reprints, with the promos of June 2007, scripted and
  run (`LordsOfTheNightTest`, Engine kernel "For Lords of the Night"), so all 150 of its new cards run. Its rulings are
  tested (`LordsOfTheNightRulingsTest`) but Set's Curse's on an unburnable target, which waits for Ilomba.
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=LotN`) run without a failure, 106 to an oust.
- **Twilight Rebellion** (2008, 2026-12-18): 17 new vampires (the anarch barons and gangs) and 40 new library cards,
  with Blood Shadowed Court (reprints) and the promos of February 2008, scripted and run (`TwilightRebellionTest`,
  Engine kernel "For Twilight Rebellion"), so all 57 of its new cards run. Its rulings, with 11 earlier ones that
  waited for its cards (Piper, Open War, Poacher's Hunting Ground), are tested (`TwilightRebellionRulingsTest`) but
  Grey Thorne's, which waits for a card requiring both Celerity and Potence.
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=TR`) run without a failure, all to an oust.
- **Keepers of Tradition** (2008, 2026-12-18): 127 new vampires and 59 new library cards among its reprints, with the
  promos of August to November 2008, scripted and run (`KeepersOfTraditionTest`, Engine kernel "For Keepers of
  Tradition"), so all 186 of its new cards run; Monocle of Clarity is not ported.
  300 five-seat fuzzer games from its cards (`-Dfuzz.set=KoT`) run without a failure, 128 to an oust. Its rulings are
  all tested (`KeepersOfTraditionRulingsTest`).
- **Ebony Kingdom** (2009, 2026-12-19): the Laibon's second set, 58 new cards with the promos of April 2009, scripted
  and run (`EbonyKingdomTest`, Engine kernel "For Ebony Kingdom"), so all of its new cards run. Its 36 rulings are
  annotated, a scenario owed for most (`EbonyKingdomRulingsTest`), with two earlier ones that waited for Abactor and
  Ilomba. 300 five-seat fuzzer games from its cards (`-Dfuzz.set=EK`) run without a failure, 299 to an oust.
- **Heirs to the Blood** (2010, 2026-12-19): 173 new cards with the storyline promos of May 2010, 329 with the reprints,
  scripted and run (`HeirsToTheBloodTest`, Engine kernel "For Heirs to the Blood"). Of its 146 rulings, 110 are tested
  (`HeirsToTheBloodRulingsTest`), 2 not testable, and 34 wait for a kernel piece each names (Mikael Birkholm's aim from the
  library, Slake the Thirst's answers to every gain of blood, Striga). 300 five-seat fuzzer games from its cards
  (`-Dfuzz.set=HttB`) run without a failure, 220 to an oust.
- **Danse Macabre** (2013, 2026-12-19): 34 cards, scripted and run (`DanseMacabreTest`, Engine kernel "For Danse
  Macabre"), its rulings all tested (`DanseMacabreRulingsTest`). 300 five-seat fuzzer games from its cards
  (`-Dfuzz.set=DM`) run without a failure, 291 to an oust.
- **The Unaligned, Anarch Unbound and Anthology** (2014 to 2017, 2026-12-19): 109 new cards (The Unaligned with its
  storyline promos of February 2015, 85 cards with the reprints; Anarch Unbound, 42; Anthology, 65), scripted and run
  (`TheUnalignedTest`, `AnarchUnboundTest`, `AnthologyTest`, Engine kernel "For The Unaligned, Anarch Unbound and
  Anthology"). Of their rulings and 13 earlier ones that waited for their cards, 46 are tested
  (`TheUnalignedRulingsTest`, `AnarchUnboundRulingsTest`), 3 not testable (information only, or no card to bring it
  about), and the rest wait for a scenario or a kernel piece each names (Gift of Proteus's announced count, Nar-Sheptha
  against Deep Song and Psyche!, Dam the Heart's River after combat, merged Sundown, Guardian Vigil). 300 five-seat fuzzer
  games from each set's cards (`-Dfuzz.set=TU`, `AU`, `Anthology`) run without a failure, 300, 290 and 300 to an oust.
- **Lost Kindred** (2019, 2026-12-19): 34 new cards (the Blood Brothers of Budapest, the Gargoyle slaves, the Samedi,
  the Salubri antitribu, the Harbingers of Skulls), 41 with the reprints, scripted and run (`LostKindredTest`, Engine
  kernel "For Lost Kindred"). Its 11 rulings are tested (`LostKindredRulingsTest`). 300 five-seat fuzzer games from its
  cards (`-Dfuzz.set=LK`) run without a failure, 298 to an oust.
- **Sabbat Preconstructed** (2019, 2026-12-19): its four precons are deck files (`data/decks/sp-*.txt`: Den of Fiends,
  Parliament of Shadows, Pact with Nephandi, Libertine Ball, from the CSV's `SP:` codes, 12 crypt and 77 library cards
  each), played by rule bots (`BotGamesTest.theNewDecksPlay`). Its 8 new vampires, with the promos of 2019 to the 2020
  Promo Pack 2, are scripted and run (`SabbatPreconstructedTest`); the two rulings those promos bring (merged Menele and
  Yazid Tamari) are tested (`SabbatPreconstructedRulingsTest`). 300 five-seat fuzzer games from its cards
  (`-Dfuzz.set=SP`) run without a failure, 218 to an oust.
- **Fifth Edition, Fifth Edition: Anarch and New Blood** (2020 to 2022, 2026-12-19): 147 new cards (Fifth Edition's
  Hecata, Lasombra and the reworked clans with the Secrets of New York and New Blood Brazil bundles and the promos of
  2020; Anarch's Brujah, Banu Haqim, Gangrel and Ministry with the promos of 2021; New Blood's starters), scripted and run
  (`FifthEditionTest`, `FifthEditionAnarchTest`, `NewBloodTest`, Engine kernel "For Fifth Edition, Fifth Edition: Anarch
  and New Blood"). Their precons are deck files (`data/decks/v5-*.txt`, `v5a-*.txt`, `nb-*.txt`: 12 crypt and 77 library
  cards each, New Blood's starters 6 and 49), played by rule bots (`BotGamesTest.theNewDecksPlay`). 300 five-seat fuzzer games from
  each set's cards (`-Dfuzz.set=V5`, `V5A`, `NB`) run without a failure, 241, 145 and 98 to an oust, once the one bug they
  found was fixed (Porto de Santos and Marchesa Liliana had chosen cards in a way the engine doesn't run). Their 18
  rulings, with three earlier ones that waited for their cards (The Gate of Acheron, Meia Lua, Parijat), are tested
  (`FifthEditionRulingsTest`) but one, Parijat's cost for a cancelled block card, a convention (ENGINE-CONV-040).
- **Fall of London, New Blood II, Fifth Edition (Companion), Thirtieth Anniversary, New Blood III and Sabbat V5**
  (2022 to 2025, 2026-12-19): every card of the six sets (Fall of London 30 with the reprints, New Blood II 119, the
  Companion 115, Thirtieth Anniversary 55, New Blood III 131, Sabbat V5 146), with the promos left over and Lambach and
  Legion, scripted and run (`FallOfLondonTest`, `FifthEditionCompanionTest`, `ThirtiethAnniversaryTest`,
  `NewBloodThreeTest`, `SabbatV5Test`; Engine kernel "For Fall of London ... Sabbat V5"). Their precons are deck files
  (`data/decks/v5c-*.txt`, `nb3-*.txt`, `sv5-*.txt`), played by rule bots (`BotGamesTest.theNewDecksPlay`). Their rulings
  are annotated, with two earlier ones that waited for Hedonism (Obedience, Cats' Guidance): 25 tested
  (`FallOfLondonRulingsTest`, `FifthEditionCompanionRulingsTest`, `ThirtiethAnniversaryRulingsTest`,
  `NewBloodThreeRulingsTest`, `SabbatV5RulingsTest`), 6 to do (Hedonism against a premature end, Heidelberg Castle, a
  slave and Hidden Lurker; Night Terrors after a second block; Phantasmagoria's ordering).
  300 five-seat fuzzer games from each set's cards (`-Dfuzz.set=NB2`, `V5C`, `30th`, `NB3`, `SV5`) run without a failure,
  291, 126, 300, 206 and 206 to an oust, once the one bug they found was fixed (Dogged Pursuit read the blocker of an
  unblocked action).
- **Library rulings across the sets** (`LibraryRulingsTest`, 2026-12-07): scenarios for the to-do rulings of library cards
  of several sets. They found: Political Struggle's votes were read after its vampire had left the ready region, so always
  0 (the card now counts them while the vampire is ready, and kind counters stay on a card set aside in play); Storage
  Annex needs two cards in hand (LSJ 20100527); a strike card's mode cost (Preternatural Evasion [CEL]'s blood) is paid
  as the strike is chosen, even if a combat-ends strike ends combat first (ANK 20200703-2); `played.played_by` is
  remembered once the card is through its "as played" window, so Infernal Familiar's investment counter is placed (it
  never had been), a cancelled card counting (LSJ 20000424) and a card another effect lets the vampire play not
  (Ian Forestal, a second Familiar: RTR 20020501); Machine Blitz's weapon, a `target` inside its strike that the engine
  never binds, is chosen as the strike is announced (it had done nothing); Melange [AUS] and Darksight [OBT] go
  on the acting minion only from the ash heap (ANK 20220805), and Melange stays its player's (`still_controlled`), its +1 bleed
  offered to them though it is on another Methuselah's minion (an ability of a card on another's minion is used from
  its user's side of the action); Treachery [pre]'s pool is burned after the referendum's effects, once the action
  resolves (LSJ 20090115-2, RTR 20010711), where it had been burned at the tally; Ethan Locke's stolen Master: Discipline card becomes his
  controller's (LSJ 19990709; a master card had stayed its player's); and the hand rule checks every Methuselah whose hand
  it can change: a Methuselah with a short hand and an empty library had kept the others' hands from being checked, so
  Infernal Pursuit [CEL]'s extra card was never discarded. An action card directed at a Methuselah it names is
  undirected when that Methuselah is its own player, blocked by prey and predator (Temptation on your own vampire,
  LSJ 20010828; its player had been asked to block it), and a vampire moved to its crypt (Memory's Fading Glimpse)
  has the cards on it burned (SFC 19960919). A combat card is offered when a cost reduction pays what the vampire
  lacks (Inner Essence for Tortured Confession, as The Shard already did for other cards); combat cards had been
  checked against the vampire's blood alone. Under Immortal Grapple's "only hand strikes", a strike that is a hand
  strike and a dodge is not usable (Stutter-Step [CEL], LSJ 20010919). When another Methuselah pays your contest and
  can't afford it (Thanks for the Donation), you may still go on: they pay what they have, which ousts them, and the
  card is yielded all the same (RTR 20010711); only the yield had been offered. Forced Awakening's blood counts the blocks by its vampire after it was played,
  even when the action then goes on as if unblocked (`action.blocked_by(m, since:)`, LSJ 20070417, ANK 20230319);
  Succulent Vitae and Foul Blood need a hunt that would gain blood (`action.hunt_would_gain`, LSJ 20050720-2); and
  equipment moved onto a minion that can't have it is burned (Wooden Stake, Rowan Ring on Beast, The Leatherface of
  Detroit: LSJ 19980831), where it had stayed on him. Kraken's Kiss counts the damage taken from the damage resolution after it was played
  (`CombatState.torporBase`, LSJ 20010610), not the whole combat's; Arson's "do not replace until after the action" waits
  for the end of the action only (`after_action`), where it shared Blood Weakens' release and was replaced at once from a
  hand it emptied (LSJ 20001120); and a hand strike whose damage "cannot be prevented by cards requiring Fortitude"
  (`hand_strike(unpreventable_by: [for])`: Blood Rage, Bollix [tha]) keeps Fortitude cards from preventing it, its bonus
  included (TOM 19960225); the argument had been ignored. Watenda pays the blood cost the card has for the opposing minion
  (`card.paid_blood_cost`, with cost changes: nothing for a card Dragos plays, LSJ 20091124), where he paid the printed
  cost; a vampire burned in combat was burned by its opponent, so the window for "after this vampire burns another
  vampire" opens after it as after a diablerie (Draught of the Soul [COMBAT], LSJ 20090922); and an ability that unlocks
  its locked bearer to attempt a block (Guard Duty) is offered to it, when it may block the action (not against Daring
  the Dawn, LSJ 20010714-2), its intercept counting as needed. It had never been offered. Rigor Mortis [THN]'s
  cancelled maneuver takes the press its card gave with it (Resist Earth's Grasp, ANK 20230114); an "after combat ends"
  effect is that combat's, so Form of Mist [PRO]'s continuation is not offered again after Hidden Lurker's combat; a
  vampire that may not play cards requiring a Discipline (a True Brujah and Celerity) plays a card's other modes (The
  Mole, Illegalism; LSJ 20050322-2), where the whole card had been refused; Rewind Time [TEM] cancels a master card with no
  action, by a ready unlocked vampire only (PIB 20120808), where it had never been offered; and the triggers of cards in
  play after a successful action (The Damned) are ordered by the acting Methuselah with the action's own effects
  (ANK 20180206). Four Sabbat action cards had been scripts with only their requirements, so they
  did nothing (Monomancy, Consecration Rites, Vaulderie, War Party): they are scripted now, and an action card with no
  `act` and no effect fails the script check. Left for Dead's "combat ends" leaves no room for a new combat with its
  ally, which is not ready (Psyche! had been offered, LSJ 20020509). An acting minion that leaves the ready region before its block
  resolves (Frozen Object [tem]'s damage sending it to torpor) ends the action: no lock and no combat (RBK
  resolve-the-action); a combat had begun and ended at once. A location or other card on a minion that changes control for good
  (Disputed Territory, Dominate Kine [DOM] on a Living Manse) goes on a minion its new controller chooses, or is burned
  with none that may hold it (RTR 19960112, ENGINE-CONV-032); given to its own controller it stays (LSJ 19971002). It
  had stayed on the old minion, and so with its old controller. The hand rule is checked again when a combat begins or ends and when a
  lasting effect starts or expires, so a hand size that holds only in combat (Raptor [ANI]) is discarded down to, and
  drawn up again for a new combat (Psyche!, LSJ 20030530). Echo of Harmonies [MEL]'s political action card, stored on its vampire,
  had never been offered: `store(card, holder, playable_by: v)` lets that vampire alone play it as if from hand, with
  its requirements, cost and 1 vote, not replaced and then to the ash heap (LSJ 20100426); Charming Lobby can't name it,
  as it isn't in the hand (ANK 20201029). A dodged strike still deals its environmental damage to its own striker
  (Breath of the Dragon at close range, LSJ 19970801); the rest of it does nothing. It had all been dodged. A Blood
  Brother in the uncontrolled region keeps its printed circle, so Unwholesome Bond [SAN] adds blood to it; no
  uncontrolled vampire had been in any circle. The action modifiers played on an action go to the vampire that takes it
  over with Mask of a Thousand Faces, the masked vampire's own bonuses staying behind (RTR 19951110); they had stayed
  with the masked vampire, so a masked bleed lost its Conditioning. Tegyrius's allegiance counters make an Assamite Camarilla
  over any later change of its underlying sect (`counter_sect` in a `lasting game`, ANK 20180626-2); the sect had been
  set once, so a later change won. A card moved to a crypt (Memory's Fading Glimpse) that is a library card become a
  vampire is burned instead (LSJ 20041201), and a merged vampire goes as its two cards, separate again, the advanced one
  nearer the bottom (LSJ 20030422); a library card had gone into the crypt, and a merged vampire's base card stayed
  stored on it. A card whose own "do not replace until" is released during a minion phase (Dodge after
  combat) is still held by The Meddling of Semsith until that minion phase ends, the longer delay winning (LSJ
  20070320-1); it had been replaced at once. The Terrorists' special is an equip action (TOM 19960130). An action that acts
  on several minions leaves out the ones it may not target (`v.targetable`: Jaroslav Pascek against a Secure Haven, RTR
  20080808); it had damaged them. Wave of Insanity [DEM] is directed at every other Methuselah controlling an ally
  (tag `directed_ally_controllers`, LSJ 20080809-1): those may block, clockwise; it had been undirected. Parmenides
  entering a contest stays his owner's (LSJ 20030304); his trigger had given him to the predator first, who then burned
  him as a copy of their own. Pochtli names the cards he takes back as the action is announced (LSJ 20010627),
  where he had chosen them as it resolved. A block of a vampire leaving torpor that resolves with no combat (Blood Brother
  Ambush) gives the blocker no chance of diablerie (RTR 20010711); it had still been offered after the ally's combat. A weapon's
  damage on a minion (`strike_damage`) is what its bearer would strike for (Illegal Search and Seizure, RTR 19980623): a
  strength+N weapon had counted as 0. Charnas the Imp put on another Methuselah's minion is an employ action
  (ANK 20230408), so Set's Call [ser] can steal it; it had been an action of another kind. Storage Annex's card goes to
  its controller's hand (`move_to_hand(..., to:)`, PIB 20150224), where a card drawn from the prey's library (Agaitas)
  had gone back to the prey. A strike card chosen from hand is owed its replacement while its "as played"
  window is open, so the hand rule draws nothing for it then; it had drawn one, and a "do not replace" card (Dodge under
  The Meddling of Semsith) then left a card to discard. Brother's Blood is played by a Blood Brother outside the combat
  (tag `bystander`, LSJ 20100527); it had never been offered. A combat the action's own "after resolution" trigger will start (Siren's
  Lure [mel]) counts as a combat waiting (`combat.pending_combat`), so Psyche! [CEL] is not offered in a block's combat
  before it (LSJ 20021121); it had been. With both combatants' Blissful Agony [VAL], only the first to resolve starts
  its combat, the other finding one waiting (PIB 20120225); both had. The acting Methuselah chooses which resolves
  first (`combat.resolve_order`); the acting minion's had always gone first. A Jimmy Dunn burned instead of contesting a
  second one may first play Reform Body as he would be burned, and is burned all the same (LSJ 19990719); it had not been
  offered. Of Noble Blood is directed when
  the vampire chosen is another Methuselah's, and blocked as undirected on your own (ANK 20190606); it had always been
  undirected. Shepherd's Innocence
  [ANI] is directed at every other Methuselah controlling a card requiring Animalism (tag
  `directed_discipline_controllers`, RBK who-may-attempt-to-block); it had been undirected. A combat card `when combat`
  is offered in every step of combat but those for maneuvers, presses and additional strikes (Apparition, LSJ 20010315);
  Apparition had been offered only after strikes were chosen. An ability with no timing
  (`any_time`) is offered in an action's acting and reaction windows too, to whoever may use an ability there (War Ghoul's
  burn against Entrancement [PRE], PIB 20121031; Alexandra during her political action, TOM 19960214); it had been offered
  only between actions. An ability "during your minion phase"
  is offered in the acting window of an action in that phase too: Puppet Master takes the target of the action under way,
  which goes on with that target and fizzles if it no longer fits (G00108, LSJ 20020725); it had been offered only between
  actions. Taken from a minion attempting to block, in the acting Methuselah's window of the attempt,
  the attempt fails (LSJ 20080326). Taken from a combatant by the opposing combatant's Methuselah, the combat ends (LSJ 20020618). Mask of a Thousand Faces is not offered once the acting minion has played
  an action modifier the masking vampire could not have played (RTR 19980623); it had been. A Ghoul Retainer may use a weapon of its
  employer's instead of its 1 damage, as if making the strike, its side effects on the employer (LSJ 20080210, TOM
  19951114), one Howler holds too (LSJ 20040607); it had only had its 1 damage. It is not a strike: a
  weapon's maneuver, press or additional strike is not given (Meat Hook, LSJ 20080210). Blood to Water is offered after range is
  chosen, before strikes are chosen too (tag `also_before_strikes`, ANK 20200703); it had been offered only after. Manstopper
  and Glaser Rounds keep their bonus on the gun for the rest of the combat, so a later strike with it, a Ghoul
  Retainer's use included (LSJ 20080210), gets it; the bonus had followed whatever the bearer struck with. Weather Control's damage goes to the combatants'
  retainers too (its text); they had been left out. Disguised Weapon [OBF] is offered with the
  vampire's strikes as it chooses one (mode tag `when_choosing_strike`), so a unique weapon the opposing minion has
  chosen as its strike is contested and its strike does nothing (LSJ 19980319); it had been played before range only. Veiled Sight is played as its vampire attempts to block, even when the
  block already succeeds (a 0 stealth left as it is, LSJ 20021211), so [CHI] gives its strike then; it had been offered only
  when intercept was needed. Machine Blitz's weapon damage is set as the strike is
  announced (LSJ 19970224), so ammo played on the gun afterwards doesn't raise it; it had been read as the strike resolved. Blood of the Cobra
  [QUI] plays a non-ranged Quietus strike card from hand as it is chosen (`borrow_strike`) and uses its strike as ranged,
  a hand or melee weapon portion still close range only (`use_borrowed_strike`, RTR 20010711); it had been a plain 1R strike. Wakes
  are offered in a card's "as played" window during an action, outside combat (ANK 20210817), so a locked vampire may
  wake and then cancel the card (Touch of Clarity, `action.woken(m)`: LSJ 20021011) or wake before the card applies (Psalm
  of the Damned, ANK 20231028); they had not been. A card attempting to block as a vampire (Unleash Hell's Fury) is a
  minion and a vampire for the cards that target one during that attempt, so KRCG News Radio gives it +1 intercept
  (ANK 20211112-2); it had been no candidate. Illusions of the Kindred runs: its vampire
  contests nothing, so a Jimmy Dunn in play stays (LSJ 19991110), and its blood comes before Erlik's "as he enters
  play" (ANK 20240724); with the combat going on (Telepathic Tracking) it does nothing (RTR 20020501). "At the end of
  combat" effects (tag `end_of_combat`: Conquer the Beast, Trap, Molotov Cocktail, Horrid Reality, Escaped Mental
  Patient) may be resolved by their controller in the "combat would end" window, so Telepathic Tracking and Psyche! can come
  before or after them (G00142, LSJ 20021113); they had always resolved after. Weather Control's damage before range is
  prevented and mended with the other damage dealt before range, once both minions are done with their pre-range effects
  (ANK 20170930), and damage a minion deals before range at a range already set to long sets off Improvised Flamethrower
  (LSJ 20100709, Outside the Hourglass now scripted); it had been resolved at once, and other pre-range damage dropped at
  the strikes. Equipment Lucian steals can't be used until the next round (LSJ 19980206):
  neither its strike nor its abilities (a Kevlar Vest's prevention) are offered, as for Gift of Bellona's weapon; it had
  been usable at once. A "+1 hunt" now adds to a hunt from a card (Legacy of Caine's steal), from its
  target (RTR 20030519); it had added to the basic hunt only. After a Major Boon no action modifier or reaction is offered but in the
  bleed's "would be successful" window (LSJ 20090205); they had been. Black Spiral Buddy's additional strike is mandatory (PIB
  20121028), given as each combat begins; it had been an ability its controller could leave unused. Charming Lobby pays its
  political action card's own cost (LSJ 20091021); it had been played free. Enticement's ban on bleeding
  holds once the action succeeds, even when it fizzles because the Edge was lost meanwhile (LSJ 20100527); it had been
  part of the effect, lost with the fizzle. Ashes to Ashes [thn] sends its
  vampire to torpor at the mend step (`torpor_at_mend`), so Decapitate, Amaranth and Undead Persistence can be played as
  it goes (LSJ 20011214-4, LSJ 20021122); it had ended combat and sent him to torpor itself, with no window. Darkness Within's
  drain is ordered against the strikes' steals by the acting minion's controller when the drained minion can't give both
  (`combat.drain_order`, LSJ 20020301); it had always come first. A justicar of another clan by Clan
  Impersonation or Derange has no title votes and yields the title at once when contested (RTR 20201130); a justicar's
  title had followed whatever clan the vampire had. The choices of an ally Set's Call steals
  as it enters play (Shambling Hordes' remove or burn) are the acting vampire's controller's (`put_ally_in_play(...,
  chooser:)`, LSJ 20030701-2); they had been asked of its new controller. Riposte's damage after combat takes an aim's
  +2 (`combat.aim_of(m)`, ANK 20170111); it had been left out. The Shackles of Enkidu are controlled by
  the controller of the vampire who used them, following it when it changes hands (tag `controlled_by_user`, RTR
  19960708); they had stayed with the Methuselah who played them. An action that fails (Chanjelin Ward,
  Alternate Personality's tails) has reached resolution, so its after-resolution window opens (G00157, ANK 20221205:
  Dabbler); it had ended with none. Cards played at the end of the round can follow Telepathic Tracking
  [AUS] in the combat-would-end window (LSJ 20021113); they had been offered only before it. Legacy of Power's torpor comes once its combat
  has ended (`on combat_ends`), so Telepathic Tracking or Psyche! drops it (RTR 20020501); it had followed at once. The
  action's effects waiting for the end of combat (Save Face's blood, Form of Mist [PRO]'s continuation) are ordered by
  the acting Methuselah when two or more come due (`OrderTask`, LSJ 20071116); they had resolved in the order made. An
  equipment's `pool_cost` is its cost for the minion it is on or would go on (Black Cat's 1 less pool: Illegal Search and
  Seizure, ANK 20181215); it had been the printed cost. Puppet Master's "during your minion phase" is offered to the turn
  player in the reacting windows of another Methuselah's action in that phase (Madness Network), so the new controller
  may block with the minion taken, its previous controller still declining (PIB 20150501); it had been offered only on
  the acting side. An action directed at a set of Methuselahs (Wave of Insanity [DEM], Petra Resonance) is directed for
  `action.directed`, and Marked Path marks that set, the controller of its vampire left out (`mark_targets`,
  LSJ 20100527); it had marked one Methuselah, and was never offered after such an action. Mask of a Thousand Faces is
  not usable once the acting vampire's own stealth beat a block attempt or a card on it (Aching Beauty) was set off,
  and the masking vampire has not as much (RTR 19980623); it had been. Infernal Pursuit [CEL]'s additional card comes with each card
  the hand rule draws up too (a weapon equipped from hand by Disguised Weapon), one replacement at a time, the discard
  down before the next (ANK 20180925-1); a card drawn up had brought no additional card. A card in another Methuselah's uncontrolled region or crypt that the chooser
  can't see is offered by its position there, never by name (Brainwash, LSJ 20040728); its name had been in the option. The Grandest Trick runs: the acting Kiasyd is an ally for the action, with no starting life
  (Vagabond Mystic, LSJ 20011214-1), and Left for Dead can keep him (LSJ 20100527); it had never been offered. Call the Great Beast runs: its ritual counters, the Baali's +1 stealth action
  adding one, and at 11 the card becomes a 9-capacity Independent infernal vampire with three chosen Disciplines at the
  superior level, the Baali burned; not with a Baali of capacity 11 or more while you control a Great Beast (LSJ 20101130).

## Later: Maleficia and Striga, Call the Great Beast, hunters (Design)
No deck needs these yet. They are recorded so the kernel doesn't close the doors they need.

### Maleficia [mal] and Striga [str]: "not a Discipline"
**Built for Maleficia** (Milestone 10, see Engine kernel), its "burn if not infernal" too (a state check, tested with a
card made for the test), and Call the Great Beast (`LibraryRulingsTest.callTheGreatBeast`); Striga is not.
**Maleficia** (101149) and **Striga** (101884) are master trifles: "Put this card on an infernal vampire. This vampire may play cards that require
Maleficia [mal] (not a Discipline). With two of these cards, he or she may play cards that require superior Maleficia [MAL]. Burn this card if this vampire
is not infernal." There are 5 cards for each; some are two-symbol cards: Fractura [str]/[cel], Greater Curse [mal]/[dai].
- **The level is the number of trifles on the vampire**: one for basic, two for superior. It's a requirement grant from cards in play, not a printed
  attribute. `v.has([mal])` reads it.
- **"Not a Discipline" is there for Call the Great Beast** (below), so the Beast can't choose [MAL] or [STR] as one of its "three Disciplines". It is
  also what effects about Disciplines see: The Grandest Trick's "doesn't … require a … Discipline", Ian Forestal's "basic level of any Discipline", Vlad
  Tepes and Mata Hari can't impersonate it ("Striga, Maleficia, etc." are not vampire traits, LSJ 20081120-1). `Discipline.kind()` separates
  `DISCIPLINE`, `VIRTUE` (imbued), `NOT_A_DISCIPLINE` (mal, str) and `TRAIT` (flight). Only `DISCIPLINE` counts where the text says Discipline.
- **"Burn this card if this vampire is not infernal"** is a state check, re-read whenever the vampire's traits change.
- Rulings: [mal] Barrenness ignores Orun, but [MAL] doesn't (ANK 20180719-1). The burn option is usable if all your vampires with [mal]/[str] are in
  torpor (LSJ 20091203), so "meets the requirement" for burn options looks at controlled vampires with the trifles.
- **Infernal** (Rulebook p. 41): doesn't unlock as normal. In its controller's unlock phase they may burn 1 pool to unlock it, an optional
  unlock-phase effect.

### Call the Great Beast (100280): a library card that becomes a vampire
**Built** (`choose_discipline(self, count: 3)`, `chosen_disciplines_superior`, `card.became_vampire`; its strength, bleed,
action and prevention are statics and abilities guarded by it).
"+1 stealth action. Put this card with X ritual counters on this Baali, where X is this Baali's capacity. This Baali can put 1 ritual counter on this
card as a +1 stealth action. If this card has 11 or more ritual counters, move this card to your ready region, burn this Baali and choose three Disciplines;
this card becomes a 9-capacity unique clanless Independent infernal vampire with 4 strength, 3 bleed, the chosen three Disciplines at the superior level
and 9 blood who can enter combat with a minion as a (D) action and can prevent 1 damage each combat."
- **Card type is a layered attribute, and here it changes permanently**: an action card → a card in play on a vampire → a vampire. The vampire's
  traits come from the card's text, plus **choices stored on the card** (the three Disciplines, only `Discipline.Kind.DISCIPLINE`, so [MAL]/[STR] can't be
  chosen; see above). Strength 4 means **vampire strength is an attribute, not a constant 1**.
- **Identity:** it is still the same library card (ENGINE-CONV-007), one of the "action creating vampire" family below (G00054): owner's ash heap when
  burned, not a vampire there, burned instead of going into a crypt. It is unique, and
  contests by name with another Great Beast.
- Rulings: the action that puts the 11th counter is **an action to put a vampire into play**, so a sterile vampire can't take it and Blood Cult Awareness
  Network's −1 stealth applies (LSJ 20060815, LSJ 20011212). An **action's classification** ("puts a vampire into play") is a property scripts
  declare. You can't play it with an 11-capacity Baali if you already control a Great Beast (LSJ 20101130: no voluntary self-contest, checked at
  play time). Requirement impersonators (Mata Hari, Vlad, ANK 20180723): capacity above 10 → they burn and it enters play at once. Otherwise it sits on
  them with counters equal to their capacity, but they can't add more (the counter action needs a real Baali).
- Infernal, so it needs the pool-to-unlock rule above, and it can carry Maleficia and Striga trifles.

### Cards that become vampires (groups G00054, G00113)
The Great Beast is one of a family: **The Embrace** (1-capacity, non-unique, same clan and sect as the acting vampire, must hunt this turn), **The
Becoming** (0-capacity, plus up to 3 Master: Discipline cards from hand), **Creation Rites / Third Tradition: Progeny / Childe of the Revolution**
(1-capacity Sabbat / Camarilla / Anarch of the acting vampire's clan, plus a searched Discipline master card), **Trophy: Progeny** (a master that becomes a
2-capacity vampire when it would move to a vampire), **Thin-Blooded Seer** (clanless, sterile, double blood costs), **Dual Form** [PRO] (a linked copy),
**Legion** and **Shock Troops** (a Master: Discipline card put into play **as a vampire**), plus Abomination, Bamba, Brother in Arms, Tumnimos and Waters of Duat.
- **A minted vampire**: the card's type layer becomes "vampire", and its base traits are whatever the creating effect says: fixed values (capacity 1,
  non-unique, sterile, clanless) plus values **copied from another vampire**. Capacity then grows with the **Master: Discipline cards** put on it (each:
  "+1 level of X and +1 capacity", which can't go on a vampire with superior X). The Becoming burns if it has no capacity-increasing Discipline card.
- **Group rulings (G00054):** in the ash heap it is not a vampire (Possession can't target it, LSJ 20020115); moved to the uncontrolled region (Banishment) it
  **stays a vampire** and can be influenced again (RTR 19990712), and The Becoming counts as capacity 1 there (LSJ 20090625); **if it would go into a crypt, it
  is burned instead** (LSJ 20041201-2). So the minted traits belong to the card **while it is in play or in an uncontrolled region**, and stop in the ash heap.
- **Placeholders (G00113):** a card used to represent something else **doesn't apply its own text**, including "Unique". A Shock Troops vampire is a
  non-unique 1-cap Sabbat with no clan and no Discipline; an Agent of Power used as a Legion fledgling gives no Discipline and doesn't burn in the
  discard phase (LSJ 20071001-1). Legion's fledgling has 1 level of the chosen card's Discipline and is **tied to its creator** ("cannot act or block or play
  cards if this vampire is not ready").
- **Dual Form** rulings fix how copies work: capacity is reduced first, so the copy has the reduced capacity (LSJ 20050116); only clan, sect, capacity and
  Disciplines are copied, not titles or traits like infernal (LSJ 20050116); Disciplines are copied **when the action resolves**, including granted ones
  (Seal of Veddartha, Agent of Power), and later gains are not (ANK 20170226, LSJ 20071005-1). The pair is linked: if either leaves the ready region the
  other burns, without a chain back (LSJ 20050117).
- Other rulings: Thin-Blooded Seer's double cost applies multiplication before additions and subtractions (PIB 20150917). Progeny and Creation Rites decide
  the optional blood move at resolution (PIB 20150418).
- DSL (when these come): a `become_vampire(card, capacity:, clan:, sect:, unique:, sterile:, copy_from:)` effect writing the base layer, and a "linked
  to" relation for Legion and Dual Form. Scripting a placeholder must not compile the represented card's own script.

### ENGINE-CONV-013: copied traits are copied once (Convention)
"Of the same clan and sect as the acting vampire" (The Embrace, Progeny, Legion…) is **read once, when the effect resolves**, and written as the new
vampire's own base values; later changes to the parent (Fall of the Camarilla, a sect change, its death) don't carry over. Only Dual Form has a ruling
(ANK 20170226, for Disciplines). The engine applies the same rule to clan and sect for the whole family. What is copied is the parent's **layered** value
at that moment (a sect set by an effect counts), but never its titles or other traits unless the card says so (LSJ 20050116).

### A vampire for one combat: Illusions of the Kindred (100954)
[chi] combat card, "Only usable before range is determined": "Combat ends. Move the bottom card from your crypt to your ready region. That minion does
not contest any other minions or titles in play. That vampire gains blood equal to half their capacity rounded down. That vampire and the opposing minion
enter combat. Remove that minion from the game at the end of combat (if they are still in play)." [CHI]: blood equal to capacity. 11 rulings, none in a deck yet.
- **Only if combat really ended.** If the combat continues anyway (Telepathic Tracking), the card does nothing at all: no crypt card, no new combat
  (RTR 20020501). It's the Rötschreck pattern (ENGINE-CONV-002, rule 3): the later sentences check `not in_combat`.
- **A queued combat.** The new combat is queued in the current action, like Psyche! and Siren's Lure. **Only one combat can be queued**: Illusions can't be
  played while another is queued, and nothing can queue one after it (LSJ 19971003, RTR 20020501). The V5 rulebook doesn't describe queued combats, so the
  rule comes from the rulings. Kernel: the action holds **one queued-combat slot**, and combats run one after another inside the action. It's a new combat,
  so the Sniper Rifle can't set its range (LSJ 20010814). If the vampire who played it goes to torpor, the new combat still happens (ANK 20180104): the
  queued combat is between the illusion and the opposing minion and doesn't need the player's vampire.
- **A vampire straight from the crypt into play**, not through influence: the bottom card, which may be one you'd never get to influence. You can't play
  it with an empty crypt (G00126). An imbued comes into play, is incapacitated and is removed (LSJ 20060323).
- **A separate identity.** It **doesn't contest** minions or titles, and it counts as a different vampire for all purposes even with the same name (Jimmy
  Dunn's ability doesn't trigger, LSJ 20100213, LSJ 19991110). It can use its title's votes even when another copy of the title is in play (LSJ 20030419).
  So the contest check and the "same name" check read a flag on the card in play, set by the effect.
- **Its own blood comes first.** The card's effect resolves fully, including the blood, before other effects triggered by the vampire entering play
  (Erlik, ANK 20240724). This fits the entering-play pipeline: the creating effect sets up the card, then the "when enters play" triggers run.
- **A temporary minion with a delayed removal**: removed from the game at the end of combat if still in play; if it never enters combat, at the end of the
  action (LSJ 19991110). If it is burned in combat (aggravated damage, a blood hunt after Amaranth), it goes to the ash heap and stays there (PIB 20110810),
  so "if they are still in play" is checked when the removal resolves. Removed from the game isn't burned, so there are no "when burned" triggers.
- DSL (when this card comes): an effect that moves a crypt card into play and **returns the vampire** (`let v = …`), a `no_contest` flag on it, a queued
  `enter_combat`, and a delayed `remove_from_game` with two release points (end of that combat, else end of the action).

### ENGINE-CONV-015: when "at the end of combat" happens (Convention)
"Remove that minion from the game at the end of combat" and "after combat" effects (Fast Reaction, Pocket Out of Time, Coordinate Attacks) both happen as
combat ends, and the rulebook gives no order between them. The engine resolves **"at the end of combat" effects as part of the combat ending, before the
"after combat" window opens**, so after-combat effects never see the illusion, and a combat queued after it starts without it. It's a choice: no ruling
covers it.

### Soul Gem of Etrius (101832) and crypt turbo (The Baron, Arika, Harbingers)
Unique equipment: "If this vampire is burned, draw the top card from your crypt. If it is younger, put the Soul Gem on him or her and move him or her to
your ready region with blood from the blood bank equal to his or her capacity; otherwise, move that card to your uncontrolled region (and burn the Soul
Gem). If bearer is diablerized, the diablerizing vampire cannot take the Soul Gem." Turbo decks put it on old vampires (The Baron 9, Arika 11), so almost
any draw is younger (younger = smaller capacity, Rulebook p. 4) and a full vampire arrives without influence. Baron turbo then uses small Necromancy
vampires to get The Baron back with **Possession** [NEC] (101423): "Move a vampire from your ash heap to your ready region with 1 blood".
- **The Gem outlives its bearer.** Equipment is burned with its bearer (p. 11), but the Gem's own effect decides: it moves to the new vampire or is
  burned. So the trigger runs on the bearer's burn event before the cards on it are burned. It works even if the bearer couldn't use equipment
  (LSJ 20010729), and the new vampire gets the Gem even if it can't (LSJ 20100527).
- **Burned, not removed.** No trigger when the bearer is removed from the game (Golconda: Inner Peace, LSJ 20000113; Abandoning the Flesh, LSJ 20021010)
  or doesn't burn (Byzar, LSJ 20100423). Ordering against other burn effects: Charge of the Buffalo's replacement comes first (LSJ 20071003-2,
  ANK 20230816); after Sacrificial Lamb the Gem applies and can't be transferred (LSJ 19970516). Drawing from an empty crypt draws nothing (G00160).
- **The chain.** If the new vampire is burned as it comes in (a second copy of a unique vampire you control: the incoming copy is burned, Rulebook p. 17),
  the Gem triggers again and the next draw is compared with **that** vampire's capacity (RTR 20010711, LSJ 20030918). With a crypt full of copies this mills
  crypt cards until a draw is not younger. It ends: each step needs a strictly smaller capacity. In the entering-play pipeline the contest check comes after
  the move, so the burned copy is a "burned vampire" carrying the Gem.
- **A new vampire.** Even with the same name as the one burned, it is a new vampire for all purposes (it can bleed if the old one already bled this turn,
  LSJ 20100213). Possession's returned vampire is new as well: effects applied before the ash heap are gone (LSJ 20040726; ENGINE-CONV-007). Both come
  in through the entering-play pipeline (contest check included), straight to the ready region, **fresh**: unlocked, and per-turn records such as "has
  already acted" or "already bled" belong to the old vampire, so the returned Baron can act again in the same minion phase. That is the turbo. The
  per-turn bookkeeping is keyed on the vampire in play, never on the card or the name.
- **Not a vampire in the ash heap:** a vampire minted by a card (G00054) can't be Possessed (LSJ 20020115), but a Spell of Life mummy's card can.
- The Baron and Baron Dieudonné "cannot play cards requiring a baron" (PIB 20151116) is a tongue-in-cheek clarification, not a rules case: titles
  are an attribute, never read from a card's name, so the engine needs nothing for it. Same family (a table joke, not in `data/rulings`): Ashur Tablets
  removing "all copies" doesn't touch Ashur-uballit. "Copies of this card" match the whole canonical name, never part of one.
- **An imbued drawn** goes to the uncontrolled region or empty into the incapacitated region with the Gem, by its starting life (LSJ 20060323).
- **Hidden information:** the drawn card is revealed to compare capacities, so a card sent to the uncontrolled region goes into every player's
  known-facts log.

### ENGINE-CONV-017: when a "younger" check reads the capacity after a burn (Convention)
**Which** capacity is not a choice: capacity is always the layered value, because effects change it everywhere (Praxis Seizure, Dual Form, and Wormwood,
which caps it "including effects that have changed it", LSJ 20051205, and is already needed in Milestone 3). The convention is only **when** it is read
for a vampire that has just been burned: its **last capacity in play**, and for a chained copy that burned on entry, the capacity it had as it came in
(after the recompute step of the entering-play pipeline). No ruling says which moment; this matches how "last known information" is read elsewhere.
**The Arika Turbo deck depends on it** (see Milestone 4): its 15 Arikas
are all capacity 11, so a new one is younger only because the burned one was a Ventrue prince at capacity 12 (Praxis Seizure, G00038). So the capacity
is read **as the burn happens, with the cards on the vampire still in place**, before the title card is burned with it (the Gem's trigger already runs
before the cards on the bearer are burned). A contested title counts as no title (Rulebook p. 18), so a contested Praxis gives no +1 and the Gem fails.
**Wormwood stops the loop too:** it starts at 10 counters, so the burned prince Arika counts as capacity X ≤ 10, and the drawn Arika is not younger,
whether its own capacity is read as printed (11) or capped (X). Scenario test: Arika Turbo against the Nephando deck's Wormwood.

### Hunters (imbued): their own subsystem
The V5 rulebook leaves them out and points to the VEKN appendix (vekn.net/rulebook/appendix-imbued-rules; 20 crypt cards, 14 powers, conviction cards,
6 cards with a conviction cost). From the appendix (paraphrased):
- **An imbued is a mortal ally crypt card**: life instead of blood (starting life = its "capacity" number), default strength 1 and bleed 1,
  a creed (like a clan) and virtues (like Disciplines, one level only; `Discipline.Kind.VIRTUE`). **Not a vampire**, so political actions and anything
  else needing a vampire are out. "Monster" = any vampire, or a non-mortal, non-animal ally or retainer; "mortal vs monster" is a predicate cards use
  (Abjure).
- **Conviction**: a new card type, played in your unlock phase, one on each imbued, **from hand or ash heap**. At most 5 on an imbued (extra ones are
  burned). Conviction cards are burned to pay conviction costs (`conviction_cost` trait). An imbued entering play without conviction may fetch one from
  library, hand or ash heap. So costs can be paid in **cards on a minion**, not only blood or pool.
- **Powers**: minion cards only imbued can use, gained by a +1 stealth action (the imbued unlocks if it succeeds), no two copies on one imbued. Used by
  **locking the power card** and paying its cost, in the window its icon gives. Always-on effects apply even while the power is locked.
- **Incapacitated region** instead of torpor at 0 life ("burn ally" effects still burn them). Any minion may burn an incapacitated imbued and take its
  equipment as a (D) action; then each ready imbued may burn 1 conviction to deal 1 unpreventable damage to the acting minion. An imbued recovers in its
  unlock phase by burning 3 conviction (+1 life), and any other way out of the region also gives +1 life (up to starting life).
- **Targeting crypt cards**: if the player can see the crypt card, it must match the effect (so imbued usually can't be targeted). Blind effects act on
  whatever turns up, with starting life read as capacity. The appendix lists which vampire-crypt effects work on imbued and which don't.
- Kernel consequences: a fifth zone kind (incapacitated) beside torpor; **minion kind** (vampire / ally / imbued, mortal / monster) as layered attributes
  (The Grandest Trick already needs this); costs payable in conviction; an unlock-phase card type; "requires an imbued" for powers.
- **Built** for Nights of Reckoning (Engine kernel, "For Nights of Reckoning"). Imbued are influenced in like vampires, their life
  counted as blood for it; conviction is on the imbued, never in hand, so it is no question of hand size; the counter-damage is
  ENGINE-CONV-039.

## Expected pain points
- Combat: ranges, maneuvers, presses, additional strikes, dodge vs first strike, prevention timing.
- Referendum vote bookkeeping (titles, ballots, sub-referendums such as prisci, p. 40).
- Mid-action changes: target change, action-type change, swapping the acting minion.
- Out-of-turn effects: out-of-turn master cards, reactions.

## Open questions
Project:
- Online multiplayer vs local play against bots only.
- Strictness: fully enforced, or a JOL-style table with the engine plus a judge.
- Done: the Maven skeleton with `vtes-cards`, `vtes-dsl` and `vtes-scripts`, scripts for every Milestone 1 card, and
  `vtes-engine` with the scenario DSL running actions, reactions, target changes, action and master cards, and abilities of
  cards in play, political actions with referendums, combat with the Milestone 1 combat cards, and delayed triggers
  and lasting effects around a block, wakes and locked reactions, and the torpor actions with diablerie and the blood
  hunt (see Engine kernel). Every Milestone 1 card now runs.
  Every ruling on the 62 cards is annotated (Rulings storage): 73 rulings, 47 tested, 26 not testable with these cards,
  none left to do. A first scripted bot (`RuleBot`) plays full games to the end. Next: its evaluation function and
  search.

Rules items waiting for a source or decision:
- Calls made from card text alone while scripting the sets, each a place a judge might rule otherwise, are listed in
  [rulings-to-check.md](rulings-to-check.md) for cross-checking.
- ENGINE-CONV-002: what happens when only one part of an "and" group is impossible (e.g. already locked); the origin of the sentence rule (likely LSJ newsgroup era).
- ENGINE-CONV-003: the auction procedure (built: `AuctionTask`), supported only indirectly by the Malkavian Time Auction and Hostile Takeover rulings.
- ENGINE-CONV-033: the rules of Vampiric Disease's counters are held by one copy of the card kept in play.
- ENGINE-CONV-034: Masquerade Endangered burns the blood the hunt gained, as it is played after the hunt.
- ENGINE-CONV-035: damage outside combat is resolved at once, with no prevention step.
- ENGINE-CONV-036: "stun" (Mind Numb) is lock and no unlock in the next unlock phase; no source found.
- ENGINE-CONV-037: Choir burns as its controller's influence phase ends, so Hanging Fermata may come at any time in it.
- ENGINE-CONV-040: Parijat's library cost is not paid for a cancelled block card (ANK 20260317 over G00155's example).
- ENGINE-CONV-039: every ready imbued at the table may answer the burning of an incapacitated imbued (the appendix says "each ready imbued").
- ENGINE-CONV-038: a card that replaces itself (Roll) under Visit from the Capuchin: the player chooses which replacement applies (ANK 20200905 over LSJ 20080723).
- ENGINE-CONV-032: a card won at an auction that was on another's minion and that the winner has no minion to hold is burned.
- ENGINE-CONV-004: linked-attribute dependency order (Treaty of Laibach), our choice.
- ENGINE-CONV-005: turn player ≠ acting Methuselah during off-turn actions (Madness Network, Enkil Cog, Ankou).
- ENGINE-CONV-006: what Reversal of Fortunes flips (only `nextTurn`; "clockwise" stays physical). No rulings exist.
- ENGINE-CONV-007: card identity across zones (effects end in the ash heap or removed from game, pause in the uncontrolled region or a contest).
- ENGINE-CONV-008: `for each` is simultaneous (one batch). ENGINE-CONV-009: Enchant Kindred's target is hidden, by analogy with Govern the Unaligned.
- ENGINE-CONV-010: a vampire treated as an ally (The Grandest Trick) has its vampire-only attributes and the effects that need a vampire paused for the action.
- ENGINE-CONV-011: two "each round" range setters (Neutral Guard + Storm Sewers): the earlier effect wins.
- ENGINE-CONV-012: a strike commitment is released only by a "may choose not to strike" that arrives after it, and an unusable or unpaid committed strike means no strike. The Sniper Rifle ruling's mention of Lucian doesn't fit.
- Sniper Rifle with Free Fight (a combatant swapped, same combat): no ruling; our reading is in "Sniper Rifle when the combat changes".
- ENGINE-CONV-013: traits a minted vampire copies ("same clan and sect as the acting vampire") are read once, at resolution; ruled only for Dual Form's Disciplines.
- ENGINE-CONV-014: Foreshadowing Destruction bounced from a 10+ to a 9-or-less pool target switches its +3 on, even above a limited bonus played meanwhile; no rules director ruling.
- ENGINE-CONV-015: "at the end of combat" effects (Illusions of the Kindred's removal) resolve as combat ends, before the "after combat" window; no ruling.
- ENGINE-CONV-017: Soul Gem's "younger" reads the burned vampire's (layered) capacity as it was at the burn, title card still on it; no ruling on the moment.
- ENGINE-CONV-016: allies' "X or Y" play-as-vampire grants are exclusive (as Grey Thorne's ruling); Samuel Haight and Talaq have no ruling.
- ENGINE-CONV-018: a card giving stealth and something else is usable only when the stealth is needed, as the Bonding [DOM] ruling (TOM 19951109) says for Bonding.
- ENGINE-CONV-019: the Edge of an ousted Methuselah returns to the central area, uncontrolled.
- ENGINE-CONV-020: a master card's pool cost and its effect are one batch for ousts, as the Villein ruling (LSJ 20020620) says for Villein.
- ENGINE-CONV-021: the blocker of a leave torpor action still locks; the rulebook replaces only the combat.
- ENGINE-CONV-022: statics' own conditions read values without statics (no dependency order in the rules).
- ENGINE-CONV-023: the other Methuselahs' phase abilities are asked once the turn player is done with the phase.
- ENGINE-CONV-025: a fizzled action pays its cost in full, except when the cost is what can't be paid; then nothing.
- ENGINE-CONV-026: the "being ousted" window (Life Boon) opens at the next step boundary, from the turn player; the ousts are then checked all at once.
- ENGINE-CONV-028: a contested card that wins its contest goes back on the minion it was on, or is burned if that minion is gone.
- ENGINE-CONV-027: "X fewer blood or pool" (Erebus, Kuyén) reduces the blood cost and the pool cost alike, never below 0; "fewer pool" (Grimgroth) only the pool.
- ENGINE-CONV-030: Emergency Preparations played in your own minion phase uses a master phase action of your next master phase and is your one out-of-turn master until then.
- ENGINE-CONV-031: Ritual of the Bitter Rose is played as the diablerie begins, before the diablerist takes the victim's blood (the user's reading; ANK 20201228 says after).
- ENGINE-CONV-029: Ravnos Carnival's counters are burned as they are announced, so a blocked action loses them.
- ENGINE-CONV-024: a title contest ends at once when a rival stops claiming it other than by yielding (burned, its card gone).
- Abandoning the Flesh: whether a cancelled diablerie still calls a blood hunt (read as no), and the acting Methuselah playing it, a reaction, for their own vampire leaving torpor; no rulings.
- Allies playing as a vampire not yet expressible: Bima ("that Discipline"), Ananasi Vampirephile (once each turn), Shadow Court Satyr.
- Phase-level impulse windows for every Methuselah outside the minion phase (Heidelberg Castle), off-turn actions for a whole clan (Madness Network), and `any_time` abilities in combat (Warsaw Station's burn).
- Prey-owned cards in your hand (Agaitas) when the prey is ousted: no ruling → `RulingNeeded`.
- Merging under temporary control: derived from the rulebook, no ruling.
- VEKN handling of forgotten optional effects (e.g. the Edge pool): check the judges' guide.
- The user may add more VDB decks.
- Later, recorded so the kernel leaves room: Maleficia/Striga (not a Discipline), cards that become vampires (Call the Great Beast, The Embrace, Legion and Master: Discipline placeholders, Dual Form), a vampire for one combat (Illusions of the Kindred: queued combat, no contest, delayed removal), Soul Gem of Etrius chains and Possession (crypt turbo), hunters (imbued, conviction, powers, incapacitation; the open points listed in their section).

### ENGINE-CONV-041: an action directed at the controllers of minions it chooses as it resolves (Convention)
Inquisition chooses "one or more bishops", and "the controllers of the chosen bishops may attempt to block in addition to
the normally eligible blockers"; Blessed Audience locks "allies or younger vampires controlled by your predator and/or prey".
Both are directed at several Methuselahs. The engine announces a target as one card, so it cannot hold several bishops chosen
at announcement. Instead the action is directed at every Methuselah who could be chosen: for Inquisition, every other
Methuselah controlling a ready bishop; for Blessed Audience, the predator and the prey, each only if they control a ready ally
or a younger vampire. Each of them may block. The minions are chosen as the action resolves, from those Methuselahs' minions.

### ENGINE-CONV-042: when a vampire "would gain" blood during an action (Convention)
Final Loosening [aus] is "only usable if the acting vampire would gain 1 or more blood. Instead, ...", and Azrael moves "1 of
the blood he would gain from a hunt". No ruling says when that is. The engine opens a window (`GainWindow`, timing
`blood_would_gain`) just before each gain of blood by a vampire during an action, whatever gives it: the basic hunt with its
bonus as one gain, a card's hunt and then its bonus, a diablerie, a steal, blood moved from another card, a card's effect.
Every Methuselah gets it in sequencing order (Rulebook p. 8), the acting one with action modifiers, the others with reactions;
it is asked only when someone has something to use in it.
- **Not in combat:** "the only minion cards that can be played during combat are combat cards" (Rulebook p. 29), so a strike's
  steal, Taste of Vitae or a diablerie during combat opens no window.
- **Only the gain is replaced:** blood stolen, moved or taken by a diablerie has left its source, and the replaced part goes to
  the bank. The replacing card's own gains open no window.
- **A hunt whose gain is replaced is still successful.** One that would gain nothing (Vampiric Disease) opens no window.
- **Blood moved one at a time** (Redistribution, Rave) makes one gain, once the moves are done.

### ENGINE-CONV-043: how much a game's cards may ask for (Convention)
The rules know no largest number and no end to what an effect repeats. The engine sets both, far above anything an official card
reaches, so that a script (a user's own: `docs/custom-cards.md`) can't take the server's time:
- **Numbers** in a script's arithmetic stay within 1,000,000 either way, amounts an effect is given within 10,000; a pool, a minion's
  blood and a count of counters go up to 10,000. Drawing stops at the empty library or crypt. A division by zero is no value: what
  reads it can't be run.
- **A card is never put on itself**, nor on a card that lies on it.
- **Work**: `Game` counts what the scripts make it do between two questions (a value read, a card looked at, a line of the log) and in
  the whole game. Past the limit (`Game.WORK_LIMIT`, `GAME_WORK_LIMIT`, `LOG_LIMIT`), or past the depth of the stack, the game stops
  with `GameStopped`, which names the card. It is a count and not a time, so the game's answers lead to the same place on every
  machine. What is read while a question is open (a view, a bot) is no part of the game and doesn't count.
- The game stays where it stopped: `next()` throws the same again, its log and answers can be read and saved. A copy counts from what the
  original had, so a sampled line that stops tells a search bot that the line is worth nothing.

### ENGINE-CONV-044: a part of a custom card that fails (Convention)
A user's script can ask for what the engine can't do: a primitive where it has no meaning, a value that isn't there, a division by zero.
For a card with a custom id (`CardRegistry.custom`):
- **A statement of an effect** that fails is left out, the log says "Blood Tithe: this part could not be run (division by zero)", and the effect goes on
  after it. What the statement did before it failed stays.
- **A play, an ability or a strike** whose conditions fail is not offered; a static gives nothing; a trigger whose condition fails doesn't fire.
- `Game.skipped()` lists these parts with the reasons, for the card's page.
- A failure outside of all these stops the game as in ENGINE-CONV-043, since the engine can't tell what state the table is in.

An official card's failure is a fault of the engine or of the script and is thrown, so that the tests find it.

### Opening products for a draft (Design)
`engine.draft` is beside the kernel: it knows card ids, sets and rarities and no game. A `ProductPlan` (a cube, or boosters by slots) with a `CardStock` (the cards and sets there are for a user) becomes a `Product`, which
opens boosters from a seed with the engine's `Rng`, so a table can be dealt again on any machine. What a booster of an official set had in it is data (`boosters.txt`, with its sources). `docs/draft.md` has the rest.

### ENGINE-CONV-045: draft effects (Convention)
The rulebook has no draft text (`docs/draft.md`). In a game with draft effects (`Game.draftEffects`):
- **It is one more way to play the card**, chosen as it is played, like a mode. A minion that can use the card's own modes can use it too when it meets its requirement.
- **What it requires** is what stands before its text: a Discipline, a clan, or nothing, which is anyone. That takes the place of the card's clan, Discipline and path. A condition in the card's words
  ("Requires a ready Anarch") is part of "above" and stays, unless the draft text gives another.
- **The cost is the printed one**, unless the draft text changes it; so is the card's type. "As above" has everything else of the mode; an effect of its own has nothing else: not the card's
  stealth, "Do not replace until", limits or keywords, which the draft texts repeat where they want them.
- **The card is as it is in that mode** while it is played and in play: a retainer "as above, but with 1 life" has 1 life.
- **Elsewhere the card is the printed one**: in the hand, library and ash heap its clan, cost and life are those printed; "a card that requires a Discipline" counts its draft modes too, as it does the others.

### ENGINE-CONV-046: cards put in play by another effect, and draft effects (Convention)
An effect that equips, recruits, employs or puts into play a card (not the card's own action) uses the card's own modes, never the draft one. The exception is a card looked for because its draft effect
counts as one of that name (419 Operation and Despiral, "counts as an Aye or an Orun, even when not in play"): put on a Laibon as an Aye or an Orun (Nkishi, Umdava), it is there in that mode.

### ENGINE-CONV-047: single draft texts (Convention)
- **Research** ("As above, but place the card on the top of your library"): the three cards, which go on top after the shuffle, the first chosen uppermost. With fewer than three cards in the library nothing is moved.
- **The three trophies** ("and gain 1 blood when you play this card"): a ready vampire you control, your choice, gains it.
- **Potio Martyrium** and the like ("[Gargoyle] As above, but this card on this Gargoyle"): the acting Gargoyle is the target.
- **Black Spiral Buddy** ("burns two life when he moves to the ready region"): as he enters play, after he has his life.
- **Narrow Minds**: an action modifier that raises the bleed is one whose mode in use does.
- **Urban Jungle** ("vampires get 2 additional votes in referendums they call"): the vampire whose action called it, for the polling.
- **Consanguineous Boon** ("choose two clans"): two different ones.
- **"Dodge."** (Apportation) is a strike: dodge.
- **Additional strikes and bleed** follow the current limits: Backstab's, Quickness's and Sanguinary Wind's additional strikes are limited (Rulebook p. 30), and Promise of 1528's +1 bleed (p. 20).
- **Art Scam, Off Kilter** ("burn the Edge to …"): the Edge is a cost, burned when the action succeeds; the action is announced only with the Edge.
- **Cryptic Rider** ("the next referendum … before the end of your next turn"): played at any time in an action, it counts for the next referendum called after it, that of the same action too (p. 27).
- **Kindred Manipulation**: the younger vampire abstains; one with an equal or higher capacity can't be chosen.
- **Lost in Crowds** stays under the limit it shares with Into Thin Air.
- **Eternals of Sirius, Tend the Flock**: what an uncontrolled vampire gets is blood from the bank.
- **Trophy: Chosen**: any Black Hand vampire in play; the card is then burned, and is no trophy.
- **419 Operation, Despiral**: count as an Aye or an Orun, whichever is asked for, and as one card where both are counted. In play only in the draft mode, elsewhere always.
- **"This Laibon"** without a marker requires a Laibon to play it, **"this vampire"** and "any vampire" a vampire (Faceless Night, Guard Dogs, Epiphany, Patsy).
- **Guard Dogs** is a wake, for a locked vampire only.
- **Khazar's Diary**: the hunt gives 3 blood in all, and the card doesn't stay in play.
- **Visionquest** ("if this hunt is successful"): a hunt that gained blood; one that gained none doesn't unlock the vampire.
- **Amulet of Temporal Perception** is still unique.
- **Thicker than Blood**: the vampire it becomes has the sect, the circle and the values of the copied one as they are then, no blood, and may act.
- **Blessed Resilience**: any vampire in torpor.
- **Quick Jab**: a hand strike or a strike with a melee weapon.
- **Community Justice** ("since your last turn"): since the beginning of it.
- **Cards found or returned to the hand**: with more than the hand size, discard down to it.

### ENGINE-CONV-048: recursions (Convention)
Limited play gives each player a number of recursions: a discard phase action that shuffles all library cards of the ash heap into the library, "whether or not there are any cards left" in library or hand (VEKN tournament rules 7.2.2).
Left open there:
- A recursion is offered only with a library card in the ash heap: one for nothing would only be a way to become able to withdraw.
- It is a discard phase action but no discard: what is paid for discarding (Camarilla Threat) isn't paid for it.
- A hand that was short because the library was empty is drawn up at once, "the number of cards in your hand should always match your hand size" (Rulebook p. 9), not at the next card played.
- Crypt cards in the ash heap stay there.
- A player with a recursion left can't announce the intent to withdraw. Announced with none left, it goes on by the usual rules.
