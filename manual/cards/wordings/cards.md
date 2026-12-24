---
label: Cards and hand
order: 80
---

# Cards and hand

## Put this card on, put this card in play

<!-- in ACTION -->
| The card says | Written |
|---|---|
| Put this card on this vampire | `act other undirected effect { put_on(self, this) }` |
| Put this card on a minion | `act other directed target m: minion where m.ready and m.controller != you effect { put_on(self, m) }` |
| Put this card in play | `act other undirected effect { put_in_play(self) }` |

Who needs it and who doesn't: [Which cards stay in play](../lasting.md#which-cards-stay-in-play).

## Burn this card

<!-- in MASTER -->
| The card says | Written |
|---|---|
| Burn this card to gain 2 pool | `tags location ability "burn" { when any_time cost { burn(self) } effect { gain_pool(you, 2) } }` |
| Burn this card during your next unlock phase | `effect { put_in_play(self) } on unlock_phase(you) { burn(self) }` |
| Burn this card if you control no ready vampires | `effect { put_in_play(self) } on state_check if you.ready_vampires() == 0 { burn(self) }` |

## Counters

<!-- in EQUIPMENT effect -->
| The card says | Written |
|---|---|
| Put 3 counters on this card | `add_counters(self, 3)` |
| Burn a counter | `remove_counters(self, 1)` |
| If this card has 3 or more counters, burn it | `if self.counters >= 3 { burn(self) }` |
| Put a corruption counter on a minion | `add_counters(m, 1, kind: "corruption", owner: you)` |

"Burn a counter to …" is a cost: `cost { remove_counters(self, 1) }`. A kind of counter, such as `"corruption"`, is any word of yours in quotes, always written the same.

## Draw and discard

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Draw 2 cards | `draw(you, 2)` |
| Discard a card | `choose c: card in hand(you) { discard(c) }` |
| Your prey discards a card at random | `discard_random(hand(you.prey), 1)` |
| Look at your prey's hand | `look_at_hand(you, you.prey)` |

## Hand size

<!-- in MASTER -->
| The card says | Written |
|---|---|
| You get +1 hand size | `tags location static { hand_size(you, +1) }` |
| +2 hand size until the end of the turn | `effect { lasting turn { hand_size(you, +2) } }` |
| Each Methuselah gets -1 hand size | `tags location static { every_hand_size(-1) }` |

## Library, ash heap and crypt

<!-- in ACTION effect -->
| The card says | Written |
|---|---|
| Search your library for an equipment card and put it into your hand | `choose c: card in library(you) where c.card_type == Equipment { move_to_hand(c) } shuffle(library(you))` |
| Move a card from your ash heap to your hand | `choose c: card in ash_heap(you) { move_to_hand(c) }` |
| Move a card from your ash heap to your library | `choose c: card in ash_heap(you) { move_to_library(c) } shuffle(library(you))` |
| Burn the top card of your prey's library | `burn(top(library(you.prey)))` |
| Look at the top 3 cards of your library and put them back in any order | `arrange_top(library(you), 3)` |
| Move a vampire from your crypt to your uncontrolled region | `draw_crypt(you, 1)` |
| Remove this card from the game | `remove_from_game(self)` |

## Do not replace until

<!-- in ACTION MODIFIER -->
| The card says | Written |
|---|---|
| Do not replace until your next unlock phase | `replace until unlock_phase(you) effect { stealth(+1) }` |
| Do not replace until after this action | `replace until action_resolved effect { stealth(+1) }` |
| Do not replace until after combat | `replace until combat_ends effect { stealth(+1) }` |
| Do not replace as long as this card is in play | `replace until leaves_play effect { put_on(self, this) }` |

## Cancel a card as it is played

<!-- in REACTION -->
| The card says | Written |
|---|---|
| Cancel an action modifier as it is played | `tags cancel_as_played when as_played if played.card_type == Action_Modifier effect { cancel(played) }` |
| …, and its cost is not paid | `tags cancel_as_played when as_played if played.card_type == Action_Modifier effect { cancel(played, cost_paid: false) }` |

A master card does it as an [out-of-turn master](../kinds/master.md#keywords).
