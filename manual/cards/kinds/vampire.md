---
label: Vampire
order: 45
---

# Vampire

Clan, capacity, Disciplines, sect, title and group are in the form. A vampire with no text of its own needs no more. The vampire itself is `self` in the script.

```kotlin
card 1000000 "Ilse of the Towers" {
  traits {
    type: [VAMPIRE]
    clan: Toreador
    capacity: 6
    disciplines: [cel] [AUS] [PRE]
    sect: Camarilla
    group: 6
    text: """Camarilla: +1 bleed. When this vampire successfully bleeds, she gains 1 blood."""
  }
  static { bleed(self, +1) }
  on successful_bleed if action.acting == self { gain_blood(self, 1) }
}
```

- The text of a vampire begins with the sect and the title: "Camarilla Prince of Prague:". Both are in the form too, and the game reads them there.
- "+1 bleed", "+1 stealth", "+1 strength" and "+1 intercept" that the vampire always has are a `static`.

## What a vampire can do

```kotlin
card 1000000 "Bastian Rook" {
  traits {
    type: [VAMPIRE]
    clan: Brujah
    capacity: 7
    disciplines: [for] [CEL] [POT]
    sect: Camarilla
    title: primogen
    group: 6
    text: """Camarilla primogen: Once each action, Bastian can burn 1 blood to get +1 intercept. He can enter combat with a minion as a +1 stealth (D) action. In combat, he can prevent 1 damage each round. Cards that require Potence cost him 1 less blood."""
  }
  ability "intercept" {
    when during_action
    limit 1 per action
    cost { burn_blood(self, 1) }
    effect { intercept(self, +1) }
  }
  ability "enter combat" {
    act other directed { stealth(+1) }
    requires this == self
    target m: minion where m.ready and m.controller != you
    effect { enter_combat(self, m) }
  }
  ability "prevent" {
    when damage_prevention if damage.target == self
    limit 1 per round
    effect { prevent(damage, 1) }
  }
  static { blood_cost_change(self, -1, discipline: [pot]) }
}
```

An ability with `act` can be used by other minions too, so `requires this == self` keeps it for this vampire.

## Advanced vampires

*Advanced* in the form. The base vampire's text and what "[MERGED]" adds are written as for a real advanced card; the simplest is to open one with *Find a card* and copy it.
