---
label: Costs
order: 80
---

# Costs

## What the card costs

The printed cost is in the form: *Pool cost*, *Blood cost*, for cards of the imbued *Conviction cost*. It is a number or X. Nothing else has to be written: the game takes it as the card is played, and asks for the X.

"X" can be used in the script like a number: `bleed(+X)`.

## What is paid beyond it

What the text demands before the effect is a `cost`: "Lock this card **to** …", "Burn 1 blood **to** …", "Discard a card **to** …". It is paid first, and whoever can't pay it can't use the card or the ability.

<!-- in EQUIPMENT -->
```kotlin
ability "stealth" {
  when during_action if action.acting == bearer
  cost { burn_blood(bearer, 1) }
  limit 1 per action
  effect { stealth(bearer, +1) }
}
```

<!-- in EQUIPMENT cost -->
| Paid | Written |
|---|---|
| lock this card | `lock(self)` |
| burn this card | `burn(self)` |
| this minion locks | `lock(bearer)` |
| burn 1 blood | `burn_blood(bearer, 1)` |
| burn 1 pool | `burn_pool(you, 1)` |
| burn the Edge | `burn_edge(you)` |
| burn a counter from this card | `remove_counters(self, 1)` |
| discard a card you have chosen | `discard(c)` |

For the last one, let the player choose the card: `target c: card in hand(you)`. A locked card can't be locked as a cost, so "Lock this card to …" needs no `limit`.

## Making something cheaper

Four ways, by what the text says. All of them take a negative number for "less" and a positive one for "more".

**A kind of card always costs less** while your card is in play: a `static`.

<!-- in EQUIPMENT static -->
| The card says | Written |
|---|---|
| Equipment costs this minion 1 less pool | `kind_cost(bearer, "equipment", -1, of: "pool")` |
| Cards that require Auspex cost this vampire 1 less blood | `blood_cost_change(bearer, -1, discipline: [aus])` |
| Master cards cost you 1 less pool | `master_cost(you, -1)` |
| A card of that name costs you 1 more pool | `cost_change("Minion Tap", +1, player: you)` |
| Actions cost this minion 1 more blood | `action_cost(bearer, +1)` |
| Strikes cost this minion 1 more blood | `strike_cost(bearer, +1)` |

**Something is cheaper when you choose to use it**, or only for cards that you describe yourself: an ability at the moment the cost is paid. `played` is the card that is being paid for.

```kotlin
card 1000000 "Friendly Fence" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Unique location.
Lock this card to reduce the cost of an equipment card played by a minion you control by 1 pool or blood."""
  }
  tags unique, location
  ability "reduce" {
    when paying_cost if played.card_type == Equipment and played.controller == you and played.pool_cost + played.blood_cost >= 1
    cost { lock(self) }
    effect { reduce_cost(played, 1) }
  }
}
```

The last part of the condition, `played.pool_cost + played.blood_cost >= 1`, keeps the ability from being offered for a card that costs nothing.

**Without locking it, once each turn:** the same, with `limit 1 per turn` in place of the `cost`.

**The superior level costs 1 less blood** ("As above, but this card costs 1 less blood"): the tag `one_blood_less` in that mode.

```kotlin
card 1000000 "Soft Steps" {
  traits {
    type: [ACTION MODIFIER]
    blood_cost: 1
    disciplines: [obf]
    text: """[obf] +2 stealth.
[OBF] As above, but this card costs 1 less blood."""
  }
  mode [obf] { effect { stealth(+2) } }
  mode [OBF] {
    tags one_blood_less
    effect { stealth(+2) }
  }
}
```

These work from cards in play, but for that tag: a card in your hand can't make itself cheaper under a condition.

Every word that changes a cost is in [Costs](../reference/costs.md) in the reference.
