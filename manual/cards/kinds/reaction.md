---
label: Reaction
order: 80
---

# Reaction

It is played by an unlocked minion during somebody else's action. That needs no line of its own.

```kotlin
card 1000000 "Sudden Noise" {
  traits {
    type: [REACTION]
    text: """Only usable by a vampire with capacity 4 or more.
+1 intercept."""
  }
  requires this.is_vampire and this.capacity >= 4
  effect { intercept(+1) }
}
```

## Against a bleed

```kotlin
card 1000000 "Not at Home" {
  traits {
    type: [REACTION]
    blood_cost: 1
    disciplines: [aus]
    text: """Only usable if a minion is bleeding you, after blocks are declined.
[aus] Reduce the bleed by 1.
[AUS] Reduce the bleed by 2."""
  }
  when blocks_declined if action.kind == bleed and action.target == you
  mode [aus] { effect { bleed(-1) } }
  mode [AUS] { effect { bleed(-2) } }
}
```

`action.target == you` is "is bleeding you". For any bleed, leave it out.

To send the bleed to somebody else, `change_target`:

```kotlin
card 1000000 "Wrong Address" {
  traits {
    type: [REACTION]
    blood_cost: 1
    disciplines: [dom]
    text: """Only usable if a minion is bleeding you, after blocks are declined.
[dom] Lock this reacting vampire. Change the target of the bleed to another Methuselah other than the acting minion's controller."""
  }
  when blocks_declined if action.kind == bleed and action.target == you
  target p: methuselah where p != you and p != action.acting.controller
  mode [dom] {
    effect {
      lock(this)
      change_target(action, p)
    }
  }
}
```

## By a locked minion

A locked minion can't play reactions. The tag `wake` marks a card that it can, and `wake(this)` lets it react and block until the action ends.

```kotlin
card 1000000 "One Eye Open" {
  traits {
    type: [REACTION]
    text: """Only usable by a locked vampire. Do not replace until your next unlock phase.
This vampire wakes."""
  }
  tags wake
  requires this.is_vampire and this.locked
  replace until unlock_phase(you)
  effect { wake(this) }
}
```

`unlock(this)` is something else: the minion is unlocked afterwards and stays so.
