---
label: Ally
order: 60
---

# Ally

Life, strength and bleed are in the form. The game knows how to recruit it, and that it can bleed, block and fight. The script holds only what else it can do, and the ally itself is `self`.

```kotlin
card 1000000 "Night Porter" {
  traits {
    type: [ALLY]
    pool_cost: 2
    life: 2
    strength: 1
    bleed: 1
    text: """Mortal with 2 life. 1 strength, 1 bleed.
This ally gets +1 intercept while unlocked."""
  }
  static if not self.locked { intercept(self, +1) }
}
```

## With a strike, an action and a choice

```kotlin
card 1000000 "Dockside Crew" {
  traits {
    type: [ALLY]
    pool_cost: 3
    life: 3
    strength: 1
    bleed: 0
    text: """Unique mortal with 3 life. 1 strength, 0 bleed.
The crew can strike: 1R damage. They can enter combat with a minion as a (D) action. During your unlock phase, you can burn 1 life from the crew to gain 1 pool."""
  }
  tags unique
  strike "1R damage" {
    range ranged
    effect { damage(opponent, 1) }
  }
  ability "enter combat" {
    act other directed
    requires this == self
    target m: minion where m.ready and m.controller != you
    effect { enter_combat(self, m) }
  }
  ability "pool" {
    when unlock_phase(you)
    limit 1 per turn
    cost { burn_blood(self, 1) }
    effect { gain_pool(you, 1) }
  }
}
```

- An ability with `act` can be used by any minion, so `requires this == self` keeps it for the ally itself.
- The life of an ally is counted as `blood` in a script: `self.blood`, `burn_blood(self, 1)`.
