---
label: Location
order: 95
---

# Location

A location stays in play. Its tags say so; `effect` and `put_in_play` aren't needed.

```kotlin
card 1000000 "The Quiet Club" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Unique location.
Lock this card during your unlock phase to give a ready vampire you control 1 blood."""
  }
  tags unique, location
  ability "blood" {
    when unlock_phase(you)
    target v: vampire where v.ready and v.controller == you
    cost { lock(self) }
    effect { gain_blood(v, 1) }
  }
}
```

## One that does something all the time

```kotlin
card 1000000 "Long Table" {
  traits {
    type: [MASTER]
    pool_cost: 2
    text: """Unique location.
You get +1 hand size. While you have the Edge, your ready vampires get +1 stealth when bleeding."""
  }
  tags unique, location
  static { hand_size(you, +1) }
  ability "stealth" {
    when during_action if action.kind == bleed and action.acting.controller == you and you.has_edge
    limit 1 per action
    effect { stealth(action.acting, +1) }
  }
}
```

## One that others can steal

The action to steal it is an ability of the location. `this` is the minion that takes the action, `self` the location.

```kotlin
card 1000000 "Contested Pier" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Unique location.
Lock this card during your master phase to gain 1 pool. Any minion can steal this location as a (D) action."""
  }
  tags unique, location
  ability "pool" {
    when master_phase(you)
    cost { lock(self) }
    effect { gain_pool(you, 1) }
  }
  ability "steal" {
    act other directed
    requires this.controller != self.controller
    effect { take_control(self, this.controller) }
  }
}
```

- `act other directed`: it is a (D) action, and the controller of the location is the one it is directed at.
- `requires this.controller != self.controller`: without it you could steal your own.
- `take_control(self, this.controller)`: the player of the acting minion controls it from now on, and `you` in this script is that player.
- "Any **vampire** can steal": `requires this.is_vampire and this.controller != self.controller`.
- "as a +1 stealth (D) action": `act other directed { stealth(+1) }`.
- "Any minion can **burn** this location as a (D) action": `act burn directed`, and `effect { burn(self) }`.

## A hunting ground

```kotlin
card 1000000 "Harbour Lights" {
  traits {
    type: [MASTER]
    pool_cost: 2
    clan: Toreador
    text: """Unique location. Hunting ground.
During your unlock phase, a ready vampire you control can gain 1 blood. A vampire can gain blood from only one hunting ground each turn."""
  }
  tags unique, location, hunting_ground
  ability "blood" {
    when unlock_phase(you)
    target v: vampire where v.ready and v.controller == you
    limit 1 per turn
    limit 1 per turn per minion shared hunting_ground
    effect { gain_blood(v, 1) }
  }
}
```
