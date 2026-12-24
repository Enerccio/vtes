---
label: Vampires and other minions
order: 70
---

# Vampires and other minions

## +1 strength, +1 bleed

<!-- in EQUIPMENT static -->
| The card says | Written |
|---|---|
| +1 strength | `strength(bearer, +1)` |
| +1 bleed | `bleed(bearer, +1)` |
| +1 stealth, +1 intercept | `stealth(bearer, +1) intercept(bearer, +1)` |
| +1 vote | `standing_votes(bearer, +1)` |
| +1 capacity | `capacity(bearer, +1)` |
| +1 hunt | `hunt_bonus(bearer, +1)` |

On the vampire's own card it is `self` in place of `bearer`.

## Disciplines

<!-- in EQUIPMENT static -->
| The card says | Written |
|---|---|
| This vampire gains basic Auspex | `discipline(bearer, [aus])` |
| This vampire gains superior Auspex | `discipline(bearer, [AUS])` |
| This vampire gets +1 level of Auspex | `discipline_level(bearer, [aus])` |

As a condition: `v.has([aus])`, which is true of a vampire with superior Auspex too.

A Discipline card is `master_discipline`, which adds the level and the capacity:

```kotlin
card 1000000 "Quiet Study" {
  traits {
    type: [MASTER]
    text: """Put this card on a vampire. This vampire gets +1 level of Auspex and +1 capacity. Cannot be put on a vampire with superior Auspex."""
  }
  target v: vampire where not v.has([AUS])
  effect { put_on(self, v) }
  static { master_discipline(bearer, [aus]) }
}
```

## Torpor and burning a vampire

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Send a vampire to torpor | `send_to_torpor(v)` |
| Move a vampire from torpor to the ready region | `recover(v)` |
| Burn a vampire | `burn(v)` |
| Commit diablerie on a vampire in torpor | `diablerize(v)` |

## Clan, sect, title

<!-- in ACTION if -->
| The card says | Written |
|---|---|
| a Toreador | `v.clan == Toreador` |
| a Camarilla vampire | `v.sect == Camarilla` |
| an anarch | `v.sect == Anarch` |
| a prince or justicar | `v.title in {prince, justicar}` |
| a titled vampire | `v.titled` |
| an independent vampire | `v.sect == Independent` |
| an ally | `m.is_ally` |
| a mortal | `m.mortal` |

## Becomes, changes sect

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| This vampire becomes Anarch | `set_sect(this, Anarch)` |
| This vampire loses his or her title | `lose_title(this)` |

## Cannot

<!-- in EQUIPMENT static -->
| The card says | Written |
|---|---|
| cannot block | `cannot_block(bearer)` |
| cannot bleed | `cannot_bleed(bearer)` |
| cannot act | `cannot_act(bearer)` |
| cannot vote | `cannot_vote(bearer)` |
| cannot hunt | `cannot_hunt(bearer)` |
| cannot gain blood | `cannot_gain_blood(bearer)` |
| cannot play reaction cards | `cannot_play_reactions(bearer)` |
| cannot strike | `cannot_strike(bearer)` |
| cannot have equipment | `cannot_have_equipment(bearer)` |
