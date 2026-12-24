---
label: Retainer
order: 65
---

# Retainer

The game knows how a minion employs. Its life is in the form, or in the text as "Animal with 1 life". `bearer` is the employer.

```kotlin
card 1000000 "Watchful Crow" {
  traits {
    type: [RETAINER]
    blood_cost: 1
    text: """Animal with 1 life.
The employer gets +1 intercept."""
  }
  static { intercept(bearer, +1) }
}
```

More life at the superior level is `starting_life`:

```kotlin
card 1000000 "Yard Dog" {
  traits {
    type: [RETAINER]
    blood_cost: 1
    disciplines: [ani]
    text: """Animal with 1 life.
[ani] During the strike resolution step of each round at close range, the dog inflicts 1 damage on the opposing minion.
[ANI] As above, but the dog has 2 life."""
  }
  mode [ani] {
    static { damage_at_strike_resolution(bearer, 1, close_only: true) }
  }
  mode [ANI] {
    static {
      starting_life(self, 2)
      damage_at_strike_resolution(bearer, 1, close_only: true)
    }
  }
}
```
