---
label: Equipment
order: 70
---

# Equipment

The game knows how a minion equips. The script says what the minion with it gets: `bearer`.

```kotlin
card 1000000 "Borrowed Coat" {
  traits {
    type: [EQUIPMENT]
    pool_cost: 1
    text: """The bearer can get +1 stealth when bleeding, once each action."""
  }
  ability "stealth" {
    when during_action if action.acting == bearer and action.kind == bleed
    limit 1 per action
    effect { stealth(bearer, +1) }
  }
}
```

## A weapon

```kotlin
card 1000000 "Pocket Revolver" {
  traits {
    type: [EQUIPMENT]
    pool_cost: 1
    text: """Weapon: gun.
Strike: 1R damage, with 1 optional maneuver each combat."""
  }
  tags weapon, gun
  strike "1R damage" {
    range ranged
    effect { damage(opponent, 1) }
    ability "optional maneuver" {
      when maneuver
      limit 1 per combat
      effect { maneuver() }
    }
  }
}
```

A melee weapon has `tags weapon, melee`, and "Strike: strength +1 damage" is `damage(opponent, bearer.strength + 1)`.

## Restrictions and burning

"Requires …" for the minion that equips is `requires`, as on any card. "Burn this card to …" is a cost:

<!-- part -->
```kotlin
card 1000000 "Padded Vest" {
  traits {
    type: [EQUIPMENT]
    pool_cost: 1
    text: """The bearer can prevent 1 damage each combat. Burn this equipment to prevent all damage from a strike."""
  }
  ability "prevent 1" {
    when damage_prevention if damage.target == bearer
    limit 1 per combat
    effect { prevent(damage, 1) }
  }
  ability "prevent all" {
    when damage_prevention if damage.target == bearer and damage.from_strike
    cost { burn(self) }
    effect { prevent(damage, damage.amount) }
  }
}
```

The test table doesn't get to see an ability like these two: watch a game for it.
