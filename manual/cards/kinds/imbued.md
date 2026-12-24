---
label: Imbued, powers and convictions
order: 40
---

# Imbued, powers and convictions

These can be made too. An imbued is written like a vampire: `self`, `static`, `ability`, `on`. `capacity` is its life, and its virtues stand where a vampire has Disciplines.

```kotlin
card 1000000 "Marta Quill" {
  traits {
    type: [IMBUED]
    clan: Defender
    capacity: 3
    disciplines: [def]
    group: 4
    text: """When Marta is in combat with a monster, she gets +1 strength."""
  }
  static during combat if combat.involves(self) and combat.opponent_of(self).monster { strength(self, +1) }
}
```

A power stays on the imbued, who is `bearer`; so does a conviction. "Burn to …" on a conviction is a cost, `burn(self)`.

```kotlin
card 1000000 "A Closer Look" {
  traits {
    type: [POWER]
    disciplines: [vis]
    text: """[REACTION] +1 intercept. Only usable when a monster is acting."""
  }
  ability "intercept" {
    when during_action if action.acting.monster
    cost { lock(self) }
    effect { intercept(bearer, +1) }
  }
}
```

<!-- in CONVICTION -->
```kotlin
ability "prevent" {
  when damage_prevention if damage.target == bearer
  cost { burn(self) }
  effect { prevent(damage, 1) }
}
```

"[1 CONVICTION]" in a text is `burn_conviction(bearer, 1)` in the `cost`.

The [test table](../testing.md) sees less of these cards than of others: when it can't play a conviction, that says little. Look at an official card that does something similar, and watch a game.
