---
label: Moments
order: 71
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Moments

`when` says when a card or an ability can be used, `on` says after what something happens by itself, `replace until` how long a card is not
replaced. Behind them stands a moment. "Knows" are the names that can be used from there on: `on blocked if blocker == self`.

What is true or false at any time (it is a phase, an action is under way) is no moment but a condition, behind `if`:
[in_phase](players-turns-and-chance.md#in_phase), [in_action](actions-and-blocks.md#in_action), [in_combat](combat.md#in_combat).

## Turns and phases

### discard_phase

A Methuselah's phase (default: yours; any: every Methuselah's, "during each Methuselah's unlock phase"); as an event, its start. Binds `turn_player`, whose phase it is.

```kotlin
when discard_phase(player: methuselah?, any: bool?)
on discard_phase(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Cicatriz](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200275-cicatriz.vtes) and [Ulugh Beg, The Watcher](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201404-ulugh-beg-the-watcher.vtes):

```kotlin
on discard_phase(you) if self.ready { gain_discard_phase_action(you, 1) }
```

### discard_phase_ends

A Methuselah's discard phase has ended (default: yours). Binds `turn_player`.

```kotlin
on discard_phase_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Rachel Brandywine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201148-rachel-brandywine.vtes) and [Count Jocalo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200294-count-jocalo.vtes):

```kotlin
static { bleed(self, +1) }
on discard_phase_ends(you) if self.ready {
  may {
    for each c: card in ash_heap(you) where c.discarded_this_phase { move_to_library(c) }
    shuffle(library(you))
  }
}
```

### influence_phase

A Methuselah's phase (default: yours; any: every Methuselah's, "during each Methuselah's unlock phase"); as an event, its start. Binds `turn_player`, whose phase it is.

```kotlin
when influence_phase(player: methuselah?, any: bool?)
on influence_phase(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Ingrid Rossler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200634-ingrid-rossler.vtes) and [Arcane Library](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100081-arcane-library.vtes):

```kotlin
on influence_phase(you) if self.ready { transfers(you, +2) }
```

### influence_phase_ends

A Methuselah's influence phase has ended, after every Methuselah was done with it (default: yours): "burn this card during your influence phase" (Choir, so that Hanging Fermata comes first; ENGINE-CONV-037). Binds `turn_player`.

```kotlin
on influence_phase_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Choir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100345-choir.vtes):

```kotlin
on influence_phase_ends if self.in_play {
```

### influenced

Right after you move a vampire from your uncontrolled region to your ready region in your influence phase (Proxy Kissed), for out-of-turn master cards tagged `any_turn`. Binds vampire.

```kotlin
when influenced
```

Knows: `vampire` (a vampire).

As in [Proxy Kissed](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101504-proxy-kissed.vtes) and [The Path of Tears](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101369-path-of-tears-the.vtes):

```kotlin
tags out_of_turn, any_turn
when influenced if vampire.clan == Giovanni
effect {
  put_on(self, vampire)
  add_blood(vampire, 1)
}
static { discipline_level(bearer, [pot]); discipline_level(bearer, [for]); capacity(bearer, +1) }
```

### master_phase

A Methuselah's phase (default: yours; any: every Methuselah's, "during each Methuselah's unlock phase"); as an event, its start. Binds `turn_player`, whose phase it is.

```kotlin
when master_phase(player: methuselah?, any: bool?)
on master_phase(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Nana Buruku](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201035-nana-buruku.vtes) and [The Parthenon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101355-parthenon-the.vtes):

```kotlin
on master_phase(you) if self.ready { gain_master_phase_action(you, 1) }
static if self.ready { hand_size(you, +1) }
```

### master_phase_ends

A Methuselah's master phase has ended, after every Methuselah was done with it (default: yours; any: every Methuselah's): "at the end of the master phase" (Pere Lachaise). Binds `turn_player`.

```kotlin
on master_phase_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Winchester Mansion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102184-winchester-mansion.vtes) and [Père Lachaise, France](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101385-pere-lachaise-france.vtes):

```kotlin
tags unique, location, not_equipment_in_play
static { discipline(bearer, [DEM]) }
on master_phase_ends if not you.played_master_from_hand { burn_blood(bearer, 1) }
```

### minion_phase

A Methuselah's phase (default: yours; any: every Methuselah's, "during each Methuselah's unlock phase"); as an event, its start. Binds `turn_player`, whose phase it is.

```kotlin
when minion_phase(player: methuselah?, any: bool?)
on minion_phase(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Faithful Servant](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100692-faithful-servant.vtes) and [Dónal O'Connor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201695-donal-o-connor.vtes):

```kotlin
on minion_phase(bearer.controller) if bearer.in_torpor { gain_blood(bearer, 1) }
```

### minion_phase_ends

A Methuselah's minion phase has ended (default: yours; any: every Methuselah's). Binds `turn_player`.

```kotlin
on minion_phase_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Tori Longwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201383-tori-longwood.vtes) and [César Holfield](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200261-cesar-holfield.vtes):

```kotlin
on minion_phase_ends if whose_turn() == you and self.actions_this_turn == 0 { lock(self) }
```

### turn_begins

A Methuselah's turn begins, before the unlock phase (default: yours; any: every Methuselah's). Binds `turn_player`.

```kotlin
on turn_begins(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Caiaphas Smith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100276-caiaphas-smith.vtes) and [Antonio Delgado](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200117-antonio-delgado.vtes):

```kotlin
tags unique
strike "1R damage" {
  range ranged
  effect { damage(opponent, 1) }
}
on combat_begins if combat.involves(self) { grant_optional_maneuver(self, 1) }
on blocked if action.acting == self and blocker.is_vampire {
  let b = blocker
  on combat_ends { burn(b) }
}
static { cannot_bleed(self) }
on turn_begins if not self.locked { take_control(self, you.predator) }
```

### turn_ends

A Methuselah's turn ends, after the discard phase (default: yours; any: every Methuselah's: Carrion Coffin). Binds `turn_player`.

```kotlin
on turn_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Sonar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101824-sonar.vtes) and [NRA PAC](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101305-nra-pac.vtes):

```kotlin
replace until turn_ends
mode [pro] {
  when during_action if action.directed
  effect { intercept(+1) }
}
mode [PRO] { effect { intercept(+1) } }
```

### unlock_phase

A Methuselah's phase (default: yours; any: every Methuselah's, "during each Methuselah's unlock phase"); as an event, its start. Binds `turn_player`, whose phase it is.

