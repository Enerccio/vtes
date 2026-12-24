---
label: Action
order: 90
---

# Action

Playing an action card is an action of the minion that plays it: `act`, the kind, and whether it is directed. Behind that, in braces, what the action has from the start.

```kotlin
card 1000000 "Quiet Evening" {
  traits {
    type: [ACTION]
    text: """+1 stealth action.
A ready vampire you control gains 2 blood."""
  }
  act other undirected { stealth(+1) }
  target v: vampire where v.ready and v.controller == you
  effect { gain_blood(v, 2) }
}
```

| Written | For |
|---|---|
| `act bleed directed` | a bleed. Without an `at` it is a bleed of your prey. |
| `act hunt undirected` | a hunt |
| `act other directed` | any other (D) action |
| `act other undirected` | any other action |
| `act equip …`, `act employ …`, `act recruit …` | an action to equip, employ, recruit |

`directed` when the text has (D), `undirected` when it hasn't. The game finds out by itself whom it is directed at: the controller of what the action is aimed at. When it is aimed at a player, name him or her with `at`:

```kotlin
card 1000000 "Unwelcome News" {
  traits {
    type: [ACTION]
    blood_cost: 1
    text: """(D) A Methuselah of your choice burns 2 pool."""
  }
  act other directed at p: methuselah where p != you
  effect { burn_pool(p, 2) }
}
```

The `effect` happens when the action is successful. A bleed needs none: burning the pool is the bleed itself. An `effect` with a bleed comes on top.

## Bleeds

```kotlin
card 1000000 "Social Climb" {
  traits {
    type: [ACTION]
    disciplines: [pre]
    text: """[pre] (D) Bleed with +1 bleed.
[PRE] (D) Bleed with +2 bleed. If the bleed is successful, this vampire gains 1 blood."""
  }
  mode [pre] { act bleed directed { bleed(+1) } }
  mode [PRE] {
    act bleed directed { bleed(+2) }
    on successful_bleed if action.acting == this { gain_blood(this, 1) }
  }
}
```

## Entering combat

```kotlin
card 1000000 "Called Out" {
  traits {
    type: [ACTION]
    text: """(D) Enter combat with a ready minion controlled by another Methuselah. This minion gets +1 strength in that combat."""
  }
  act other directed
  target m: minion where m.ready and m.controller != you
  effect {
    lasting combat { strength(this, +1) }
    enter_combat(this, m)
  }
}
```

An action can stay in play, on somebody or by itself: [What stays and what lasts](../lasting.md#which-cards-stay-in-play).
