---
label: Action modifier
order: 85
---

# Action modifier

It is played during an action of your own, by the acting minion. That needs no line of its own.

```kotlin
card 1000000 "Step Into Shade" {
  traits {
    type: [ACTION MODIFIER]
    disciplines: [obf]
    text: """[obf] +1 stealth.
[OBF] +2 stealth."""
  }
  mode [obf] { effect { stealth(+1) } }
  mode [OBF] { effect { stealth(+2) } }
}
```

`stealth(+1)` and `bleed(+1)` without a minion are for the acting minion and the action under way.

## Only during a bleed

```kotlin
card 1000000 "Honeyed Words" {
  traits {
    type: [ACTION MODIFIER]
    blood_cost: 1
    disciplines: [dom]
    text: """Only usable during a bleed action.
[dom] +1 bleed (limited).
[DOM] +2 bleed (limited)."""
  }
  tags limited
  when during_action if action.kind == bleed
  mode [dom] { effect { bleed(+1) } }
  mode [DOM] { effect { bleed(+2) } }
}
```

## At another time of the action

| The card says | Written |
|---|---|
| Only usable as the action is announced | `when action_announced` |
| Only usable if a minion attempts to block | `when block_attempted if action.acting == this` |
| Only usable if this minion is blocked, before block resolution | `when blocked_before_resolution if action.acting == this` |
| Only usable after blocks are declined | `when blocks_declined if action.acting == this` |
| Only usable after a successful action | `when after_resolution if action.acting == this and action.successful` |
| Only usable during a referendum | `when polling` |

```kotlin
card 1000000 "Not Tonight" {
  traits {
    type: [ACTION MODIFIER]
    blood_cost: 1
    disciplines: [obf]
    text: """[obf] +1 stealth.
[OBF] Only usable if a minion attempts to block. That attempt fails, and the minion cannot attempt to block this action again."""
  }
  mode [obf] { effect { stealth(+1) } }
  mode [OBF] {
    when block_attempted if action.acting == this
    effect {
      together {
        block_fails()
        cannot_block(blocker)
      }
    }
  }
}
```

`tags limited` belongs to "(limited)" in the text: only one such bleed modifier can be used in an action (rulebook p. 20).
