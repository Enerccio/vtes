---
label: "And, or, but, may"
order: 60
---

# And, or, but, may

The small words between the sentences.

## As above, but

Nothing is taken over from one mode to the other, so "As above" is written out again in the superior mode.

<!-- in ACTION MODIFIER -->
```kotlin
mode [pre] { effect { stealth(+1) } }
mode [PRE] {
  effect {
    stealth(+1)
    bleed(+1)
  }
}
```

What both have in common can stand once outside the modes: a `when`, a `target`, a `requires`. "As above, but this card costs 1 less blood" is the tag `one_blood_less`: [Costs](../costs.md#making-something-cheaper).

## You may, you can

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| You may draw a card | `may { draw(you, 1) }` |
| You may burn 1 blood to gain 1 pool | `if this.blood >= 1 { may { burn_blood(this, 1) gain_pool(you, 1) } }` |
| You may choose a vampire | `may { choose v: vampire where v.ready { gain_blood(v, 1) } }` |
| Your prey may burn 1 pool | `may by you.prey { burn_pool(you.prey, 1) }` |

On a card in play, "you can …" is an `ability`.

## Either, or

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Gain 1 pool or draw a card | `either { gain_pool(you, 1) } or { draw(you, 1) }` |
| Your prey burns 1 pool or 2 blood from their vampires, their choice | `either by you.prey { burn_pool(you.prey, 1) } or { burn_controlled_blood(you.prey, 2) }` |

"Maneuver or press" on a combat card is two modes: [Combat card](../kinds/combat.md#the-other-steps).

## If, otherwise, instead

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| If this vampire is titled, gain 1 pool | `if this.titled { gain_pool(you, 1) }` |
| If …, …. Otherwise, … | `if you.has_edge { gain_pool(you, 2) } else { gain_pool(you, 1) }` |
| Gain 1 pool, or 2 instead if you have the Edge | `if you.has_edge { gain_pool(you, 2) } else { gain_pool(you, 1) }` |

## And, then

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Gain 1 pool. Draw a card. | `gain_pool(you, 1) draw(you, 1)` |
| Gain 1 pool and draw a card | `together { gain_pool(you, 1) draw(you, 1) }` |

## Each, for each, up to

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| each ready vampire | `for each v: vampire where v.ready { gain_blood(v, 1) }` |
| each other Methuselah | `for each p: methuselah where p != you { burn_pool(p, 1) }` |
| up to 3 | `choose n: int where n >= 0 and n <= 3 { gain_blood(this, n) }` |
| any number of | `choose n: int where n >= 0 and n <= this.blood { blood_to_pool(this, n) }` |

## Another, other than

<!-- in ACTION -->
| The card says | Written |
|---|---|
| another vampire | `target v: vampire where v != this` |
| another Methuselah | `target p: methuselah where p != you` |
| your predator or prey | `target p: methuselah where p == you.prey or p == you.predator` |