```kotlin
when unlock_phase(player: methuselah?, any: bool?)
on unlock_phase(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Danielle Diron](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200316-danielle-diron.vtes) and [Wake with Evening's Freshness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102137-wake-with-evening-s-freshness.vtes):

```kotlin
on unlock_phase(you) if self.ready and self.blood == 0 { gain_blood(self, 2) }
```

### unlock_phase_ends

A Methuselah's unlock phase has ended (default: yours; any: every Methuselah's): "by the end of the unlock phase" (Anarch Revolt, LSJ 20080106). Binds `turn_player`.

```kotlin
on unlock_phase_ends(player: methuselah?, any: bool?)
```

- `player`: a player, can be left out
- `any`: true or false, can be left out

Knows: `turn_player` (a player).

As in [Anarch Revolt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100055-anarch-revolt.vtes) and [Leadership Vacuum](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101078-leadership-vacuum.vtes):

```kotlin
effect { put_in_play(self) }
on unlock_phase_ends(any: true) if turn_player.ready_vampires(sect: Anarch) == 0 { burn_pool(turn_player, 1) }
ability "burn" {
  act political undirected
  requires this.is_vampire
  passes { burn(self) }
}
```

## Playing cards

### any_time

No timing given: whenever the controller has the impulse, in any phase, action or combat, but never in an "as played" window ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Effects with no timing).

```kotlin
when any_time
```

As in [Nitidas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201061-nitidas.vtes) and [The Barrens](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100135-barrens-the.vtes):

```kotlin
ability "hand size" {
  when any_time
  cost { lock(self) }
  effect { lasting turn { hand_size(you, +1) } }
}
```

### as_played

As a card is played: only cancels and wakes ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), "As played" window).

```kotlin
when as_played
```

Knows: `played` (a card).

As in [Sudden Reversal](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101896-sudden-reversal.vtes) and [Death Seeker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100510-death-seeker.vtes):

```kotlin
tags out_of_turn
when as_played if played.card_type == Master and played.controller != you
effect { cancel(played, cost_paid: false) }
```

### card_being_played

A card is being played: its as-played window opens, and triggers here resolve before anyone may cancel it (Andrew Stuart, LSJ 20100728).

```kotlin
on card_being_played
```

Knows: `played` (a card).

As in [Andrew Stuart](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200086-andrew-stuart.vtes) and [Two Wrongs](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102052-two-wrongs.vtes):

```kotlin
on card_being_played if played.played_by == self and played.requires_discipline([tha]) {
  let t = top(library(you))
  reveal(t)
  if t.requires_discipline([tha]) {
    together {
      cancel(played)
      burn_blood(self, 1)
    }
  }
}
```

### card_burned

A card in play was burned by a minion: its opponent in combat, the minion whose card or ability burned it, or the acting minion of a directed action (Aye: "if this Laibon burns a minion, equipment, or location in play"). Not raised for the cards burned along with it. `was_ready`: the card was a ready minion (Code of Samiel: "burns a ready vampire").

```kotlin
on card_burned
```

Knows: `card` (a card), `burner` (a minion), `was_ready` (true or false).

As in [Aye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100120-aye.vtes) and [Code of Samiel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100372-code-of-samiel.vtes):

```kotlin
on card_burned if burner == bearer and bearer.sect == Laibon and self.first_named_on_bearer
```

### card_cancelled

A card has been cancelled as it was played; canceller is the Methuselah who played the cancelling card (Johannes Castelein, Victor Donaldson).

```kotlin
on card_cancelled
```

Knows: `played` (a card), `canceller` (a player).

As in [Victor Donaldson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201438-victor-donaldson.vtes) and [Johannes Castelein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200713-johannes-castelein.vtes):

```kotlin
on card_cancelled if played.name == "Golconda: Inner Peace" and played.played_by_player == you {
  may {
    move_to_library(played)
    shuffle(library(you))
  }
}
```

### card_drawn

A Methuselah draws a card from their library (Blackhorse Tanner).

```kotlin
on card_drawn
```

Knows: `drawer` (a player), `drawn` (a card).

As in [Slag](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201298-slag.vtes) and [Blackhorse Tanner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200204-blackhorse-tanner.vtes):

```kotlin
on card_drawn if self.ready and referendum_under_way() and drawer != you { look_at(you, drawn) }
```

### card_locks

A card or minion becomes locked.

```kotlin
on card_locks
```

Knows: `locked` (a card).

As in [Dreams of the Sphinx](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100588-dreams-of-the-sphinx.vtes):

```kotlin
on card_locks if locked == self {
```

### card_moved

A card on a minion was moved onto another card, in play all along (Journal of Hrorsh: "burn these counters if this card is moved"; equipment taken or stolen).

```kotlin
on card_moved
```

Knows: `card` (a card).

As in [Journal of Hrorsh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101026-journal-of-hrorsh.vtes):

```kotlin
tags unique
on action_resolved if action.acting == bearer and action.successful and bearer.clan == Salubri and action.card != self { add_counters(self, 1) }
on card_moved if card == self { remove_counters(self, self.counters) }
ability "pool" {
  when any_time if not in_action() and bearer.ready and bearer.clan == Salubri
  by bearer.controller
  limit 1 per turn
  effect {
    gain_pool(bearer.controller, self.counters)
    remove_from_game(bearer)
  }
}
```

### card_played

A card has been played (after its as-played window): "after another Gehenna event is played".

```kotlin
on card_played
```

Knows: `played` (a card).

As in [Jesse Menks](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200698-jesse-menks.vtes) and [Troglodytia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201387-troglodytia.vtes):

```kotlin
on card_played if played.has_tag(#gehenna) and played.controller == you and self.ready { unlock(self) }
```

### card_resolved

A card's effect has resolved (Deal with the Devil: "Do not replace this card until after you discard your hand", replace until `card_resolved`).

```kotlin
on card_resolved
```

Knows: `played` (a card).

As in [Deal with the Devil](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100506-deal-with-the-devil.vtes):

```kotlin
replace until card_resolved
effect {
  for each c: card in hand(you) { move_to_ash_heap(c) }
  draw_up(you)
}
```

### card_unlocks

A locked card or minion unlocks, by any effect (Vampiric Disease: "each time a vampire ... unlocks", ANK 20221210-2); an unlocked one unlocking does not (ANK 20170227).

```kotlin
on card_unlocks
```

Knows: `unlocked` (a card).

As in [The Treatment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102017-treatment-the.vtes) and [Anima Gathering](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100068-anima-gathering.vtes):

```kotlin
target v: vampire where v.ready and v.title == prince and v.bled_since_turn_of(you)
effect { put_on(self, v) }
on card_unlocks if unlocked == bearer and bearer.title == prince {
  damage(bearer, 1, unpreventable: true, environmental: true)
}
ability "burn" {
  act burn directed
  requires this == bearer
  effect { burn(self) }
}
```

### enters_play

As the card enters play (default: this card): as a window, the "as enters play" step of the entering-play pipeline, before the contest check ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Unique cards and contests); as an event, once it is in play (any: every card entering play, bound as entering: Giovanni Acceptance's "as any Giovanni enters play").

```kotlin
when enters_play(card: card?, any: bool?)
on enters_play(card: card?, any: bool?)
```

- `card`: a card, can be left out
- `any`: true or false, can be left out

Knows: `entering` (a card).

As in [Dr. Solomon Grey](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200383-dr-solomon-grey.vtes) and [Joseph DiGiaccomo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200722-joseph-digiaccomo.vtes):

```kotlin
on enters_play if entering == self { burn_pool(you, 1) }
```

### leaves_play

The card (default: this card) leaves play: burned, removed, contested or its controller ousted.

```kotlin
on leaves_play(card: card?)
```

- `card`: a card, can be left out

As in [Fall of the Camarilla](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100695-fall-of-the-camarilla.vtes) and [Bez Dunsirn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200195-bez-dunsirn.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 3
replace until leaves_play
static { sect_rewrite(Camarilla, Independent) }
```

### paying_cost

As a card's cost is paid (cost reductions: The Shard).

```kotlin
when paying_cost
```

Knows: `played` (a card).

As in [Guillermo Arsuaga](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200546-guillermo-arsuaga.vtes) and [Regina Blake](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201648-regina-blake.vtes):

```kotlin
ability "reduce" {
  when paying_cost if played.has_tag(#haven) and played.played_by == self and played.pool_cost + played.blood_cost >= 1
  effect { reduce_cost(played, 1) }
}
```

### replacing

The Methuselah (default: you) would draw to replace a card; with `instead()` a trigger replaces the draw (Visit from the Capuchin).

```kotlin
on replacing(player: methuselah?)
```

- `player`: a player, can be left out

Knows: `replaced` (a card).

As in [Visit from the Capuchin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102126-visit-from-the-capuchin.vtes) and [Shilmulo Tarot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101767-shilmulo-tarot.vtes):

```kotlin
on replacing(you) if replaced != self {
```

### state_check

A check of the table's state, made at the next step boundary after anything happened (an event raised, a lasting effect made): for "burn this card if ..." (Maleficia: `on state_check if not bearer.infernal { burn(self) }`). It fires again while its condition holds, so its body must end the condition.

```kotlin
on state_check
```

As in [Hunger Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100944-hunger-moon.vtes) and [Al-Muntathir, God's Witness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200038-al-muntathir-god-s-witness.vtes):

```kotlin
effect { put_in_play(self) }
on successful_hunt if action.hunt_gain >= 1 { move_blood_to_card(action.acting, self, 1) }
on state_check if self.counters >= 5 { burn(self) }
```

## Combat

### after_combat

After the combat resulting from a block, before the action ends or continues (Cats' Guidance \[ani\], Shadow Boxing \[OBF\]\[POT\]): the acting minion's action modifiers, the others' reactions, under sequencing; combat is the combat just ended.

```kotlin
when after_combat
```

Knows: `action` (an action), `combat` (a combat).

As in [Gold Pan Dan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200527-gold-pan-dan.vtes) and [Go-getter](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102355-go-getter.vtes):

```kotlin
ability "unlock" {
  when after_combat if combat.involves(self) and not combat.opponent_of(self).ready
  limit 1 per turn
  cost { burn_blood(self, 1) }
  effect { unlock(self) }
}
```

### after_strikes

After both combatants have chosen their strikes, before they resolve (Island of Yiaros: "usable after both combatants have chosen their strike"); cards with no timing of their own in combat are played here too.

```kotlin
when after_strikes
```

Knows: `combat` (a combat).

As in [Primal Instincts](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101485-primal-instincts.vtes) and [Sanguinary Wind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101678-sanguinary-wind.vtes):

```kotlin
mode [aus] { strike { effect { dodge() } } }
mode [AUS] {
  when after_strikes if combat.acting == this
  effect { rechoose_strike(this) }
}
```

### before_range

Before range is determined (Rulebook p. 29, step 1): sequencing as in combat, the acting minion first. It opens after the range-setting effects that hold for the round already applied ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Setting the range).

```kotlin
when before_range
```

Knows: `combat` (a combat).

As in [Inflict](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100982-inflict.vtes) and [Expiate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100674-expiate.vtes):

```kotlin
when before_range
effect { lasting combat { reflect_damage(this, inflict: true) } }
```

### before_strikes

After range is determined, before strikes are chosen (Immortal Grapple).

```kotlin
when before_strikes
```

Knows: `combat` (a combat).

As in [Sanguinary Wind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101678-sanguinary-wind.vtes) and [Blood of Acid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100203-blood-of-acid.vtes):

```kotlin
mode [cel] {
  when before_strikes
  effect { lasting round { undodgeable_strikes(this) } }
}
mode [CEL] {
  when after_strikes
  effect { lasting round { undodgeable_strikes(this) } }
}
```

### blood_gained

Any time cards of the card's type are played in combat (but the maneuver, press and additional strike steps) or in an action, after its resolution and a diablerie included: the condition says whose blood gain it answers (Slake the Thirst).

```kotlin
when blood_gained
```

As in [Slake the Thirst](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101797-slake-the-thirst.vtes):

```kotlin
requires this.clan == Blood_Brother
mode [san] [COMBAT] {
  when blood_gained if this.gained_blood_in_combat
  target b: vampire where b.ready and b != this and b.clan == Blood_Brother and b.same_circle(this)
  effect { slake(b, this, in_combat: true) }
}
mode [SAN] [ACTION MODIFIER] {
  when blood_gained if action.acting == this and this.gained_blood_in_action
  target b: vampire where b.ready and b != this and b.clan == Blood_Brother and b.same_circle(this)
  effect { slake(b, this) }
}
```

### blood_reduced_to_zero

A vampire in combat has lost its last blood, from any source, checked at the step boundaries of the combat and as it ends; not one that entered combat with none (Anathema, RTR 19980623). opponent: the opposing minion.

```kotlin
on blood_reduced_to_zero
```

Knows: `minion` (a minion), `opponent` (a minion).

As in [Anathema](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100060-anathema.vtes):

```kotlin
requires this.title in {prince, justicar}
terms { choose v: vampire where v.ready }
passes { put_on(self, v) }
on blood_reduced_to_zero if minion == bearer {
  if self.in_play {
    let cap = bearer.capacity
    let who = opponent.controller
    burn(bearer)
    gain_pool(who, cap)
  }
}
```

### burned_in_combat

A minion is burned during combat.

```kotlin
on burned_in_combat
```

Knows: `minion` (a minion), `combat` (a combat).

As in [Angela Decker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200090-angela-decker.vtes) and [Mr. Noir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201016-mr-noir.vtes):

```kotlin
on burned_in_combat if minion == self { burn_pool(you, 2) }
```

### combat

During combat: a combat card with it is usable at any time in combat, in every step but those for maneuvers, presses and additional strikes (Apparition, LSJ 20010315).

```kotlin
when combat
```

Knows: `combat` (a combat), `opponent` (a minion).

As in [Lisa Noble](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200839-lisa-noble.vtes) and [Harold Tanner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200571-harold-tanner.vtes):

```kotlin
static during combat if combat.involves(self) and combat.round == 1 { strength(self, -1) }
```

### combat_begins

A combat has begun, before range is determined in its first round.

```kotlin
on combat_begins
```

Knows: `combat` (a combat).

As in [Daliah](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200308-daliah.vtes) and [Caique](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201792-caique.vtes):

```kotlin
on combat_begins if combat.involves(self) { may { gain_blood(self, 1) } }
```

### combat_ends

A combat has ended.

```kotlin
on combat_ends
```

Knows: `combat` (a combat).

As in [Boxed In](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100244-boxed-in.vtes) and [Fake Out](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100693-fake-out.vtes):

```kotlin
replace until combat_ends
effect { press() }
```

### combat_would_end

Combat would end at the end of a round with both combatants still ready (no press to continue): cards that start a new round instead (Telepathic Tracking \[AUS\], group G00142), alternating from the acting minion.

```kotlin
when combat_would_end
```

Knows: `combat` (a combat).

As in [Psyche!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101507-psyche.vtes) and [Telepathic Tracking](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101950-telepathic-tracking.vtes):

```kotlin
mode [cel] { effect { press() } }
mode [CEL] {
  when combat_would_end
  requires not combat.queued and not combat.pending_combat
  effect { queue_combat() }
}
```

### damage_dealt

A strike of the opposing minion deals damage to a minion in combat, before prevention (Improvised Flamethrower: "inflicts any damage on this minion at long range (even if it is prevented)"): the minion, the amount, whether the round is at long range and whether any of it is aggravated.

```kotlin
on damage_dealt
```

Knows: `minion` (a minion), `amount` (a number), `long_range` (true or false), `aggravated` (true or false), `combat` (a combat).

As in [Improvised Flamethrower](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100964-improvised-flamethrower.vtes) and [Abyssal Hunter](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100014-abyssal-hunter.vtes):

```kotlin
tags weapon
strike "2R aggravated" {
  limit 1 per combat
  range ranged
  effect { damage(opponent, 2, aggravated: true) }
}
on damage_dealt if minion == bearer and long_range {
  let b = bearer
  burn(self)
  damage(b, 2, aggravated: true, environmental: true)
}
```

### damage_inflicted

Damage was successfully inflicted on a minion in combat, after prevention, at the mend step (Masochism): the minion and the amount.

```kotlin
on damage_inflicted
```

Knows: `minion` (a minion), `amount` (a number).

As in [Target Leg](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101940-target-leg.vtes) and [Elie Sansaricq](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201797-elie-sansaricq.vtes):

```kotlin
tags aim, discard_two_combat_to_cancel
limit 1 per round per minion shared aim
when strike_chosen
effect {
  let o = opponent
  let r = combat.round
  on damage_inflicted if minion == o and combat.round == r {
    lasting action { maneuvers_presses_only(o) }
  }
}
```

### damage_prevention

Damage resolution, prevent step (Rulebook p. 31).

```kotlin
when damage_prevention
```

Knows: `damage` (damage), `combat` (a combat).

As in [Omaya](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201079-omaya.vtes) and [Flak Jacket](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100739-flak-jacket.vtes):

```kotlin
ability "prevent" {
  when damage_prevention if damage.target == self
  limit 1 per combat
  effect { prevent(damage, 1) }
}
```

### maneuver

When maneuvers can be played (the range step).

```kotlin
when maneuver
```

Knows: `combat` (a combat).

As in [Don Cruez, The Idealist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200362-don-cruez-the-idealist.vtes) and [Form of the Serpent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100773-form-of-the-serpent.vtes):

```kotlin
ability "maneuver" {
  when maneuver
  limit 1 per combat
  cost { burn_blood(self, 1) }
  effect { maneuver() }
}
```

### press

The press step of a round (Rulebook p. 32), for abilities: Marty Lechtansi's press "can only be used during the press step" (PIB 20150121).

```kotlin
when press
```

Knows: `combat` (a combat).

As in [Marty Lechtansi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200945-marty-lechtansi.vtes) and [Laecanus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200806-laecanus.vtes):

```kotlin
ability "press" {
  when press if combat.involves(self)
  limit 1 per combat
  cost { burn_blood(self, 1) }
  effect { press() }
}
```

### press_step

The press step of a round of combat begins (Conquer the Beast).

```kotlin
on press_step
```

Knows: `combat` (a combat).

As in [Backstep](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100125-backstep.vtes) and [Trap](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102012-trap.vtes):

```kotlin
effect {
  maneuver(long_only: true)
  let me = this
  on press_step if combat.involves(me) and combat.damage_this_round(me) >= 1 { grant_optional_press(combat.opponent_of(me), 1) }
}
```

### range_determined

The range of a round is determined, before strikes are chosen (Vampiric Disease, ANK 20210422).

```kotlin
on range_determined
```

Knows: `combat` (a combat).

As in [Lorrie Dunsirn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200859-lorrie-dunsirn.vtes) and [Vampiric Disease](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102088-vampiric-disease.vtes):

```kotlin
tags scarce, limited
static {
  sterile(self)
  strength(self, +1)
  cannot_play_reactions(self)
  cannot_have_equipment(self)
  cannot_use_equipment(self)
  cannot_employ(self)
  cannot_maneuver_to_long(self)
  cannot_end_by_press(self)
  action_cost(self, 1, non_hunt: true, pool: true)
}
on combat_begins if combat.involves(self) { mandatory_press(self) }
on range_determined if combat.involves(self) { additional_strike(self, 1, limited: true) }
```

### round_ends

The end of a round of combat, after damage resolution (Taste of Vitae, Disarm), before presses; as an event, raised as it begins (Violet Tremain).

```kotlin
when round_ends
on round_ends
```

Knows: `combat` (a combat).

As in [Taste of Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101945-taste-of-vitae.vtes) and [Righteous Aura](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101635-righteous-aura.vtes):

```kotlin
limit 1 per round per minion
when round_ends if opponent.is_vampire
requires not this.going_to_torpor and not this.being_burned
effect { gain_blood(this, combat.blood_lost_to_damage(opponent)) }
```

### strike_chosen

A minion has chosen its strike for the round: aims are played by it (Target Vitals: "only usable as this minion chooses a strike"; LSJ 20080409).

```kotlin
when strike_chosen
```

Knows: `combat` (a combat).

As in [Target Leg](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101940-target-leg.vtes) and [Target Retainer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101941-target-retainer.vtes):

```kotlin
tags aim, discard_two_combat_to_cancel
limit 1 per round per minion shared aim
when strike_chosen
effect {
  let o = opponent
  let r = combat.round
  on damage_inflicted if minion == o and combat.round == r {
    lasting action { maneuvers_presses_only(o) }
  }
}
```

### strike_damage

As the strikes' damage is resolved, before prevention, alternating from the acting minion (Twisting the Knife: "only usable as damage from a hand or melee weapon strike is resolved").

```kotlin
when strike_damage
```

Knows: `combat` (a combat).

As in [Twisting the Knife](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102051-twisting-the-knife.vtes):

```kotlin
when strike_damage if combat.inflicting(this) >= 3 and (combat.strike_of(this).hand or combat.strike_of(this).melee)
limit 1 per round per minion
mode [pot] { effect { damage(opponent, 1) } }
mode [POT] {
  effect {
    damage(opponent, 1)
    grant_optional_press(this, 1)
  }
}
```

### strike_declared

After a strike is declared, before strike resolution.

```kotlin
when strike_declared
```

Knows: `combat` (a combat).

As in [Rötschreck](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101654-rotschreck.vtes):

```kotlin
when strike_declared
```

### strike_resolved

After a pair of strikes has resolved and its damage been inflicted, before any additional strike and the press step (Shoulder Drop, ANK 20171225).

```kotlin
when strike_resolved
```

Knows: `combat` (a combat).

As in [Shoulder Drop](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101771-shoulder-drop.vtes):

```kotlin
tags grapple
limit 1 per round per minion
when strike_resolved if combat.strike_of(this).hand and combat.damage_inflicted_by(this) >= 1
effect {
  let o = combat.opponent_of(this)
  if this.ready { damage(o, 1) }
  lasting round { cannot_press(o) }
}
```

### torpor_replacement

A vampire is about to go to torpor at the mend step: cards that do something instead (Decapitate \[POT\]: burned, so it doesn't go).

```kotlin
when torpor_replacement
```

Knows: `vampire` (a vampire), `combat` (a combat).

As in [Amaranth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100043-amaranth.vtes) and [Tortured Confession](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101996-tortured-confession.vtes):

```kotlin
requires this.is_vampire and this.can_diablerise and not this.going_to_torpor and not this.being_burned
when torpor_replacement if vampire == opponent
effect { diablerize(opponent) }
```

### weapon_inflicted

A strike made with a weapon has inflicted damage, after prevention, at the mend step (Wooden Stake): the weapon and the minion it damaged.

```kotlin
on weapon_inflicted
```

Knows: `weapon` (a card), `victim` (a minion), `combat` (a combat).

As in [Spike-Thrower](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101846-spike-thrower.vtes) and [Wooden Stake](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102192-wooden-stake.vtes):

```kotlin
tags weapon
strike "1R" {
  range long
  limit 1 per round
  effect { weapon_strike(bonus: 0, ranged: true) }
}
on weapon_inflicted if weapon == self and victim.is_vampire {
  let v = victim
  lasting next_unlock { does_not_unlock(v) }
}
```

## Actions, blocks and referendums

### action_announced

As the action is announced.

```kotlin
when action_announced
```

Knows: `action` (an action).

As in [Mantle of the Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101162-mantle-of-the-moon.vtes) and [Gang Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100802-gang-tactics.vtes):

```kotlin
when action_announced if action.acting == this
effect { cannot_be_blocked(this) }
```

### action_resolved

The action has resolved ("after action resolution, if the action was successful").

```kotlin
on action_resolved
```

Knows: `action` (an action).

As in [Luke Fellows](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200881-luke-fellows.vtes) and [Herbert Westin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200591-herbert-westin.vtes):

```kotlin
on action_resolved if action.acting == self and action.kind == bleed and action.bleed_successful { unlock(self) }
```

### action_resolving

The action begins to resolve, successful or blocked: after the last reactions, before its effects, or before the block's lock and combat ("before action resolution": Forced Awakening, LSJ 19990421). Only for an `on` inside the action's own effects.

```kotlin
on action_resolving
```

Knows: `action` (an action).

As in [Ogwon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201072-ogwon.vtes) and [Forced Awakening](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100760-forced-awakening.vtes):

```kotlin
on block_failed if action.acting == self and (blocker.is_ally or blocker.is_vampire and blocker.younger_than(self)) {
  let b = blocker
  on action_resolving { burn_blood(b, 1) }
}
```

### action_taken

A minion has announced an action, before anything is played in it (Malkavian Derangement: Alternate Personality's "each time the Malkavian takes an action"; Triole's Revenge's "hunts while at full capacity").

```kotlin
on action_taken
```

Knows: `action` (an action).

As in [Evan Klein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201627-evan-klein.vtes) and [Legba](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200828-legba.vtes):

```kotlin
on action_taken if action.directed and action.targets_minion(self) {
  if not coin_flip() { end_action(fails: true) }
}
```

### after_resolution

After resolution of the action.

```kotlin
when after_resolution
```

Knows: `action` (an action), `referendum` (a referendum).

As in [Esteem](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100664-esteem.vtes) and [Political Backlash](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101413-political-backlash.vtes):

```kotlin
when after_resolution if action.successful and action.directed and action.target.has_edge
effect { gain_edge(you) }
```

### before_referendum

A political action is successful, before its referendum (Yawp Court); if the acting vampire is not ready after it, there is no referendum.

```kotlin
when before_referendum
```

Knows: `action` (an action).

As in [Yawp Court](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102199-yawp-court.vtes):

```kotlin
tags unique, location, kept_after_new_combat
requires you.ready_vampires(sect: Sabbat) >= 1
effect { put_in_play(self) }
ability "enter combat" {
  when before_referendum
  target s: vampire where s.ready and not s.locked and s.controller == you and s.sect == Sabbat and s != action.acting
  cost { lock(self) }
  effect {
    lock(s)
    let a = action.acting
    on combat_ends if combat.ready_at_end(a) { damage(s, 2, environmental: true) }
    enter_combat(s, a)
  }
}
```

### before_votes_cast

The polling step, before any vote or ballot is cast (Rulebook p. 28: cards usable "before votes and ballots are cast"; Closed Session).

```kotlin
when before_votes_cast
```

Knows: `action` (an action), `referendum` (a referendum).

As in [Igoli's Loyalty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100950-igoli-s-loyalty.vtes) and [Disarming Presence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100550-disarming-presence.vtes):

```kotlin
requires this.clan == Ishtarri
when before_votes_cast
effect { igoli(this) }
```

### bleed_about_to_succeed

The bleed is about to be successful, just before it resolves: triggers here may still change its amount (Spying Mission's +2).

```kotlin
on bleed_about_to_succeed
```

Knows: `action` (an action).

As in [Spying Mission](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101857-spying-mission.vtes):

```kotlin
on bleed_about_to_succeed if action.acting == bearer and action.target == self.linked {
```

### bleed_would_succeed

A bleed would be successful (for 1 or more): after action modifiers, once the other Methuselahs have declined to block and to play reactions, for the acting Methuselah (Spying Mission \[OBF\], FAQ p. 50); nothing else is played until the action resolves (LSJ 19980105).

```kotlin
when bleed_would_succeed
```

Knows: `action` (an action).

As in [Andre LeRoux](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200080-andre-leroux.vtes) and [Dis Pater](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100548-dis-pater.vtes):

```kotlin
ability "bleed" {
  when bleed_would_succeed if action.acting.is_vampire and action.acting.controller == you and action.bleed_amount >= 1
  limit 1 per action
  effect {
    bleed(-1)
    let a = self
    lasting turn { bleed(a, +2) }
  }
}
```

### block_attempted

A minion has declared a block attempt (state B, Rulebook p. 26).

```kotlin
when block_attempted
```

Knows: `action` (an action), `blocker` (a minion).

As in [Stygian Shroud](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102282-stygian-shroud.vtes) and [Forced Confessional](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102250-forced-confessional.vtes):

```kotlin
when block_attempted if action.acting == this
mode [obl] { effect { intercept(action.blocker, -1) } }
mode [OBL] {
  effect {
    burn_blood(this, 1)
    block_fails()
  }
}
```

### block_failed

A block attempt failed (Rigby: "if Rigby attempts to block ... and fails").

```kotlin
on block_failed
```

Knows: `action` (an action), `blocker` (a minion).

As in [Rigby, Crusade Vanguard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201190-rigby-crusade-vanguard.vtes) and [Gracis Nostinus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200532-gracis-nostinus.vtes):

```kotlin
on block_failed if blocker == self and action.acting.sect == Sabbat {
  choose b: vampire where b.ready and b.controller == you.predator and b.title == bishop and b.blood < b.capacity {
    move_blood(self, b, 1)
  }
}
```

### blocked

A block attempt succeeded.

```kotlin
on blocked
```

Knows: `action` (an action), `blocker` (a minion).

As in [Assad Salhoum](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200147-assad-salhoum.vtes) and [Aelswith, The Irresistible](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201735-aelswith-the-irresistible.vtes):

```kotlin
on blocked if blocker == self { gain_blood(self, 1) }
```

### blocked_before_resolution

The action is blocked, before block resolution.

```kotlin
when blocked_before_resolution
on blocked_before_resolution
```

Knows: `action` (an action), `blocker` (a minion).

As in [Change of Target](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100323-change-of-target.vtes) and [Horrific Countenance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100936-horrific-countenance.vtes):

```kotlin
when blocked_before_resolution if action.acting == this
effect {
  unlock(this)
  end_action(successful: false)
  lasting turn { cannot_repeat_action(this, action) }
}
```

### blocks_declined

State C of the action: blocks declined by all (Rulebook p. 26).

```kotlin
when blocks_declined
```

Knows: `action` (an action).

As in [Archon Investigation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100085-archon-investigation.vtes) and [Bait and Switch](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102218-bait-and-switch.vtes):

```kotlin
tags out_of_turn
when blocks_declined if action.kind == bleed and action.target == you and action.bleed_amount >= 4
target v: minion where v == action.acting
effect {
  burn(v)
  end_action(successful: false)
}
```

### blood_would_gain

During an action, a vampire would gain blood: from a hunt, a diablerie, a steal, or any card's effect, outside combat, before the gain (ENGINE-CONV-042). Every Methuselah in sequencing order may play a card that replaces the gain (Final Loosening \[aus\]: "Only usable if the acting vampire would gain 1 or more blood. Instead, ..."), the acting one action modifiers, the others reactions; abilities too (Azrael). Binds gainer and gained (the blood it would gain), and the action.

```kotlin
when blood_would_gain
```

Knows: `gainer` (a vampire), `gained` (a number), `action` (an action).

As in [Azrael](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200156-azrael.vtes) and [Final Loosening](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100730-final-loosening.vtes):

```kotlin
static { cannot_end_by_press(self) }
ability "move blood" {
  when blood_would_gain if gainer == self and action.acting == self and action.kind == hunt and gained >= 1
  limit 1 per action
  target v: vampire where v.ready and v.controller == self.controller and v != self
  effect {
    replace_gain(1)
    gain_blood(v, 1)
  }
}
```

### during_action

Any time during an action (action modifiers, reactions).

```kotlin
when during_action
```

Knows: `action` (an action).

As in [Lisette Vizquel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200842-lisette-vizquel.vtes) and [Iniko, The Black Lion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200636-iniko-the-black-lion.vtes):

```kotlin
static during during_action if action.diablerie { intercept(self, +1) }
```

### polling

The polling step of a referendum.

```kotlin
when polling
```

Knows: `action` (an action), `referendum` (a referendum).

As in [Surprise Influence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101909-surprise-influence.vtes) and [Ominous Chorus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102278-ominous-chorus.vtes):

```kotlin
when polling if referendum.political
effect { votes(this, 2) }
```

### referendum_cancelled

A referendum was cancelled (Johannes Castelein: "a referendum he calls is canceled"); caller: the vampire that called it; canceller: the Methuselah whose effect cancelled it.

```kotlin
on referendum_cancelled
```

Knows: `caller` (a minion), `canceller` (a player).

As in [Johannes Castelein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200713-johannes-castelein.vtes):

```kotlin
on card_cancelled if played.played_by == self and (played.card_type == Political_Action) {
  burn_pool(canceller, 2)
}
on referendum_cancelled if caller == self { burn_pool(canceller, 2) }
```

### referendum_resolved

The referendum's results are tallied ("once results are tallied": Hartmut Stover).

```kotlin
on referendum_resolved
```

Knows: `action` (an action), `referendum` (a referendum).

As in [Armin Brenner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200138-armin-brenner.vtes) and [Sybren van Oosten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201570-sybren-van-oosten.vtes):

```kotlin
on referendum_resolved if referendum.caller == self and referendum.passed { may { gain_pool(you, 1) } }
```

### successful_bleed

A bleed was successful, for 1 or more.

```kotlin
on successful_bleed
```

Knows: `action` (an action).

As in [Fotini Katsikaris](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201751-fotini-katsikaris.vtes) and [Doctor Streck](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200351-doctor-streck.vtes):

```kotlin
on successful_bleed if action.acting == self { lasting turn { hand_size(you, +1) } }
```

### successful_hunt

A vampire has successfully hunted.

```kotlin
on successful_hunt
```

Knows: `action` (an action).

As in [Hunger Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100944-hunger-moon.vtes) and [Eddie Gaines](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200400-eddie-gaines.vtes):

```kotlin
effect { put_in_play(self) }
on successful_hunt if action.hunt_gain >= 1 { move_blood_to_card(action.acting, self, 1) }
on state_check if self.counters >= 5 { burn(self) }
```

## What happens to minions, blood and pool

### awarded

This trophy is placed on a vampire (Rulebook p. 41: awarded for burning a Red List minion); binds the vampire as minion.

```kotlin
on awarded
```

Knows: `minion` (a minion).

As in [Trophy: Discipline](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102030-trophy-discipline.vtes) and [Trophy: Clan Respect](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102028-trophy-clan-respect.vtes):

```kotlin
tags trophy
effect { put_in_play(self) }
on awarded { choose_discipline(self) }
static { discipline_as_superior(bearer, self.chosen_discipline) }
```

### bearer_burned

The minion this card is on is burned (not removed from the game). The card is not burned with it: it is kept aside, in play, until this trigger has run, which must then put it somewhere (Soul Gem of Etrius).

```kotlin
on bearer_burned
```

Knows: `minion` (a minion).

As in [Potio Martyrium](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101425-potio-martyrium.vtes) and [The Name Forgotten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101263-name-forgotten-the.vtes):

```kotlin
on bearer_burned if in_combat() {
```

### becomes_anarch

A vampire becomes Anarch: by the action to become Anarch, or an effect that sets its sect (Hackerspace).

```kotlin
on becomes_anarch
```

Knows: `vampire` (a vampire).

As in [Hackerspace](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100876-hackerspace.vtes):

```kotlin
on becomes_anarch if vampire.controller == you { add_counters(self, 1) }
```

### becomes_liaison

A vampire becomes a liaison (Rise of the Nephtali).

```kotlin
on becomes_liaison
```

Knows: `vampire` (a vampire).

As in [Rise of the Nephtali](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101639-rise-of-the-nephtali.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 1
replace until becomes_liaison
effect { put_in_play(self) }
ability "liaison" {
  act other undirected
  requires this.is_vampire and this.sect == Independent
  effect { make_liaison(this) }
}
```

### being_ousted

A Methuselah is about to be ousted ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Boons and ousting): out-of-turn cards that keep them in the game (Life Boon).

```kotlin
when being_ousted
```

Knows: `ousted` (a player).

As in [Life Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101103-life-boon.vtes) and [Extremis Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100676-extremis-boon.vtes):

```kotlin
when being_ousted if ousted != you
```

### blood_hunt_burns

A blood hunt referendum has passed and would burn the vampire (Lay Low): played instead of the burn, by the vampire's controller; the other Methuselahs then play out-of-turn master cards there (Absolution of the Diabolist).

```kotlin
when blood_hunt_burns
```

Knows: `vampire` (a vampire).

As in [Count Zaroff](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200297-count-zaroff.vtes) and [Gangrel Conspiracy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100805-gangrel-conspiracy.vtes):

```kotlin
ability "cancel" {
  when blood_hunt_burns if vampire == self
  cost { burn_pool(you, 1) }
  effect {
    cancel_blood_hunt()
    move_to_uncontrolled(self)
  }
}
```

### diablerie

A vampire has committed diablerie.

```kotlin
on diablerie
```

Knows: `diablerist` (a vampire), `victim` (a vampire).

As in [Marta](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200941-marta.vtes) and [Sandra White](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201232-sandra-white.vtes):

```kotlin
on diablerie if diablerist == self and self.younger_than(victim) { may { gain_blood(self, 1) } }
```

### diablerie_begins

As a vampire is diablerised, before the diablerist takes its blood, for the diablerist's controller (Ritual of the Bitter Rose: the victim's blood is still on it, ENGINE-CONV-031).

```kotlin
when diablerie_begins
```

Knows: `diablerist` (a vampire), `victim` (a vampire).

As in [Ritual of the Bitter Rose](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101642-ritual-of-the-bitter-rose.vtes):

```kotlin
when diablerie_begins if diablerist == this
effect {
  for each v: vampire where v.controller == you and v.ready { gain_blood(v, victim.blood) }
}
```

### edge_burned_for_vote

A Methuselah burns the Edge for a vote in a referendum (Melissa Barton).

```kotlin
on edge_burned_for_vote
```

Knows: `player` (a player).

As in [Melissa Barton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200973-melissa-barton.vtes) and [Vincent Day, Paladin and Paragon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201448-vincent-day-paladin-and-paragon.vtes):

```kotlin
on edge_burned_for_vote { gain_blood(self, 1) }
```

### edge_gained

A Methuselah gains the Edge anew (from another or the central area).

```kotlin
on edge_gained
```

Knows: `gainer` (a player).

As in [Curse of Nitocris](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100483-curse-of-nitocris.vtes) and [Form of Corruption](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100770-form-of-corruption.vtes):

```kotlin
tags unique
effect {
  choose m: methuselah {
    together {
      put_in_play(self)
      take_control(self, m)
    }
  }
}
on unlock_phase(you) { burn_pool(you, 1) }
on edge_gained { choose m: methuselah { take_control(self, m) } }
```

### edge_lost

A Methuselah lost the Edge: another gained it, or it was burned (Sennadurek); raised at the next step boundary.

```kotlin
on edge_lost
```

Knows: `loser` (a player).

As in [Sennadurek](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201263-sennadurek.vtes):

```kotlin
tags black_hand, scarce
on edge_lost if whose_turn() != you {
  unlock(self)
  may { look_at_hand(you, loser) }
}
```

### employed_by_effect

A minion recruits an ally or employs a retainer other than by an action (Pack Alpha, Piper): the minion and the card (Baba Yaga, PIB 20150105-2).

```kotlin
on employed_by_effect
```

Knows: `minion` (a minion), `card` (a card).

As in [Baba Yaga, the Iron Hag](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200157-baba-yaga-the-iron-hag.vtes):

```kotlin
on employed_by_effect if minion == self and self.counters_of("unlocked") == 0 {
```

### equipped_from_hand

A minion is equipped with an equipment card from a hand other than by an equip action of its own (Concealed Weapon), at no reduced price (Topaz, PIB 20150105-2).

```kotlin
on equipped_from_hand
```

Knows: `equipper` (a card), `equipment` (a card).

As in [Synner-G](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201332-synner-g.vtes) and [Vulture](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201460-vulture.vtes):

```kotlin
on action_resolved if action.acting == self and action.kind == equip and action.successful and action.equips_from_hand
    and action.card.has_tag(#electronic) {
  may { unlock(self) }
}
on equipped_from_hand if equipper == self and equipment.has_tag(#electronic) {
  may { unlock(self) }
}
```

### goes_to_torpor

A vampire goes to torpor.

```kotlin
on goes_to_torpor
```

Knows: `vampire` (a vampire).

As in [Julius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200737-julius.vtes) and [Hasina Kesi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200577-hasina-kesi.vtes):

```kotlin
on goes_to_torpor if vampire == self { burn(self) }
```

### infernal_unlock_paid

A Methuselah burned 1 pool to unlock an infernal minion in their unlock phase (Rulebook p. 41; Ruins of Charizel).

```kotlin
on infernal_unlock_paid
```

Knows: `payer` (a player).

As in [Ruins of Charizel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101659-ruins-of-charizel.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
on infernal_unlock_paid if payer == you { add_counters(self, 1) }
ability "reduce bleed" {
  when during_action if action.kind == bleed and action.target == you and self.counters >= 1
  limit 1 per action
  target x: int where x >= 1 and x <= self.counters
  cost { remove_counters(self, x) }
  effect { bleed(action.acting, 0 - x) }
}
on discard_phase(you.predator) { remove_counters(self, self.counters) }
```

### leaves_torpor

A vampire moves from torpor to the ready region (any way).

```kotlin
on leaves_torpor
```

Knows: `vampire` (a vampire).

As in [Torpid Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101994-torpid-blood.vtes) and [Augury of Doom](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102310-augury-of-doom.vtes):

```kotlin
tags gehenna
replace until leaves_torpor
static {
  for each v: vampire where v.in_torpor { action_cost(v, +1) }
  rescue_cost(+1, older_only: true)
}
```

### methuselah_ousted

A Methuselah has been ousted (Absimiliard's Army). player: in "replace until", only that Methuselah's ousting (The Rising: "until your prey is ousted").

```kotlin
on methuselah_ousted(player: methuselah?)
```

- `player`: a player, can be left out

Knows: `ousted` (a player).

As in [The Rising](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101640-rising-the.vtes) and [Khabar: Glory](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101043-khabar-glory.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 2
replace until methuselah_ousted(you.prey)
effect { put_in_play(self) }
static { no_pool_gain_own_turn() }
```

### minion_burned

A minion was burned from play (Tension in the Ranks). `was_ready`: it was in the ready region; `former_controller`: who controlled it.

```kotlin
on minion_burned
```

Knows: `minion` (a minion), `was_ready` (true or false), `former_controller` (a player).

As in [The Capuchin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200242-capuchin-the.vtes) and [Sundervere, The Devil Brahmin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201324-sundervere-the-devil-brahmin.vtes):

```kotlin
static { bleed(self, +1); hand_size(you, +2); intercept(self, +1) }
on minion_burned if minion == self {
  move_to_uncontrolled(self)
  next_influence_transfers(former_controller, 3)
}
```

### minion_removed

A minion in play was removed from the game as its Methuselah was ousted (The Black Throne, ANK 20180129-2); the cards it had are read with `had_tagged`.

```kotlin
on minion_removed
```

Knows: `minion` (a minion), `was_ready` (true or false).

As in [Priority Contract](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101487-priority-contract.vtes) and [The Black Throne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100172-black-throne-the.vtes):

```kotlin
on minion_removed if was_ready and (minion == bearer or minion == self.last_bearer) { may { gain_pool(you, 3) } }
```

### pool_gained

A Methuselah gains pool, from any effect (The Realm of the Black Sun).

```kotlin
on pool_gained
```

Knows: `gainer` (a player).

As in [The Realm of the Black Sun](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101562-realm-of-the-black-sun-the.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
on pool_gained if gainer == you.prey and in_phase("master", you.prey) { may { gain_pool(you, 1) } }
ability "burn" {
  act burn directed { if this.titled { stealth(-1) } }
  effect { burn(self) }
}
```

### pool_lost

A Methuselah loses pool, burned or paid (Conniver, Poison Pill).

```kotlin
on pool_lost
```

Knows: `loser` (a player), `amount` (a number), `turn_player` (a player).

As in [Poison Pill](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101406-poison-pill.vtes) and [Conniver](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100407-conniver.vtes):

```kotlin
when before_votes_cast
effect {
  let p = you
  let a = action.acting.controller
  on pool_lost if loser == p and referendum.passed { burn_pool(a, amount) }
}
```

### retainer_burned

A retainer employed by a minion was burned (Cursed Abattoir: "a zombie (ally or retainer) you control"); `former_controller`: who controlled its employer.

```kotlin
on retainer_burned
```

Knows: `retainer` (a card), `former_controller` (a player).

As in [Cursed Abattoir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102313-cursed-abattoir.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
on minion_burned if former_controller == you and minion.of_kind("zombie") { may { add_counters(self, 1) } }
on retainer_burned if former_controller == you and retainer.of_kind("zombie") { may { add_counters(self, 1) } }
ability "bleed" {
  when during_action if action.kind == bleed and action.acting.controller == you and action.acting.is_ally
    and action.acting.of_kind("zombie")
  limit 1 per action
  cost { remove_counters(self, 1) }
  effect { bleed(action.acting, +1) }
}
```

### titled_leaves_ready

A ready titled vampire has just been burned or sent to torpor: out-of-turn master cards of the other Methuselahs (Leadership Vacuum).

```kotlin
when titled_leaves_ready
```

Knows: `leaving` (a minion).

As in [Leadership Vacuum](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101078-leadership-vacuum.vtes):

```kotlin
when titled_leaves_ready if leaving.controller != you
```

### titled_to_torpor

A titled vampire goes to torpor (The New Inquisition).

```kotlin
on titled_to_torpor
```

Knows: `vampire` (a vampire).

As in [The New Inquisition](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101279-new-inquisition-the.vtes):

```kotlin
replace until titled_to_torpor
```

### vampire_burned

A vampire has just burned another by diablerie, before the blood hunt, for the burner's controller (Soul Stealing \[nec\], RTR 19991206).

```kotlin
when vampire_burned
```

Knows: `burner` (a vampire), `burned` (a vampire).

As in [Subdued by the Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101890-subdued-by-the-blood.vtes) and [Rebirth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101565-rebirth.vtes):

```kotlin
tags out_of_turn, trifle, any_turn
when vampire_burned if burned.is_vampire and burned.capacity > 2 * burner.capacity
effect {
  let d = burner
  let v = burned
  move_to_ready(v)
  move_blood(d, v, d.blood)
  remove_from_game(d)
}
```

### would_burn

A controlled vampire would be burned: by aggravated damage in combat, or by a diablerie, before the diablerist takes its blood (Reform Body); its controller may play cards. Binds vampire. Not for a blood hunt (LSJ 20010814-4).

```kotlin
when would_burn
```

Knows: `vampire` (a vampire).

As in [Reform Body](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101581-reform-body.vtes) and [Byzar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200229-byzar.vtes):

```kotlin
when would_burn if vampire == this
mode [vic] { effect { torpor_instead_of_burn() } }
mode [VIC] {
  effect {
    torpor_instead_of_burn()
    gain_blood(this, 2)
  }
}
```
