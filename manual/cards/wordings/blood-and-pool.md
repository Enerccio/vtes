---
label: Pool, blood and the Edge
order: 95
---

# Pool, blood and the Edge

In the tables `v` is a vampire and `p` a player that was chosen, `this` the minion that plays the card.

## Gain or burn pool

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Gain 2 pool | `gain_pool(you, 2)` |
| Burn 1 pool | `burn_pool(you, 1)` |
| Your prey burns 1 pool | `burn_pool(you.prey, 1)` |
| Each Methuselah burns 1 pool | `for each p: methuselah { burn_pool(p, 1) }` |
| Move 2 pool from your prey to your pool | `move_pool(you.prey, you, 2)` |
| Gain 1 pool for each ready vampire you control | `gain_pool(you, you.ready_vampires())` |

## Gain blood from the blood bank

`gain_blood` always takes from the blood bank. A vampire can't have more than his or her capacity; the rest goes back.

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| This vampire gains 1 blood | `gain_blood(this, 1)` |
| A vampire gains enough blood to reach full capacity | `gain_blood(v, v.capacity - v.blood)` |
| Each ready vampire you control gains 1 blood | `for each v: vampire where v.ready and v.controller == you { gain_blood(v, 1) }` |
| Add 2 blood to a vampire in your uncontrolled region | `choose v: vampire in uncontrolled(you) { add_blood(v, 2) }` |

## Burn or move blood

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| This vampire burns 1 blood | `burn_blood(this, 1)` |
| Burn 1 blood **to** … | a cost: [Costs](../costs.md#what-is-paid-beyond-it) |
| Move 1 blood from this vampire to another | `move_blood(this, v, 1)` |
| Move 2 blood from a vampire to your pool | `blood_to_pool(v, 2, to: you)` |
| Move 1 pool to a vampire | `pool_to_blood(v, 1)` |
| Steal 1 blood from a vampire | `steal_blood(v, this, 1)` |
| Your prey burns 2 blood from vampires he or she controls | `burn_controlled_blood(you.prey, 2)` |

An ally's life is counted as blood: `burn_blood(m, 1)` takes 1 life.

## The Edge

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Gain the Edge | `gain_edge(you)` |
| Burn the Edge | `burn_edge(you)` |
| If you have the Edge, … | `if you.has_edge { gain_pool(you, 1) }` |
