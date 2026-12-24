---
label: Messages
order: 45
---

# Messages

A message under the script says what is wrong, and a click on it goes to the place. **Begin with the first one**: the others often go away with it. In what follows, the script is wrong on purpose, and the message below it is what the app says.

## A word that doesn't exist

<!-- wrong in MASTER effect -->
```kotlin
gain_poll(you, 1)
```

```text
unknown primitive 'gain_poll': did you mean 'gain_pool'?
```

A slip, or a word that the language has under another name. Look in the [wordings](wordings/index.md) or ask *Help*.

## A bracket is missing

<!-- wrong -->
```kotlin
card 1000000 "Old Money" {
  traits {
    type: [MASTER]
    text: """Gain 2 pool."""
  }
  effect { gain_pool(you, 2)
}
```

```text
syntax: the script ends too early
```

Count the braces: each `{` needs its `}`. Put the caret beside one, and the editor marks the other.

<!-- wrong in MASTER effect -->
```kotlin
if you.has_edge gain_pool(you, 1)
```

```text
syntax: '{' is missing before 'gain_pool'
```

After `if …`, `may`, `else`, `lasting turn` comes a block in braces, for a single line too.

## One equals sign

<!-- wrong in MASTER -->
```kotlin
target v: vampire where v.controller = you
effect { lock(v) }
```

```text
syntax: '=' does not belong here
```

"Is the same" is `==`.

## Something without its owner

<!-- wrong in MASTER -->
```kotlin
target v: vampire where ready
effect { lock(v) }
```

```text
'ready' alone says nothing: it belongs to something, as in this.ready
```

Here it is `v.ready`.

## A moment as a condition

<!-- wrong in MASTER -->
```kotlin
tags location
ability "pool" {
  when any_time if master_phase(you)
  limit 1 per turn
  effect { gain_pool(you, 1) }
}
```

```text
'master_phase' is a moment, for 'when' and 'on'. Whether it is that phase is asked with in_phase("master", you)
```

Either `when master_phase(you)`, or `if in_phase("master", you)`: [Moments and conditions](moments.md#phases-as-conditions).

## When and on

<!-- wrong in MASTER -->
```kotlin
tags location
ability "pool" {
  when successful_bleed
  effect { gain_pool(you, 1) }
}
```

```text
'successful_bleed' is an event, not a window: use it with 'on'
```

An event is something that happens; nobody chooses it, so it is `on successful_bleed { … }` without an `ability`. A window is a time in which a player can do something: `when`. The [moments](../reference/moments.md) say which is which.

## Only while a card is in play

<!-- wrong in ACTION effect -->
```kotlin
no_action_lock(this, kind: recruit)
```

```text
'no_action_lock' holds as long as a card is in play, not for a time: write static { no_action_lock(…) } on the card itself, outside of its effect
```

Some of what makes something different works only in a `static`, a little of it only in an effect. The [reference](../reference/index.md) says so where it is the case.

## Quotes

<!-- wrong in ACTION MODIFIER -->
```kotlin
when during_action if action.kind == "bleed"
effect { bleed(+1) }
```

```text
'==': action_kind cannot be compared with string: write bleed, without quotes
```

Names that the language knows have no quotes: clans, sects, titles, card types, kinds of action and minion. Names of phases, cities, cards and counters have them: `in_phase("master", you)`.

## No this on a master card

<!-- wrong in MASTER effect -->
```kotlin
lock(this)
```

```text
unknown name 'this': did you mean 'actions_this_turn(…)'?
```

`this` is the minion that plays the card, and no minion plays a master. Let the player choose one: `target m: minion where m.controller == you`.

## The wrong kind of thing

<!-- wrong in MASTER effect -->
```kotlin
lock(you)
```

```text
lock card: expected card, found methuselah
```

The word, then the part of it, then what was asked for and what stands there. `lock` takes a card.

<!-- wrong in MASTER effect -->
```kotlin
gain_pool(1)
```

```text
gain_pool: missing 'amount'; (player: methuselah, amount: int)
```

Something is missing in the brackets. The message shows all that goes in: here, who gains the pool.

## An effect where something lasting is asked for

<!-- wrong in MASTER -->
```kotlin
tags location
static { gain_pool(you, 1) }
```

```text
'gain_pool' is a one-shot effect; only modifiers are allowed here
```

When should it happen? Then it is `on unlock_phase(you) { … }` or an `ability`.

## The text and the script say different things

<!-- wrong -->
```kotlin
card 1000000 "Step Into Shade" {
  traits {
    type: [ACTION MODIFIER]
    disciplines: [obf]
    text: """[obf] +1 stealth.
[OBF] +2 stealth."""
  }
  mode [obf] { effect { stealth(+1) } }
}
```

```text
modes [[obf]] do not match the card text's markers [[OBF], [obf]]
```

The text has an icon without a mode, here `[OBF]`.

| It says | Do |
|---|---|
| "the script has no rules, but the card text has" | Write what the card does. Until then the card does nothing. |
| "a mode with no marker needs an 'Alternatively' in the card text" | Two ways without an icon are told apart by that word in the text: "Maneuver. Alternatively, press." |
| "add tag …" | [The first line](text.md#the-first-line) |
| "the card text delays replacement" | Add `replace until …`: [Do not replace until](wordings/cards.md#do-not-replace-until) |
| "needs a limit … or a lock cost" | "During your … phase, you can" is once in that phase: add `limit 1 per turn`. |
| "the card's disciplines trait does not include" | Set the Discipline in the form too. |
| "is no icon, and stands on the card as it is" | A slip in the brackets of an icon in the text. |

## An action that isn't one

<!-- wrong -->
```kotlin
card 1000000 "Payday" {
  traits {
    type: [ACTION]
    text: """Gain 1 pool."""
  }
  effect { gain_pool(you, 1) }
}
```

```text
an action card with no act, never offered: "Gain 1 pool."
```

An action card needs its `act`: here, `act other undirected`.

## Stealth on a political action

<!-- wrong in POLITICAL ACTION -->
```kotlin
act political undirected { stealth(+1) }
passes { gain_pool(you, 1) }
```

```text
a political action has +1 stealth by default (Rulebook p. 22): stealth(+1) in its act would make it +2
```

Leave the whole `act` out.

## The card's number

<!-- wrong -->
```kotlin
card 1000005 "Old Money" {
  traits {
    type: [MASTER]
    text: """Gain 2 pool."""
  }
  effect { gain_pool(you, 2) }
}
```

```text
the card's number is 1000000, not 1000005
```

Each card has the number that the app gave it, and decks find it by that. After copying a whole script from elsewhere, put your own number back; the message names it.
