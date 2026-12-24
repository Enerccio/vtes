---
label: Of an action
order: 97
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of an action

The action under way: `action`.

## acting

The acting minion.

```kotlin
action.acting -> a minion
```

As in [Aelswith, The Irresistible](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201735-aelswith-the-irresistible.vtes) and [Iniko, The Black Lion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200636-iniko-the-black-lion.vtes):

```kotlin
on blocked if action.acting == self { burn_pool(blocker.controller, 1) }
```

## attempted_block_by

The minion is the blocker or has attempted to block this action, whether the attempt failed or not (Blessing of Chaos, LSJ 20080818).

```kotlin
action.attempted_block_by(minion: minion) -> true or false
```

- `minion`: a minion

As in [Maskini](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200953-maskini.vtes) and [Gwyedd](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200556-gwyedd.vtes):

```kotlin
on action_resolved if action.acting == self and not action.successful { burn_blood(self, 1) }
on action_resolved if action.attempted_block_by(self) and action.blocker != self { burn_blood(self, 1) }
```

## attempting

A block attempt is under way (state B, Rulebook p. 26), not yet resolved.

```kotlin
action.attempting -> true or false
```

As in [Watch Commander](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102154-watch-commander.vtes) and [Dirk](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200347-dirk.vtes):

```kotlin
requires this.black_hand
when during_action if action.directed and action.attempting and action.blocker == this
effect { intercept(+1) }
```

## basic

The rulebook's own action (Rulebook pp. 20-23), not one an action card or a card in play gives (Igo the Hungry: "the default rulebook hunt action", PIB 20150820-2).

```kotlin
action.basic -> true or false
```

As in [Igo the Hungry](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200625-igo-the-hungry.vtes) and [Zöe](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201509-zoe.vtes):

```kotlin
static during during_action if action.kind == hunt and action.basic and action.acting == self { stealth(self, -1) }
```

## bleed_amount

The bleed amount as it stands now, with every modifier.

```kotlin
action.bleed_amount -> a number
```

As in [Archon Investigation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100085-archon-investigation.vtes) and [Andre LeRoux](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200080-andre-leroux.vtes):

```kotlin
tags out_of_turn
when blocks_declined if action.kind == bleed and action.target == you and action.bleed_amount >= 4
target v: minion where v == action.acting
effect {
  burn(v)
  end_action(successful: false)
}
```

## bleed_payer

Who burns the pool for the bleed: its target, unless a card says otherwise (Major Boon).

```kotlin
action.bleed_payer -> a player
```

As in [Major Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101145-major-boon.vtes):

```kotlin
tags out_of_turn, boon
when blocks_declined if action.kind == bleed and action.target != you and action.acting.controller != you
  and action.bleed_amount >= 1 and action.bleed_payer == action.target
effect {
  put_in_play(self)
  mark_player(self, action.target)
  bleed_payer(you, self)
}
ability "boon" {
  when blocks_declined if action.kind == bleed and action.target == you and action.bleed_payer == you and action.bleed_amount >= 1
  cost { burn(self) }
  effect { bleed_payer(self.marked_player) }
}
```

## bleed_successful

A bleed whose amount was 1 or more on success (Rulebook p. 20, FAQ p. 46); an action card's effect runs after the bleed itself resolved.

```kotlin
action.bleed_successful -> true or false
```

As in [Forgery](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100768-forgery.vtes) and [Luke Fellows](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200881-luke-fellows.vtes):

```kotlin
requires this.capacity >= 5
act bleed directed
effect { if action.bleed_successful { gain_blood(this, 1) } }
```

## block_combat_cancelled

The block's combat is cancelled (a slave took it, Ghoul Escort): the acting minion is no longer about to enter combat with the blocker (Obedience, ANK 20171212).

```kotlin
action.block_combat_cancelled -> true or false
```

As in [Obedience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101309-obedience.vtes):

```kotlin
when blocked_before_resolution if blocker == this and action.acting.younger_than(this) and not action.block_combat_cancelled
mode [dom] {
  effect {
    unlock(action.acting)
    cannot_repeat_action(action.acting, action)
    end_action()
  }
}
mode [DOM] {
  effect {
    cannot_repeat_action(action.acting, action)
    end_action()
  }
}
```

## block_count

How many successful blocks this action has had so far (Forced Awakening).

```kotlin
action.block_count -> a number
```

As in [Forced Awakening](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100760-forced-awakening.vtes) and [WMRH Talk Radio](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102189-wmrh-talk-radio.vtes):

