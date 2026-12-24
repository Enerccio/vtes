---
label: When and how often
order: 100
---

# When and how often

## During your phase

<!-- in MASTER -->
| The card says | Written |
|---|---|
| During your unlock phase, you can … | `ability "gain" { when unlock_phase(you) limit 1 per turn effect { gain_pool(you, 1) } }` |
| During your master phase, you can … | `ability "gain" { when master_phase(you) limit 1 per turn effect { gain_pool(you, 1) } }` |
| During your unlock phase, gain 1 pool (it has to happen) | `on unlock_phase(you) { gain_pool(you, 1) }` |
| During each Methuselah's unlock phase, that Methuselah burns 1 pool | `on unlock_phase(any: true) { burn_pool(turn_player, 1) }` |
| During your prey's discard phase | `on discard_phase(any: true) if turn_player == you.prey { burn_pool(you.prey, 1) }` |
| At the end of your turn | `on turn_ends if turn_player == you { gain_pool(you, 1) }` |
| At the end of each unlock phase | `on unlock_phase_ends(any: true) { burn_pool(turn_player, 1) }` |

The other phases are `minion_phase`, `influence_phase` and `discard_phase`. As a condition it is `in_phase("master", you)`: [Phases as conditions](../moments.md#phases-as-conditions).

## Once each turn, action or combat

<!-- in EQUIPMENT ability -->
| The card says | Written |
|---|---|
| once each turn | `limit 1 per turn` |
| twice each turn | `limit 2 per turn` |
| once each action | `limit 1 per action` |
| once each combat | `limit 1 per combat` |
| once each round of combat | `limit 1 per round` |
| once each game | `limit 1 per game` |

"A vampire can play only one … each action" is `limit 1 per action per minion`, "only one can be played in a game" is `limit 1 per game per name`. See [How often](../lasting.md#how-often).

## Only usable when

<!-- in ACTION MODIFIER -->
| The card says | Written |
|---|---|
| Only usable during a bleed action | `when during_action if action.kind == bleed effect { stealth(+1) }` |
| Only usable during a (D) action | `when during_action if action.directed effect { stealth(+1) }` |
| Only usable when a minion attempts to block | `when block_attempted effect { stealth(+1) }` |
| Only usable after blocks are declined | `when blocks_declined effect { bleed(+1) }` |
| Only usable as the action is announced | `when action_announced effect { stealth(+1) }` |
| Only usable after a successful action | `when after_resolution if action.successful effect { unlock(this) }` |
| Only usable after an unsuccessful action | `when after_resolution if not action.successful effect { unlock(this) }` |
| Only usable if the action was blocked | `when after_resolution if action.blocked effect { unlock(this) }` |
| Only usable during a referendum | `when polling effect { votes(+1) }` |
| Only usable by a vampire with capacity 5 or less | `requires this.capacity <= 5 effect { stealth(+1) }` |

## Until, for the remainder of

<!-- in COMBAT effect -->
| The card says | Written |
|---|---|
| this round, for the remainder of the round | `lasting round { strength(this, +1) }` |
| this combat, for the remainder of combat | `lasting combat { strength(this, +1) }` |
| for the current action | `lasting action { intercept(this, +1) }` |
| until the end of the turn | `lasting turn { bleed(this, +1) }` |
| through its next unlock phase | `lasting next_unlock { cannot_block(opponent) }` |
| for the rest of the game | `lasting game { strength(this, +1) }` |

## Whenever, when, after

<!-- in EQUIPMENT -->
| The card says | Written |
|---|---|
| When this minion successfully bleeds, … | `on successful_bleed if action.acting == bearer { gain_pool(you, 1) }` |
| After a successful hunt, … | `on successful_hunt if action.acting == bearer { gain_blood(bearer, 1) }` |
| When this minion's action is blocked, … | `on blocked if action.acting == bearer { burn_blood(bearer, 1) }` |
| When this minion blocks, … | `on blocked if blocker == bearer { gain_blood(bearer, 1) }` |
| After combat, … | `on combat_ends if combat.involves(bearer) { gain_blood(bearer, 1) }` |
| When this card enters play, … | `on enters_play { draw(you, 1) }` |
| When a Methuselah is ousted, … | `on methuselah_ousted { gain_pool(you, 1) }` |
| When a vampire goes to torpor, … | `on goes_to_torpor { gain_pool(you, 1) }` |

## While

<!-- in EQUIPMENT -->
| The card says | Written |
|---|---|
| While this minion is unlocked, he or she gets +1 intercept | `static if not bearer.locked { intercept(bearer, +1) }` |
| While you have the Edge | `static if you.has_edge { hand_size(you, +1) }` |
| While this minion is ready | `static if bearer.ready { bleed(bearer, +1) }` |
| While you control a ready prince | `static if count_vampires(ready: true, title: prince) >= 1 { hand_size(you, +1) }` |
| In combat, … | `static during combat if combat.involves(bearer) { strength(bearer, +1) }` |
| When bleeding, … | `static during during_action if action.acting == bearer and action.kind == bleed { stealth(bearer, +1) }` |
