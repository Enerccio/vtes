---
label: Cards and where they are
order: 78
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Cards and where they are

Hand, library, crypt and ash heap; putting cards in play or on others; counters, names and tags; what may be played.

Used most: [burn](#burn), [put_on](#put_on), [put_in_play](#put_in_play), [add_counters](#add_counters), [hand](#hand), [library](#library), [remove_counters](#remove_counters), [ash_heap](#ash_heap), [shuffle](#shuffle), [mark](#mark).

## Effects

Something happens, once.

### add_counters

Put counters on a card (not blood: a card's own counters). kind: counters of a kind of their own, read by `counters_of`, on a minion too (Week of Nightmares' nightmare counters). owner: the Methuselah whose counters they are ("your corruption counters": The Platinum Protocol). It can be a cost.

```kotlin
add_counters(card: card, amount: int, kind: string?, owner: methuselah?)
```

- `card`: a card
- `amount`: a number
- `kind`: the name of the counters: any word, the same wherever the card speaks of them, can be left out
- `owner`: a player, can be left out

As in [Alan Sovereign](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200040-alan-sovereign.vtes) and [Mugur Sabau](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201018-mugur-sabau.vtes):

```kotlin
on enters_play(any: true) if entering.controller == you and entering.has_tag(#investment) { add_counters(entering, 1) }
```

### arrange_top

The Methuselah looks at the top cards of a library and puts them back in an order of their choosing (Maris Streck: "look at and rearrange the top 5 cards of your library").

```kotlin
arrange_top(zone: zone, count: int)
```

- `zone`: a place for cards, as `hand(you)`
- `count`: a number

As in [St. Patrick's Cathedral, New York](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102390-st-patrick-s-cathedral-new-york.vtes) and [Eulogio Sánchez de los Reyes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201750-eulogio-sanchez-de-los-reyes.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability "arrange" {
  when unlock_phase(you)
  cost { lock(self) }
  effect { arrange_top(library(you), 3) }
}
```

### burn

Burn a card (to its owner's ash heap). A cost in "burn X to do Y" (Carlton Van Wyk). It can be a cost.

```kotlin
burn(card: card)
```

- `card`: a card

As in [Julius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200737-julius.vtes) and [Vulnerability](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102134-vulnerability.vtes):

```kotlin
on goes_to_torpor if vampire == self { burn(self) }
```

### burn_random

Burn cards at random from a zone (a hand).

```kotlin
burn_random(zone: zone, amount: int)
```

- `zone`: a place for cards, as `hand(you)`
- `amount`: a number

As in [The Uncoiling](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102057-uncoiling-the.vtes) and [Constant Revolution](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100416-constant-revolution.vtes):

```kotlin
replace until leaves_play
on discard_phase(you) { burn_random(events(other_than: self), 1) }
ability "burn" {
  when discard_phase(any: true) if turn_player != you
  by turn_player
  limit 1 per turn
  cost {
    spend_discard_phase_action(turn_player)
    burn_pool(turn_player, count(events(other_than: self)))
  }
  effect { burn(self) }
}
```

### cancel

Cancel a card as it is played ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Cancel effects): it has no effect but still counts as played. Its cost is paid as normal unless `cost_paid` is false. A cancelled action card: the acting minion does not lock; a cancelled strike card: the minion chooses another strike (Rulebook p. 16).

```kotlin
cancel(card: card, cost_paid: bool?)
```

- `card`: a card
- `cost_paid`: true or false, can be left out

As in [Sudden Reversal](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101896-sudden-reversal.vtes) and [Death Seeker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100510-death-seeker.vtes):

```kotlin
tags out_of_turn
when as_played if played.card_type == Master and played.controller != you
effect { cancel(played, cost_paid: false) }
```

### cancel_tagged_effects

End the lasting effects of cards with the tag that were used on the minion (Tranquility Shield: "cancel the effects of frenzy cards that have already been used on this vampire this combat"): those naming it as a target or as the opposing minion, not played by it.

```kotlin
cancel_tagged_effects(minion: minion, tag: tag)
```

- `minion`: a minion
- `tag`: a tag, as #gun

As in [Tranquility Shield](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102362-tranquility-shield.vtes):

```kotlin
cancel_tagged_effects(this, #frenzy)
cancel_tagged_effects(this, #frenzy)
```

### cut_library

The Methuselah may cut their library once: the number of cards they choose (none for no cut) goes from the top to the bottom (Unity: "you can cut however you want", LSJ 20060413).

```kotlin
cut_library(player: methuselah)
```

- `player`: a player

As in [Unity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102074-unity.vtes):

```kotlin
cut_library(you)
```

### discard

Discard a card from hand to its owner's ash heap. It is replaced (Rulebook p. 16) unless replace is false; `replace_later`: not replaced until the discarding Methuselah's next master phase (Nightmares upon Nightmares). It can be a cost.

```kotlin
discard(card: card, replace: bool?, replace_later: bool?)
```

- `card`: a card
- `replace`: true or false, can be left out
- `replace_later`: true or false, can be left out

As in [The Barrens](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100135-barrens-the.vtes) and [Richard de Worde](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201649-richard-de-worde.vtes):

```kotlin
tags unique, location
ability {
  when any_time
  cost { lock(self) }
  effect { choose h: card in hand(you) { discard(h) } }
}
```

### discard_down

A Methuselah discards (not replaced) down to their hand size, choosing the cards.

```kotlin
discard_down(player: methuselah)
```

- `player`: a player

As in [Beckett](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200183-beckett.vtes) and [Okulos](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201618-okulos.vtes):

```kotlin
ability "draw" {
  act other undirected { stealth(+1) }
  requires this == self
  effect {
    draw(you, 3)
    discard_down(you)
  }
}
```

### discard_random

Discard cards at random from a zone (a hand), each replaced as a discard is (Dr. Jest: "and draw back up to his or her hand size afterward"). `replace_after_action`: not replaced until the action is over (Truth of Blood). `no_replacement`: not replaced; the effect draws its own (Lady Constancia).

```kotlin
discard_random(zone: zone, amount: int, replace_after_action: bool?, no_replacement: bool?)
```

- `zone`: a place for cards, as `hand(you)`
- `amount`: a number
- `replace_after_action`: true or false, can be left out
- `no_replacement`: true or false, can be left out

As in [Jaggedy Andy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200665-jaggedy-andy.vtes) and [Caique](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201792-caique.vtes):

```kotlin
on goes_to_torpor if vampire == self {
  discard_random(hand(you), 2)
}
```

### draw

A Methuselah draws cards from their library (not a replacement: no replacement effects apply).

```kotlin
draw(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Herbert Westin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200591-herbert-westin.vtes) and [Beckett](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200183-beckett.vtes):

```kotlin
on action_resolved if action.acting == self and action.kind == equip and action.successful {
  may { draw(you, 1) }
}
```

### draw_crypt

Draw cards from the crypt to the uncontrolled region.

```kotlin
draw_crypt(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Kindred Intelligence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101050-kindred-intelligence.vtes) and [Effective Management](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100616-effective-management.vtes):

```kotlin
act other undirected { stealth(+1) }
effect { draw_crypt(you, 1) }
```

### draw_up

A Methuselah draws up to their hand size.

```kotlin
draw_up(player: methuselah)
```

- `player`: a player

As in [Uchenna](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201401-uchenna.vtes) and [Giotto Verducci](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200520-giotto-verducci.vtes):

```kotlin
ability "burn a card" {
  when master_phase(you) if self.ready
  limit 1 per turn
  cost { burn_blood(self, 1) }
  effect {
    choose c: card in hand(you) { move_to_ash_heap(c) }
    draw_up(you)
  }
}
```

### equip

Equip the minion with the equipment card (requirements and cost apply as normal). `ignore_requirements`: its requirements don't apply; `half_cost`: its pool cost is halved, rounded down (Alastor). free: no cost is paid; `no_contest`: it does not contest any card in play (Horrid Reality).

```kotlin
equip(minion: minion, equipment: card, ignore_requirements: bool?, half_cost: bool?, free: bool?, no_contest: bool?, cost_change: int?)
```

- `minion`: a minion
- `equipment`: a card
- `ignore_requirements`: true or false, can be left out
- `half_cost`: true or false, can be left out
- `free`: true or false, can be left out
- `no_contest`: true or false, can be left out
- `cost_change`: a number, can be left out

As in [Qadir al-Asmai](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201813-qadir-al-asmai.vtes) and [Anonymous Freight](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100072-anonymous-freight.vtes):

```kotlin
ability "equip" {
  when unlock_phase(you)
  limit 1 per game
  effect { choose w: card in hand(you) where w.has_tag(#weapon) { equip(self, w) } }
}
```

### exempt

The Methuselah ignores the card's effects for the rest of the game (Recalled to the Founder).

```kotlin
exempt(player: methuselah, card: card)
```

- `player`: a player
- `card`: a card

As in [Recalled to the Founder](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101566-recalled-to-the-founder.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 2
replace until leaves_play
on unlock_phase(any: true) if not turn_player.exempt_from(self) {
  choose c: clan where turn_player.vampire_count(c) >= 3 by turn_player {
    choose v: vampire where v.controller == turn_player and v.clan == c by turn_player {
      if not v.gehenna_immune {
        let cap = v.capacity
        burn(v)
        if cap >= 6 { exempt(turn_player, self) }
      }
    }
  }
}
```

### instead

In a trigger on a 'would' event (replacing): the event does not happen; the rest of the trigger replaces it. When several replacements apply, the player affected chooses which (ANK 20200905).

```kotlin
instead()
```

As in [Visit from the Capuchin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102126-visit-from-the-capuchin.vtes) and [Shilmulo Tarot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101767-shilmulo-tarot.vtes):

```kotlin
instead()
```

### link

The card refers to the Methuselah from now on (a boon's other party); read as card.linked.

```kotlin
link(card: card, player: methuselah)
```

- `card`: a card
- `player`: a player

As in [Life Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101103-life-boon.vtes) and [Spying Mission](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101857-spying-mission.vtes):

```kotlin
link(self, ousted)
```

### lock_named_on

Lock that many unlocked cards of that name on the minion (Aye). It can be a cost.

```kotlin
lock_named_on(minion: minion, name: string, count: int)
```

- `minion`: a minion
- `name`: the name of a card, exactly as it is printed
- `count`: a number

As in [Dusk Work](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100595-dusk-work.vtes) and [Ngozi Ekwensu](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201053-ngozi-ekwensu.vtes):

```kotlin
requires this.sect == Laibon and this.count_named_on("Aye", unlocked: true) >= 3
when after_resolution if action.acting == this
effect {
  lock_named_on(this, "Aye", 3)
  unlock(this)
}
```

### look_at

The Methuselah looks at the card (Harrod: a card in the prey's uncontrolled region; Darius Styx): information only, logged for that Methuselah.

```kotlin
look_at(viewer: methuselah, card: card)
```

- `viewer`: a player
- `card`: a card

As in [Slag](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201298-slag.vtes) and [Gerard Rafin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200510-gerard-rafin.vtes):

```kotlin
on card_drawn if self.ready and referendum_under_way() and drawer != you { look_at(you, drawn) }
```

### look_at_hand

The first Methuselah looks at the second's hand (Nkechi): the cards go into their known facts.

```kotlin
look_at_hand(viewer: methuselah, player: methuselah)
```

- `viewer`: a player
- `player`: a player

As in [Icarus, The Manchurian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200619-icarus-the-manchurian.vtes) and [Sennadurek](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201263-sennadurek.vtes):

```kotlin
on successful_bleed if action.acting == self { may { look_at_hand(you, action.target) } }
```

### mark

The card refers to the minion (or card) from now on (The Rack's chosen vampire); read as card.marked (card.marked_card for a card that is not a minion: Klaus van der Veken's hunting ground).

```kotlin
mark(card: card, minion: card)
```

- `card`: a card
- `minion`: a card

As in [Smudge the Ignored](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201301-smudge-the-ignored.vtes) and [Blood Bond](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100194-blood-bond.vtes):

```kotlin
on diablerie if diablerist == self and self.younger_than(victim) { mark(self, self) }
static if self.marked == self { strength(self, +1) }
```

### mark_player

The card refers to the Methuselah from now on (Major Boon's "that Methuselah"); read as card.marked_player.

```kotlin
mark_player(card: card, player: methuselah)
```

- `card`: a card
- `player`: a player

As in [Aggressive Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100026-aggressive-tactics.vtes) and [The Meddling of Semsith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101192-meddling-of-semsith-the.vtes):

```kotlin
target m: methuselah
effect {
  put_in_play(self)
  mark_player(self, m)
}
static { hand_size(self.marked_player, -1) }
ability "burn" {
  act burn directed
  requires this.is_vampire
  effect { burn(self) }
}
```

### mark_targets

The card refers to the Methuselahs the current action is directed at from now on: its target, or each of the set it is directed at (Wave of Insanity \[DEM\]); read by action.directed_at_marked (Marked Path).

```kotlin
mark_targets(card: card)
```

- `card`: a card

As in [Shadow Cast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102280-shadow-cast.vtes) and [Marked Path](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101169-marked-path.vtes):

```kotlin
mark_targets(self)
```

### move_counters

Move all counters from a card to another.

```kotlin
move_counters(from: card, to: card)
```

- `from`: a card
- `to`: a card

As in [Wasserschloss Anif, Austria](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102152-wasserschloss-anif-austria.vtes):

```kotlin
effect { move_counters(self, t) }
```

### move_to_ash_heap

Move a card to its owner's ash heap without burning or discarding it (an exchange with the ash heap: Garibaldi-Meucci Museum).

```kotlin
move_to_ash_heap(card: card)
```

- `card`: a card

As in [Zygodat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201511-zygodat.vtes) and [Uchenna](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201401-uchenna.vtes):

```kotlin
on successful_bleed if action.acting == self {
  may { for each c: card in top_cards(library(action.target), 2) { move_to_ash_heap(c) } }
}
```

### move_to_crypt

Move a crypt card to the top of its owner's crypt (Gaspare Giovanni); bottom: to the bottom (Memory's Fading Glimpse).

```kotlin
move_to_crypt(card: card, bottom: bool?)
```

- `card`: a card
- `bottom`: true or false, can be left out

As in [Family Gathering](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102289-family-gathering.vtes) and [Gaspare Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200495-gaspare-giovanni.vtes):

```kotlin
tags trifle
effect {
  let t = top(crypt(you))
  reveal(t)
  if vampire(t).clan == Hecata {
    move_to_uncontrolled(t)
    add_blood(vampire(t), 1)
  } else { move_to_crypt(t, bottom: true) }
}
```

### move_to_hand

Move a card to its owner's hand (from a library or an ash heap; returning a played card); to: another Methuselah's hand (Storage Annex's card to its controller, PIB 20150224).

```kotlin
move_to_hand(card: card, to: methuselah?)
```

- `card`: a card
- `to`: a player, can be left out

As in [Dan Murdock](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200312-dan-murdock.vtes) and [Scrounging](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101700-scrounging.vtes):

```kotlin
ability "search" {
  act other undirected
  requires this == self
  effect {
    choose a: card in library(you) where a.name == "Giant's Blood" { move_to_hand(a) }
    shuffle(library(you))
  }
}
```

### move_to_library

Move a card into its owner's library: on top, or at the bottom when bottom is true; shuffle afterwards with `shuffle()` when the card says so.

```kotlin
move_to_library(card: card, bottom: bool?)
```

- `card`: a card
- `bottom`: true or false, can be left out

As in [Schuyler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201252-schuyler.vtes) and [Henry Taylor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200590-henry-taylor.vtes):

```kotlin
on blocked if action.acting == self {
  may by you.prey {
    choose c: card in ash_heap(you.prey) where c.library_card { move_to_library(c) }
  }
}
```

### no_effect_on

The card being played has no effect on the minion: each step of it that names the minion does nothing (Resilient Mind; a Form of Corruption is not put on it, LSJ 20031223).

```kotlin
no_effect_on(card: card, minion: minion)
```

- `card`: a card
- `minion`: a minion

As in [Resilient Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101609-resilient-mind.vtes):

```kotlin
effect { no_effect_on(played, bearer) }
```

### put_ally_in_play

Put an ally (or retainer) card into play with life equal to its starting life, under the controller of the effect; its cost is paid as normal unless `pay_cost` is false. minion: a retainer goes on that minion (Compel the Spirit \[NEC\]). chooser: the Methuselah who makes the choices of its "after it enters play" trigger (Set's Call: the acting vampire's controller, LSJ 20030701-2). `cost_change`: a retainer's blood and pool costs changed by that much, each it has (Children of Stone \[VIS\]: -1).

```kotlin
put_ally_in_play(card: card, pay_cost: bool?, minion: minion?, chooser: methuselah?, cost_change: int?)
```

- `card`: a card
- `pay_cost`: true or false, can be left out
- `minion`: a minion, can be left out
- `chooser`: a player, can be left out
- `cost_change`: a number, can be left out

As in [Antonio d'Erlette](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200116-antonio-d-erlette.vtes) and [The Summoning](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101902-summoning-the.vtes):

```kotlin
ability {
  when influence_phase(you) if self.ready
  cost { spend_transfers(4) }
  effect {
    either {
      choose a: card in library(you) where a.of_kind("mage") and self.meets_requirements(a) { put_ally_in_play(a) }
      shuffle(library(you))
    } or {
      choose a: card in hand(you) where a.of_kind("mage") and self.meets_requirements(a) { put_ally_in_play(a) }
    }
  }
}
```

### put_in_play

Put a card in play in its controller's area. controller: under the control of that Methuselah (the Holds of Anarchs: "give this card to").

```kotlin
put_in_play(card: card, controller: methuselah?)
```

- `card`: a card
- `controller`: a player, can be left out

As in [Brinksmanship](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100255-brinksmanship.vtes) and [Last Stand](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101074-last-stand.vtes):

```kotlin
passes { put_in_play(self) }
static { forces_withdrawal(you) }
```

### put_on

Put a card on a minion, or on another card (Forger's Hammer on a weapon).

```kotlin
put_on(card: card, minion: card)
```

- `card`: a card
- `minion`: a card

As in [Gangrel Atavism](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100804-gangrel-atavism.vtes) and [Bestial Visage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100154-bestial-visage.vtes):

```kotlin
target v: vampire where v.clan == Gangrel
effect { put_on(self, v) }
static { bleed(bearer, -1) }
```

### rearrange_equipment

Beginning with the player and going clockwise, each Methuselah may move equipment between their ready minions, one card at a time (Nod).

```kotlin
rearrange_equipment(player: methuselah)
```

- `player`: a player

As in [Nod](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101295-nod.vtes):

```kotlin
tags trifle
effect { rearrange_equipment(you) }
```

### release_replacement

Any "do not replace until" of the card is ended, its controller drawing the replacement owed (Black Hand Ritual).

```kotlin
release_replacement(card: card)
```

- `card`: a card

As in [Black Hand Ritual](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100168-black-hand-ritual.vtes):

```kotlin
requires this.black_hand and this.ready
mode "unlock" {
  act other undirected { stealth(+1) }
  target v: vampire where v.black_hand and v.younger_than(this) and v.locked and v.ready
  effect { unlock(v) }
}
mode "burn" {
  act other directed { stealth(+1) }
  target c: card where c.in_play and c.has_tag(#gehenna)
  effect {
    release_replacement(c)
    burn(c)
  }
}
```

### remove_counters

Burn counters from a card (of the kind, and the owner, if given). It can be a cost.

```kotlin
remove_counters(card: card, amount: int, kind: string?, owner: methuselah?)
```

- `card`: a card
- `amount`: a number
- `kind`: the name of the counters: any word, the same wherever the card speaks of them, can be left out
- `owner`: a player, can be left out

As in [Wormwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102194-wormwood.vtes) and [Dr. Marisa Fletcher, CDC](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100577-dr-marisa-fletcher-cdc.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 1
replace until discard_phase(you)
on enters_play { add_counters(self, 10) }
on card_played if played != self and played.has_tag(#gehenna) { remove_counters(self, 1) }
static { capacity_cap(self.counters) }
```

### remove_from_game

Remove a card from the game. A cost in "remove X from the game to do Y" (Anarch Convert, Emerald Legionnaire). It can be a cost.

```kotlin
remove_from_game(card: card)
```

- `card`: a card

As in [Permanent Vacation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101390-permanent-vacation.vtes) and [Redeem the Lost Soul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101577-redeem-the-lost-soul.vtes):

```kotlin
terms { choose a: minion where a.is_ally and a.ready }
passes { remove_from_game(a) }
```

### remove_named

Remove that many cards with the card's name from the zone from the game (Victim of Habit: three copies, chosen by the effect's controller).

```kotlin
remove_named(zone: zone, card: card, amount: int)
```

- `zone`: a place for cards, as `hand(you)`
- `card`: a card
- `amount`: a number

As in [Giovanni del Georgio](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200521-giovanni-del-georgio.vtes) and [Victim of Habit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102118-victim-of-habit.vtes):

```kotlin
ability "hunt" {
  act hunt undirected { stealth(+1) }
  requires this == self
  target c: card in ash_heap(you.prey) where count_named(ash_heap(you.prey), c) >= 2
  effect {
    remove_named(ash_heap(you.prey), c, 2)
    gain_blood(self, 3)
  }
}
```

### remove_named_everywhere

The card and every vampire with its name in any crypt, uncontrolled region or ash heap are removed from the game, then every crypt is shuffled (The Name Forgotten).

```kotlin
remove_named_everywhere(card: card)
```

- `card`: a card

As in [The Name Forgotten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101263-name-forgotten-the.vtes):

```kotlin
remove_named_everywhere(b)
```

### remove_random_from_game

Remove that many cards of a zone from the game at random; `library_only`: library cards only (The Gate of Acheron: "remove a library card at random in their ash heap from the game").

```kotlin
remove_random_from_game(zone: zone, amount: int, library_only: bool?)
```

- `zone`: a place for cards, as `hand(you)`
- `amount`: a number
- `library_only`: true or false, can be left out

As in [The Gate of Acheron](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102290-gate-of-acheron-the.vtes):

```kotlin
remove_random_from_game(ash_heap(turn_player), self.counters_of("gate") - k, library_only: true)
```

### replace_after_combat

The card, burned or discarded from hand, is replaced only once the combat ends, its owner's hand short until then (The Death of My Conscience: "do not replace these cards until after combat").

```kotlin
replace_after_combat(card: card)
```

- `card`: a card

As in [Masque of Judas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101181-masque-of-judas.vtes) and [The Death of My Conscience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100507-death-of-my-conscience-the.vtes):

```kotlin
replace_after_combat(c1)
replace_after_combat(c2)
```

### return_action_card

The action card of the current action returns to its owner's hand (Red Herring).

```kotlin
return_action_card()
```

As in [Red Herring](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101573-red-herring.vtes):

```kotlin
return_action_card()
return_action_card()
```

### return_from_storage

A vampire stored on a card goes back into play, in the region it left, locked if locked is true (Descent into Darkness).

```kotlin
return_from_storage(card: card, locked: bool?)
```

- `card`: a card
- `locked`: true or false, can be left out

As in [Descent into Darkness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100528-descent-into-darkness.vtes):

```kotlin
return_from_storage(v, locked: self.counters_of("superior") == 0)
```

### reveal

Show the card to all players (it goes into every player's known facts).

```kotlin
reveal(card: card)
```

- `card`: a card

As in [Recruitment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101569-recruitment.vtes) and [The Stranger Among Us](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101881-stranger-among-us-the.vtes):

```kotlin
effect {
  choose c: card in crypt(you) {
    reveal(c)
    move_to_uncontrolled(c)
  }
  shuffle(crypt(you))
}
```

### set_counters

The card has exactly that many of its own counters (Conquer the Beast: "reset the number of counters on this card to 3"). kind: counters of that kind. Allowed in a cost to record a value as the card is played (Machine Blitz: the chosen weapon's damage, set as the strike is announced). It can be a cost.

```kotlin
set_counters(card: card, count: int, kind: string?)
```

- `card`: a card
- `count`: a number
- `kind`: the name of the counters: any word, the same wherever the card speaks of them, can be left out

As in [Elie Sansaricq](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201797-elie-sansaricq.vtes) and [Blanche Hill](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200206-blanche-hill.vtes):

```kotlin
on damage_inflicted if minion.in_combat and minion.combat_opponent == self and self.counters_of("elie_combat") < 1 {
  add_counters(minion, 1, kind: "corruption", owner: you)
  add_counters(self, 1, kind: "elie_combat")
}
on combat_ends { set_counters(self, 0, kind: "elie_combat") }
```

### shuffle

Shuffle a library or crypt.

```kotlin
shuffle(zone: zone)
```

- `zone`: a place for cards, as `hand(you)`

As in [Recruitment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101569-recruitment.vtes) and [The Stranger Among Us](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101881-stranger-among-us-the.vtes):

```kotlin
effect {
  choose c: card in crypt(you) {
    reveal(c)
    move_to_uncontrolled(c)
  }
  shuffle(crypt(you))
}
```

### shuffle_top

Shuffle the top cards of a library or crypt among themselves (Anatole: "shuffle the top 5 cards of your library").

```kotlin
shuffle_top(zone: zone, amount: int)
```

- `zone`: a place for cards, as `hand(you)`
- `amount`: a number

As in [Anatole, Prophet of Gehenna](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200079-anatole-prophet-of-gehenna.vtes):

```kotlin
ability "look" {
  when master_phase(you) if self.ready
  limit 1 per turn
  effect {
    for each c: card in top_cards(library(you), 5) { look_at(you, c) }
    shuffle_top(library(you), 5)
  }
}
static {
  intercept(self, +1)
}
```

### store

Move the card face down and out of play onto the holder (group G00028: Shilmulo Tarot); its controller can look at it. Burned with the holder. With `playable_by`, that minion can play it as if from your hand, not replaced (Echo of Harmonies \[MEL\]).

```kotlin
store(card: card, holder: card, playable_by: card?, by_any_of: methuselah?, as_if: discipline?)
```

- `card`: a card
- `holder`: a card
- `playable_by`: a card, can be left out
- `by_any_of`: a player, can be left out
- `as_if`: a Discipline, as \[aus\] or \[AUS\], can be left out

As in [Hukros](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200612-hukros.vtes) and [Research](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101607-research.vtes):

```kotlin
ability "store" {
  when unlock_phase(you)
  limit 1 per turn
  effect { choose c: card in hand(you) { store(c, self, playable_by: self) } }
}
```

### use_shared_this_turn

The minion uses a card of that shared limit this turn, as an ability with "limit 1 per turn per minion shared \<tag\>" would (Poacher's Hunting Ground: each chosen anarch).

```kotlin
use_shared_this_turn(minion: minion, tag: tag)
```

- `minion`: a minion
- `tag`: a tag, as #gun

As in [Poacher's Hunting Ground](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101404-poacher-s-hunting-ground.vtes):

```kotlin
tags location, hunting_ground, derivative
effect { put_in_play(self) }
ability {
  when unlock_phase(you)
  limit 1 per turn
  effect {
    for each v: minion in select(ready_region(you), others_tagged(#hunting_ground, except: #derivative))
        where v.is_vampire and v.sect == Anarch and not v.used_shared_this_turn(#hunting_ground) {
      use_shared_this_turn(v, #hunting_ground)
      gain_blood(v, 1)
    }
  }
}
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### aim_from_library

As the minion chooses a gun strike, the first aim card from the top of its controller's library is offered with the aims in hand, at no cost, its requirements the minion's to meet; the library is shuffled after (Mikael Birkholm, LSJ 20100511). Only in `static`.

```kotlin
aim_from_library(minion: minion)
```

- `minion`: a minion

As in [Mikael Birkholm](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200988-mikael-birkholm.vtes):

```kotlin
tags scarce
static { cannot_play_discipline_cards(self, discipline: [cel]); hand_size(you, +1) }
static { aim_from_library(self) }
```

### cannot_cancel_frenzy

The minion cannot cancel frenzy cards: no card it plays and no ability of a card on it cancels a frenzy card as it is played (Taming the Beast).

```kotlin
cannot_cancel_frenzy(minion: minion)
```

- `minion`: a minion

As in [Taming the Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101934-taming-the-beast.vtes):

```kotlin
lasting combat { cannot_cancel_frenzy(this); cannot_end_by_press(this) }
lasting combat { cannot_cancel_frenzy(this); cannot_end_by_press(this) }
```

### cannot_have_tagged

No card with the tag can be put on the minion (Iliana: "contracts cannot be placed on Iliana"): `may_hold` is false for it. Only in `static`.

```kotlin
cannot_have_tagged(minion: minion, tag: tag)
```

- `minion`: a minion
- `tag`: a tag, as #gun

As in [Lynn Thompson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200893-lynn-thompson.vtes) and [Iliana](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200626-iliana.vtes):

```kotlin
static { cannot_have_tagged(self, #haven) }
```

### cannot_play_action_cards

The minion cannot play action cards (Beast, The Leatherface of Detroit); basic actions and actions from cards in play stay open. Only in `static`.

```kotlin
cannot_play_action_cards(minion: minion)
```

- `minion`: a minion

As in [Beast, The Leatherface of Detroit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200179-beast-the-leatherface-of-detroit.vtes) and [Total Insanity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101997-total-insanity.vtes):

```kotlin
static {
  strength(self, +1)
  cannot_play_action_cards(self)
  cannot_use_equipment(self)
  cannot_have_equipment(self)
  cannot_employ(self)
}
ability "enter combat" {
  act other directed at m: methuselah where m != you
  requires this == self
  target t: minion where t.ready and t.controller == m
  effect { enter_combat(self, t) }
}
```

### cannot_play_cards

The minion cannot play cards (Fantasy World).

```kotlin
cannot_play_cards(minion: minion)
```

- `minion`: a minion

As in [Fantasy World](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100701-fantasy-world.vtes) and [Legion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101092-legion.vtes):

```kotlin
cannot_play_cards(bearer)
```

### cannot_play_discipline_cards

The minion cannot play cards requiring a Discipline (Mind of a Child), or only cards requiring that one (Blessing of Chaos), or only of that card type.

```kotlin
cannot_play_discipline_cards(minion: minion, discipline: discipline?, card_type: card_type?)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `card_type`: a card type, can be left out

As in [Shalmath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201274-shalmath.vtes) and [Al-Muntathir, God's Witness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200038-al-muntathir-god-s-witness.vtes):

```kotlin
tags scarce
static { cannot_play_discipline_cards(self, discipline: [cel]) }
ability "unlock" {
  when any_time if self.locked
  limit 1 per turn
  effect { unlock(self) }
}
```

### cannot_play_named

The minion cannot play cards of that name (Preternatural Strength: Torn Signpost).

```kotlin
cannot_play_named(minion: minion, name: string)
```

- `minion`: a minion
- `name`: the name of a card, exactly as it is printed

As in [Preternatural Strength](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101483-preternatural-strength.vtes) and [Dark Influences](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100493-dark-influences.vtes):

```kotlin
cannot_play_named(bearer, "Torn Signpost")
```

### cannot_play_tagged

The minion cannot play cards with the tag (Immense Size: grapple cards).

```kotlin
cannot_play_tagged(minion: minion, tag: tag)
```

- `minion`: a minion
- `tag`: a tag, as #gun

As in [Immense Size](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100958-immense-size.vtes):

```kotlin
limit 1 per combat per minion
when before_range
mode [vic] {
  effect { let o = opponent
    lasting combat { cannot_play_tagged(o, #grapple) } }
}
mode [VIC] {
  effect {
    let o = opponent
    lasting combat { cannot_play_tagged(o, #grapple) }
    grant_optional_press(this, 1)
  }
}
```

### combat_cards_replaced_at_unlock

Combat cards the minion plays are not replaced until its controller's next unlock phase (Nedal, The Careless). Only in `static`.

```kotlin
combat_cards_replaced_at_unlock(minion: minion)
```

- `minion`: a minion

As in [Nedal, The Careless](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201040-nedal-the-careless.vtes):

```kotlin
static { combat_cards_replaced_at_unlock(self) }
```

### delayed_discipline_replacement

Cards requiring a Discipline that the minion plays during an action are not replaced until the end of that action or until a Methuselah's hand is empty, whichever comes first (Blood Weakens). Only in `static`.

```kotlin
delayed_discipline_replacement(minion: minion)
```

- `minion`: a minion

As in [Blood Weakens](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100217-blood-weakens.vtes):

```kotlin
tags gehenna
replace until diablerie
static {
  for each m: minion where not m.diablerist_since_gehenna { delayed_discipline_replacement(m) }
}
```

### discard_action_replaced_at_unlock

A card discarded as a discard phase action is replaced only as its Methuselah's next unlock phase begins, before anything unlocks (Port Authority, ANK 20200629-2). Only in `static`.

```kotlin
discard_action_replaced_at_unlock()
```

As in [Port Authority](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101420-port-authority.vtes):

```kotlin
tags government
effect { put_in_play(self) }
static { discard_action_replaced_at_unlock() }
```

### discards_to_library

Cards the Methuselah discards may go on top of the library instead of the ash heap (Pandora's Whisper \[MYT\]).

```kotlin
discards_to_library(player: methuselah)
```

- `player`: a player

As in [Pandora's Whisper](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101349-pandora-s-whisper.vtes):

```kotlin
lasting action { discards_to_library(you) }
```

### draw_extra_on_replace

Each time the Methuselah replaces a card, they draw an additional card and discard down to their hand size (Infernal Pursuit \[CEL\], in a lasting combat); copies add up (TOM 19950921-2).

```kotlin
draw_extra_on_replace(player: methuselah)
```

- `player`: a player

As in [Infernal Pursuit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100980-infernal-pursuit.vtes):

```kotlin
mode [cel] {
  effect { press() }
}
mode [CEL] {
  effect {
    lasting combat { draw_extra_on_replace(you) }
    draw(you, 1)
  }
}
```

### every_hand_size

Every Methuselah's hand size changes (Jan Pieterzoon: "every Methuselah's hand size is reduced by 1"). Only in `static`.

```kotlin
every_hand_size(amount: int)
```

- `amount`: a number

As in [Jan Pieterzoon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200669-jan-pieterzoon.vtes) and [Aristotle de Laurent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200137-aristotle-de-laurent.vtes):

```kotlin
static if self.ready { every_hand_size(-1) }
static {
  bleed(self, +1)
}
```

### extra_replacement_draw

Each time the minion's controller draws to replace a card the minion played as an acting minion, they may draw an additional card (discard afterward), after seeing the replacement (Learjet, LSJ 20050224-4); with a delayed replacement, when it is drawn (PIB 20110718). discipline: only for cards requiring it, and played by the minion in any role (Ira Rivers: "when Ira plays a card that requires Auspex"). Only in `static`.

```kotlin
extra_replacement_draw(minion: minion, discipline: discipline?, card_type: card_type?)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `card_type`: a card type, can be left out

As in [Duality](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200391-duality.vtes) and [Learjet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101080-learjet.vtes):

```kotlin
static { extra_replacement_draw(self, discipline: [vic]) }
```

### face_down

The card is turned face down, out of play, for the scope (Dagger's and Kerrie's ranged strike: until the end of the action): it can't be used, and an effect that burns it at the end of a round or action leaves it (Baal's Bloody Talons, Cleave: LSJ 20100211-2).

```kotlin
face_down(card: card)
```

- `card`: a card

As in [Kerrie](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101039-kerrie.vtes) and [Dagger](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100487-dagger.vtes):

```kotlin
tags weapon, melee
requires this.sect == Laibon
strike "strength+1" {
  effect { damage(opponent, bearer.strength + 1) }
}
strike "strength ranged" {
  range ranged
  effect {
    damage(opponent, bearer.strength)
    lasting action { face_down(self) }
  }
}
```

### forces_withdrawal

Brinksmanship: any Methuselah who has exhausted their library and begins their unlock phase with less than a full hand must attempt to withdraw (Rulebook p. 38); a failed withdrawal ousts them at their next unlock phase, and a successful one ousts the player named. Only in `static`.

```kotlin
forces_withdrawal(player: methuselah)
```

- `player`: a player

As in [Brinksmanship](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100255-brinksmanship.vtes):

```kotlin
passes { put_in_play(self) }
static { forces_withdrawal(you) }
```

### hand_size

The Methuselah's hand size changes (Rulebook p. 16: unreplaced cards count against it). `after_round`: only once the combat is past that round (Relentless Pursuit \[POT\]: "if another round of combat starts").

```kotlin
hand_size(player: methuselah, amount: int, after_round: int?)
```

- `player`: a player
- `amount`: a number
- `after_round`: a number, can be left out

As in [Luana do Lago](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201805-luana-do-lago.vtes) and [André the Manipulator](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200081-andre-the-manipulator.vtes):

```kotlin
static { hand_size(you, +1) }
```

### immune_to_named

Cards of that name cannot choose the minion as a target (Johann Matheson: "cards named Ecstasy ... cannot target Johann").

```kotlin
immune_to_named(minion: minion, name: string)
```

- `minion`: a minion
- `name`: the name of a card, exactly as it is printed

As in [Johann Matheson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200712-johann-matheson.vtes) and [Penitent Resilience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101382-penitent-resilience.vtes):

```kotlin
static {
  immune_to_named(self, "Ecstasy")
  immune_to_named(self, "The Jones")
  immune_to_named(self, "XTC-Laced Blood")
}
```

### immune_to_tag

Cards with the tag cannot choose the minion as a target (Sire's Index Finger: "immune to frenzy cards").

```kotlin
immune_to_tag(minion: minion, tag: tag)
```

- `minion`: a minion
- `tag`: a tag, as #gun

As in [Aleister Crowley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200043-aleister-crowley.vtes) and [Sire's Index Finger](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101785-sire-s-index-finger.vtes):

```kotlin
static { immune_to_tag(self, #frenzy) }
```

### loses_abilities

The card has no effects: its abilities are not offered and its statics not read (Klaus van der Veken: "may cancel the effects of one of your prey's hunting grounds"). Only in `static`.

```kotlin
loses_abilities(card: card)
```

- `card`: a card

As in [Klaus van der Veken](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200788-klaus-van-der-veken.vtes) and [Seeds of Corruption](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101713-seeds-of-corruption.vtes):

```kotlin
ability "cancel a hunting ground" {
  when unlock_phase(any: true) if turn_player == you.prey
  limit 1 per turn
  effect { choose h: card where h.controller == you.prey and h.has_tag(#hunting_ground) { mark(self, h) } }
}
static if self.marked_card.controller == you.prey { loses_abilities(self.marked_card) }
```

### no_more

No more cards with the tag can be put in play (Blood Trade: boons). Only in `static`.

```kotlin
no_more(tag: tag)
```

- `tag`: a tag, as #gun

As in [The Fourth Cycle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100781-fourth-cycle-the.vtes) and [Blood Trade](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100215-blood-trade.vtes):

```kotlin
requires gehenna_events() >= 2
effect {
  put_in_play(self)
  for each g: card where g.in_play and (g.has_tag(#gehenna) or g.card_type == Conviction) and g != self { burn(g) }
  for each v: vampire where v.ready and v.capacity <= 3 { send_to_torpor(v) }
}
static { no_more(#gehenna) }
```

### no_more_named

No minion can play cards of that name (Veles' Hunt: "no more Veles' Hunts can be played this game").

```kotlin
no_more_named(name: string)
```

- `name`: the name of a card, exactly as it is printed

As in [Veles' Hunt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102099-veles-hunt.vtes):

```kotlin
requires this.clan == Gangrel
terms {
  choose m: minion where m.ready and m.controller == you.prey and (m.is_ally or (m.younger_than(action.acting) and not m.titled))
  on referendum_resolved if not referendum.passed { lasting game { no_more_named("Veles' Hunt") } }
}
passes { burn(m) }
```

### no_replacement_in_minion_phase

The Methuselah does not replace cards during any Methuselah's minion phase (The Meddling of Semsith): a card to replace then is replaced as that minion phase ends. A card's own "do not replace until" stands as it is (LSJ 20070320-1: the longest wins). Only in `static`.

```kotlin
no_replacement_in_minion_phase(player: methuselah)
```

- `player`: a player

As in [The Meddling of Semsith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101192-meddling-of-semsith-the.vtes):

```kotlin
terms {
  choose m: methuselah where m != you { mark_player(self, m) }
}
passes { put_in_play(self) }
static {
  hand_size(you, -1)
  no_replacement_in_minion_phase(self.marked_player)
}
ability "burn" {
  act political undirected
  requires this.is_vampire
  passes { burn(self) }
}
```

### no_replacement_while_acting

While the minion is acting, the cards it plays are not replaced until the end of the action (Skidmark, Minor Curse \[mal\]); `until_discard_phase`: until the discard phase of that turn (Minor Curse \[MAL\]). Only in `static`.

```kotlin
no_replacement_while_acting(minion: minion, until_discard_phase: bool?)
```

- `minion`: a minion
- `until_discard_phase`: true or false, can be left out

As in [Skidmark](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201295-skidmark.vtes) and [Minor Curse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101220-minor-curse.vtes):

```kotlin
static { no_replacement_while_acting(self) }
```

### no_replacement_while_unlocked

While the minion is unlocked, its controller does not replace the cards they play during their own turn until it locks or the turn ends (Hagar Stone). Only in `static`.

```kotlin
no_replacement_while_unlocked(minion: minion)
```

- `minion`: a minion

As in [Hagar Stone](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200560-hagar-stone.vtes):

```kotlin
tags black_hand
static if self.ready { hand_size(you, +1) }
static { no_replacement_while_unlocked(self) }
```

### open_hand

The Methuselah plays with an open hand: every Methuselah sees the cards in their hand (Owl Companion).

```kotlin
open_hand(player: methuselah)
```

- `player`: a player

As in [Harold Tanner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200571-harold-tanner.vtes) and [Uriel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201416-uriel.vtes):

```kotlin
static during combat if combat.involves(self) { open_hand(combat.opponent_of(self).controller) }
```

### play_from_ash_heaps

The minion may play a card of the type from another Methuselah's ash heap as if it were in its controller's hand: not replaced, and removed from the game when it would be burned (Vestgeir). Only in `static`.

```kotlin
play_from_ash_heaps(minion: minion, card_type: card_type)
```

- `minion`: a minion
- `card_type`: a card type

As in [Vestgeir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201437-vestgeir.vtes):

```kotlin
static { bleed(self, +1); play_from_ash_heaps(self, Political_Action) }
```

### random_discard_each_round

While the minion is in combat, its controller discards 1 card at random at each round's normal strike resolution (Fear of the Void Below \[DAI\]).

```kotlin
random_discard_each_round(minion: minion)
```

- `minion`: a minion

As in [Fear of the Void Below](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100711-fear-of-the-void-below.vtes):

```kotlin
random_discard_each_round(o)
```

### reactions_not_replaced

In a lasting action: reaction cards played during the minion's action are not replaced until the end of the action (Consign to Oblivion \[OBL\]).

```kotlin
reactions_not_replaced(minion: minion)
```

- `minion`: a minion

As in [Consign to Oblivion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102288-consign-to-oblivion.vtes):

```kotlin
when action_announced if action.acting == this
mode [obl] { effect { lasting action { acting_reaction_cost(this, 1) } } }
mode [OBL] {
  effect {
    lasting action {
      acting_reaction_cost(this, 1)
      reactions_not_replaced(this)
    }
  }
}
```

### replacement_source

The player may draw the replacement of a card they play from another Methuselah's library (Agaitas): only the replacement as the card is played, not a delayed one (LSJ 20020718) or an additional draw (LSJ 20011202). `face_up`: the card drawn stays face up in their hand; it goes to its owner's zones (RTR 19970425). Only in `static`.

```kotlin
replacement_source(player: methuselah, library_of: methuselah, face_up: bool?)
```

- `player`: a player
- `library_of`: a player
- `face_up`: true or false, can be left out

As in [Agaitas, The Scholar of Antiquities](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200019-agaitas-the-scholar-of-antiquities.vtes):

```kotlin
static { replacement_source(you, you.prey, face_up: true) }
```

### sees_hands

The Methuselah sees every Methuselah's hand while it lasts (Pulse of the Canaille \[aus\]: "For the remainder of this turn, you may look at all Methuselahs' hands").

```kotlin
sees_hands(player: methuselah)
```

- `player`: a player

As in [Pulse of the Canaille](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101517-pulse-of-the-canaille.vtes):

```kotlin
act other undirected { stealth(+1) }
holding_limit 1
mode [aus] {
  effect {
    for each m: methuselah where m != you { look_at_hand(you, m) }
    lasting turn { sees_hands(you) }
  }
}
mode [AUS] {
  effect { put_on(self, this) }
  static { bleed(bearer, +2) }
}
```

### sees_top

The viewer may look at the top card of the owner's "library" or "crypt" (Tusk, Grendel; Tiberius: the prey's library in your unlock phase). Information only. Only in `static`.

```kotlin
sees_top(viewer: methuselah, owner: methuselah, zone: string)
```

- `viewer`: a player
- `owner`: a player
- `zone`: a pile of cards, one of `"library"`, `"crypt"`

As in [Grendel the Worm-Eaten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200539-grendel-the-worm-eaten.vtes) and [Tusk, The Talebearer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201395-tusk-the-talebearer.vtes):

```kotlin
static if self.ready { sees_top(you, you, "crypt") }
```

### stored_names_as_superior

The minion plays cards named as the cards stored on the holder as if it had the Disciplines they require at the superior level (Inceptor). Only in `static`.

```kotlin
stored_names_as_superior(minion: minion, holder: card)
```

- `minion`: a minion
- `holder`: a card

As in [Inceptor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100969-inceptor.vtes):

```kotlin
tags unique
target v: vampire where v.capacity == 1
effect {
  put_on(self, v)
  for each c: card in select(hand(you), 3) { store(c, self) }
  for each c: card in select(ash_heap(you), 3 - count(stored(self))) { store(c, self) }
  for each c: card in select(library(you), 3 - count(stored(self))) { store(c, self) }
  shuffle(library(you))
}
static { stored_names_as_superior(bearer, self) }
```

## Values

For conditions and numbers: they change nothing.

### ash_heap

A Methuselah's ash heap.

```kotlin
ash_heap(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Mark of the Damned](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101167-mark-of-the-damned.vtes) and [Spiritual Guidance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101851-spiritual-guidance.vtes):

```kotlin
passes { for each m: methuselah { burn_pool(m, count(ash_heap(m.prey), crypt_only: true)) } }
```

### ash_heaps

Every Methuselah's ash heap, for a target there (Grasp the Ghostly: "from another Methuselah's ash heap"; a target is otherwise chosen among cards in play).

```kotlin
ash_heaps() -> a place for cards, as hand(you)
```

As in [Psychophagia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102302-psychophagia.vtes) and [Bujo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100265-bujo.vtes):

```kotlin
act hunt undirected { stealth(+1) }
target c: card in ash_heaps() where c.card_type == Ally
effect {
  remove_from_game(c)
  either { gain_blood(this, 3) }
  or { gain_blood(this, 2); unlock(this) }
}
```

### bottom

The bottom card of a zone (a crypt: Illusions of the Kindred).

```kotlin
bottom(zone: zone) -> a card
```

- `zone`: a place for cards, as `hand(you)`

As in [Illusions of the Kindred](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100954-illusions-of-the-kindred.vtes):

```kotlin
let v = vampire(bottom(crypt(you)))
let v = vampire(bottom(crypt(you)))
```

### count

How many cards a zone holds; `crypt_only`: only vampire crypt cards, not imbued (Mark of the Damned: "the number of vampires in his or her prey's ash heap"); named: only cards of that name (Botched Move); requiring: only cards requiring that Discipline (Gift of Proteus); master: only master cards (Angelica, The Canonicus).

```kotlin
count(zone: zone, crypt_only: bool?, named: string?, requiring: discipline?, master: bool?) -> a number
```

- `zone`: a place for cards, as `hand(you)`
- `crypt_only`: true or false, can be left out
- `named`: the name of a card, exactly as it is printed, can be left out
- `requiring`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `master`: true or false, can be left out

As in [Mark of the Damned](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101167-mark-of-the-damned.vtes) and [Praxis Solomon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101473-praxis-solomon.vtes):

```kotlin
passes { for each m: methuselah { burn_pool(m, count(ash_heap(m.prey), crypt_only: true)) } }
```

### count_name

The cards in the zone with that name (Static Virtue: the Aye and Orun in hand or library).

```kotlin
count_name(zone: zone, name: string) -> a number
```

- `zone`: a place for cards, as `hand(you)`
- `name`: the name of a card, exactly as it is printed

As in [Static Virtue](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101862-static-virtue.vtes):

```kotlin
and k <= count_name(hand(you), "Aye") + count_name(library(you), "Aye")
and k <= count_name(hand(you), "Orun") + count_name(library(you), "Orun") {
```

### count_named

The cards in the zone with the same name as the card (Victim of Habit).

```kotlin
count_named(zone: zone, card: card) -> a number
```

- `zone`: a place for cards, as `hand(you)`
- `card`: a card

As in [Giovanni del Georgio](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200521-giovanni-del-georgio.vtes) and [Glutton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100839-glutton.vtes):

```kotlin
ability "hunt" {
  act hunt undirected { stealth(+1) }
  requires this == self
  target c: card in ash_heap(you.prey) where count_named(ash_heap(you.prey), c) >= 2
  effect {
    remove_named(ash_heap(you.prey), c, 2)
    gain_blood(self, 3)
  }
}
```

### count_with_counters

How many vampires have counters of that kind (Carver's Meat Packing and Storage).

```kotlin
count_with_counters(kind: string) -> a number
```

- `kind`: the name of the counters: any word, the same wherever the card speaks of them

As in [Carver's Meat Packing and Storage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100303-carver-s-meat-packing-and-storage.vtes) and [Revolutionary Council](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101631-revolutionary-council.vtes):

```kotlin
effect { add_blood(v, count_with_counters("hostage")) }
```

### crypt

A Methuselah's crypt (hidden; its top card is drawn by top).

```kotlin
crypt(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Recruitment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101569-recruitment.vtes) and [Effective Management](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100616-effective-management.vtes):

```kotlin
effect {
  choose c: card in crypt(you) {
    reveal(c)
    move_to_uncontrolled(c)
  }
  shuffle(crypt(you))
}
```

### empty_crypts

How many Methuselahs still in the game have an empty crypt (Petra Resonance).

```kotlin
empty_crypts() -> a number
```

As in [Petra Resonance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101396-petra-resonance.vtes):

```kotlin
tags directed_all
requires this.clan == Malkavian and empty_crypts() == 0
act other undirected { stealth(+1) }
effect { crypt_showdown(3) }
```

### events

The events in play, every Methuselah's (`other_than`: leaving that one out).

```kotlin
events(other_than: card?) -> a place for cards, as hand(you)
```

- `other_than`: a card, can be left out

As in [The Uncoiling](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102057-uncoiling-the.vtes):

```kotlin
replace until leaves_play
on discard_phase(you) { burn_random(events(other_than: self), 1) }
ability "burn" {
  when discard_phase(any: true) if turn_player != you
  by turn_player
  limit 1 per turn
  cost {
    spend_discard_phase_action(turn_player)
    burn_pool(turn_player, count(events(other_than: self)))
  }
  effect { burn(self) }
}
```

### first_of_type

The first card of that type in a zone, working down from the top (Vast Wealth: "the first equipment you find in your library"); none if there is no such card. tag: only cards with the tag (Horrid Reality: "the first weapon").

```kotlin
first_of_type(zone: zone, card_type: card_type, tag: tag?) -> a card
```

- `zone`: a place for cards, as `hand(you)`
- `card_type`: a card type
- `tag`: a tag, as #gun, can be left out

As in [Repo Man](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101605-repo-man.vtes) and [Vast Wealth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102092-vast-wealth.vtes):

```kotlin
let v = first_of_type(library(you), Equipment, tag: #vehicle)
```

### gehenna_cards

How many Gehenna cards are in play, controlled by of if given, or by others than `other_than` (Becoming of Ennoia).

```kotlin
gehenna_cards(of: methuselah?, other_than: methuselah?) -> a number
```

- `of`: a player, can be left out
- `other_than`: a player, can be left out

As in [Emergency Powers](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100635-emergency-powers.vtes) and [Céleste Lamontagne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200259-celeste-lamontagne.vtes):

```kotlin
act other undirected { stealth(+1) }
tags unique
requires this.seraph
effect { put_on(self, this) }
static during polling if referendum.political { standing_votes(bearer, gehenna_cards()) }
on state_check if gehenna_events() == 0 { burn(self) }
```

### gehenna_events

How many Gehenna events are in play.

```kotlin
gehenna_events() -> a number
```

As in [Mukhtar Bey](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201021-mukhtar-bey.vtes) and [Fall of the Camarilla](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100695-fall-of-the-camarilla.vtes):

```kotlin
static { cannot_press_to_continue(self) }
on unlock_phase(you) if gehenna_events() >= 5 { burn(self) }
```

### hand

A Methuselah's hand.

```kotlin
hand(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Jaggedy Andy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200665-jaggedy-andy.vtes) and [Caique](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201792-caique.vtes):

```kotlin
on goes_to_torpor if vampire == self {
  discard_random(hand(you), 2)
}
```

### library

A Methuselah's library (searching it is a choice from a hidden zone).

```kotlin
library(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Zygodat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201511-zygodat.vtes) and [Hecate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200580-hecate.vtes):

```kotlin
on successful_bleed if action.acting == self {
  may { for each c: card in top_cards(library(action.target), 2) { move_to_ash_heap(c) } }
}
```

### named_in_play

A card of that name is in play, at any seat (The Mausoleum: "if the card named Ventrue Headquarters is not in play").

```kotlin
named_in_play(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Radu Bistri](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201150-radu-bistri.vtes) and [The Mausoleum, Venice](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101187-mausoleum-venice-the.vtes):

```kotlin
ability "blood" {
  when unlock_phase(you) if named_in_play("Purchase Pact")
  limit 1 per turn
  effect { gain_blood(self, 1) }
}
```

### others_tagged

Cards with the tag in play controlled by Methuselahs other than you, leaving out those with the except tag (Poacher's Hunting Ground: non-derivative hunting grounds).

```kotlin
others_tagged(tag: tag, except: tag?) -> a number
```

- `tag`: a tag, as #gun
- `except`: a tag, as #gun, can be left out

As in [Poacher's Hunting Ground](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101404-poacher-s-hunting-ground.vtes):

```kotlin
tags location, hunting_ground, derivative
effect { put_in_play(self) }
ability {
  when unlock_phase(you)
  limit 1 per turn
  effect {
    for each v: minion in select(ready_region(you), others_tagged(#hunting_ground, except: #derivative))
        where v.is_vampire and v.sect == Anarch and not v.used_shared_this_turn(#hunting_ground) {
      use_shared_this_turn(v, #hunting_ground)
      gain_blood(v, 1)
    }
  }
}
```

### random_card

A card of the zone at random (Darius Styx: "1 random card from another Methuselah's hand"); none if the zone is empty.

```kotlin
random_card(zone: zone) -> a card
```

- `zone`: a place for cards, as `hand(you)`

As in [Gerard Rafin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200510-gerard-rafin.vtes) and [Fortune Teller](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100776-fortune-teller.vtes):

```kotlin
ability "look" {
  when unlock_phase(you) if self.ready
  limit 1 per turn
  effect { look_at(you, random_card(hand(you.prey))) }
}
```

### ready_named

A ready vampire of that name is in play, whoever controls it (Aabbt Kindred: "unless Nefertiti is ready").

```kotlin
ready_named(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Valkyrie](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201423-valkyrie.vtes) and [Margaret Milliner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200917-margaret-milliner.vtes):

```kotlin
static { strength(self, +1) }
static if not ready_named("Brunhilde") { cannot_take_directed_actions(self) }
```

### select

Cards chosen from a zone, up to max (exact: exactly max, or all if fewer), by the controller or by; `library_only`: true offers only library cards, not crypt cards (Ashur Tablets).

```kotlin
select(zone: zone, max: int, by: methuselah?, exact: bool?, library_only: bool?) -> a place for cards, as hand(you)
```

- `zone`: a place for cards, as `hand(you)`
- `max`: a number
- `by`: a player, can be left out
- `exact`: true or false, can be left out
- `library_only`: true or false, can be left out

As in [Research](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101607-research.vtes) and [Scrounging](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101700-scrounging.vtes):

```kotlin
limit 1 per game per player
effect {
  put_in_play(self)
  for each c: card in select(library(you), 3, exact: true) { store(c, self) }
  shuffle(library(you))
}
```

### stored

The cards stored on a card (store).

```kotlin
stored(holder: card) -> a place for cards, as hand(you)
```

- `holder`: a card

As in [Blessing of the Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100184-blessing-of-the-beast.vtes) and [Shilmulo Tarot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101767-shilmulo-tarot.vtes):

```kotlin
holding_limit 1
target v: vampire where v.controller == you and v.clan == Ahrimane
effect {
  put_on(self, v)
  for each c: card in hand(you) where c.requires_discipline([spi]) { may { store(c, self, playable_by: v) } }
}
on state_check if self.in_play and count(stored(self)) == 0 { burn(self) }
```

### tagged_in_play

Cards with the tag in play, unique ones only if unique is true (Santaleous: "+1 bleed for each unique hunting ground in play").

```kotlin
tagged_in_play(tag: tag, unique: bool?) -> a number
```

- `tag`: a tag, as #gun
- `unique`: true or false, can be left out

As in [Santaleous](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201235-santaleous.vtes):

```kotlin
static { bleed(self, tagged_in_play(#hunting_ground, unique: true)) }
ability "cancel" {
  when as_played if played.card_type == Master
  cost { burn_blood(self, 3) }
  effect { cancel(played) }
}
```

### top

The top card of a zone (a library).

```kotlin
top(zone: zone) -> a card
```

- `zone`: a place for cards, as `hand(you)`

As in [Yong-Sun, Harmonist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201488-yong-sun-harmonist.vtes) and [Hecate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200580-hecate.vtes):

```kotlin
ability "burn crypt" {
  act other directed at m: methuselah where m == you.prey
  requires this == self
  effect { burn(top(crypt(m))) }
}
```

### top_cards

The top cards of a zone (as many as there are, up to the amount).

```kotlin
top_cards(zone: zone, amount: int) -> a place for cards, as hand(you)
```

- `zone`: a place for cards, as `hand(you)`
- `amount`: a number

As in [Zygodat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201511-zygodat.vtes) and [The Slaughterhouse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101800-slaughterhouse-the.vtes):

```kotlin
on successful_bleed if action.acting == self {
  may { for each c: card in top_cards(library(action.target), 2) { move_to_ash_heap(c) } }
}
```