```kotlin
requires this.locked
effect {
  wake(this)
  let w = this
  let n = action.block_count
  on action_resolving if not action.blocked_by(w, since: n) { burn_blood(w, 1) }
}
```

## block_decided

The Methuselah has declined to block the action or has a block attempt under way or made (Netwar \[aus\]: the target declares first, LSJ 20100507).

```kotlin
action.block_decided(player: methuselah) -> true or false
```

- `player`: a player

As in [Netwar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101275-netwar.vtes):

```kotlin
when during_action if not action.directed or action.target == you or action.block_decided(action.target)
```

## blocked

The action was blocked.

```kotlin
action.blocked -> true or false
```

As in [Freak Drive](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100788-freak-drive.vtes) and [Babble](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100122-babble.vtes):

```kotlin
when after_resolution if action.acting == this
mode [for] {
  requires action.successful
  effect { unlock(this) }
}
mode [FOR] {
  requires action.blocked and not action.ended
  effect { unlock(this) }
}
```

## blocked_by

The minion's block of this action succeeded, counting only blocks after the first `since` (an action continued as if unblocked may be blocked again: Forced Awakening, ANK 20230319).

```kotlin
action.blocked_by(minion: minion, since: int?) -> true or false
```

- `minion`: a minion
- `since`: a number, can be left out

