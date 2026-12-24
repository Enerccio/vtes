---
label: How a script is built
order: 95
---

# How a script is built

A script is a list of parts in the braces of `card`. Most cards need three or four of them.

| Part | For | More |
|---|---|---|
| `traits { … }` | what is printed: type, text, costs, Disciplines | [below](#traits) |
| `tags unique, location` | what the card is, in the words of the rules | [Tags](../reference/tags.md) |
| `mode [obf] { … }` | a way to play it: one for each icon in the text | [below](#modes) |
| `requires …` | what has to be true of whoever plays it | [Moments and conditions](moments.md#requirements) |
| `when …` | the time at which it can be played | [Moments and conditions](moments.md) |
| `act …` | playing it is an action | [Actions](kinds/action.md) |
| `target …` | what the player chooses as it is played | [Targets and choices](choices.md) |
| `cost { … }` | what is paid beyond the printed cost | [Costs](costs.md) |
| `limit 1 per turn` | how often | [What stays and what lasts](lasting.md#how-often) |
| `effect { … }` | what happens | [below](#effects) |
| `static { … }` | what is so all the time while the card is in play | [What stays and what lasts](lasting.md) |
| `on …` | what happens by itself after something else | [What stays and what lasts](lasting.md#triggers) |
| `ability "name" { … }` | what can be used again and again while it is in play | [What stays and what lasts](lasting.md#abilities) |
| `strike "name" { … }` | a strike | [Combat cards](kinds/combat.md) |
| `terms { … }`, `passes { … }` | a referendum | [Political actions](kinds/political-action.md) |
| `replace until …` | "Do not replace until" | [Wordings of cards and hand](wordings/cards.md) |

The order of the parts doesn't matter, nor do line breaks and spaces. What stands behind `//` is a note for yourself.

## Who is who

These names are always there:

| Name | Who |
|---|---|
| `you` | the player who plays the card, or controls it once it is in play |
| `self` | the card itself |
| `this` | the minion that plays the card or uses the ability. A master card has none: no minion plays it. |
| `bearer` | the minion that the card is on |
| `X` | the X that was paid, on a card with an X in its cost |

Others are there only while there is something to call by the name: `action` during an action, `opponent` and `combat` in a combat, `blocker` when somebody blocks, `referendum` during one. Each
[moment](../reference/moments.md) lists what it knows.

What belongs to one of them stands behind a dot: `this.blood`, `you.prey`, `action.acting`, `self.controller`. It can go on: `bearer.controller.pool`. All of them are in
[What things have](../reference/things/index.md).

## Traits

The form writes them. In the script they look like this:

```kotlin
card 1000000 "Night Lesson" {
  traits {
    type: [ACTION MODIFIER] [REACTION]
    blood_cost: 1
    clan: Tremere, Tremere_antitribu
    disciplines: [aus]
    text: """[aus] [ACTION MODIFIER] +1 stealth.
[aus] [REACTION] +1 intercept."""
  }
  mode [aus] [ACTION MODIFIER] { effect { stealth(+1) } }
  mode [aus] [REACTION] { effect { intercept(+1) } }
}
```

- The text stands between `"""` and `"""`, with its line breaks.
- A name of two words has a line between them: `Tremere_antitribu`.
- Several types or Disciplines side by side, `[aus] [dom]`, are all needed. With a comma, `[aus], [dom]`, one of them is enough.
- A cost is a number or `X`.

## Modes

A line of the text that begins with an icon is one way to play the card, a `mode`. The icon is written as three letters in brackets: small letters for the basic level, `[obf]`, capitals for the superior one, `[OBF]`.

```kotlin
card 1000000 "Step Into Shade" {
  traits {
    type: [ACTION MODIFIER]
    disciplines: [obf]
    text: """Only usable during a bleed action.
[obf] +1 stealth.
[OBF] As above, and +1 bleed."""
  }
  when during_action if action.kind == bleed
  mode [obf] { effect { stealth(+1) } }
  mode [OBF] {
    effect {
      stealth(+1)
      bleed(+1)
    }
  }
}
```

- Every icon in the text needs its mode, and every mode its icon.
- What stands outside the modes holds for all of them: here, the `when`.
- "As above" is written out. Nothing is taken over from one mode to the next.
- Two ways without an icon ("Maneuver. Alternatively, press.") are two modes with names: `mode "maneuver"` and `mode "press"`.
- The player chooses one of the modes that the minion can use. With `tags combine_modes` several of them can be used together.

## A draft effect

Some cards have a second text for limited play, where decks are built from the cards of a few boosters. It goes into a `draft` block with a text of its own. It can be used only in a game with **Draft effects** switched on (on the play page, in the setup); in any other game the card is as if the block weren't there.

```kotlin
card 1000000 "Step Aside" {
  traits {
    type: [COMBAT]
    disciplines: [cel]
    text: """[cel] Maneuver.
[CEL] Strike: dodge."""
  }
  mode [cel] {
    when maneuver
    effect { maneuver() }
  }
  mode [CEL] { strike { effect { dodge() } } }
  draft {
    text: """[aus] As [CEL] above.
[dom] As [cel] above, but do not replace until after combat."""
    mode [aus] as [CEL]
    mode [dom] as [cel] { replace until combat_ends }
  }
}
```

- `mode [aus] as [CEL]` is the mode `[CEL]` for a vampire with `[aus]`. Nothing has to be written twice.
- `as above` repeats the only mode of a card without modes: `mode as above` for anyone, `mode [Tremere] as above` for a clan.
- What stands in the braces takes the place of the same thing in the mode: another `requires`, `when`, `effect`, `replace until`, an ability of the same name. Another cost or life is written `traits { pool_cost: 1 }`.
- `mode [aus] { … }` without `as` is an effect of its own. It has the card's cost, and nothing else of the card.
- An empty `draft { }` lets anyone play a master card, whatever clan or title it asks for.

The form keeps the block as it is.

## Effects

What stands in an `effect` happens in order, one line after the other. The words are calls: the word, and in brackets what it is about.

<!-- in COMBAT effect -->
```kotlin
gain_pool(you, 1)
damage(opponent, 2, aggravated: true)
```

Give the parts in the order that the [reference](../reference/index.md) shows. One that can be left out is given by its name, with a colon.

| In an effect | For |
|---|---|
| `if … { … } else { … }` | something happens only if it is so |
| `may { … }` | the player can choose not to |
| `either { … } or { … }` | the player chooses one |
| `choose v: vampire where … { … }` | a choice while the card resolves |
| `for each v: vampire where … { … }` | for all that fit, at the same time |
| `together { … }` | things that the text joins with "and": they are one |
| `lasting turn { … }` | something that is so for a while |
| `let n = this.blood` | a name for a value, as it is now |

## Numbers and conditions

You can calculate with `+`, `-`, `*` and `/`, compare with `==` (the same), `!=` (not the same), `<`, `<=`, `>`, `>=`, and join conditions with `and`, `or`, `not`. More in
[Moments and conditions](moments.md#conditions).
