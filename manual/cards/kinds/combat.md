---
label: Combat card
order: 75
---

# Combat card

A combat card is either a strike, or it is played at another step of the round.

## Strikes

```kotlin
card 1000000 "Thrown Glass" {
  traits {
    type: [COMBAT]
    disciplines: [cel]
    text: """[cel] Strike: 1R damage.
[CEL] Strike: 1R damage, with 1 optional maneuver."""
  }
  mode [cel] {
    strike { range ranged effect { damage(opponent, 1) } }
  }
  mode [CEL] {
    strike {
      range ranged
      effect { damage(opponent, 1) }
      ability "optional maneuver" {
        when maneuver
        effect { maneuver() }
      }
    }
  }
}
```

- `opponent` is the other minion.
- `range ranged` is the R in "1R damage": usable at close and at long range. Without a `range` the strike works at close range only.
- An `ability` inside a strike belongs to the strike: whoever uses it has to make that strike.

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Strike: 2 damage | `strike { effect { damage(opponent, 2) } }` |
| Strike: 2R damage | `strike { range ranged effect { damage(opponent, 2) } }` |
| Strike: 1 aggravated damage | `strike { effect { damage(opponent, 1, aggravated: true) } }` |
| Strike: strength +1 damage | `strike { effect { damage(opponent, this.strength + 1) } }` |
| Strike: hand strike at +2 damage | `strike { effect { hand_strike(bonus: 2) } }` |
| Strike: dodge | `strike { effect { dodge() } }` |
| Strike: combat ends | `strike { effect { end_combat() } }` |
| Strike: steal 1 blood | `strike { effect { steal_blood(opponent, this, 1) } }` |
| Strike: 1 damage, with 1 optional press | `strike { effect { damage(opponent, 1) grant_optional_press(this, 1) } }` |
| with first strike | `tags first_strike strike { effect { damage(opponent, 1) } }` |

## The other steps

```kotlin
card 1000000 "Shoulder Through" {
  traits {
    type: [COMBAT]
    text: """Maneuver. Alternatively, press."""
  }
  mode "maneuver" { when maneuver effect { maneuver() } }
  mode "press" { when press effect { press() } }
}
```

| The card says | Written |
|---|---|
| Only usable before range is determined | `when before_range` |
| Maneuver | `when maneuver` and `effect { maneuver() }` |
| Only usable before strikes are chosen | `when before_strikes` |
| Only usable at close range | `… if combat.range == close_range` |
| Prevent 1 damage | `when damage_prevention if damage.target == this` and `effect { prevent(damage, 1) }` |
| Press | `when press` and `effect { press() }` |
| Only usable at the end of a round | `when round_ends` |

```kotlin
card 1000000 "Thick Hide" {
  traits {
    type: [COMBAT]
    disciplines: [for]
    text: """[for] Prevent 1 damage.
[FOR] Prevent 2 damage from the opponent's strike."""
  }
  mode [for] {
    when damage_prevention if damage.target == this
    effect { prevent(damage, 1) }
  }
  mode [FOR] {
    when damage_prevention if damage.target == this and damage.from_strike
    effect { prevent(damage, 2) }
  }
}
```

Something that holds for the round or the combat goes into `lasting round { … }` or `lasting combat { … }`:

```kotlin
card 1000000 "Swollen Fists" {
  traits {
    type: [COMBAT]
    blood_cost: 1
    disciplines: [pot]
    text: """Only usable before range is determined.
[pot] This vampire gets +1 strength this round.
[POT] This vampire gets +1 strength this combat."""
  }
  when before_range
  mode [pot] { effect { lasting round { strength(this, +1) } } }
  mode [POT] { effect { lasting combat { strength(this, +1) } } }
}
```