As in [Gwyedd](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200556-gwyedd.vtes) and [Cats' Guidance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100308-cats-guidance.vtes):

```kotlin
on action_resolved if action.acting == self and action.undirected {
  for each v: vampire where v.ready and v.younger_than(self) and action.attempted_block_by(v) and not action.blocked_by(v) { lock(v) }
}
```

## blocker

The minion that blocked it, if any; while a block is attempted, the minion attempting it.

```kotlin
action.blocker -> a minion
```

As in [Miranda Sanova](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200993-miranda-sanova.vtes) and [Nik](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201059-nik.vtes):

```kotlin
static during during_action if action.acting == self and action.blocker.clan == Brujah { intercept(action.blocker, -1) }
```

## blocks_declined

Every Methuselah who may block has declined to (state C, Rulebook p. 26): "after blocks are declined" (Ophidian Gaze \[PRE\]\[SER\]).

```kotlin
action.blocks_declined -> true or false
```

As in [Ophidian Gaze](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101325-ophidian-gaze.vtes):

```kotlin
mode [pre][ser] {
  when during_action if action.kind == bleed and action.target == you
  effect { bleed(action.acting, -2) }
}
mode [PRE][SER] {
  when as_played if in_action() and action.kind == political and action.blocks_declined and played.card_type == Action_Modifier
  effect { cancel(played, cost_paid: false) }
}
```

## blood_lost_by

The blood the minion lost to damage in this action's combats (Momentary Delay: "this vampire has lost 3 or more blood").

```kotlin
action.blood_lost_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Momentary Delay](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101236-momentary-delay.vtes):

```kotlin
requires this.capacity >= 7
when after_combat if action.acting == this and (action.blocker.is_ally or action.blocker.capacity <= 5) and combat.round <= 1
  and action.blood_lost_by(this) < 3 and not action.combat_ended_by(this)
effect { continue_as_unblocked(this, 0) }
```

## brings_vampire

The action puts a vampire or ghoul in play or adds counters to an uncontrolled vampire (Blood Cult Awareness Network): an action card that makes or moves a vampire or adds blood, or a recruit of a ghoul.

```kotlin
action.brings_vampire -> true or false
```

As in [Blood Cult Awareness Network](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100198-blood-cult-awareness-network.vtes) and [João Bilé](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200707-joao-bile.vtes):

```kotlin
tags inquisition
requires you.imbued_in_play > 0
effect { put_in_play(self) }
static during during_action if action.brings_vampire and you.imbued_in_play > 0 {
  stealth(action.acting, -1)
  action_cost(action.acting, 1)
}
```

## burned_minion_of

The directed action burned a minion the Methuselah controlled, outside combat (Predator's Transformation \[ABO\]: a (D) action that burns an ally counts, ANK 20220507).

```kotlin
action.burned_minion_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Predator's Transformation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101479-predator-s-transformation.vtes):

```kotlin
when after_resolution if action.acting == this and action.directed and action.burned_minion_of(you.prey)
```

## can_take

The minion could take this action itself: a vampire for the actions only vampires take, the action card's requirements for its mode; never an action a card in play gives (Mask of a Thousand Faces, LSJ 20020926).

```kotlin
action.can_take(minion: minion) -> true or false
```

- `minion`: a minion

As in [Massassi's Honor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101186-massassi-s-honor.vtes) and [Mask of a Thousand Faces](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101179-mask-of-a-thousand-faces.vtes):

```kotlin
requires this.clan == Osebo
when blocked_before_resolution if action.acting == this
target o: vampire where o.ready and not o.locked and o.controller == you and o.clan == Osebo and o != this and action.can_take(o)
effect {
  put_in_play(self)
  for each c: card in ash_heap(you) where c.played_in_action_by(this) and c != self { store(c, self, playable_by: o) }
  repeat_action(o, self)
}
```

## card

The action card (the ally of a recruit action: Lobotomy); none for a basic action.

```kotlin
action.card -> a card
```

As in [Keegan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201659-keegan.vtes) and [Adhiambo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200013-adhiambo.vtes):

```kotlin
ability "unlock" {
  when after_resolution if action.acting == self and action.successful and action.card.requires_clan(Gangrel)
  limit 1 per turn
  effect { unlock(self) }
}
```

## card_requires

The action card, or the card in play giving the action, requires the Discipline ("actions requiring Necromancy"); a basic action requires none.

```kotlin
action.card_requires(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Andrea Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200082-andrea-giovanni.vtes) and [Marijava Ghoul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101164-marijava-ghoul.vtes):

```kotlin
static during during_action if action.acting == self and action.card_requires([nec]) { stealth(self, +1) }
```

## combat_ended_by

The minion ended a combat of this action with an effect of its own, before the press step (Momentary Delay: "or ended combat before the press step").

```kotlin
action.combat_ended_by(minion: minion) -> true or false
```

- `minion`: a minion

As in [Momentary Delay](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101236-momentary-delay.vtes):

```kotlin
requires this.capacity >= 7
when after_combat if action.acting == this and (action.blocker.is_ally or action.blocker.capacity <= 5) and combat.round <= 1
  and action.blood_lost_by(this) < 3 and not action.combat_ended_by(this)
effect { continue_as_unblocked(this, 0) }
```

## corruption_burned_by

Corruption counters owned by the Methuselah were burned during the action (Rise of the Fallen).

```kotlin
action.corruption_burned_by(player: methuselah) -> true or false
```

- `player`: a player

As in [Rise of the Fallen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101638-rise-of-the-fallen.vtes):

```kotlin
tags unique
requires this.infernal
act other undirected { stealth(+1) }
effect { put_in_play(self) }
on action_resolved if action.corruption_burned_by(you) { burn_pool(you.prey, 1) }
ability "burn" {
  when unlock_phase(any: true)
  by turn_player
  limit 1 per turn
  cost { choose v: vampire where v.controller == turn_player and v.ready and v.counters_of("corruption") >= 1 { burn(v) } }
  effect { burn(self) }
}
```

## costs_blood

The action's cost, as announced, includes blood (its card's or the basic action's: rescue from torpor).

```kotlin
action.costs_blood -> true or false
```

As in [The Grandest Trick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100849-grandest-trick-the.vtes) and [Cavalier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100310-cavalier.vtes):

```kotlin
when action_announced
requires not action.costs_blood and not action.requires_vampire and not action.requires_clan
  and not action.requires_discipline
effect {
  cannot_be_blocked(this, by: vampires)
  treated_as_ally(this)
}
```

## diablerie

A diablerise action (Depravity: "during diablerie actions").

```kotlin
action.diablerie -> true or false
```

As in [Lisette Vizquel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200842-lisette-vizquel.vtes) and [Khalil Ravana](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200778-khalil-ravana.vtes):

```kotlin
static during during_action if action.diablerie { intercept(self, +1) }
```

## directed

It is a directed action, (D).

```kotlin
action.directed -> true or false
```

As in [Ariane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200132-ariane.vtes) and [Durok](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201795-durok.vtes):

```kotlin
static during during_action if action.acting == self and not action.directed { stealth(self, -1) }
```

## directed_at

Directed at the Methuselah or a card they control.

```kotlin
action.directed_at(player: methuselah) -> true or false
```

- `player`: a player

As in [The Warrens](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102216-warrens-the.vtes) and [Eyes of the Dead](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100684-eyes-of-the-dead.vtes):

```kotlin
when during_action if action.directed_at(you)
effect { if this.titled { intercept(+3) } else { intercept(+2) } }
```

## directed_at_marked

Directed at the same Methuselah, or the same set of Methuselahs, as the action the card marked with `mark_targets`; the controller of the card's bearer is not part of the marked set (Marked Path, LSJ 20100527).

```kotlin
action.directed_at_marked(card: card) -> true or false
```

- `card`: a card

As in [Shadow Cast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102280-shadow-cast.vtes) and [Marked Path](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101169-marked-path.vtes):

```kotlin
when during_action if action.acting == bearer and action.directed_at_marked(self)
```

## directed_at_without

The action is directed at a Methuselah, or at a set of them (Wave of Insanity \[DEM\]), one or more of whom control no ready vampire of the sect (Kestrelle Hayes, PIB 20150526).

```kotlin
action.directed_at_without(sect: sect) -> true or false
```

- `sect`: a sect

As in [Kestrelle Hayes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200775-kestrelle-hayes.vtes):

```kotlin
tags black_hand
static during during_action if action.acting == self and action.directed_at_without(Sabbat) { stealth(self, +1) }
```

## disciplines_used_by

How many Disciplines the minion used to play cards during this action, the cancelled ones included (Dabbler, ANK 20220411).

```kotlin
action.disciplines_used_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Dabbler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100485-dabbler.vtes):

```kotlin
when after_resolution if action.disciplines_used_by(bearer) >= 3
```

## ended

An effect ended the action before resolution (Change of Target, Kiss of Ra).

```kotlin
action.ended -> true or false
```

As in [Freak Drive](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100788-freak-drive.vtes):

```kotlin
when after_resolution if action.acting == this
mode [for] {
  requires action.successful
  effect { unlock(this) }
}
mode [FOR] {
  requires action.blocked and not action.ended
  effect { unlock(this) }
}
```

## enters_combat

The action is one to enter combat: the action card's effect, or the effect of an action given by the card in play, enters combat (Lithrac).

```kotlin
action.enters_combat -> true or false
```

As in [Earl "Shaka74" Deams](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200397-earl-shaka74-deams.vtes) and [Adhiambo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200013-adhiambo.vtes):

```kotlin
static during during_action if action.acting == self and not action.enters_combat { stealth(self, +1) }
on unlock_phase(you) if you.ready_imbued > 2 { burn_conviction(self, 1) }
```

## equips_from_hand

An equip action with equipment played from hand, not moved from another minion (Forger's Hammer).

```kotlin
action.equips_from_hand -> true or false
```

As in [Synner-G](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201332-synner-g.vtes) and [Forger's Hammer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100767-forger-s-hammer.vtes):

```kotlin
on action_resolved if action.acting == self and action.kind == equip and action.successful and action.equips_from_hand
    and action.card.has_tag(#electronic) {
  may { unlock(self) }
}
on equipped_from_hand if equipper == self and equipment.has_tag(#electronic) {
  may { unlock(self) }
}
```

## first_in_phase

The first action of the current minion phase (Channel 10).

```kotlin
action.first_in_phase -> true or false
```

As in [Channel 10](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100327-channel-10.vtes):

```kotlin
tags unique, location
ability {
  when during_action if not action.first_in_phase
  cost { lock(self) }
  target m: minion where m.controller == you
  effect { intercept(m, +2) }
}
```

## fizzled

The action resolved unblocked but had no effect: a requirement or a target no longer met, or its cost not payable in full (G00077, G00078, G00139; ENGINE-CONV-025). It still counts as successful.

```kotlin
action.fizzled -> true or false
```

No official card uses it.

## hunt_gain

The blood the hunt gained (Masquerade Endangered: "does not gain any blood from the hunt").

```kotlin
action.hunt_gain -> a number
```

As in [Hunger Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100944-hunger-moon.vtes) and [Immaculate Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100957-immaculate-vitae.vtes):

```kotlin
effect { put_in_play(self) }
on successful_hunt if action.hunt_gain >= 1 { move_blood_to_card(action.acting, self, 1) }
on state_check if self.counters >= 5 { burn(self) }
```

## hunt_successful

A hunt that gained the hunter blood: the basic hunt's 1, or what a card's hunt action gave (Restricted Vitae's steal); one that gained none is a successful action but not a successful hunt (LSJ 20050720-2).

```kotlin
action.hunt_successful -> true or false
```

As in [Inbase Discotek, Frankfurt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100968-inbase-discotek-frankfurt.vtes) and [XTC-Laced Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102198-xtc-laced-blood.vtes):

```kotlin
tags unique, location
ability "blood" {
  when after_resolution if action.kind == hunt and action.hunt_successful
  cost { lock(self) }
  effect { gain_blood(action.acting, 1) }
}
```

## hunt_would_gain

The blood the hunt would gain if it resolved now: the basic hunt's 1 with its bonuses (Foul Blood's -1), 0 for a vampire that can't gain blood by hunting; 1 for a card's hunt. A hunt that gains none is not about to succeed (Succulent Vitae, LSJ 20050720-2).

```kotlin
action.hunt_would_gain -> a number
```

As in [Foul Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100778-foul-blood.vtes) and [Succulent Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101894-succulent-vitae.vtes):

```kotlin
when blocks_declined if action.kind == hunt and action.acting.is_vampire and action.hunt_would_gain > 0
```

## intercept

The intercept of the minion attempting to block, as it stands now; 0 with no block attempt (Forest of Shadows: "only increase your stealth to 1 greater than the blocking minion's current intercept").

```kotlin
action.intercept -> a number
```

As in [Gaël Pilet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200491-gael-pilet.vtes) and [Forest of Shadows](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100766-forest-of-shadows.vtes):

```kotlin
static during during_action if action.intercept > 1 and action.blocker == self { intercept(self, 1 - action.intercept) }
```

## kind

What kind of action it is: bleed, hunt, political.

```kotlin
action.kind -> a kind of action
```

As in [Christine Boscacci](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200273-christine-boscacci.vtes) and [Martina Srnankova](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201601-martina-srnankova.vtes):

```kotlin
static during during_action if action.kind == bleed { intercept(self, -1) }
```

## made_anarch

The action made the vampire Anarch (CrimethInc.: "an action ... making this vampire Anarch").

```kotlin
action.made_anarch(vampire: minion) -> true or false
```

- `vampire`: a minion

As in [CrimethInc.](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100446-crimethinc.vtes):

```kotlin
when after_resolution if action.successful and (action.acting == this and action.requires_sect(Anarch) or action.made_anarch(this))
```

## modifier_requiring

A vampire played an action modifier card requiring the Discipline in this action (Phased Motion Detector).

```kotlin
action.modifier_requiring(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Phased Motion Detector](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101398-phased-motion-detector.vtes):

```kotlin
tags electronic
holding_limit 1
static during during_action if action.modifier_requiring([chi]) or action.modifier_requiring([obf])
    or action.modifier_requiring([obt]) {
  intercept(bearer, +1, even_if_not_needed: true)
}
```

## pool_burned_by

Pool the Methuselah burned or paid during this action, by any effect, a bleed or a referendum's terms (Věnceslava, The Implacable).

```kotlin
action.pool_burned_by(methuselah: methuselah) -> a number
```

- `methuselah`: a player

As in [Věnceslava, The Implacable](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201776-venceslava-the-implacable.vtes):

```kotlin
ability "pool" {
  when after_resolution if action.acting == self and action.pool_burned_by(you.prey) >= 1
  limit 1 per turn
  effect { gain_pool(you, 1) }
}
```

## pool_lost

The pool the bleed's target lost (Alamut).

```kotlin
action.pool_lost -> a number
```

As in [Dirty Little Secrets](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100547-dirty-little-secrets.vtes) and [Vendetta](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102101-vendetta.vtes):

```kotlin
when after_resolution if action.acting == this and action.kind == bleed and action.bleed_successful
effect { for each c: card in top_cards(library(action.target), action.pool_lost) { move_to_ash_heap(c) } }
```

## puts_vampire_in_play

The action card puts a vampire in play: it makes one (`become_vampire`) or moves one to the ready region (Jibade el-Bahrawi).

```kotlin
action.puts_vampire_in_play -> true or false
```

As in [Jibade el-Bahrawi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200703-jibade-el-bahrawi.vtes) and [Lambach](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200811-lambach.vtes):

```kotlin
static during during_action if action.acting == self
    and (action.kind == recruit or action.kind == employ or action.recruits_ally
      or action.puts_vampire_in_play) { stealth(self, +1) }
static {
  kind_cost(self, "ally", -1)
  kind_cost(self, "retainer", -1)
}
```

## reactions_played

A reaction card was played in the action, a cancelled one too (Perfectionist: "a successful action during which no reaction cards were played", LSJ 20070330).

```kotlin
action.reactions_played -> true or false
```

As in [Unleashing the Bestial Soul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102263-unleashing-the-bestial-soul.vtes) and [Perfectionist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101388-perfectionist.vtes):

```kotlin
when action_announced
mode [dom] {
  target m: minion where m.ready
  effect { cannot_play_reactions(m) }
}
mode [DOM] {
  target m: minion where m.ready
  effect {
    cannot_play_reactions(m)
    let k = action.reactions_played
    lasting action { if action.reactions_played == k { acting_reaction_cost(action.acting, 1) } }
  }
}
```

## reactions_unplayable

The minion played a reaction card this action that the other could not play, by its Disciplines, clan or other requirements (Shilmulo Deception: "Not usable if the blocking minion played any reaction cards that this vampire could not play").

```kotlin
action.reactions_unplayable(minion: minion, other: minion) -> true or false
```

- `minion`: a minion
- `other`: a minion

As in [Shilmulo Deception](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101766-shilmulo-deception.vtes):

```kotlin
when blocked_before_resolution if action.blocker.controller == you and action.blocker != this
requires this.ready and not this.locked and not action.reactions_unplayable(action.blocker, this)
mode [chi] { effect { swap_blocker(this) } }
mode [CHI] {
  effect {
    swap_blocker(this)
    grant_optional_maneuver(this, 1)
  }
}
```

## recruits_ally

The action card's mode has its minion recruit an ally (The Summoning \[PRE\]: Jibade's +1 stealth when recruiting, LSJ 20091207).

```kotlin
action.recruits_ally -> true or false
```

As in [Jibade el-Bahrawi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200703-jibade-el-bahrawi.vtes):

```kotlin
static during during_action if action.acting == self
    and (action.kind == recruit or action.kind == employ or action.recruits_ally
      or action.puts_vampire_in_play) { stealth(self, +1) }
static {
  kind_cost(self, "ally", -1)
  kind_cost(self, "retainer", -1)
}
```

## requires_clan

The action's card requires a clan.

```kotlin
action.requires_clan -> true or false
```

As in [The Grandest Trick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100849-grandest-trick-the.vtes):

```kotlin
when action_announced
requires not action.costs_blood and not action.requires_vampire and not action.requires_clan
  and not action.requires_discipline
effect {
  cannot_be_blocked(this, by: vampires)
  treated_as_ally(this)
}
```

## requires_discipline

The action's card requires a Discipline: a real one (Discipline.Kind), not Maleficia or Striga, which say "(not a Discipline)", nor a virtue or Flight.

```kotlin
action.requires_discipline -> true or false
```

As in [The Grandest Trick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100849-grandest-trick-the.vtes):

```kotlin
when action_announced
requires not action.costs_blood and not action.requires_vampire and not action.requires_clan
  and not action.requires_discipline
effect {
  cannot_be_blocked(this, by: vampires)
  treated_as_ally(this)
}
```

## requires_sect

The action requires a minion of the sect: its card does, or the card in play that provides it (G00138); a baron's counts as an Anarch's (LSJ 20080603).

```kotlin
action.requires_sect(sect: sect) -> true or false
```

- `sect`: a sect

As in [An Anarch Manifesto](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100053-anarch-manifesto-an.vtes) and [No Confidence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101290-no-confidence.vtes):

```kotlin
holding_limit 1
static during during_action if action.acting == bearer and bearer.sect == Anarch and action.requires_sect(Anarch) {
  stealth(bearer, +1)
}
static during combat if combat.involves(bearer) and combat.opponent_of(bearer).titled
    and combat.opponent_of(bearer).sect != Anarch { strength(combat.opponent_of(bearer), +1) }
```

## requires_vampire

Only a vampire can take it: hunt, political action, rescue, diablerie (Rulebook pp. 20-23), or a card that requires a vampire.

```kotlin
action.requires_vampire -> true or false
```

As in [The Grandest Trick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100849-grandest-trick-the.vtes):

```kotlin
when action_announced
requires not action.costs_blood and not action.requires_vampire and not action.requires_clan
  and not action.requires_discipline
effect {
  cannot_be_blocked(this, by: vampires)
  treated_as_ally(this)
}
```

## stealth

The acting minion's stealth as it stands now (Forest of Shadows).

```kotlin
action.stealth -> a number
```

As in [Keep it Simple](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101038-keep-it-simple.vtes) and [Night Terrors](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102254-night-terrors.vtes):

```kotlin
when during_action if action.kind == bleed and action.target == you
effect { bleed(-action.stealth) }
```

## successful

The action succeeded (read after resolution), a fizzled one included.

```kotlin
action.successful -> true or false
```

As in [Esteem](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100664-esteem.vtes) and [Herbert Westin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200591-herbert-westin.vtes):

```kotlin
when after_resolution if action.successful and action.directed and action.target.has_edge
effect { gain_edge(you) }
```

## target

The Methuselah a directed action is directed at.

```kotlin
action.target -> a player
```

As in [Doctor Streck](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200351-doctor-streck.vtes) and [Icarus, The Manchurian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200619-icarus-the-manchurian.vtes):

```kotlin
on successful_bleed if action.acting == self { discard_random(hand(action.target), 1) }
```

## targets_card

The action targets that card (Guard Duty, Haunt: an action directed at a location).

```kotlin
action.targets_card(card: card) -> true or false
```

- `card`: a card

As in [Body Bag](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100229-body-bag.vtes) and [Edward Vignes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200403-edward-vignes.vtes):

```kotlin
tags haven
requires this.sect == Anarch
ability "fail" {
  when during_action if action.directed and action.targets_card(bearer) and bearer.ready and bearer.sect == Anarch
  limit 1 per action
  cost { burn_blood(bearer, 2) }
  effect { end_action(fails: true) }
}
```

## targets_card_of

The action targets a card the Methuselah controls (Peacemaker, Scry the Hearthstone: "directed at you (or a card you control)").

```kotlin
action.targets_card_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Durok](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201795-durok.vtes) and [Steadfastness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101864-steadfastness.vtes):

```kotlin
static during during_action if action.directed and action.targets_card_of(you) { intercept(self, +1) }
```

## targets_card_on

The action targets a card on the minion (Bind the Night-Walker).

```kotlin
action.targets_card_on(minion: minion) -> true or false
```

- `minion`: a minion

As in [Bind the Night-Walker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100161-bind-the-night-walker.vtes):

```kotlin
tags usable_locked
requires this.has_named("Kerrie")
when during_action if (action.targets_minion(this) or action.targets_card_on(this)) and action.acting.is_vampire
  and not action.acting.has([aus])
limit 1 per turn per minion
effect { end_action(fails: true) }
```

## targets_clan

The action names a vampire of the clan among its targets (Saulot's Avenging Fist: "if that vampire is Tremere, this is a +1 stealth action").

```kotlin
action.targets_clan(clan: clan) -> true or false
```

- `clan`: a clan

As in [Saulot's Avenging Fist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102257-saulot-s-avenging-fist.vtes):

```kotlin
tags unique, archetype
target v: vampire where v.controller == you and v.ready and v.clan == Salubri and not v.has_tagged(#archetype)
effect { put_on(self, v) }
static { strength(bearer, +1) }
ability "enter combat" {
  act other directed at m: methuselah where m != you { if action.targets_clan(Tremere) { stealth(+1) } }
  requires this == bearer
  target t: vampire where t.ready and t.controller == m and t.clan != Salubri
  effect { enter_combat(this, t) }
}
```

## targets_imbued

The action names an imbued among its targets (Champion).

```kotlin
action.targets_imbued -> true or false
```

As in [Champion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100322-champion.vtes):

```kotlin
ability "champion" {
  when blocks_declined if action.acting.monster and action.acting.controller != you
    and (action.directed_at(you) or action.targets_imbued)
  cost {
    lock(self)
    burn_conviction(bearer, 2)
  }
  effect {
    end_action(fails: true)
    enter_combat(action.acting, bearer)
  }
}
```

## targets_location_of

The action targets a location the Methuselah controls (General Perfidio Díos).

```kotlin
action.targets_location_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Kalila](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200744-kalila.vtes) and [General Perfidio Díos](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200500-general-perfidio-dios.vtes):

```kotlin
static during during_action if action.acting == self and action.directed and action.targets_location_of(action.target) { stealth(self, +1) }
```

## targets_location_or_equipment

The action targets a location or an equipment in play (Bulscu: "during actions directed at a location or an equipment").

```kotlin
action.targets_location_or_equipment -> true or false
```

As in [Bulscu](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200227-bulscu.vtes):

```kotlin
static { strength(self, +1) }
static during during_action if action.acting == self and action.targets_location_or_equipment { stealth(self, +1) }
static if self.merged { title(self, prince, city: "Budapest") }
```

## targets_marked

The action names a card of that name, or one with the tag or bearing a card with the tag (Mithraic Cultist: "actions directed at Mithras or a Mithraic Mysteries card or member").

```kotlin
action.targets_marked(name: string, tag: tag) -> true or false
```

- `name`: the name of a card, exactly as it is printed
- `tag`: a tag, as #gun

As in [Mithraic Cultist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102241-mithraic-cultist.vtes):

```kotlin
tags trifle, mithraic
target v: vampire where v.controller == you and v.name != "Mithras" and not v.has_named("Mithraic Cultist")
effect { put_on(self, v) }
static if you.controls_named("Mithras") { standing_votes(bearer, 1) }
static during during_action if action.targets_marked("Mithras", #mithraic) { intercept(bearer, +1) }
```

## targets_minion

The action names the minion among its targets (Chanjelin Ward: any one of its targets is enough, LSJ 20080809-2).

```kotlin
action.targets_minion(minion: minion) -> true or false
```

- `minion`: a minion

As in [Evan Klein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201627-evan-klein.vtes) and [MacAlister Marshall](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200894-macalister-marshall.vtes):

```kotlin
on action_taken if action.directed and action.targets_minion(self) {
  if not coin_flip() { end_action(fails: true) }
}
```

## targets_minion_of

The action names a minion the Methuselah controls among its targets (Talley, The Hound: any one is enough, RTR 20080808); except: not that one; sect: a vampire of that sect (Communal Haven: Temple); ally: an ally (Ahrimane Protectorate: "directed at an ally or location you control").

```kotlin
action.targets_minion_of(player: methuselah, except: minion?, sect: sect?, clan: clan?, ally: bool?) -> true or false
```

- `player`: a player
- `except`: a minion, can be left out
- `sect`: a sect, can be left out
- `clan`: a clan, can be left out
- `ally`: true or false, can be left out

As in [Delizbieta of the Dark Eyes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200332-delizbieta-of-the-dark-eyes.vtes) and [Talley, The Hound](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201337-talley-the-hound.vtes):

```kotlin
static during during_action if action.directed and action.targets_minion_of(you, clan: Ravnos) { intercept(self, +1) }
```

## targets_non_mortal

The action targets a minion that is not mortal (Orun).

```kotlin
action.targets_non_mortal -> true or false
```

As in [Orun](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101331-orun.vtes):

```kotlin
tags trifle
target v: vampire where v.sect == Laibon
effect { put_on(self, v) }
static if bearer.sect == Laibon { capacity_for_others(bearer, +2) }
static if self.first_named_on_bearer and bearer.sect == Laibon { standing_votes(bearer, bearer.count_named_on("Orun") / 3) }
on successful_bleed if action.acting == bearer and bearer.sect == Laibon and action.bleed_amount > 2 and self.first_named_on_bearer { burn(self) }
on action_resolved if action.acting == bearer and bearer.sect == Laibon and action.successful and action.directed
    and action.targets_non_mortal and self.first_named_on_bearer { burn(self) }
on state_check if self.first_named_on_bearer and bearer.count_named_on("Aye") + bearer.count_named_on("Orun") > bearer.capacity { burn(self) }
```

## undirected

It is no directed action.

```kotlin
action.undirected -> true or false
```

As in [Soar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101818-soar.vtes) and [Antonino](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200115-antonino.vtes):

```kotlin
requires this.has([fli])
when during_action if action.undirected
effect { stealth(+1) }
```

## used_discipline

The minion played a card requiring the Discipline in this action, a cancelled one included (Ossian).

```kotlin
action.used_discipline(minion: minion, discipline: discipline) -> true or false
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

No official card uses it.

## vp_gained_by

The Methuselah gained a victory point during this action (Edge of the World).

```kotlin
action.vp_gained_by(player: methuselah) -> true or false
```

- `player`: a player

As in [Edge of the World](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100613-edge-of-the-world.vtes):

```kotlin
requires this.clan == Guruhi and this.ready and (this == action.acting or this != action.acting)
limit 1 per action per name
when after_resolution if action.vp_gained_by(you)
effect {
  gain_pool(you, 4)
  if this == action.acting {
    unlock(this)
    gain_blood(this, this.capacity - this.blood)
  }
}
```

## woken

The minion was woken this action: it blocks and plays reactions as though unlocked (glossary; Touch of Clarity after Eyes of Argus).

```kotlin
action.woken(minion: minion) -> true or false
```

- `minion`: a minion

As in [Touch of Clarity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101998-touch-of-clarity.vtes):

```kotlin
tags cancel_as_played
when as_played if not played.card_type == Combat and played.played_by != this
  and (played.requires_discipline([dem]) or played.requires_discipline([dom]) or played.requires_discipline([pre]))
requires this.ready and (not this.locked or action.woken(this))
mode [dem] {
  effect {
    cancel(played, cost_paid: false)
    lock(this)
  }
}
mode [DEM] {
  effect { cancel(played, cost_paid: false) }
}
```
