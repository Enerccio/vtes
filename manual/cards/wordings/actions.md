---
label: Actions, stealth, blocks and bleeds
order: 90
---

# Actions, stealth, blocks and bleeds

## +1 stealth action, (D) action

<!-- in ACTION -->
| The card says | Written |
|---|---|
| +1 stealth action | `act other undirected { stealth(+1) } effect { gain_pool(you, 1) }` |
| (D) … | `act other directed target m: minion where m.controller != you effect { lock(m) }` |
| +1 stealth action. (D) … | `act other directed { stealth(+1) } target m: minion where m.controller != you effect { lock(m) }` |
| (D) Bleed with +1 bleed | `act bleed directed { bleed(+1) }` |
| +1 stealth action. (D) Bleed | `act bleed directed { stealth(+1) }` |
| (D) Bleed any Methuselah | `act bleed directed at p: methuselah where p != you` |
| Any minion can burn this card as a (D) action | an ability: [Steal or burn a card as an action](control.md#steal-or-burn-a-card-as-an-action) |

## This minion can … as an action

<!-- in VAMPIRE -->
| The card says | Written |
|---|---|
| She can gain 1 pool as a +1 stealth action | `ability "pool" { act other undirected { stealth(+1) } requires this == self effect { gain_pool(you, 1) } }` |
| He can lock a minion as a (D) action | `ability "lock" { act other directed requires this == self target m: minion where m.ready and m.controller != you effect { lock(m) } }` |

On an equipment the one who acts is `requires this == bearer`.

## Stealth and intercept

<!-- in EQUIPMENT -->
| The card says | Written |
|---|---|
| The bearer gets +1 stealth | `static { stealth(bearer, +1) }` |
| +1 stealth when bleeding | `static during during_action if action.acting == bearer and action.kind == bleed { stealth(bearer, +1) }` |
| The bearer gets +1 intercept | `static { intercept(bearer, +1) }` |
| +1 intercept against (D) actions | `static during during_action if action.directed { intercept(bearer, +1) }` |
| +1 intercept against vampires | `static { intercept(bearer, +1, against: vampires) }` |
| can get +1 stealth, once each action | `ability "stealth" { when during_action if action.acting == bearer limit 1 per action effect { stealth(bearer, +1) } }` |
| can burn 1 blood to get +1 intercept | `ability "intercept" { when during_action limit 1 per action cost { burn_blood(bearer, 1) } effect { intercept(bearer, +1) } }` |

Straight in the effect of an action modifier or reaction it is `stealth(+1)` and `intercept(+1)`, without a minion: for this minion and this action.

## Cannot be blocked

<!-- in ACTION MODIFIER effect -->
| The card says | Written |
|---|---|
| This action cannot be blocked | `cannot_be_blocked(this)` |
| cannot be blocked by allies | `cannot_be_blocked(this, by: allies)` |
| cannot be blocked by vampires | `cannot_be_blocked(this, by: vampires)` |
| cannot be blocked by untitled minions | `cannot_be_blocked(this, by: untitled)` |
| cannot be blocked by younger vampires | `cannot_be_blocked_by_younger(this)` |
| cannot be blocked by vampires with capacity 5 or more | `cannot_be_blocked_by_capacity(this, 5)` |
| cannot be blocked by Ventrue | `cannot_be_blocked_by_clan(this, Ventrue)` |

## Block fails, cannot block

<!-- in ACTION MODIFIER -->
| The card says | Written |
|---|---|
| The block attempt fails | `when block_attempted effect { block_fails() }` |
| … and that minion cannot block this action | `when block_attempted effect { together { block_fails() cannot_block(blocker) } }` |
| A minion you choose cannot block this action | `target m: minion where m.controller != you effect { lasting action { cannot_block(m) } }` |
| The action continues as if unblocked | `when blocked_before_resolution if action.acting == this effect { continue_as_unblocked(this, 0) }` |

A minion that can't block at all is a `static { cannot_block(bearer) }`.

## More or less bleed

<!-- in ACTION MODIFIER effect -->
| The card says | Written |
|---|---|
| +1 bleed | `bleed(+1)` |
| +1 bleed for each … | `bleed(this.votes)` |
| +1 bleed until the end of the turn | `lasting turn { bleed(this, +1) }` |

A bleed is reduced with `bleed(-1)` in a reaction. The bleed of the action under way is `action.bleed_amount`; the target of it is `action.target`.

## Is bleeding you

<!-- in REACTION -->
| The card says | Written |
|---|---|
| Only usable if a minion is bleeding you | `when during_action if action.kind == bleed and action.target == you effect { bleed(-1) }` |
| … after blocks are declined | `when blocks_declined if action.kind == bleed and action.target == you effect { bleed(-1) }` |
| Change the target of the bleed to another Methuselah | `when blocks_declined if action.kind == bleed and action.target == you target p: methuselah where p != you and p != action.acting.controller effect { change_target(action, p) }` |

## Lock and unlock

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Lock a minion | `lock(m)` |
| Lock this card **to** … | a cost: [Lock X to do something](control.md#lock-x-to-do-something) |
| Unlock this vampire | `unlock(this)` |
| does not unlock as normal | `lasting next_unlock { does_not_unlock(m) }` |
| Unlock all your locations | `for each c: card where c.in_play and c.controller == you and c.has_tag(#location) { unlock(c) }` |

## Wakes

<!-- in REACTION -->
| The card says | Written |
|---|---|
| Only usable by a locked vampire. This vampire wakes. | `tags wake requires this.is_vampire and this.locked effect { wake(this) }` |
| This vampire unlocks and attempts to block | `tags wake requires this.locked effect { together { unlock(this) attempt_block(this) } }` |

## Act again

<!-- in ACTION MODIFIER -->
| The card says | Written |
|---|---|
| Only usable after a successful action. Unlock this vampire. | `when after_resolution if action.acting == this and action.successful effect { unlock(this) }` |
