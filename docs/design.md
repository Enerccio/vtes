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
- Planned first step: write about 20 known nasty interactions as scenarios, then design the kernel
  until all of them can be expressed.

## Technology and modules (Design)
Java web app, following marginalia's stack: Java 25, Vaadin Flow, Spring XML (no Boot), Hibernate +
SQLite + Flyway, WAR on Jetty, Maven multi-module.

**The engine is not entity/repo/service shaped.** Bots need to simulate thousands of games per decision, so the
engine core is plain Java, with no Spring, JPA or proxies. It is deterministic (seed + agent answers → same game)
and has cheap state copies (immutable/persistent state). Entity → repository → service is used only around it, for
persisted data.

```
vtes/
  pom.xml          parent
  vtes-cards/      card model + loaders (CSV, rulings YAML, KRCG json); pure Java
  vtes-dsl/        ANTLR grammar, parser, type checker, compiler → engine effects
  vtes-engine/     kernel: state, event pipeline, windows/impulse, agent questions; pure Java
  vtes-bots/       agents: scripted (evaluation + search), LLM, later learned
  vtes-app/        Vaadin + Spring XML + Hibernate/SQLite/Flyway webapp
  cards/           *.vtes card scripts (compiled and checked by vtes-dsl's tests on every build)
```

- **vtes-app entities:** `User`, `Deck` (+ `DeckCard`), `Game` (seed, seating, event log, conventions used),
  `JudgeRuling` (situation key → answer), `BotProfile`. Services: `DeckService` (import Amaranth/VDB/TWDA formats),
  `GameService` (runs the engine, persists the log), `RulingService`. UI: deck builder, game table (server
  push), judge console for open `RulingNeeded` questions.
- **Card data is not in the database.** It's static and loaded at startup into an immutable in-memory registry.
  Only mutable data (decks, games, rulings) is persisted.
- **Decided (2026-11-25): `vtes-app` depends on marginalia's `marginalia-platform`** (`io.github.enerccio:marginalia-platform`,
  1.9.1 at the time of the decision; module `../marginalia/marginalia/platform`). It provides users/login, settings, AI model config,
  OpenAI-compatible inference, the Vaadin UI shell (workspace, dialogs, jobs, notifications), and `MockLLMServer`/`PlatformTestBase` for tests,
  so VTES doesn't build auth or LLM plumbing. Accepted cost: VTES follows marginalia's release cycle (pin the version, bump deliberately).
  **Only `vtes-app` (and the LLM agents in `vtes-bots`, behind an interface) may depend on it.** `vtes-cards`, `vtes-dsl` and `vtes-engine` stay
  platform-free, so the engine remains plain, fast Java for bulk simulation.

## Card scripting (Design)
- Card behaviour lives in an **external DSL** (ANTLR 4, `antlr4-maven-plugin`) and is compiled to engine
  effect objects by visitors. Reasons: LLM-drafted scripts can be parsed, type-checked and scenario-tested
  automatically; static analysis can extract windows, targets and effects for coverage reports and bot move
  generation; scripts are sandboxed and portable; and they stay close to card text, so players can review them.
- Declarative parts (cost, requirements, type, play windows, targets) come from the CSV where possible.
- `native "id"` is the escape hatch to a registered Java class, for cards the DSL can't express (aim for about 5%).
  Each native card is a sign the DSL is missing a primitive.
- Card scripts are compiled at build time, so a broken script fails the build.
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
  - **Scripts are checked against the data**: the CSV name, the mode markers of the text (`[pre]` / `[PRE]` / `[REACTION]`),
    keyword tags from the first line, "Do not replace until", the card's disciplines, and cited rulings (they must be the
    card's or its groups'). A script can't silently drift from the card.
  - **Names are bound by context**: the card type and the `when` window decide what `this`, `action`, `referendum`,
    `combat`, `opponent`, `blocker`, `damage` mean; using one that is not bound is a compile error.
  - **Versions**: each card program carries a hash of its script, and the script set one over all cards, for the game log.
- Still open: the default window of each card type (the IR leaves `when` null, so the engine decides), and how the
  engine applies modifiers written in an `effect` (they last the current action by default).

Rötschreck in the language (`cards/acceptance.vtes`):
```
card 101654 "Rötschreck" {
  tags out_of_turn, frenzy
  when strike_declared
  target v: vampire where combat.involves(v)
    and combat.strike_of(combat.opponent_of(v)).declared_aggravated
    and combat.strike_of(combat.opponent_of(v)).effective_at_range
  effect {
    put_on(self, v)
    end_combat(abort: true)
    if not v.in_combat { together { lock(v); send_to_torpor(v) } }
  }
  static { does_not_unlock(bearer) }
  on unlock_phase(bearer.controller) { burn(self) }
}
```

