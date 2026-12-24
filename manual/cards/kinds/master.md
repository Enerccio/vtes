---
label: Master
order: 100
---

# Master

A master card is played by a player, not by a minion: there is a `you` and no `this`. It is played in your master phase; you needn't write that.

```kotlin
card 1000000 "Old Money" {
  traits {
    type: [MASTER]
    text: """Gain 2 pool."""
  }
  effect { gain_pool(you, 2) }
}
```

## On a minion

```kotlin
card 1000000 "Quiet Patron" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Put this card on a ready vampire you control. This vampire gets +1 bleed. A minion can burn this card as a (D) action."""
  }
  target v: vampire where v.ready and v.controller == you
  effect { put_on(self, v) }
  static { bleed(bearer, +1) }
  ability "burn" {
    act burn directed
    requires this.controller != self.controller
    effect { burn(self) }
  }
}
```

- `put_on(self, v)` puts it on the vampire, who is `bearer` from then on.
- The ability with `act` is an action that any minion can take, so `requires` says whose. `this` is that minion.

## Keywords

| The card says | Written |
|---|---|
| Unique | `tags unique` |
| Trifle | `tags trifle` |
| Out-of-turn | `tags out_of_turn`, and a `when` |
| Discipline cards ("+1 capacity and a level of …") | see [Wordings of vampires](../wordings/minions.md) |

An out-of-turn master is played at a moment of somebody else's turn. This one cancels a card:

```kotlin
card 1000000 "Second Thoughts" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Out-of-turn.
Cancel a master card as it is played by another Methuselah."""
  }
  tags out_of_turn
  when as_played if played.card_type == Master and played.controller != you
  effect { cancel(played) }
}
```
