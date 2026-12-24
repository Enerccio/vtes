---
label: Steal, burn and control
order: 75
---

# Steal, burn and control

## Steal or burn a card as an action

These abilities stand on the card that can be stolen or burned.

<!-- in MASTER -->
| The card says | Written |
|---|---|
| Any minion can steal this location as a (D) action | `tags location ability "steal" { act other directed requires this.controller != self.controller effect { take_control(self, this.controller) } }` |
| Any vampire can steal this location as a +1 stealth (D) action | `tags location ability "steal" { act other directed { stealth(+1) } requires this.is_vampire and this.controller != self.controller effect { take_control(self, this.controller) } }` |
| Any minion can burn this card as a (D) action | `tags location ability "burn" { act burn directed requires this.controller != self.controller effect { burn(self) } }` |
| Vampires can call a referendum to burn this card | `tags location ability "burn" { act political undirected requires this.is_vampire passes { burn(self) } }` |

## Steal something

<!-- in ACTION -->
| The card says | Written |
|---|---|
| (D) Steal a location | `act other directed target c: card where c.in_play and c.has_tag(#location) and c.controller != you effect { take_control(c, you) }` |
| (D) Steal an equipment from a minion | `act other directed target c: card where c.in_play and c.card_type == Equipment and c.controller != you effect { put_on(c, this) }` |
| (D) Take control of an ally until the end of the turn | `act other directed target m: minion where m.ready and m.is_ally and m.controller != you effect { take_control(m, you, until_end_of_turn: true) }` |
| (D) Steal 1 blood from a vampire | `act other directed target v: vampire where v.ready and v.controller != you effect { steal_blood(v, this, 1) }` |

## Burn something

<!-- in ACTION -->
| The card says | Written |
|---|---|
| (D) Burn a location | `act other directed target c: card where c.in_play and c.has_tag(#location) and c.controller != you effect { burn(c) }` |
| (D) Burn an equipment | `act other directed target c: card where c.in_play and c.card_type == Equipment and c.controller != you effect { burn(c) }` |
| (D) Burn an ally or a retainer | `act other directed target c: card where c.in_play and (c.card_type == Ally or c.card_type == Retainer) and c.controller != you effect { burn(c) }` |

## Lock X to do something

<!-- in MASTER -->
| The card says | Written |
|---|---|
| Lock this card to gain 1 pool | `tags location ability "pool" { when any_time cost { lock(self) } effect { gain_pool(you, 1) } }` |
| Lock this card during your master phase to gain 1 pool | `tags location ability "pool" { when master_phase(you) cost { lock(self) } effect { gain_pool(you, 1) } }` |
| Lock this card to give a minion you control +1 stealth | `tags location ability "stealth" { when during_action if action.acting.controller == you cost { lock(self) } effect { stealth(action.acting, +1) } }` |
| Lock this card to give a minion you control +1 intercept | `tags location ability "intercept" { when during_action target m: minion where m.ready and m.controller == you cost { lock(self) } effect { intercept(m, +1) } }` |
| Lock this card and a ready vampire you control to … | `tags location ability "both" { when any_time target v: vampire where v.ready and not v.locked and v.controller == you cost { lock(self) lock(v) } effect { gain_pool(you, 2) } }` |