### ENGINE-CONV-008: "each" is simultaneous (Convention)
`for each` in a script acts on every match at once, as one event batch ("each Methuselah burns 1 pool for each point",
Kine Resources Contested). So ousts it causes are simultaneous (the VP-without-6-pool rule, Rulebook p. 37, applies). The
rulebook doesn't define "each" as simultaneous; a card that means "one after another" needs an explicit sequence.

### ENGINE-CONV-009: Enchant Kindred's target is hidden (Convention)
Govern the Unaligned [DOM] has a ruling that the target vampire is not revealed (LSJ 20010108), so it is chosen as the
action is announced and kept hidden. Enchant Kindred [PRE] has the same text shape ("+1 stealth action. Add 2 blood to a
younger vampire in your uncontrolled region.") and no ruling. The engine treats it the same way, by analogy.

### Rulings storage (Design)
- Upstream `data/rulings/*.yaml` is read-only and never edited; it is refreshed by script.
- Our annotations: YAML validated by JSON Schema, one entry per ruling, linked by card + reference tag +
  hash of the ruling text, because upstream has no stable ruling IDs. A changed hash flags the annotation as stale.
  Fields include the affected windows, `status` (tested | convention | not-testable | todo) and the scenarios that
  cover it.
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

Engine requirements from day one, whatever the bot: legal move generation for every question; fast copies
of the state; per-player views; feature extraction from a view into a fixed format; deterministic replay.

## Who wrote and who verified the code (Design)
Taken over from the sibling project Joi. The point is cost: a cheaper model writes the code, and the strongest one reads
it later, in batches, on the user's request. The longer the wait, the more later commits build on a mistake, so the user
verifies at the end of a feature. [verification.md](../verification.md) at the root is mainly a log of verifications: a
line saying up to which commit the code is verified and a table with one row per verification (date, the model id that
verified, the reasoning level it ran at, the commits it checked, notes on how). A commit that is not in it is simply
unverified, and the next verification goes over all of them. A verification runs only when the user asks; it reads the
code around each diff, fixes what it finds, and the commits it makes meanwhile belong to its row ("Verified up to" moves
to the newest of them). A row records that a model reviewed the commits, not that they are correct. Verified history is
never rebased or squashed. The log started before the first commit, so the first verification goes over the whole code.
Who wrote a commit is secondary: an optional table of hash and model id, filled in one commit behind (a commit cannot
contain its own hash). The rules are in `CLAUDE.md`. The model id is not written into commit messages.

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
  to them. Reactions normally need an action, so this needs a per-card `usable_without_action` flag. And since wakes are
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

### Seating, turn order and direction
Three separate things, never one list:
1. **Seating ring** (physical, fixed): predator is to the right, prey to the left. Ousting closes up the ring.
2. **Direction of play** (a flag): **Reversal of Fortunes** (101629, political action): "direction of play is reversed. Prey is still
   to the left, however." It has no rulings. Can be toggled again.
3. **Next turn** = `nextTurn(turnPlayer)`, by default following the direction, but overridable: **Last Stand** (101074): when another
   Methuselah is ousted, the turn ends after the current action, **the ousted player's predator takes the next turn**, and there is no discard phase (the new
   turn starts immediately, so e.g. The Unmasking is not replaced). The minion phase ends (LSJ 20090731).

**ENGINE-CONV-006 (Convention):** what reversal flips. Proposal: only `nextTurn` follows the direction. **"Clockwise" in the rules and in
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
- **No voluntary self-contest:** if an effect would force you to contest your own card, the incoming copy is burned.
- Contest decisions happen in the unlock phase, *after* "start of unlock phase" expiries (Malkavian Dementia ends before unlocking or deciding contests).

**Anarch Convert** (200076, Caitiff, group ANY, capacity 1): "As the convert enters play, you can remove him from the game to make a non-titled vampire you
control Anarch and either gain 1 pool or draw 1 card from your crypt." Rulings:
- The "as enters play" ability **can be used before he enters a contest** with another copy in play, and that is not self-contesting
  (LSJ 20080526, RTR 2018, ANK 2021). About 6 other vampires have the same ruling (also "before, not after").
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

### Replacement draws and committed hidden cards
- **The replacement count depends on how the play resolves.** Concealed Weapon (100392) takes two cards from hand (itself + the weapon). Infernal Pursuit rulings: "If
  canceled as it is played, its effect is not applied and **only one card is drawn as a replacement**". A later cancelled combat card draws an extra
  replacement (ANK 20191211). No card is replaced during the "as played" window (G00058). So the replacement count is computed **after** that window closes, from the
  cards that actually left the hand. A cancelled card's "do not replace until" clause is cancelled too.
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
  The rules don't define a bidding procedure → **ENGINE-CONV-003** (proposed: open ascending bids in impulse order,
  closes when everyone passes in a row, ties go to the earlier bidder). Same driver as polling. Supported by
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
  is its caller's 1 vote. Discarding a political action card for its vote is allowed only if no card called the referendum.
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
  is dodge or combat-ends, or if the aggravated damage is treated as normal. So a dry run of the full pipeline is wrong here.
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

