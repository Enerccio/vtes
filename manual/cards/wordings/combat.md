---
label: Combat
order: 85
---

# Combat

## Range

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Maneuver | `when maneuver effect { maneuver() }` |
| Maneuver, only to get to long range | `when maneuver effect { maneuver(long_only: true) }` |
| Set the range to close | `when before_range effect { set_range(close_range) }` |
| Only usable at long range | `when before_strikes if combat.range == long_range effect { gain_blood(this, 1) }` |
| The opponent cannot maneuver to long range | `when before_range effect { lasting combat { cannot_maneuver_to_long(opponent) } }` |

In conditions the ranges are `close_range` and `long_range`. In a `strike`, `range close` is close only, `range ranged` a strike with an R.

## With 1 optional maneuver, with 1 optional press

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Strike: …, with 1 optional maneuver | `strike { range ranged effect { damage(opponent, 1) } ability "optional maneuver" { when maneuver effect { maneuver() } } }` |
| Strike: …, with 1 optional press | `strike { effect { damage(opponent, 1) grant_optional_press(this, 1) } }` |
| This vampire gets 1 optional press this round | `when before_strikes effect { grant_optional_press(this, 1) }` |

## Damage

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Strike: 2 damage | `strike { effect { damage(opponent, 2) } }` |
| Strike: 1R aggravated damage | `strike { range ranged effect { damage(opponent, 1, aggravated: true) } }` |
| Strike: hand strike at +1 damage | `strike { effect { hand_strike(bonus: 1) } }` |
| +1 strength this round | `when before_strikes effect { lasting round { strength(this, +1) } }` |
| This vampire's hand strikes inflict aggravated damage | `when before_strikes effect { lasting round { aggravated_hand_strikes(this) } }` |
| 1 additional strike | `when after_strikes effect { additional_strike(this, 1) }` |

## Prevent damage

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Prevent 1 damage | `when damage_prevention if damage.target == this effect { prevent(damage, 1) }` |
| Prevent all damage from the opponent's strike | `when damage_prevention if damage.target == this and damage.from_strike effect { prevent(damage, damage.amount) }` |
| Prevent 1 non-aggravated damage | `when damage_prevention if damage.target == this and damage.aggravated == 0 effect { prevent(damage, 1) }` |

## Dodge, combat ends

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Strike: dodge | `strike { effect { dodge() } }` |
| Strike: combat ends | `strike { effect { end_combat() } }` |
| Combat ends (not a strike) | `when before_range effect { end_combat() }` |

## Press

<!-- in COMBAT -->
| The card says | Written |
|---|---|
| Press | `when press effect { press() }` |
| Press, only usable to continue combat | `when press effect { press(continue_only: true) }` |
| Press, only usable to end combat | `when press effect { press(end_only: true) }` |

## Enter combat

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Enter combat with a minion | `enter_combat(this, m)` |
| … with +1 strength in that combat | `lasting combat { strength(this, +1) } enter_combat(this, m)` |

As a card or an ability it is an action: `act other directed`. See [Entering combat](../kinds/action.md#entering-combat).

## The opposing minion

<!-- in COMBAT if -->
| The card says | Written |
|---|---|
| if the opposing minion is a vampire | `opponent.is_vampire` |
| if the opponent is an ally | `opponent.is_ally` |
| if the opponent is younger | `opponent.is_vampire and opponent.younger_than(this)` |
| in the first round | `combat.round == 1` |
| if this vampire is the acting minion | `combat.acting == this` |

On a card in play, there is no `opponent`: use `combat.opponent_of(bearer)`, and ask `combat.involves(bearer)` first.
