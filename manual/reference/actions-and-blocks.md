---
label: Actions, bleeds and blocks
order: 75
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Actions, bleeds and blocks

Stealth and intercept, bleeding, who may act, block and react, locking and unlocking.

Used most: [stealth](#stealth), [bleed](#bleed), [lock](#lock), [unlock](#unlock), [intercept](#intercept), [cannot_block](#cannot_block), [end_action](#end_action), [does_not_unlock](#does_not_unlock), [block_fails](#block_fails), [block_without_combat](#block_without_combat).

## Effects

Something happens, once.

### attempt_block

The minion attempts to block the current action. `any_seat`: ignoring the prey, predator and target restrictions on who may block, and only those (Eagle's Sight \[AUS\], RTR 19950413).

```kotlin
attempt_block(minion: minion, any_seat: bool?)
```

- `minion`: a minion
- `any_seat`: true or false, can be left out

As in [Eluding the Arms of Morpheus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100628-eluding-the-arms-of-morpheus.vtes) and [Eagle's Sight](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100598-eagle-s-sight.vtes):

```kotlin
tags usable_locked
requires this.locked
when during_action if action.acting.controller != you
effect {
  unlock(this)
  attempt_block(this)
}
```

### bleed_fails

"Instead, the bleed burns no pool, is unsuccessful": the current bleed action succeeds but its bleed does not (no pool burned, no Edge, not a successful bleed): Spying Mission \[OBF\].

```kotlin
bleed_fails()
```

As in [Spying Mission](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101857-spying-mission.vtes):

```kotlin
bleed_fails()
```

### bleed_payer

The player burns the pool for the current bleed instead of its target, and the bleed is still successful (Major Boon); with card: that card is burned if the bleed burns no pool.

```kotlin
bleed_payer(player: methuselah, card: card?)
```

- `player`: a player
- `card`: a card, can be left out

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

### block_fails

The current block attempt fails (or is cancelled): the action goes on as if this minion had not attempted to block.

```kotlin
block_fails()
```

As in [Stygian Shroud](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102282-stygian-shroud.vtes) and [Horrific Countenance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100936-horrific-countenance.vtes):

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

### block_without_combat

The block of the current action resolves with no combat: the blocker still locks (unless something says otherwise), and the action is blocked (Ghoul Escort: "burn this retainer and unlock instead of entering combat").

```kotlin
block_without_combat()
```

As in [Stone Travel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101875-stone-travel.vtes) and [Ghoul Escort](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100817-ghoul-escort.vtes):

```kotlin
mode [obt] {
  cost { burn_blood(this, 1) }
  effect { stealth(+1) }
}
mode [myt] { effect { stealth(+1) } }
mode [MYT] {
  effect {
    stealth(+1)
    let v = this
    on blocked { may { block_without_combat() } }
  }
}
```

### change_target

Change the target Methuselah of the current directed action (back to state A, [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md)).

```kotlin
change_target(action: action, player: methuselah)
```

- `action`: an action
- `player`: a player

As in [Bait and Switch](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102218-bait-and-switch.vtes) and [Lost in Translation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101126-lost-in-translation.vtes):

```kotlin
requires this.title == baron
when blocks_declined if action.kind == bleed and action.target == you
effect {
  lock(this)
  choose m: methuselah where m != you and m != action.acting.controller { change_target(action, m) }
}
```

### continue_as_unblocked

After combat, the action continues as if unblocked, the minion with +stealth even if not yet needed (Form of Mist \[PRO\]); a combat queued after it (Psyche!) cancels it.

```kotlin
continue_as_unblocked(minion: minion, stealth: int)
```

- `minion`: a minion
- `stealth`: a number

As in [Go-getter](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102355-go-getter.vtes) and [Torrent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101995-torrent.vtes):

```kotlin
mode [obf] {
  requires action.kind != bleed
  effect { stealth(this, +1) }
}
mode [OBF] {
  requires action.kind != bleed
  when after_combat if action.acting == this
  cost { burn_blood(this, 1) }
  effect { continue_as_unblocked(this, 0) }
}
```

### decline_block

The Methuselah cannot attempt to block the current action again (Crocodile's Tongue).

```kotlin
decline_block(player: methuselah)
```

- `player`: a player

As in [Crocodile's Tongue](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100450-crocodile-s-tongue.vtes):

```kotlin
decline_block(b.controller)
decline_block(b.controller)
```

### end_action

The current action ends; unsuccessful unless stated. fails: "the action fails", which reached resolution, so the same action can't be taken again (Alternate Personality, G00157); otherwise an action ended before resolution with no successful block is effectively cancelled (ANK 20211015). `after_combat`: the action goes on until the combat it starts is over, the same acting minion and the effects applied during it still holding, and then ends (Ensconced, LSJ 20070217).

```kotlin
end_action(successful: bool?, fails: bool?, after_combat: bool?)
```

- `successful`: true or false, can be left out
- `fails`: true or false, can be left out
- `after_combat`: true or false, can be left out

As in [Evan Klein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201627-evan-klein.vtes) and [Change of Target](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100323-change-of-target.vtes):

```kotlin
on action_taken if action.directed and action.targets_minion(self) {
  if not coin_flip() { end_action(fails: true) }
}
```

### lock

Lock a minion or a card. It can be a cost.

```kotlin
lock(card: card)
```

- `card`: a card

As in [Misdirection](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101225-misdirection.vtes) and [Letter from Vienna](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101097-letter-from-vienna.vtes):

```kotlin
target m: minion
effect { lock(m) }
```

### next_action_stealth

The minion's next action this turn gets that much stealth (Tangle Atropos' Hand \[TEM\]).

```kotlin
next_action_stealth(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Tangle Atropos' Hand](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101935-tangle-atropos-hand.vtes):

```kotlin
next_action_stealth(a, +1)
```

### next_actions_stealth

The next X actions minions the Methuselah controls perform this turn, after the current one, get +1 stealth (Veil the Legions \[OBF\]).

```kotlin
next_actions_stealth(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Veil the Legions](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102097-veil-the-legions.vtes):

```kotlin
either { burn_blood(this, 1); next_actions_stealth(you, 1) }
or { burn_blood(this, 2); next_actions_stealth(you, 2) }
or { burn_blood(this, 3); next_actions_stealth(you, 3) }
```

### repeat_action

After this action, the minion must attempt the same action, with the same target (Massassi's Honor); the card is burned once that action is over, or at once if the action is not possible.

```kotlin
repeat_action(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Massassi's Honor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101186-massassi-s-honor.vtes):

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

### swap_blocker

The current block is made with this minion as the blocking minion instead (Shilmulo Deception).

```kotlin
swap_blocker(minion: minion)
```

- `minion`: a minion

As in [Shilmulo Deception](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101766-shilmulo-deception.vtes) and [Coterie Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100432-coterie-tactics.vtes):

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

### take_action

The minion takes an action now, out of the normal turn: its controller is the acting Methuselah, the turn player stays who it is (ENGINE-CONV-005). `bleed_prey`: only the basic bleed of its prey (The Portrait), none if it has bled this turn.

```kotlin
take_action(minion: minion, bleed_prey: bool?)
```

- `minion`: a minion
- `bleed_prey`: true or false, can be left out

As in [Enkil Cog](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100645-enkil-cog.vtes) and [The Portrait](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101422-portrait-the.vtes):

```kotlin
tags unique
requires this.capacity >= 10
when after_resolution if action.acting == this and action.kind == bleed and action.bleed_successful
  and action.target == you.prey
effect { put_on(self, this) }
static { bleed(bearer, +1) }
ability {
  when minion_phase(any: true)
  cost { lock(self) }
  effect { take_action(bearer) }
}
```

### take_over_action

The acting minion unlocks and the minion locks and becomes the acting minion; the action goes on, the same action with its modifiers (Mask of a Thousand Faces, RTR 19951110).

```kotlin
take_over_action(minion: minion)
```

- `minion`: a minion

As in [Mask of a Thousand Faces](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101179-mask-of-a-thousand-faces.vtes):

```kotlin
mode [obf] {
  requires this != action.acting and this.controller == action.acting.controller and this.is_vampire and this.ready
    and not this.locked and action.can_take(this)
  effect { take_over_action(this) }
}
mode [OBF] {
  requires this != action.acting and this.controller == action.acting.controller and this.is_vampire and this.ready
    and not this.locked and action.can_take(this)
  effect { take_over_action(this); stealth(+1) }
}
```

### unlock

Unlock a minion or a card.

```kotlin
unlock(card: card)
```

- `card`: a card

As in [Jesse Menks](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200698-jesse-menks.vtes) and [Joseph DiGiaccomo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200722-joseph-digiaccomo.vtes):

```kotlin
on card_played if played.has_tag(#gehenna) and played.controller == you and self.ready { unlock(self) }
```

### wake

The minion wakes: it ignores the requirement to be unlocked for reactions and blocks until the end of the action. reactions: only reaction cards requiring that Discipline (Helena: "attempt to block and/or play reaction cards that require Auspex as if unlocked"). `blocks_only`: block attempts only, no reaction card (No Secrets From the Magaji: "may attempt to block ... as if unlocked" is not a wake, LSJ 20070208).

```kotlin
wake(minion: minion, reactions: discipline?, blocks_only: bool?)
```

- `minion`: a minion
- `reactions`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `blocks_only`: true or false, can be left out

As in [Wake with Evening's Freshness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102137-wake-with-evening-s-freshness.vtes) and [On the Qui Vive](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101321-on-the-qui-vive.vtes):

```kotlin
tags wake
requires this.locked
replace until unlock_phase(you)
effect { wake(this) }
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### actions_stealth

The Methuselah's minions' actions are at +X stealth (Psychic Veil); `vampires_only`: only their vampires' (\[obf\]).

```kotlin
actions_stealth(player: methuselah, amount: int, vampires_only: bool?)
```

- `player`: a player
- `amount`: a number
- `vampires_only`: true or false, can be left out

As in [Psychic Veil](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101510-psychic-veil.vtes):

```kotlin
mode [obf] {
  act other undirected { }
  effect { lasting turn { actions_stealth(you, 1, vampires_only: true) } }
}
mode [OBF] {
  act other undirected { }
  effect { lasting turn { actions_stealth(you, 1) } }
}
```

### bleed

+X bleed (default: this minion).

```kotlin
bleed(minion: minion?, amount: int)
```

- `minion`: a minion, can be left out
- `amount`: a number

As in [Adrianne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200016-adrianne.vtes) and [Agru Kabera](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200023-agru-kabera.vtes):

```kotlin
static { bleed(self, +1) }
```

### bleed_against

Vampires with capacity at most `capacity_at_most` get amount bleed against the Methuselah (Aranthebes). clan: only vampires of the clan (Hektor: "Baali get +1 bleed against you"). Only in `static`.

```kotlin
bleed_against(player: methuselah, capacity_at_most: int, amount: int, clan: clan?, titled: bool?)
```

- `player`: a player
- `capacity_at_most`: a number
- `amount`: a number
- `clan`: a clan, can be left out
- `titled`: true or false, can be left out

As in [Freddy Gage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200482-freddy-gage.vtes) and [Hektor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200584-hektor.vtes):

```kotlin
static { bleed_against(you, 99, 1, titled: true) }
```

### bleed_bonus_vs

The minion gets that much bleed and stealth when bleeding the Methuselah (Hexaped: "+1 bleed and +1 stealth when bleeding the Methuselah with that link counter").

```kotlin
bleed_bonus_vs(minion: minion, player: methuselah, bleed: int, stealth: int)
```

- `minion`: a minion
- `player`: a player
- `bleed`: a number
- `stealth`: a number

As in [Hexaped](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100914-hexaped.vtes):

```kotlin
ability "link" {
  act other directed at m: methuselah { stealth(+1) }
  requires this == self
  effect {
    add_counters(self, 1, kind: "link")
    mark_player(self, m)
    if self.recruited and self.recruited_by.clan == Tremere_antitribu {
      let r = self.recruited_by
      lasting game { bleed_bonus_vs(r, m, 1, 1) }
    }
    remove_from_game(self)
  }
}
```

### bleed_burn_cap

"If you would burn more than 2 pool to a bleed, you burn 2 pool instead" (Protected Resources): the Methuselah burns at most that much for a bleed; the bleed amount is unchanged (LSJ 20030211), so the bleed is still successful and gives the Edge, and the cap applies after every bleed modifier (TOM 19960413).

```kotlin
bleed_burn_cap(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Protected Resources](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101500-protected-resources.vtes) and [Strix](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101887-strix.vtes):

```kotlin
static { bleed_burn_cap(you, 2) }
on successful_bleed if action.acting.controller == you { burn(self) }
```

### bleed_cap

"If more than N pool is bled with this action, ignore the excess": the current bleed burns at most that much pool, whatever its bleed amount (Cat Burglary, Night Moves). Written in the act block. Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
bleed_cap(amount: int)
```

- `amount`: a number

As in [Bloodwork](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100225-bloodwork.vtes) and [Cat Burglary](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100305-cat-burglary.vtes):

```kotlin
requires this.black_hand
act bleed directed {
  bleed(+1)
  bleed_cap(2)
  if action.target.ready_vampires(sect: Sabbat) >= 1 { stealth(+1) }
}
```

### block_any_seat

The minion may attempt to block a vampire controlled by another Methuselah, ignoring the normal prey, predator or target restrictions (Anneke); every other restriction holds (as Eagle's Sight: RTR 19950413).

```kotlin
block_any_seat(minion: minion)
```

- `minion`: a minion

As in [Anneke](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200106-anneke.vtes) and [Enzo Giovanni, Pentex Board of Directors](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200425-enzo-giovanni-pentex-board-of-directors.vtes):

```kotlin
static { bleed(self, +1) }
static { block_any_seat(self) }
```

### blocks_as_ally

The vampire may block as an ally (Sonja Blue): "cannot be blocked by vampires" and the other restrictions on vampires blocking don't stop it. Only in `static`.

```kotlin
blocks_as_ally(minion: minion)
```

- `minion`: a minion

As in [Sonja Blue](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201306-sonja-blue.vtes):

```kotlin
static { blocks_as_ally(self) }
```

### blocks_as_vampire

The card in play can attempt to block an action directed at its controller (or a card they control), locked or not, as a vampire of that capacity with that intercept and 0 blood during the attempt; it does not lock, and a successful block has no combat (Unleash Hell's Fury, LSJ 20100210). Only in `static`.

```kotlin
blocks_as_vampire(card: card, capacity: int, intercept: int)
```

- `card`: a card
- `capacity`: a number
- `intercept`: a number

As in [Unleash Hell's Fury](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102076-unleash-hell-s-fury.vtes):

```kotlin
static { blocks_as_vampire(self, 9, 2) }
```

### cannot_act

The minion cannot take actions (Ponticulus).

```kotlin
cannot_act(minion: minion)
```

- `minion`: a minion

As in [Gharston Roland](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200511-gharston-roland.vtes) and [Hellhound](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100911-hellhound.vtes):

```kotlin
static if actions_this_turn() >= 1 { cannot_act(self) }
```

### cannot_be_blocked

The minion's actions cannot be blocked (except: actions of that kind can; by: only minions of that kind cannot block, others still can; `small_monsters`: vampires with capacity less than 7 and monster allies who cost less than 4 pool, Project; `non_zombie_allies`: allies but zombies, Force of Personality \[PRE\]; `titled_vampires`: Propaganda; `small_noninfernal`: non-infernal vampires with capacity less than 6, Notorious Brutality).

```kotlin
cannot_be_blocked(minion: minion, except: action_kind?, by: minion_kind?)
```

- `minion`: a minion
- `except`: a kind of action, can be left out, one of `bleed`, `hunt`, `political` (a political action), `equip`, `recruit` (recruiting an ally), `employ` (employing a retainer), `burn` (an action that burns a card in play, as its text gives it), `other` (every action that has no name of its own), `leave_torpor` (a vampire in torpor leaves it), `rescue` (rescuing a vampire from torpor), `diablerise` (diablerie of a vampire in torpor)
- `by`: a kind of minion, can be left out, one of `vampires`, `allies`, `titled_vampires` (vampires with a title), `untitled` (minions without a title, allies too), `infernal` (infernal minions), `monsters` (vampires, and allies that are neither mortal nor animal), `non_mortal_allies` (allies that are not mortal), `non_zombie_allies` (allies that are not zombies), `small_monsters` (vampires with capacity 6 or less, and monsters among the allies that cost 3 pool or less), `small_noninfernal` (vampires with capacity 5 or less that are not infernal)

As in [Mantle of the Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101162-mantle-of-the-moon.vtes) and [Lord Fianna](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200855-lord-fianna.vtes):

```kotlin
when action_announced if action.acting == this
effect { cannot_be_blocked(this) }
```

### cannot_be_blocked_by_capacity

Vampires with that capacity or more cannot attempt to block the minion (The Signet of King Saul); below: vampires with less than that capacity instead (Predator's Mastery \[ABO\]).

```kotlin
cannot_be_blocked_by_capacity(minion: minion, capacity: int, below: bool?)
```

- `minion`: a minion
- `capacity`: a number
- `below`: true or false, can be left out

As in [The Signet of King Saul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101781-signet-of-king-saul-the.vtes) and [Rexton "Savage" Abernathy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201770-rexton-savage-abernathy.vtes):

```kotlin
tags unique
static { cannot_be_blocked_by_capacity(bearer, 8) }
```

### cannot_be_blocked_by_clan

Vampires of the clan cannot block the minion's actions (Clan Loyalty: "no vampires of that clan may block the acting vampire for the remainder of the turn"). `younger_only`: only the younger ones (Aisling Sturbridge: "younger Tremere cannot block Aisling").

```kotlin
cannot_be_blocked_by_clan(minion: minion, clan: clan, younger_only: bool?)
```

- `minion`: a minion
- `clan`: a clan
- `younger_only`: true or false, can be left out

As in [Aisling Sturbridge](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200031-aisling-sturbridge.vtes) and [Cloak of the Abalone](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100361-cloak-of-the-abalone.vtes):

```kotlin
static {
  cannot_be_blocked_by_clan(self, Tremere, younger_only: true)
}
```

### cannot_be_blocked_by_counters

Minions with counters of the kind owned by the Methuselah cannot block the minion (Nakhthorheb: "minions with any of your corruption counters cannot block him").

```kotlin
cannot_be_blocked_by_counters(minion: minion, kind: string, owner: methuselah)
```

- `minion`: a minion
- `kind`: the name of the counters: any word, the same wherever the card speaks of them
- `owner`: a player

As in [Nakhthorheb](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201033-nakhthorheb.vtes):

```kotlin
static { strength(self, +1) }
ability "unlock" {
  when minion_phase(you)
  requires self.locked
  limit 1 per turn
  effect { unlock(self) }
}
static { cannot_be_blocked_by_counters(self, "corruption", you) }
```

### cannot_be_blocked_by_younger

Vampires younger than the minion cannot block its action (Neutral Guard \[OBE\]).

```kotlin
cannot_be_blocked_by_younger(minion: minion)
```

- `minion`: a minion

As in [Neutral Guard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101276-neutral-guard.vtes):

```kotlin
when action_announced if action.acting == this
mode [for] {
  effect { block_cost(this, 1) }
}
mode [obe] {
  effect { lasting action { long_range_each_round(this) } }
}
mode [OBE] {
  effect {
    lasting action { long_range_each_round(this) }
    cannot_be_blocked(this, by: allies)
    cannot_be_blocked_by_younger(this)
  }
}
```

### cannot_bleed

The minion cannot bleed the Methuselah, nor have a bleed redirected to them (Minor Boon: "this vampire cannot bleed you", PIB 20130711); with no Methuselah, it cannot bleed at all (Caiaphas Smith).

```kotlin
cannot_bleed(minion: minion, player: methuselah?)
```

- `minion`: a minion
- `player`: a player, can be left out

As in [Oath of Loyalty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101308-oath-of-loyalty.vtes) and [Caiaphas Smith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100276-caiaphas-smith.vtes):

```kotlin
target v: vampire where v.clan == Assamite and v.controller != you
effect { put_on(self, v) }
static { cannot_bleed(bearer, you) }
ability "burn" {
  act burn directed
  requires this.clan == Assamite and this != bearer
  effect { burn(self) }
}
```

### cannot_block

The minion cannot block.

```kotlin
cannot_block(minion: minion)
```

- `minion`: a minion

As in [Ryszard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201216-ryszard.vtes) and [Volker, The Puppet Prince](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201458-volker-the-puppet-prince.vtes):

```kotlin
static during during_action if action.acting.titled { cannot_block(self) }
```

### cannot_block_clan

The minion cannot block the actions of vampires of the clan (Destructive Secrets: "cannot block Nosferatu until the end of the turn").

```kotlin
cannot_block_clan(minion: minion, clan: clan)
```

- `minion`: a minion
- `clan`: a clan

As in [Destructive Secrets](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100531-destructive-secrets.vtes):

```kotlin
act other directed at m: methuselah where m != you { stealth(+1) }
target t: minion where t.controller == m
effect {
  lasting turn { cannot_block_clan(t, Nosferatu) }
}
```

### cannot_block_minion

The minion cannot block the actions of the other minion (Blood Bond: "cannot block this acting vampire"). Only in `static`.

```kotlin
cannot_block_minion(minion: minion, acting: minion)
```

- `minion`: a minion
- `acting`: a minion

As in [Elizabeth Dimitros](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200414-elizabeth-dimitros.vtes) and [Sacré-Cœur Cathedral, France](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101670-sacre-c-ur-cathedral-france.vtes):

```kotlin
static { for each v: vampire where v.name == "Hesha Ruhadze" { cannot_block_minion(v, self) } }
```

### cannot_block_older

The vampire cannot block older vampires (Kuta). Only in `static`.

```kotlin
cannot_block_older(minion: minion)
```

- `minion`: a minion

As in [Kuta](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101069-kuta.vtes):

```kotlin
requires this.sect == Laibon
terms { choose v: vampire where v.ready and v.younger_than(action.acting) and v.capacity <= 6 }
passes { put_on(self, v) }
static { action_cost(bearer, 1, directed: true) }
static { cannot_block_older(bearer) }
ability "burn" {
  act political undirected
  requires this.is_vampire
  passes { burn(self) }
}
```

### cannot_block_player

The minion cannot block the actions of the Methuselah's minions (Lesser Boon).

```kotlin
cannot_block_player(minion: minion, player: methuselah)
```

- `minion`: a minion
- `player`: a player

As in [Lesser Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101095-lesser-boon.vtes):

```kotlin
tags out_of_turn, boon
when blocked_before_resolution if blocker.controller == you
effect {
  let a = action.acting
  together {
    block_fails()
    cannot_be_blocked(a)
  }
  put_on(self, a)
}
static { cannot_block_player(bearer, self.controller) }
on blocked if action.acting == bearer and blocker.controller == self.controller { burn(self) }
on state_check if bearer.controller.pool < 6 { burn(self) }
```

### cannot_block_vampires

The minion cannot block a vampire's action (Mylan Horseed). Only in `static`.

```kotlin
cannot_block_vampires(minion: minion)
```

- `minion`: a minion

As in [Vagabond Mystic](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102087-vagabond-mystic.vtes) and [Mylan Horseed](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101261-mylan-horseed.vtes):

```kotlin
tags unique
static {
  starting_life(self, 2)
  cannot_block_vampires(self)
}
ability "life" {
  when any_time
  cost { lock(self) }
  target a: minion where a.is_ally and a.controller == you and a.blood < a.starting_life
  effect { gain_blood(a, 1) }
}
```

### cannot_employ

The minion cannot employ retainers (Depravity; Beast: "cannot have ... retainers"). Only in `static`.

```kotlin
cannot_employ(minion: minion)
```

- `minion`: a minion

As in [Depravity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100526-depravity.vtes) and [Beast, The Leatherface of Detroit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200179-beast-the-leatherface-of-detroit.vtes):

```kotlin
tags unique
target v: vampire where v.ready and v.controller == you
effect { put_on(self, v) }
static {
  strength(bearer, +1)
  cannot_recruit(bearer)
  cannot_employ(bearer)
}
static during during_action if action.acting == bearer and action.diablerie { stealth(bearer, +1) }
```

### cannot_play_reactions

The minion cannot play reaction cards, nor use the reaction abilities of cards in play (Psalm of the Damned \[mal\]: "cannot play reaction cards (including \[REACTION\] abilities of power cards) this action").

```kotlin
cannot_play_reactions(minion: minion)
```

- `minion`: a minion

As in [Basir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200175-basir.vtes) and [Psalm of the Damned](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101505-psalm-of-the-damned.vtes):

```kotlin
static { cannot_diablerise(self) } // blood cursed
static { cannot_block(self); cannot_play_reactions(self) }
on enters_play(any: true) if entering.master_discipline and entering.bearer == self and in_phase("master", you) {
  add_blood(self, 1)
}
```

### cannot_react_to

The minion cannot block or play reaction cards while the other minion is acting (Blind Spot).

```kotlin
cannot_react_to(minion: minion, acting: minion)
```

- `minion`: a minion
- `acting`: a minion

As in [Blind Spot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100188-blind-spot.vtes):

```kotlin
target v: vampire where v.ready and v.controller == you
target o: minion where o.ready and o.controller == you.prey and (o.is_ally or (o.is_vampire and o.capacity < v.capacity))
effect {
  lasting turn { cannot_react_to(o, v) }
}
```

### cannot_recruit

The minion cannot recruit allies (Depravity). Only in `static`.

```kotlin
cannot_recruit(minion: minion)
```

- `minion`: a minion

As in [Marlena](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200939-marlena.vtes) and [Depravity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100526-depravity.vtes):

```kotlin
static { no_action_lock(self, kind: recruit) }
static if self.recruited_this_turn { cannot_recruit(self) }
```

### cannot_repeat_action

The minion cannot perform the same action again.

```kotlin
cannot_repeat_action(minion: minion, action: action)
```

- `minion`: a minion
- `action`: an action

As in [Change of Target](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100323-change-of-target.vtes) and [Denial of Aphrodite's Favor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100523-denial-of-aphrodite-s-favor.vtes):

```kotlin
when blocked_before_resolution if action.acting == this
effect {
  unlock(this)
  end_action(successful: false)
  lasting turn { cannot_repeat_action(this, action) }
}
```

### cannot_rescue

The vampire cannot rescue other vampires from torpor (Boss Callihan). Only in `static`.

```kotlin
cannot_rescue(minion: minion)
```

- `minion`: a minion

As in [Boss Callihan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200212-boss-callihan.vtes):

```kotlin
static { cannot_rescue(self) }
```

### cannot_take_directed_actions

The minion cannot take directed actions (Aabbt Kindred, unless Nefertiti is ready).

```kotlin
cannot_take_directed_actions(minion: minion)
```

- `minion`: a minion

As in [Valkyrie](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201423-valkyrie.vtes) and [Aabbt Kindred](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200001-aabbt-kindred.vtes):

```kotlin
static { strength(self, +1) }
static if not ready_named("Brunhilde") { cannot_take_directed_actions(self) }
```

### cannot_take_political_actions

The vampire cannot take political actions (Gillian Krader).

```kotlin
cannot_take_political_actions(minion: minion)
```

- `minion`: a minion

As in [Gillian Krader](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200519-gillian-krader.vtes) and [Bela](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200186-bela.vtes):

```kotlin
static { cannot_take_political_actions(self) }
```

### cannot_take_undirected_actions

The minion takes no undirected action but a hunt (Pariah). Only in `static`.

```kotlin
cannot_take_undirected_actions(minion: minion)
```

- `minion`: a minion

As in [Pariah](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201094-pariah.vtes):

```kotlin
cannot_take_undirected_actions(self)
```

### cannot_unlock

The minion cannot unlock, by any effect (The Sleeping Mind \[DOM\]: "during this action, minions cannot unlock"); a wake is not an unlock.

```kotlin
cannot_unlock(minion: minion)
```

- `minion`: a minion

As in [The Sleeping Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101805-sleeping-mind-the.vtes):

```kotlin
when action_announced
mode [dom] {
  target v: vampire where v.locked
  effect { lasting action { cannot_block(v) } }
}
mode [DOM] { effect { lasting action { for each m: minion { cannot_unlock(m) } } } }
```

### clan_intercept

Vampires of the clan get that much intercept against the minion's actions (Paolo Sardenzo: "Giovanni get +1 intercept against him").

```kotlin
clan_intercept(minion: minion, clan: clan, amount: int)
```

- `minion`: a minion
- `clan`: a clan
- `amount`: a number

As in [Paolo Sardenzo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201092-paolo-sardenzo.vtes):

```kotlin
on enters_play(any: true) if entering.of_kind("wraith") { may { gain_blood(self, 1) } }
static { clan_intercept(self, Giovanni, +1) }
```

### conditional_bleed

+X bleed (default: this minion) while the action's target has that much pool or less, read live: it counts against the limit only while it applies (Foreshadowing Destruction \[DOM\], PIB 20110817, ANK 20211019-2; ENGINE-CONV-014). Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
conditional_bleed(amount: int, target_pool_at_most: int, minion: minion?)
```

- `amount`: a number
- `target_pool_at_most`: a number
- `minion`: a minion, can be left out

As in [Foreshadowing Destruction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100765-foreshadowing-destruction.vtes):

```kotlin
tags limited
when during_action if action.kind == bleed
mode [dom] { effect { bleed(+1) } }
mode [DOM] {
  effect { conditional_bleed(+3, target_pool_at_most: 9) }
}
```

### directed_stealth

Minions get that much stealth on directed actions (National Guard Support: -1). Only in `static`.

```kotlin
directed_stealth(amount: int)
```

- `amount`: a number

As in [National Guard Support](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101266-national-guard-support.vtes):

```kotlin
requires this.titled and not named_in_play("National Guard Support")
passes { put_in_play(self) }
static if self.in_play { directed_stealth(-1) }
on unlock_phase(you) if self.in_play { add_counters(self, 1) }
ability "burn" {
  act political undirected
  requires this.is_vampire
  terms { lasting referendum { votes(this, self.counters) } }
  passes { burn(self) }
}
```

### does_not_unlock

The minion (or card: Corporal Reservoir) does not unlock as normal.

```kotlin
does_not_unlock(minion: card)
```

- `minion`: a card

As in [Sheepdog](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101762-sheepdog.vtes) and [On the Qui Vive](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101321-on-the-qui-vive.vtes):

```kotlin
act other undirected
effect {
  gain_blood(this, 4)
  put_on(self, this)
}
static { does_not_unlock(bearer) }
on unlock_phase(you) { burn(self) }
```

### equip_stealth

The action to equip with this card is at +X stealth (Unlicensed Taxicab). Only in `static`.

```kotlin
equip_stealth(card: card, amount: int)
```

- `card`: a card
- `amount`: a number

As in [Unlicensed Taxicab](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102078-unlicensed-taxicab.vtes):

```kotlin
tags vehicle
holding_limit 1 tag vehicle
static { equip_stealth(self, 1) }
static during during_action if action.acting == bearer
    and (action.kind == hunt or action.kind == recruit or action.kind == employ) { stealth(bearer, +1) }
on blocked if action.acting == bearer and (action.blocker.title == prince or action.blocker.title == archbishop) {
  burn(self)
}
```

### guards_locations

If a card played or controlled by another Methuselah would burn a location the minion's controller controls, they can burn the minion instead (Guardian Ghoul). Only in `static`.

```kotlin
guards_locations(minion: minion)
```

- `minion`: a minion

As in [Guardian Ghoul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100867-guardian-ghoul.vtes):

```kotlin
static { guards_locations(self) }
```

### immune_to_reactions

Reaction cards requiring the Discipline do not affect the minion (Perfect Clarity \[tha\]): during its action they are not played, but for those that only give intercept to a blocker; a bleed redirection is stopped too (LSJ 20010621).

```kotlin
immune_to_reactions(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Perfect Clarity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101386-perfect-clarity.vtes):

```kotlin
immune_to_reactions(this, [dom])
immune_to_reactions(this, [pre])
immune_to_reactions(this, [dom])
```

### intercept

+X intercept (default: this minion). against: only against acting minions of that kind (Carlton Van Wyk, The Unmasking: against vampires; Illuminate: against monsters).

```kotlin
intercept(minion: minion?, amount: int, even_if_not_needed: bool?, against: minion_kind?)
```

- `minion`: a minion, can be left out
- `amount`: a number
- `even_if_not_needed`: true or false, can be left out
- `against`: a kind of minion, can be left out, one of `vampires`, `allies`, `titled_vampires` (vampires with a title), `untitled` (minions without a title, allies too), `infernal` (infernal minions), `monsters` (vampires, and allies that are neither mortal nor animal), `non_mortal_allies` (allies that are not mortal), `non_zombie_allies` (allies that are not zombies), `small_monsters` (vampires with capacity 6 or less, and monsters among the allies that cost 3 pool or less), `small_noninfernal` (vampires with capacity 5 or less that are not infernal)

As in [Anton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200113-anton.vtes) and [Bupe Kuila](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200228-bupe-kuila.vtes):

```kotlin
static { intercept(self, +1) }
```

### lock_failed_blockers

For the rest of the action, minions whose block attempt fails become locked as the action resolves, unless it is blocked after all (Faceless Night \[OBF\], ANK 20190509, ANK 20171017). Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
lock_failed_blockers()
```

As in [Faceless Night](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100687-faceless-night.vtes):

```kotlin
mode [obf] {
  effect { stealth(+1) }
}
mode [OBF] {
  effect {
    stealth(+1)
    lock_failed_blockers()
  }
}
```

### may_block_actions_on

Unlocked minions of the clan may attempt to block an action aimed at the card, beside the normal blockers (Madness Network's burn action). Only in `static`.

```kotlin
may_block_actions_on(card: card, clan: clan)
```

- `card`: a card
- `clan`: a clan

As in [Madness Network](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101139-madness-network.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
static {
  off_turn_actions(Malkavian)
  may_block_actions_on(self, Malkavian)
}
ability "burn" {
  act other directed
  requires this.controller != self.controller
  effect { burn(self) }
}
```

### must_bleed

The minion's only action is a bleed, while it can take one (Chain of Command); basic: only the basic bleed, and a minion that bled before it applied is stuck that turn (Elen Kamjian).

```kotlin
must_bleed(minion: minion, basic: bool?)
```

- `minion`: a minion
- `basic`: true or false, can be left out

As in [Elen Kamjian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201585-elen-kamjian.vtes) and [Chain of Command](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100316-chain-of-command.vtes):

```kotlin
static if you.locked_minions >= 1 { must_bleed(self, basic: true) }
static during during_action if action.acting == self and action.kind == bleed and you.locked_minions >= 1 { bleed(self, +1) }
```

### must_take_card_action

In its controller's minion phase the minion must take the action of the ability named "forced" of a card tagged `forced_action` on it, unless it must hunt (Lunatic Eruption); once it has taken one this turn, or with none it can take, it is free (LSJ 20090226). Only in `static`.

```kotlin
must_take_card_action(minion: minion)
```

- `minion`: a minion

As in [Cry Wolf](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100475-cry-wolf.vtes) and [Lunatic Eruption](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101132-lunatic-eruption.vtes):

```kotlin
static { must_take_card_action(self) }
```

### no_action_lock

The minion does not lock when it takes an action of that kind (Marlena: "does not lock when performing a recruit ally action"). Only in `static`.

```kotlin
no_action_lock(minion: minion, kind: action_kind)
```

- `minion`: a minion
- `kind`: a kind of action, one of `bleed`, `hunt`, `political` (a political action), `equip`, `recruit` (recruiting an ally), `employ` (employing a retainer), `burn` (an action that burns a card in play, as its text gives it), `other` (every action that has no name of its own), `leave_torpor` (a vampire in torpor leaves it), `rescue` (rescuing a vampire from torpor), `diablerise` (diablerie of a vampire in torpor)

As in [Marlena](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200939-marlena.vtes):

```kotlin
static { no_action_lock(self, kind: recruit) }
static if self.recruited_this_turn { cannot_recruit(self) }
```

### no_action_modifiers

No action modifier cards can be played (Blood Siege: "no action modifiers can be played during or after this referendum", in a lasting action made with the terms).

```kotlin
no_action_modifiers()
```

As in [Approximation of Loyalty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100078-approximation-of-loyalty.vtes) and [Blood Siege](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100210-blood-siege.vtes):

```kotlin
requires this.capacity >= 7
mode [pre] {
  when action_announced
  target m: minion where m.ready and (m.is_ally or m.is_vampire and m.capacity <= 6)
  effect { cannot_block(m) }
}
mode [PRE] {
  when as_played if played.card_type == Reaction
    and (played.played_by.is_ally or played.played_by.is_vampire and played.played_by.capacity <= 6)
  effect {
    cancel(played, cost_paid: false)
    no_action_modifiers()
  }
}
```

### no_block_lock

The minion does not lock when its block succeeds (Justine, against a vampire with capacity below 4); combat begins as usual.

```kotlin
no_block_lock(minion: minion)
```

- `minion`: a minion

As in [Justine, Elder of Dallas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200739-justine-elder-of-dallas.vtes) and [Lucas Halton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200868-lucas-halton.vtes):

```kotlin
static during during_action if action.blocker == self and action.acting.is_vampire and action.acting.capacity < 4 { no_block_lock(self) }
```

### no_equipment_bleed

Equipment other than the action's card adds no bleed to the minion's current action (Camera Phone: "no other equipment can increase the bleed amount of this action").

```kotlin
no_equipment_bleed(minion: minion)
```

- `minion`: a minion

As in [Camera Phone](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100287-camera-phone.vtes):

```kotlin
tags electronic
ability "bleed" {
  act bleed directed { bleed(+1) }
  requires this == bearer
}
static during during_action if action.acting == bearer and action.card == self { no_equipment_bleed(bearer) }
```

### no_equipment_intercept

Equipment cannot grant intercept: their intercept is lost while this holds (Din of the Damned, for the action).

```kotlin
no_equipment_intercept()
```

As in [Din of the Damned](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100544-din-of-the-damned.vtes):

```kotlin
when action_announced if action.undirected and action.acting == this
effect {
  lasting action {
    no_equipment_intercept()
    acting_reaction_cost(this, 1, intercept_only: true)
  }
}
```

### no_target_change

Minion cards that would change the target of the current bleed are not playable: "cancel a minion card that would change the target of the bleed as it is played (no cost is paid)" (Contingency Planning), which comes to the same.

```kotlin
no_target_change()
```

As in [Contingency Planning](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100419-contingency-planning.vtes):

```kotlin
tags out_of_turn, own_minion_phase
when during_action if action.kind == bleed and action.acting.controller == you
effect {
  bleed_cap(1)
  lasting action { no_target_change() }
}
```

### off_turn_actions

Unlocked minions of the clan may take actions in any Methuselah's minion phase, ready or not (Madness Network, RTR 19950509; [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Madness Network). Only in `static`.

```kotlin
off_turn_actions(clan: clan)
```

- `clan`: a clan

As in [Madness Network](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101139-madness-network.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
static {
  off_turn_actions(Malkavian)
  may_block_actions_on(self, Malkavian)
}
ability "burn" {
  act other directed
  requires this.controller != self.controller
  effect { burn(self) }
}
```

### only_card_actions

The minion cannot take actions but those the card gives (Reality \[chi\]: "cannot perform actions except to burn this card"). Only in `static`.

```kotlin
only_card_actions(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Reality](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101560-reality.vtes):

```kotlin
static { only_card_actions(bearer, self) }
```

### only_diablerie

While a vampire in torpor the minion can diablerise is there, its only actions are diableries, none of them mandatory; if it must hunt, it may diablerise instead (Undying Thirst). Only in `static`.

```kotlin
only_diablerie(minion: minion)
```

- `minion`: a minion

As in [Undying Thirst](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102069-undying-thirst.vtes):

```kotlin
requires this.clan == Baali
when blocked_before_resolution if action.blocker == this and action.acting.is_vampire
effect { put_on(self, action.acting) }
static { only_diablerie(bearer) }
```

### player_bleed

Each minion the Methuselah controls gets that much bleed (Dream World \[PRE\]; "until a bleed action is blocked": guarded by `bleeds_blocked`).

```kotlin
player_bleed(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Dream World](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100587-dream-world.vtes):

```kotlin
mode [pre] {
  act bleed directed { bleed(+1) }
}
mode [PRE] {
  act other undirected { stealth(+1) }
  tags dream_world_superior
  limit 1 per turn shared dream_world_superior
  effect {
    let n = you.bleeds_blocked
    lasting turn { if you.bleeds_blocked == n { player_bleed(you, +1) } }
  }
}
```

### player_cannot_repeat_action

Minions the Methuselah controls cannot perform the same action again (Delaying Tactics). Only in an effect or in `lasting`, not in `static`.

```kotlin
player_cannot_repeat_action(player: methuselah, action: action)
```

- `player`: a player
- `action`: an action

As in [Delaying Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100519-delaying-tactics.vtes) and [Red Herring](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101573-red-herring.vtes):

```kotlin
when polling if referendum.political
effect {
  cancel_referendum()
  unlock(action.acting)
  if referendum.called_by_card {
    move_to_hand(referendum.card)
  }
  lasting turn { player_cannot_repeat_action(action.acting.controller, action) }
}
```

### recruit_as_if

The minion may recruit allies of the kind as if it met their requirements (Petaniqua \[ADV\]: a werewolf). Only in `static`.

```kotlin
recruit_as_if(minion: minion, kind: string)
```

- `minion`: a minion
- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`

As in [Winterlich](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201471-winterlich.vtes) and [Petaniqua](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201113-petaniqua.vtes):

```kotlin
static { recruit_as_if(self, "changeling") }
static if self.ready { kind_cost(self, "changeling", -1, of: "pool", any_of_yours: true) }
```

### sect_intercept

Vampires of the sect get that much intercept (Priestess of Sekhmet: "while the employer is bleeding, Camarilla vampires get -1 intercept"). Only in `static`.

```kotlin
sect_intercept(sect: sect, amount: int)
```

- `sect`: a sect
- `amount`: a number

As in [Priestess of Sekhmet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101484-priestess-of-sekhmet.vtes):

```kotlin
holding_limit 1
static during during_action if action.acting == bearer and action.kind == bleed and bearer.clan == Ministry
    and action.target.ready_vampires(sect: Camarilla) >= 1 {
  bleed(bearer, +1)
}
static during during_action if action.acting == bearer and action.kind == bleed {
  sect_intercept(Camarilla, -1)
}
```

### stealth

+X stealth (default: this minion).

```kotlin
stealth(minion: minion?, amount: int, even_if_not_needed: bool?)
```

- `minion`: a minion, can be left out
- `amount`: a number
- `even_if_not_needed`: true or false, can be left out

As in [Jost Werner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200727-jost-werner.vtes) and [Lucretia, Cess Queen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200876-lucretia-cess-queen.vtes):

```kotlin
static { stealth(self, +1) }
```

### torpor_block

In an act block: if the action is blocked there is no combat, and a blocking vampire that can commit diablerie may diablerise the acting vampire, as for the leave torpor action (Rapid Healing, Movement of the Slow Body; Rulebook p. 23). Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
torpor_block()
```

As in [Recure of the Homeland](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101571-recure-of-the-homeland.vtes) and [Movement of the Slow Body](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101247-movement-of-the-slow-body.vtes):

```kotlin
requires this.in_torpor
tags usable_locked
act other undirected { stealth(+1); torpor_block() }
effect { move_to_ready(this) }
```

### treated_as_ally

The vampire is a mortal ally for the scope (The Grandest Trick): its blood is its life, it cannot spend or burn blood or use Disciplines, aggravated damage is normal damage, at 0 life it burns. It has no starting life (LSJ 20011214-1). 'As if' requirement grants still work, as for an ally playing a card as a vampire (LSJ 20070301). Attributes that only vampires have are paused (ENGINE-CONV-010). No effect on a minion that is not a vampire. Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
treated_as_ally(minion: minion)
```

- `minion`: a minion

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

### untargetable

The minion cannot be the target of other Methuselahs' actions (Secure Haven). capacity: only of actions by allies and by vampires with that capacity or less (Veneficti: "a directed action performed by an ally or a vampire with capacity 6 or less"). requiring: only of action cards requiring that Discipline (True Faith: "directed actions requiring Dominate or Presence"); `requiring_clan`: cards requiring that clan (Martinelli's Ring); `master_cards`: only other Methuselahs' master cards (Mimir). Only in `static`.

```kotlin
untargetable(minion: minion, capacity: int?, requiring: discipline?, requiring_clan: clan?, master_cards: bool?)
```

- `minion`: a minion
- `capacity`: a number, can be left out
- `requiring`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `requiring_clan`: a clan, can be left out
- `master_cards`: true or false, can be left out

As in [Mimir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200991-mimir.vtes) and [Trophy: Safe Passage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102038-trophy-safe-passage.vtes):

```kotlin
static {
  untargetable(self, master_cards: true)
  bleed(self, +1)
}
```

### untargetable_without

Minions without the Discipline at that level cannot take actions directed at the minion (Sleep Unseen).

```kotlin
untargetable_without(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Shadow Cloak](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102281-shadow-cloak.vtes) and [Sleep Unseen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101804-sleep-unseen.vtes):

```kotlin
mode [obl] {
  when during_action if action.acting == this
  effect { stealth(+1) }
}
mode [OBL] {
  when after_resolution if action.acting == this and action.successful
  effect { put_on(self, this) }
}
static { untargetable_without(bearer, [aus]) }
on unlock_phase(you) { burn(self) }
```

## Values

For conditions and numbers: they change nothing.

### acting_minion

The acting minion of the action under way (bound only during an action).

```kotlin
acting_minion() -> a minion
```

As in [Mithras](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201001-mithras.vtes) and [Lucita](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200875-lucita.vtes):

```kotlin
static { standing_votes(self, 2); bleed(self, +2); strength(self, +1) }
ability "cancel" {
  when as_played if acting_minion() == self and played.card_type == Reaction and played.played_by.younger_than(self)
  limit 1 per action
  cost { burn_blood(self, 2) }
  effect { cancel(played, cost_paid: false) }
}
```

### actions_this_turn

How many actions minions have announced this turn (Gharston Roland).

```kotlin
actions_this_turn() -> a number
```

As in [Gharston Roland](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200511-gharston-roland.vtes) and [Uncontrolled Impulse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102059-uncontrolled-impulse.vtes):

```kotlin
static if actions_this_turn() >= 1 { cannot_act(self) }
```

### equip_action_with

An equip action with that card is under way, not an equipping by an effect (Baseball Bat: "if the action to equip with the Baseball Bat is successful"; Concealed Weapon's doesn't count, LSJ 20080702-2).

```kotlin
equip_action_with(card: card) -> true or false
```

- `card`: a card

As in [Baseball Bat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100137-baseball-bat.vtes):

```kotlin
tags weapon, melee
replace until action_resolved
strike "strength+1 damage" {
  effect { damage(opponent, bearer.strength + 1) }
}
effect {
  if equip_action_with(self) {
    let m = this
    on turn_ends { unlock(m) }
  }
}
```

### in_action

An action is under way (until it is over: its after-resolution damage and blood hunt included, ANK 20171124, LSJ 20090722-2).

```kotlin
in_action() -> true or false
```

As in [Heidelberg Castle, Germany](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100908-heidelberg-castle-germany.vtes) and [Shadow Body](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101735-shadow-body.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability {
  when any_time if not in_action()
  cost { lock(self) }
  target a: vampire where a.ready and a.controller == you
  target b: vampire where b.ready and b.controller == you and b != a
  effect { rearrange(a, b) }
}
```

### in_directed_action

A directed action is under way (Code of Samiel: "sends a vampire to torpor ... as a (D) action"; `acting_minion()` is its acting minion).

```kotlin
in_directed_action() -> true or false
```

As in [Code of Samiel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100372-code-of-samiel.vtes):

```kotlin
on goes_to_torpor if in_directed_action() and not in_combat() and acting_minion().is_vampire
and burner.controller == you and (in_combat() or in_directed_action() and acting_minion() == burner) {
```