Use it as the first acceptance test for the DSL: if Rötschreck is clean, the primitives are right.

## Milestone 1: two precons (V5 Toreador vs V5 Tremere)
First vertical slice: script exactly the cards in `data/decks/v5-toreador.txt` and `data/decks/v5-tremere.txt` (12 crypt + 77 library each, no shared cards,
62 distinct cards, ~84 rulings) plus the base actions. They complement each other: politics (Kine Resources Contested, Parity Shift, vote modifiers, princes, Toreador Justicar) vs
stealth/intercept bleed (Govern, Bonding, Deflection, Eyes of Argus); combat (Majesty, Resist Earth's Grasp, Theft of Vitae, Apportation, guns/Kevlar); a locked-minion reaction
(Second Tradition) and a wake card (On the Qui Vive); a delayed replacement (Mirror Walk); two-type cards; trifles and locations; Consanguineous Boon (a **political action** with the Boon keyword, never put in play, so no boon relationship; it only tests the keyword); library search
+ equip (Magic of the Smith); 2× crypt copies (no self-contest); simultaneous ousts (Kine Resources Contested). Not covered: cancels as played, out-of-turn masters, combat aborts → next pair.
Playable head to head (each player is the other's predator and prey) or with copies at 4–5 players. Done when: full games run to the end between scripted bots and every ruling
on these 62 cards is a scenario or tagged not-testable. Precon lists come from CSV set codes like `V5:PTo1` (the `P<deck><count>` part).

## Milestones 2–3: user's tournament decks (`scripts/deck_coverage.py`)
- **Milestone 2: "Agaitas Takes a Learjet to the Slaughterhouse" vs "Only Barons"**: 56 new cards beyond Milestone 1, none shared between the two, 119 rulings.
  Adds: Agaitas + Learjet (drawing from prey's library), Enkil Cog (off-turn action), Anarch Convert (as-enters-play vs contest), Archon Investigation (out-of-turn master),
  Bollix (cancel as played), Concealed Weapon (two-card play), Gehenna events with delayed replacement (Nightmares, Unmasking, Restricted Vitae, Torpid Blood…), Carlton
  Van Wyk (diablerie), Constant Revolution (random), wake reactions (Organized Resistance).
- **Milestone 3: "Nephando events V5"** (tournament finalist): only **19 more cards**, but a heavy rules load: Fall of the Camarilla (global sect rewrite), Blood Trade,
  Wormwood, Thirst, Recalled to the Founder, Scourge of the Enochians (event controller passes), Visit from the Capuchin, Direct Intervention, Delaying Tactics.
- **Still uncovered after these:** combat abort (Rötschreck), boons in play, temporary control, the master cancel chain (Sudden Reversal / Wash), Madness Network.

## Expected pain points
- Combat: ranges, maneuvers, presses, additional strikes, dodge vs first strike, prevention timing.
- Referendum vote bookkeeping (titles, ballots, sub-referendums such as prisci, p. 40).
- Mid-action changes: target change, action-type change, swapping the acting minion.
- Out-of-turn effects: out-of-turn master cards, reactions.

## Open questions
Project:
- Online multiplayer vs local play against bots only.
- Strictness: fully enforced, or a JOL-style table with the engine plus a judge.
- Done: the Maven skeleton with `vtes-cards` and `vtes-dsl`, and scripts for every Milestone 1 card. Next: `vtes-engine`
  (state, event pipeline, windows, agent questions) interpreting the IR, and the scenario DSL, then the Milestone 1 kernel.

Rules items waiting for a source or decision:
- ENGINE-CONV-002: what happens when only one part of an "and" group is impossible (e.g. already locked); the origin of the sentence rule (likely LSJ newsgroup era).
- ENGINE-CONV-003: the auction procedure (proposed), supported only indirectly by the Malkavian Time Auction ruling.
- ENGINE-CONV-004: linked-attribute dependency order (Treaty of Laibach), our choice.
- ENGINE-CONV-005: turn player ≠ acting Methuselah during off-turn actions (Madness Network, Enkil Cog, Ankou).
- ENGINE-CONV-006: what Reversal of Fortunes flips (proposed: only `nextTurn`; "clockwise" stays physical). No rulings exist.
- ENGINE-CONV-007: card identity across zones (effects end in the ash heap or removed from game, pause in the uncontrolled region or a contest).
- ENGINE-CONV-008: `for each` is simultaneous (one batch). ENGINE-CONV-009: Enchant Kindred's target is hidden, by analogy with Govern the Unaligned.
- Prey-owned cards in your hand (Agaitas) when the prey is ousted: no ruling → `RulingNeeded`.
- Merging under temporary control: derived from the rulebook, no ruling.
- VEKN handling of forgotten optional effects (e.g. the Edge pool): check the judges' guide.
- Still uncovered by any deck: Rötschreck, boons in play, temporary control, the Sudden Reversal/Wash chain, Madness Network. The user may add more VDB decks.
