# Writing a deck plan (prompt template)

A deck plan is how a deck is meant to be played, written once and read by the rule bot and the search bot, so
their games follow it with no LLM call (docs/design.md, Bots → Deck plans). A person can write one by hand; to have an
LLM draft it, give it the prompt below with the deck list and the text of every card in it. Save the answer as
`data/decks/plans/<deck file name without .txt>.yaml`, then run `mvn test -pl vtes-bots -am -Dtest=DeckPlanTest`:
the loader checks every name against the deck and reports every mistake, and the plan is kept only if the
tournament harness says it helps (`-Dtournament=rules/plan:rules` against `-Dtournament=rules:rules`, with
`-Dtournament.deck=<deck file>`, 1000 games each).

---

You are writing a strategy file for a bot that plays the Vampire: The Eternal Struggle deck below. The bot already plays
sensibly by rules of thumb (it bleeds, hunts when low, blocks bleeds at it, plays the modifiers and reactions it is
offered, influences while pool lasts). The plan only tells it what this deck does differently. Keep it short: every
part you add must make the deck play better, and anything you are unsure of is better left out.

Answer with one YAML document and nothing else. Names must be written exactly as in the card texts below (quote any
name with a colon or comma: `"Praxis Seizure: Berlin"`, `"Slaughterhouse, The"`). The parts, all optional except
`deck`:

```yaml
deck: <the deck's name>
notes: >
  How the deck wins, in a few sentences (for people; the bot doesn't read it).
groups:                # names for sets of cards, usable wherever a card is named
  <group>: ["<card>", "<card>"]
vampires:              # roles: combo (a combo piece: never blocks, gets transfers first), acts (its actions first),
  <vampire>: [acts]    # blocker (stays back to block), support (takes no action but hunting, never blocks)
priorities:            # the bot's numbers, by phase (the defaults are in RuleBot.Params.DEFAULT)
  influence: {reserve: 8, maxMinions: 3, cryptMargin: 9}     # pool kept, minions before transfers stop, crypt draws
  minion: {huntLow: 2, bleed: 70, actionCard: 74, equip: 29, political: 37, diablerise: 68}
  master: {master: 43}
  discard: {discardDead: 15}
  responses: {blockBleed: 87, blockPolitical: 40, blockTorpor: -1, modifier: 23}
cards:                 # the score for playing a card outside a combo step (-1: never; a bleed scores about 70)
  <card>: 20
reserve:               # copies held in hand for a combo: not played outside one of its steps while the hand has
  <card or group>: 1   # no more than this many, and never discarded
targeting:
  methuselah: prey     # prey, weakest (least pool) or strongest (most pool), for cards that choose a Methuselah
combos:
  - name: <name>
    by: <vampire or role> # the minion that plays the steps
    when: [<condition>]   # conditions for every step
    steps:                # each step: play this card when its conditions hold; a step beats every other option
      - card: <card or group>
        when: [<condition>, ...]
        x: blood-2        # for a cost of X: a number, or the vampire's blood less a number
        mode: inferior    # optional: the Discipline level to play it at (superior by default)
```

Conditions are about the vampire that plays the step: `has <card>` (the card is on it), `hand <card>` (in your hand),
`locked`, `unlocked`, `acting` (it is the acting minion of the current action), `blood >= N`, `capacity >= N`, and
about you: `pool >= N`, `prey_pool <= N` (with `>=`, `<=`, `=`, `>`, `<`). Each may start with `not`. A combo is a
set of steps whose conditions say when each comes: write them so that only the right step holds at each moment (for
example, a card that should come only once the title is in place says `has <title card>`). Add steps that dig for a
missing piece (a draw card, `when: [not hand <piece>]`) if the deck has them.

The deck list:

<deck list>

The cards' texts:

<card name>: <card text>
...
