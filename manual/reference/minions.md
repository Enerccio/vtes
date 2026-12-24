---
label: Vampires and other minions
order: 74
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Vampires and other minions

Disciplines, capacity, clan and sect, torpor and diablerie, control, allies and retainers.

Used most: [take_control](#take_control), [uncontrolled](#uncontrolled), [minion](#minion), [discipline](#discipline), [cannot_diablerise](#cannot_diablerise), [vampire](#vampire), [sterile](#sterile), [send_to_torpor](#send_to_torpor), [capacity](#capacity), [move_to_uncontrolled](#move_to_uncontrolled).

## Effects

Something happens, once.

### become_ally

The card becomes a mortal ally (Jake Washington) with that life, strength and bleed, in the ready region; unique if unique is true. Not an ally outside play (LSJ 20071014).

```kotlin
become_ally(card: card, life: int, strength: int, bleed: int, unique: bool?, placeholder: bool?, removed: bool?, controller: methuselah?)
```

- `card`: a card
- `life`: a number
- `strength`: a number
- `bleed`: a number
- `unique`: true or false, can be left out
- `placeholder`: true or false, can be left out
- `removed`: true or false, can be left out
- `controller`: a player, can be left out

As in [Jake Washington](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101019-jake-washington.vtes) and [Blood Brother Ambush](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100195-blood-brother-ambush.vtes):

```kotlin
tags unique
effect {
  put_in_play(self)
  become_ally(self, 1, 0, 0, unique: true)
}
ability "burn" {
  when unlock_phase(you)
  limit 1 per turn
  target v: vampire where v.ready and v.blood == 0
  effect {
    burn(self)
    choose n: int where n >= 1 and n <= 4 { add_blood(v, n) }
  }
}
```

### become_vampire

The card becomes a vampire (group G00054, [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md): Cards that become vampires): its type layer becomes vampire, with the capacity and sect given and the clan of `clan_of`, read once as the effect resolves (ENGINE-CONV-013). Non-unique unless unique is true. Use `minion(card)` to name it afterwards. placeholder: a Master: Discipline card standing for a vampire (Shock Troops, G00113), with the basic level of the card's Discipline and none of its own text.

```kotlin
become_vampire(card: card, capacity: int, sect: sect, clan_of: minion?, unique: bool?, placeholder: bool?, clan: clan?)
```

- `card`: a card
- `capacity`: a number
- `sect`: a sect
- `clan_of`: a minion, can be left out
- `unique`: true or false, can be left out
- `placeholder`: true or false, can be left out
- `clan`: a clan, can be left out

As in [The Embrace](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100633-embrace-the.vtes) and [Tumnimos](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102046-tumnimos.vtes):

```kotlin
requires this.is_vampire and not this.sterile
act other undirected { stealth(+1) }
effect {
  put_in_play(self)
  together {
    become_vampire(self, 1, this.sect, clan_of: this)
    lasting turn { must_hunt(minion(self)) }
  }
}
```

### choose_circle

The vampire's controller chooses a circle (New Blood: Blood Brothers' circles, any name); the vampire belongs to it. The engine offers the circles of the Blood Brothers in play and a new one of its own. A card that names a circle (Achilles' Heel: "choose a circle") holds it the same way, read by `same_circle`. like: no choice, but the circle of that Blood Brother; a choice only when it counts as of any circle (Thicker than Blood's draft effect).

```kotlin
choose_circle(vampire: card, like: minion?)
```

- `vampire`: a card
- `like`: a minion, can be left out

As in [New Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201052-new-blood.vtes) and [Achilles' Heel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100017-achilles-heel.vtes):

```kotlin
on enters_play if in_phase("influence", you) {
  together {
    choose_circle(self)
    draw_crypt(you, 1)
  }
}
static { sterile(self) }
```

### choose_clan

The card's controller chooses a clan (any but Caitiff and the imbued creeds), imprinted on the card as the clan of the minion it is on, the sect left as it is (Clan Impersonation). clan: that clan, with no choice (Unacceptable Appearance: "considered a Pander"). named: the clan is only named on the card, read as card.chosen_clan, not given to its bearer (Trophy: Clan Respect).

```kotlin
choose_clan(card: card, clan: clan?, named: bool?)
```

- `card`: a card
- `clan`: a clan, can be left out
- `named`: true or false, can be left out

As in [Trophy: Clan Respect](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102028-trophy-clan-respect.vtes) and [Clan Impersonation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100353-clan-impersonation.vtes):

```kotlin
tags trophy
effect { put_in_play(self) }
on awarded { choose_clan(self, named: true) }
static { cannot_be_blocked_by_clan(bearer, self.chosen_clan) }
```

### choose_discipline

The card's controller chooses a Discipline (Infernal Pact), read as card.chosen_discipline; with count, that many different ones (Call the Great Beast's three), read by `chosen_disciplines_superior`; `superior_of`: one that minion has at the superior level (Field Training); `not_superior_on`: not one that minion has at the superior level (Sanguine Instruction).

```kotlin
choose_discipline(card: card, count: int?, superior_of: minion?, not_superior_on: minion?)
```

- `card`: a card
- `count`: a number, can be left out
- `superior_of`: a minion, can be left out
- `not_superior_on`: a minion, can be left out

As in [Spontaneous Power](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101855-spontaneous-power.vtes) and [Trophy: Discipline](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102030-trophy-discipline.vtes):

```kotlin
tags unique
target v: vampire
effect {
  put_on(self, v)
  choose_discipline(self, count: 1)
}
static { chosen_discipline_level(bearer, self) }
```

### copy_disciplines

The card, a vampire now, has the Disciplines the other vampire has, at the levels it has them, read once (Dual Form \[PRO\], LSJ 20071005-1).

```kotlin
copy_disciplines(card: card, from: minion)
```

- `card`: a card
- `from`: a minion

As in [Dual Form](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100592-dual-form.vtes):

```kotlin
copy_disciplines(v, this)
```

### diablerize

The vampire playing the card commits diablerie on the vampire (Rulebook p. 34), with the blood hunt after it, instead of the victim going to torpor (Amaranth).

```kotlin
diablerize(victim: minion)
```

- `victim`: a minion

As in [Amaranth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100043-amaranth.vtes) and [Fire on the Mountain](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100735-fire-on-the-mountain.vtes):

```kotlin
requires this.is_vampire and this.can_diablerise and not this.going_to_torpor and not this.being_burned
when torpor_replacement if vampire == opponent
effect { diablerize(opponent) }
```

### free_slave

The slave is a slave no more (Virstania: "remove his or her slave status"): read as minion.freed, which the slaves' own rules check.

```kotlin
free_slave(minion: minion)
```

- `minion`: a minion

As in [Virstania, The Great Mother](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201454-virstania-the-great-mother.vtes) and [Reindoctrination](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101589-reindoctrination.vtes):

```kotlin
ability "free a slave" {
  act other undirected { stealth(+1) }
  requires this.clan == Gargoyle and this.has_tag(#slave) and not this.freed and self.ready and this.controller == you
  effect {
    free_slave(this)
    set_sect(this, Independent)
  }
}
ability "bleed" {
  act bleed directed { bleed(+1) }
  requires this.clan == Gargoyle and (not this.has_tag(#slave) or this.freed) and self.ready and this.controller == you
  cost { burn_blood(this, 1) }
}
```

### gain_discipline_level

The minion's controller chooses a Discipline it doesn't have at superior; it gets +1 level of it (basic if it had none) until its controller's next unlock phase (Vial of Elder Vitae).

```kotlin
gain_discipline_level(minion: minion)
```

- `minion`: a minion

As in [Vial of Elder Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102114-vial-of-elder-vitae.vtes):

```kotlin
ability "burn" {
  when any_time
  effect {
    let v = bearer
    burn(self)
    gain_discipline_level(v)
  }
}
```

### gain_discipline_of_victim

The vampire's controller chooses a Discipline the victim has, read now, before a diablerie burns it; the vampire gets +1 level of it for the rest of the game (Cloak of Blood).

```kotlin
gain_discipline_of_victim(minion: minion, victim: minion)
```

- `minion`: a minion
- `victim`: a minion

As in [Cloak of Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100360-cloak-of-blood.vtes):

```kotlin
requires this.capacity > 5 and this.can_diablerise
act other directed
target v: vampire where v.in_torpor
effect {
  lasting action { standing_votes(this, +2) }
  may { gain_discipline_of_victim(this, v) }
  diablerize(v)
}
```

### gain_superior_discipline_of

The minion's controller chooses a Discipline another ready vampire the Methuselah controls has at superior; the minion gets +1 level of it for the rest of the game (Nickolai, The Survivor).

```kotlin
gain_superior_discipline_of(minion: minion, player: methuselah)
```

- `minion`: a minion
- `player`: a player

As in [Nickolai, The Survivor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201056-nickolai-the-survivor.vtes):

```kotlin
ability "Discipline" {
  act other undirected { stealth(+1) }
  requires this == self
  cost { burn_blood(self, 1) }
  effect { gain_superior_discipline_of(self, you) }
}
```

### imprint

Copies the minion's clan and sect onto the card, once (Derange: set as it is played, LSJ 20070707). `clan_only`: the clan alone, the bearer keeping its sect (Revelation of the Sire).

```kotlin
imprint(card: card, minion: minion, clan_only: bool?)
```

- `card`: a card
- `minion`: a minion
- `clan_only`: true or false, can be left out

As in [Revelation of the Sire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101625-revelation-of-the-sire.vtes) and [Derange](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100527-derange.vtes):

```kotlin
act other undirected
requires this.is_vampire and not this.sterile and this.clan != Caitiff
target v: vampire where v.clan == Caitiff and v.younger_than(this)
effect {
  put_on(self, v)
  imprint(self, this, clan_only: true)
}
static { capacity(bearer, +1) }
```

### imprint_sect

The card gives its bearer the sect while it is on it (Writ of Acceptance: "considered a Camarilla vampire"); the bearer's clan stays its own.

```kotlin
imprint_sect(card: card, sect: sect)
```

- `card`: a card
- `sect`: a sect

As in [Writ of Acceptance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102196-writ-of-acceptance.vtes) and [The Red Question](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101575-red-question-the.vtes):

```kotlin
effect { imprint_sect(self, Camarilla) }
```

### incapacitate

The imbued goes to the incapacitated region.

```kotlin
incapacitate(minion: minion)
```

- `minion`: a minion

As in [Soul Gem of Etrius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101832-soul-gem-of-etrius.vtes):

```kotlin
incapacitate(c)
```

### merge_from_crypt

Search the controller's crypt for the other version of the vampire (advanced or base) and merge it with the vampire (Gift of Experience; Rulebook p. 36); anywhere: the uncontrolled region and the ash heap too (Epiphany).

```kotlin
merge_from_crypt(vampire: minion, anywhere: bool?)
```

- `vampire`: a minion
- `anywhere`: true or false, can be left out

As in [Gift of Experience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100826-gift-of-experience.vtes) and [Legacy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101085-legacy.vtes):

```kotlin
target v: vampire where v.controller == you and v.ready and not v.locked and not v.merged
effect {
  lock(v)
  merge_from_crypt(v)
}
```

### move_to_uncontrolled

Move a vampire to its last permanent controller's uncontrolled region, breaking temporary control (Banishment; from an ash heap: Hand of Conrad). Cards and counters on it stay, out of play, their effects paused (ENGINE-CONV-007, PIB 20140122).

```kotlin
move_to_uncontrolled(card: card)
```

- `card`: a card

As in [The Peace of Khetamon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101379-peace-of-khetamon-the.vtes) and [Banishment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100131-banishment.vtes):

```kotlin
terms { choose v: vampire where v.in_torpor }
passes { move_to_uncontrolled(v) }
```

### pass_control_counterclockwise

Control of the card passes counter-clockwise, from its controller's predator round, to the first Methuselah who controls a ready vampire of the sect, or the card is burned if none does (The Admonitions).

```kotlin
pass_control_counterclockwise(card: card, sect: sect)
```

- `card`: a card
- `sect`: a sect

As in [The Admonitions](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100023-admonitions-the.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
ability "discard" {
  when any_time if you.ready_vampires(sect: Sabbat) >= 1
  cost { lock(self) }
  effect { choose c: card in hand(you) { discard(c) } }
}
ability "draw" {
  when any_time if you.ready_vampires(black_hand: true) >= 1
  cost { lock(self) }
  effect { draw(you, 2) }
}
on discard_phase(you) { pass_control_counterclockwise(self, sect: Sabbat) }
```

### raise_inferior_discipline

The minion's controller chooses a Discipline it has at inferior; it has it at superior until its controller's next master phase (Camarilla Vitae Slave).

```kotlin
raise_inferior_discipline(minion: minion)
```

- `minion`: a minion

As in [Camarilla Vitae Slave](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100286-camarilla-vitae-slave.vtes) and [Feral Spirit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100721-feral-spirit.vtes):

```kotlin
static { capacity(bearer, +1) }
ability {
  when master_phase(bearer.controller)
  limit 1 per turn
  effect { raise_inferior_discipline(bearer) }
}
```

### recover

An incapacitated imbued moves to its controller's ready region and gains 1 life, not above its starting life (Bond, Jennie "Cassie247" Orne).

```kotlin
recover(minion: minion)
```

- `minion`: a minion

As in [Bond](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100234-bond.vtes) and [Jennie "Cassie247" Orne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200689-jennie-cassie247-orne.vtes):

```kotlin
act other undirected { stealth(+1) }
target i: minion where i.incapacitated
effect { recover(i) }
```

### redistribute_circle

Move blood and equipment among the Blood Brothers of the minion's circle, as its controller wishes (Redistribution).

```kotlin
redistribute_circle(minion: minion)
```

- `minion`: a minion

As in [Redistribution](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101579-redistribution.vtes):

```kotlin
redistribute_circle(this)
redistribute_circle(this)
```

### reduce_capacity

The vampire's capacity is 1 lower, never below 1, until its controller uses a master phase action to lock it (Elixir of Distillation); several add up.

```kotlin
reduce_capacity(vampire: minion)
```

- `vampire`: a minion

As in [Elixir of Distillation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100627-elixir-of-distillation.vtes):

```kotlin
tags weapon
requires this.sect == Anarch
strike "burn 1 blood and capacity" {
  range ranged
  effect {
    if opponent.is_vampire {
      burn_blood(opponent, 1)
      reduce_capacity(opponent)
    }
    burn(self)
  }
}
```

### send_to_torpor

Send a vampire to torpor.

```kotlin
send_to_torpor(vampire: vampire)
```

- `vampire`: a vampire

As in [Cedrick Calhoun](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201626-cedrick-calhoun.vtes) and [Mistaken Identity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101227-mistaken-identity.vtes):

```kotlin
on referendum_resolved if referendum.caller == self and not referendum.passed {
  on action_resolved { if self.ready { send_to_torpor(self) } }
}
```

### set_sect

The vampire's sect becomes the sect (a set-layer effect, [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Events and global rule changes): permanent, unless in a lasting block.

```kotlin
set_sect(vampire: minion, sect: sect)
```

- `vampire`: a minion
- `sect`: a sect

As in [Into the Fire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101000-into-the-fire.vtes) and [Out of the Frying Pan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101336-out-of-the-frying-pan.vtes):

```kotlin
tags trifle
target v: vampire where v.controller == you and v.ready and v.sect != Sabbat
effect { set_sect(v, Sabbat) }
```

### take_control

The Methuselah takes control of the card (a location stolen as an action, an event passed on: Scourge of the Enochians). `until_end_of_turn`: temporary control (G00001), back to the previous controller at the end of the turn (Puppet Master). `until_unlock_of`: until that Methuselah's next unlock phase, ended before unlocking (Parmenides: "your predator takes control of him until your next unlock phase").

```kotlin
take_control(
    card: card,
    player: methuselah,
    until_end_of_turn: bool?,
    until_next_unlock: bool?,
    until_end_of_next_action: bool?,
    must_bleed_prey: bool?,
    until_end_of_next_turn: bool?,
    until_unlock_of: methuselah?,
    until_end_of_minion_phase: bool?)
```

- `card`: a card
- `player`: a player
- `until_end_of_turn`: true or false, can be left out
- `until_next_unlock`: true or false, can be left out
- `until_end_of_next_action`: true or false, can be left out
- `must_bleed_prey`: true or false, can be left out
- `until_end_of_next_turn`: true or false, can be left out
- `until_unlock_of`: a player, can be left out
- `until_end_of_minion_phase`: true or false, can be left out

As in [Disputed Territory](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100557-disputed-territory.vtes) and [Scourge of the Enochians](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101697-scourge-of-the-enochians.vtes):

```kotlin
terms {
  choose l: card where l.has_tag(#location)
  choose m: methuselah
}
passes { take_control(l, m) }
```

### torpor_instead_of_burn

The vampire that would be burned goes to torpor instead (Reform Body); a diablerie is then unsuccessful: nothing is taken and no blood hunt is called (LSJ 19970224).

```kotlin
torpor_instead_of_burn()
```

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

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### any_circle

Blood Brothers play cards that require Sanguinus as if the minion were a member of any circle (Angelo): `same_circle` holds between it and any minion. Only in `static`.

```kotlin
any_circle(minion: minion)
```

- `minion`: a minion

As in [Angelo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200094-angelo.vtes):

```kotlin
tags red_list
static {
  sterile(self)
  cannot_employ(self)
}
static { any_circle(self) }
ability "burn a location" {
  act other directed at m: methuselah where m != you
  requires this == self
  target l: card where l.has_tag(#location) and l.controller == m and l.in_play
  effect { burn(l) }
}
```

### any_discipline_basic

The vampire may play cards that require a Discipline as though it had the basic level of that Discipline (Ian Forestal); not Maleficia or Striga, which are not Disciplines. Only in `static`.

```kotlin
any_discipline_basic(minion: minion)
```

- `minion`: a minion

As in [Ian Forestal](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200616-ian-forestal.vtes) and [Infernal Familiar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100978-infernal-familiar.vtes):

```kotlin
static { any_discipline_basic(self) }
static { master_discipline_superior(self) }
```

### as_any_clan_and_sect

The vampire, and its controller, play cards requiring a sect and/or clan as if it were of that sect and clan (Mata Hari): only the requirements of the card being played see it so. `once_each_game`: each clan and sect only once each game (Vidal Jarbeaux), counted as the card is played, a cancelled one too (ANK 20200710). traits: also a title (as a member of its sect), Red List, Black Hand, Seraph or flight, or the lack of one, each once each game the same way (Vidal Jarbeaux, LSJ 20050128, LSJ 20081120-1); the card's own effects see it. `titles_and_sects`: a title (as a member of its sect) and a sect, never a clan (Vlad Tepes). Only in `static`.

```kotlin
as_any_clan_and_sect(minion: minion, once_each_game: bool?, traits: bool?, titles_and_sects: bool?)
```

- `minion`: a minion
- `once_each_game`: true or false, can be left out
- `traits`: true or false, can be left out
- `titles_and_sects`: true or false, can be left out

As in [Vlad Tepes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201456-vlad-tepes.vtes) and [Vidal Jarbeaux](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201446-vidal-jarbeaux.vtes):

```kotlin
static { as_any_clan_and_sect(self, titles_and_sects: true); bleed(self, +1) }
```

### becomes_red_list

The minion is Red List (Red List, Trumped-Up Charges), in a lasting game block or a static of a card on it.

```kotlin
becomes_red_list(minion: minion)
```

- `minion`: a minion

As in [Red List](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101574-red-list.vtes) and [Public Enemy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101512-public-enemy.vtes):

```kotlin
requires this.ready and this.titled and not this.red_list
act other directed at m: methuselah where m != you
target t: minion where t.ready and t.controller == m and (t.is_ally or t.is_vampire and t.younger_than(this))
effect {
  cannot_block(t)
  lasting game { becomes_red_list(t) }
}
```

### cannot_diablerise

The vampire cannot commit diablerie: no diablerise action, no diablerie as the blocker of a leave torpor action (Alastor). Only in `static`.

```kotlin
cannot_diablerise(minion: minion)
```

- `minion`: a minion

As in [Pedrag Hasek](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201107-pedrag-hasek.vtes) and [Abd al-Rashid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200004-abd-al-rashid.vtes):

```kotlin
static { cannot_diablerise(self) }
```

### cannot_have_equipment

The minion cannot have equipment: none is offered to it, from hand or another minion (Beast, The Leatherface of Detroit; Ponticulus). Only in `static`.

```kotlin
cannot_have_equipment(minion: minion)
```

- `minion`: a minion

As in [Helen Fairchild](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200585-helen-fairchild.vtes) and [Beast, The Leatherface of Detroit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200179-beast-the-leatherface-of-detroit.vtes):

```kotlin
static { sterile(self); cannot_have_equipment(self); cannot_use_equipment(self) }
```

### cannot_play_superior

The minion cannot play cards at the superior level of a Discipline (Fata Amria). Only in `static`.

```kotlin
cannot_play_superior(minion: minion)
```

- `minion`: a minion

As in [Fata Amria](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100706-fata-amria.vtes):

```kotlin
static { cannot_play_superior(bearer) }
```

### cannot_use_equipment

The minion cannot use equipment (Form of the Bat).

```kotlin
cannot_use_equipment(minion: minion)
```

- `minion`: a minion

As in [Helen Fairchild](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200585-helen-fairchild.vtes) and [Howler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200607-howler.vtes):

```kotlin
static { sterile(self); cannot_have_equipment(self); cannot_use_equipment(self) }
```

### capacity

The vampire's capacity changes. From a card representing a title, only while the bearer holds that title: none while it is contested or replaced (G00038, TOM 19960210).

```kotlin
capacity(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Camarilla Vitae Slave](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100286-camarilla-vitae-slave.vtes) and [Wrath of the Inner Circle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102195-wrath-of-the-inner-circle.vtes):

```kotlin
static { capacity(bearer, +1) }
ability {
  when master_phase(bearer.controller)
  limit 1 per turn
  effect { raise_inferior_discipline(bearer) }
}
```

### capacity_cap

Vampires with capacity greater than the amount (minimum 1) are considered to have that capacity, including changes from other effects (Wormwood, LSJ 20051205); excess blood drains. Only in `static`.

```kotlin
capacity_cap(amount: int)
```

- `amount`: a number

As in [Wormwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102194-wormwood.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 1
replace until discard_phase(you)
on enters_play { add_counters(self, 10) }
on card_played if played != self and played.has_tag(#gehenna) { remove_counters(self, 1) }
static { capacity_cap(self.counters) }
```

### capacity_for_others

For cards played by other Methuselahs, the vampire has that much more capacity (Orun). Only in `static`.

```kotlin
capacity_for_others(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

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
on state_check if self.first_named_on_bearer and bearer.count_named_on("Aye", or_named: "Orun") > bearer.capacity { burn(self) }
```

### chosen_discipline_level

The vampire has one more level of the Discipline chosen on the card (Spontaneous Power). Only in `static`.

```kotlin
chosen_discipline_level(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Spontaneous Power](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101855-spontaneous-power.vtes) and [Vial of Zapathasura's Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102391-vial-of-zapathasura-s-vitae.vtes):

```kotlin
tags unique
target v: vampire
effect {
  put_on(self, v)
  choose_discipline(self, count: 1)
}
static { chosen_discipline_level(bearer, self) }
```

### chosen_disciplines_superior

The minion has the superior level of each Discipline chosen for the card (`choose_discipline` with count: Call the Great Beast). Only in `static`.

```kotlin
chosen_disciplines_superior(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Call the Great Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100280-call-the-great-beast.vtes):

```kotlin
chosen_disciplines_superior(minion(self), self)
```

### circle

The minion belongs to that Blood Brother circle (Rulebook p. 41: "Chicago Circle:" on the card). Only in `static`.

```kotlin
circle(minion: minion, name: string)
```

- `minion`: a minion
- `name`: the city of a Blood Brother circle, such as `"Budapest"`, `"Chicago"`, `"Kiev"`, `"Mexico City"`, `"Torrance"`

As in [Kyrylo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200799-kyrylo.vtes) and [Ilse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200628-ilse.vtes):

```kotlin
static { circle(self, "Kiev"); sterile(self) }
```

### clan_and_sect_from

The minion has the clan and sect imprinted on the card (Derange; ENGINE-CONV-013). Only in `static`.

```kotlin
clan_and_sect_from(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Feral Spirit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100721-feral-spirit.vtes) and [Derange](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100527-derange.vtes):

```kotlin
target v: vampire where v.controller == you and (v.clan == Gangrel or v.clan == Gangrel_antitribu)
effect {
  put_on(self, v)
  set_sect(v, Sabbat)
  raise_inferior_discipline(v)
}
static {
  clan_and_sect_from(bearer, self)
  discipline(bearer, [spi])
  sterile(bearer)
}
```

### clan_discipline

Vampires of the clan have the Discipline at that level (Khazar's Diary: "Giovanni get superior Necromancy").

```kotlin
clan_discipline(clan: clan, discipline: discipline)
```

- `clan`: a clan
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Khazar's Diary (Endless Night)](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101046-khazar-s-diary-endless-night.vtes):

```kotlin
static if self.counters >= 7 { clan_discipline(Giovanni, [NEC]) }
```

### combat_cards_as_superior

Vampires with the basic level of the discipline can play combat cards requiring it as if they had it at superior (Tremere Convocation). Only in `static`.

```kotlin
combat_cards_as_superior(discipline: discipline)
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Tremere Convocation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102020-tremere-convocation.vtes):

```kotlin
static { combat_cards_as_superior([tha]) }
```

### combat_disciplines_superior

The vampire plays combat cards as if it had the superior level of each Discipline it has (Haven Affinity). Only in `static`.

```kotlin
combat_disciplines_superior(minion: minion)
```

- `minion`: a minion

As in [Haven Affinity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100895-haven-affinity.vtes):

```kotlin
tags unique
target v: vampire where v.controller == you and v.clan == Tzimisce
effect { put_on(self, v) }
static during combat if combat.from_block_by(bearer) { combat_disciplines_superior(bearer) }
```

### counter_sect

A vampire of the clan with any counters of that kind is considered of the sect, whatever its underlying sect becomes (Tegyrius, Vizier's allegiance counters, ANK 20180626-2).

```kotlin
counter_sect(kind: string, clan: clan, sect: sect)
```

- `kind`: the name of the counters: any word, the same wherever the card speaks of them
- `clan`: a clan
- `sect`: a sect

As in [Tegyrius, Vizier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201352-tegyrius-vizier.vtes):

```kotlin
ability "allegiance" {
  act other undirected { stealth(+1) }
  requires this.is_vampire and this.clan == Assamite and self.ready
  effect {
    add_counters(this, 1, kind: "allegiance")
    lasting game { counter_sect("allegiance", Assamite, Camarilla) }
  }
}
static { cannot_diablerise(self) } // blood cursed (Rulebook glossary: cannot commit diablerie)
static {
  strength(self, +1)
}
```

### diablerist_cannot_take

A vampire diablerizing the bearer cannot take this card (Soul Gem of Etrius). Only in `static`.

```kotlin
diablerist_cannot_take(card: card)
```

- `card`: a card

As in [Soul Gem of Etrius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101832-soul-gem-of-etrius.vtes):

```kotlin
static { diablerist_cannot_take(self) }
```

### discipline

The minion has the discipline at that level (equipment: Hand of Conrad's \[POT\]); unusable while the minion cannot use the card that gives it (RTR 20010711).

```kotlin
discipline(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Handsome Dan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200563-handsome-dan.vtes) and [Malachai](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200901-malachai.vtes):

```kotlin
static { discipline(self, [fli]) }
```

### discipline_as_superior

The minion plays cards requiring the Discipline as though it had the superior level (Infernal Pact), whether it has the Discipline or not. Only in `static`.

```kotlin
discipline_as_superior(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Trophy: Discipline](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102030-trophy-discipline.vtes) and [Infernal Pact](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100979-infernal-pact.vtes):

```kotlin
tags trophy
effect { put_in_play(self) }
on awarded { choose_discipline(self) }
static { discipline_as_superior(bearer, self.chosen_discipline) }
```

### discipline_basic_for

The Methuselah's vampires may play cards requiring the Discipline at the basic level as though they had it, the card costing them extra blood more (Phagian); minion: only that vampire (Amulet of Temporal Perception: "this vampire can burn 1 blood to play a card requiring Temporis as if they had basic Temporis"). Only in `static`.

```kotlin
discipline_basic_for(player: methuselah, discipline: discipline, extra: int, minion: minion?)
```

- `player`: a player
- `discipline`: a Discipline, as \[aus\] or \[AUS\]
- `extra`: a number
- `minion`: a minion, can be left out

As in [Phagian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201119-phagian.vtes) and [Amulet of Temporal Perception](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100048-amulet-of-temporal-perception.vtes):

```kotlin
static { discipline_basic_for(you, [nec], 1) }
```

### discipline_cards_no_capacity

Master: Discipline cards on the vampire give it no capacity, only their Discipline (Seterpenre: "Discipline cards do not affect his capacity").

```kotlin
discipline_cards_no_capacity(minion: minion)
```

- `minion`: a minion

As in [Seterpenre](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201269-seterpenre.vtes):

```kotlin
static { discipline_cards_no_capacity(self) }
```

### discipline_level

The vampire has one more level of the discipline than it would (none to basic, basic to superior), without being a Master: Discipline card (Proxy Kissed: "+1 level of Potence").

```kotlin
discipline_level(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Proxy Kissed](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101504-proxy-kissed.vtes) and [Sanguine Instruction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101680-sanguine-instruction.vtes):

```kotlin
tags out_of_turn, any_turn
when influenced if vampire.clan == Giovanni
effect {
  put_on(self, vampire)
  add_blood(vampire, 1)
}
static { discipline_level(bearer, [pot]); discipline_level(bearer, [for]); capacity(bearer, +1) }
```

### disciplines_of

The minion plays cards as if it had every Discipline of the other vampire, at its level (Gestalt \[SAN\]: "as if he or she possessed all of the chosen Blood Brothers' Disciplines"), in a lasting block.

```kotlin
disciplines_of(minion: minion, from: minion)
```

- `minion`: a minion
- `from`: a minion

As in [Gestalt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100815-gestalt.vtes):

```kotlin
lasting action { disciplines_of(me, b) }
```

### gains_black_hand

The vampire is Black Hand while it is Sabbat (Blooding, Cadet: LSJ 20070322).

```kotlin
gains_black_hand(minion: minion)
```

- `minion`: a minion

As in [Blooding](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100220-blooding.vtes) and [Mateusz Kazimirski, Biker of Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200959-mateusz-kazimirski-biker-of-blood.vtes):

```kotlin
requires this.sect == Sabbat
holding_limit 1
requires this.sect == Sabbat
act other undirected { stealth(+1) }
effect {
  put_on(self, this)
  gain_blood(this, 1)
}
static { gains_black_hand(bearer) }
```

### gains_infernal

The minion is infernal (Barbaro Lucchese's taint counters: "the minion becomes infernal"), in a lasting block.

```kotlin
gains_infernal(minion: minion)
```

- `minion`: a minion

As in [The Textbook Damnation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101962-textbook-damnation-the.vtes) and [Infamous Insurgent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100975-infamous-insurgent.vtes):

```kotlin
tags unique
static {
  discipline(bearer, [DAI])
  gains_infernal(bearer)
  blood_cost_change(bearer, -2, discipline: [dai])
}
on master_phase(bearer.controller) if bearer.locked { burn(self) }
```

### gains_seraph

The vampire is a Seraph (Seraph). Only in `static`.

```kotlin
gains_seraph(minion: minion)
```

- `minion`: a minion

As in [Seraph](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101723-seraph.vtes) and [Trophy: Chosen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102027-trophy-chosen.vtes):

```kotlin
requires this.black_hand
terms {
  choose v: vampire where v.black_hand and not v.seraph and v.capacity > 5
  lasting referendum { for each n: vampire where n.sect != Sabbat { cannot_vote(n) } }
}
passes {
  put_on(self, v)
  gain_blood(v, 2)
}
static { gains_seraph(bearer) }
```

### hand_size_by_capacity

Each Methuselah gets +1 hand size for each ready vampire with capacity above that they control (Servius Marius Pustula). Only in `static`.

```kotlin
hand_size_by_capacity(capacity: int)
```

- `capacity`: a number

As in [Servius Marius Pustula](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201268-servius-marius-pustula.vtes):

```kotlin
static { hand_size_by_capacity(7) }
```

### held_in_torpor

The vampire cannot be moved to the ready region or be diablerised (Carver's Meat Packing and Storage's hostage counters). Only in `static`.

```kotlin
held_in_torpor(minion: minion)
```

- `minion`: a minion

As in [Carver's Meat Packing and Storage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100303-carver-s-meat-packing-and-storage.vtes):

```kotlin
static { for each v: vampire where v.counters_of("hostage") >= 1 { held_in_torpor(v) } }
```

### immune_to_gehenna

Gehenna events in play do not affect the vampire: the statics of a card tagged gehenna naming it are not read (Karen Suadela). Only in `static`.

```kotlin
immune_to_gehenna(minion: minion)
```

- `minion`: a minion

As in [Karen Suadela](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200753-karen-suadela.vtes):

```kotlin
static if self.title == prince { immune_to_gehenna(self) }
static during during_action if action.acting == self and action.undirected { stealth(self, +1) }
```

### kind_instead

The ally is of that kind instead of what it used to be (Pressing Flesh: "This ally is a zombie instead of what it used to be"): `of_kind` reads it. Only in `static`.

```kotlin
kind_instead(minion: minion, kind: string)
```

- `minion`: a minion
- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`

As in [Pressing Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101481-pressing-flesh.vtes):

```kotlin
kind_instead(bearer, "zombie")
```

### kind_starting_life

Allies and retainers of the kind come into play with more life (Carmine Giovanni: "Wraiths come into play with 1 additional life"). player: only those that Methuselah controls (Ashur-uballit: "zombies ... you recruit or employ"). Only in `static`.

```kotlin
kind_starting_life(kind: string, amount: int, player: methuselah?)
```

- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`
- `amount`: a number
- `player`: a player, can be left out

As in [Ashur-uballit, Son of the Abyss](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201741-ashur-uballit-son-of-the-abyss.vtes) and [Carmine Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200247-carmine-giovanni.vtes):

```kotlin
static { bleed(self, +1) }
static if self.ready { kind_starting_life("zombie", 1, player: you) }
```

### life_from_bearer

A retainer that would lose life or be burned: its bearer burns a blood or life instead, and the retainer is burned only if the bearer can't (Ilomba). Only in `static`.

```kotlin
life_from_bearer(retainer: card)
```

- `retainer`: a card

As in [Ilomba](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100956-ilomba.vtes):

```kotlin
requires this.sect == Laibon
holding_limit 1
mode "yours" {
  act employ undirected
  target t: minion where t.ready and t.controller == you
  effect { put_on(self, t); set_counters(self, 1) }
}
mode "another's" {
  act employ directed at p: methuselah where p != you { stealth(+1) }
  target t: minion where t.ready and t.controller == p
  effect { put_on(self, t); set_counters(self, 1) }
}
static { life_from_bearer(self) }
```

### linked_discipline

Each vampire of the clan is considered to have the second Discipline at the level it has the first, read from the layer below every link (Treaty of Laibach; ENGINE-CONV-004). Only in `static`.

```kotlin
linked_discipline(clan: clan, from: discipline, to: discipline)
```

- `clan`: a clan
- `from`: a Discipline, as \[aus\] or \[AUS\]
- `to`: a Discipline, as \[aus\] or \[AUS\]

As in [Treaty of Laibach](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102018-treaty-of-laibach.vtes):

```kotlin
tags unique
requires you.ready_vampires(clan: Follower_of_Set) >= 1 and you.ready_vampires(clan: Tremere) >= 1
effect { put_in_play(self) }
static {
  linked_discipline(Follower_of_Set, [ser], [tha])
  linked_discipline(Tremere, [tha], [ser])
}
```

### master_discipline

A Master: Discipline card on the vampire: +1 level of the discipline (a basic level for the first, superior with a second or over a basic printed one) and +1 capacity.

```kotlin
master_discipline(minion: minion, discipline: discipline)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Animalism](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100070-animalism.vtes) and [Auspex](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100114-auspex.vtes):

```kotlin
target v: vampire where not v.has([ANI])
effect { put_on(self, v) }
static { master_discipline(bearer, [ani]) }
```

### master_discipline_superior

Each Master: Discipline card on the vampire gives it the superior level of its Discipline (Ian Forestal). Only in `static`.

```kotlin
master_discipline_superior(minion: minion)
```

- `minion`: a minion

As in [Ian Forestal](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200616-ian-forestal.vtes):

```kotlin
static { any_discipline_basic(self) }
static { master_discipline_superior(self) }
```

### merged_sect

The merged vampire is of the sect, until an effect sets another ("\[MERGED\] Independent": Tariq, Petaniqua; an anarch token is burned as it merges, ANK 20180523).

```kotlin
merged_sect(minion: minion, sect: sect)
```

- `minion`: a minion
- `sect`: a sect

As in [Yazid Tamari](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201486-yazid-tamari.vtes) and [Tariq, The Silent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201345-tariq-the-silent.vtes):

```kotlin
tags black_hand
static during during_action if action.acting == self and action.directed { stealth(self, +1) }
static if self.merged { merged_sect(self, Anarch) }
```

### must_diablerise

While an older vampire it may diablerise is in torpor, the vampire's diablerie actions are mandatory, unless it must hunt (Phillipe Rigaud). Only in `static`.

```kotlin
must_diablerise(minion: minion)
```

- `minion`: a minion

As in [Phillipe Rigaud](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201123-phillipe-rigaud.vtes):

```kotlin
tags black_hand
static {
  must_diablerise(self)
}
static during during_action if action.undirected { cannot_block(self) }
```

### not_infernal

The minion is not infernal (Rulebook p. 41: it unlocks as normal, and cards that need an infernal vampire don't see it). No printed card does this yet; Maleficia's "burn this card if this vampire is not infernal" is tested with a card made for the test.

```kotlin
not_infernal(minion: minion)
```

- `minion`: a minion

As in [Valerius Maior, Hell's Fool](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201422-valerius-maior-hell-s-fool.vtes):

```kotlin
tags infernal, red_list
static during during_action if action.attempted_block_by(self) {
  cannot_play_discipline_cards(action.acting, discipline: [chi], card_type: Action_Modifier)
  cannot_play_discipline_cards(action.acting, discipline: [obf], card_type: Action_Modifier)
  cannot_play_discipline_cards(action.acting, discipline: [chi], card_type: Combat)
  cannot_play_discipline_cards(action.acting, discipline: [obf], card_type: Combat)
}
static if self.merged { not_infernal(self); not_red_list(self); capacity(self, -2); merged_sect(self, Independent) }
```

### not_mortal

The ally is not mortal (Ghouled: "considered a ghoul and not a mortal"). Only in `static`.

```kotlin
not_mortal(minion: minion)
```

- `minion`: a minion

As in [Ghouled](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100820-ghouled.vtes):

```kotlin
when action_announced if action.kind == recruit and action.card.of_kind("mortal")
effect {
  on action_resolved {
    if action.successful {
      put_on(self, minion(action.card))
      add_counters(action.card, 1)
    }
  }
}
static { not_mortal(bearer) }
static { play_as_vampire(bearer, [pot], card_type: Combat, once_each_combat: true) }
```

### not_red_list

The minion is no longer Red List (Priority Shift; Valerius Maior merged).

```kotlin
not_red_list(minion: minion)
```

- `minion`: a minion

As in [Priority Shift](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101488-priority-shift.vtes) and [Valerius Maior, Hell's Fool](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201422-valerius-maior-hell-s-fool.vtes):

```kotlin
requires this.ready and this.titled and not this.red_list
act other undirected { stealth(+1) }
target t: minion where t.red_list
effect { lasting game { not_red_list(t) } }
```

### play_as_clan

The minion plays cards requiring the clan as if it were of it (Tatiana Stepanova: "as if she were of that required clan"): only the requirements of the card being played see it so. Only in `static`.

```kotlin
play_as_clan(minion: minion, clan: clan)
```

- `minion`: a minion
- `clan`: a clan

As in [Gem Ghastly](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200498-gem-ghastly.vtes) and [Philip van Vermeer IV](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201121-philip-van-vermeer-iv.vtes):

```kotlin
static { play_as_clan(self, Ventrue) }
```

### play_as_sect

The minion plays cards requiring the sect as if it were of it (Kemintiri \[MERGED\]: "a Camarilla vampire"); with `play_as_clan`, any combination of them. Only in `static`.

```kotlin
play_as_sect(minion: minion, sect: sect)
```

- `minion`: a minion
- `sect`: a sect

As in [Victor Gerard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201439-victor-gerard.vtes) and [Kemintiri](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200770-kemintiri.vtes):

```kotlin
static { play_as_sect(self, Camarilla) }
static if self.title == baron { play_as_title(self, prince) }
```

### play_as_title

The minion may play a card that requires the title as if it had it, burning the card named to do so (Will of the Council: "burn this card to play a card that requires a prince as if he or she were a prince"). Only that card's requirements see the title. With no card nothing is burned (Kemintiri \[MERGED\]: "as if she met a justicar title"). named: only cards of that name; `from_ash_heap`: they may be played from its controller's ash heap too (Imperator, Karsh: "cards named Blood Hunt from your hand or ash heap as a prince"). blood: the minion burns that much blood more to do so, `action_only`: only for action cards (Matteus: "may burn 1 additional blood to play an action card that requires an archbishop or cardinal"). Only in `static`.

```kotlin
play_as_title(minion: minion, title: title, card: card?, named: string?, from_ash_heap: bool?, blood: int?, action_only: bool?)
```

- `minion`: a minion
- `title`: a title
- `card`: a card, can be left out
- `named`: the name of a card, exactly as it is printed, can be left out
- `from_ash_heap`: true or false, can be left out
- `blood`: a number, can be left out
- `action_only`: true or false, can be left out

As in [Addison Payne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201787-addison-payne.vtes) and [Karl Schrekt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201621-karl-schrekt.vtes):

```kotlin
static { play_as_title(self, prince) }
```

### play_as_vampire

The ally can play cards requiring the basic level of the discipline 'as a vampire' (Rulebook p. 11, group G00011). It is a vampire only for the effects generated by playing that card, lasting ones included, never for effects of cards in play ('the vampire with this card'), and not otherwise: an ally playing 'as an Anarch vampire' is not Anarch for An Anarch Manifesto (ANK 20230417). Its life is its blood; capacity (default 1) is used where the card asks for an older vampire or a capacity; sect (default Independent, G00111) is the sect it plays as. Gained life does not drain; aggravated damage burns life; torpor burns it instead; it cannot commit diablerie (G00011). Several `play_as_vampire` on one card combine ('and/or'): a card requiring two of their disciplines can be played. exclusive: this grant only covers cards whose discipline requirement is this discipline alone ('Celerity or Potence', Grey Thorne, ANK 20180731-1; ENGINE-CONV-016). `card_type` / `not_card_type`: only cards of that type (Reanimated Corpse: combat cards) or not of it (Nocturn: non-ally, Spectral Servitor: non-action).

```kotlin
play_as_vampire(
    minion: minion,
    discipline: discipline,
    capacity: int?,
    sect: sect?,
    exclusive: bool?,
    card_type: card_type?,
    not_card_type: card_type?,
    once_each_combat: bool?,
    once_each_turn: bool?)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]
- `capacity`: a number, can be left out
- `sect`: a sect, can be left out
- `exclusive`: true or false, can be left out
- `card_type`: a card type, can be left out
- `not_card_type`: a card type, can be left out
- `once_each_combat`: true or false, can be left out
- `once_each_turn`: true or false, can be left out

As in [Rafastio Ghoul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101537-rafastio-ghoul.vtes) and [Ghouled Street Thug](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100821-ghouled-street-thug.vtes):

```kotlin
static { play_as_vampire(self, [tha], capacity: 3) }
```

### play_as_vampire_from_card

The ally plays cards requiring the basic level of the Discipline of each Master: Discipline card on it as a vampire (Bima, LSJ 20071006). Only in `static`.

```kotlin
play_as_vampire_from_card(minion: minion)
```

- `minion`: a minion

As in [Bima](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100160-bima.vtes):

```kotlin
on enters_play {
  either {
    choose d: card in hand(you) where d.master_discipline { put_on(d, self) }
  } or {
    burn(self)
  }
}
static { play_as_vampire_from_card(self) }
```

### retainers_lose_abilities

Retainers employed by the minion lose their abilities (Stanislava, against her opponents in combat). `animal_only`: only animal retainers (Midget, Trainer \[ANI\]).

```kotlin
retainers_lose_abilities(minion: minion, animal_only: bool?)
```

- `minion`: a minion
- `animal_only`: true or false, can be left out

As in [Stanislava](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201312-stanislava.vtes) and [Olid Loa](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101319-olid-loa.vtes):

```kotlin
static during combat if combat.involves(self) { retainers_lose_abilities(combat.opponent_of(self)) }
static {
  cannot_be_blocked(self, by: allies)
  bleed(self, +2)
}
```

### sect_rewrite

A global rewrite of the sect layer ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Fall of the Camarilla): vampires whose sect is from are considered to be of sect to, applied after the set-sect effects whatever their time, and title benefits need the sect to match. Only in `static`.

```kotlin
sect_rewrite(from: sect, to: sect)
```

- `from`: a sect
- `to`: a sect

As in [Fall of the Camarilla](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100695-fall-of-the-camarilla.vtes) and [Fall of the Sabbat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100696-fall-of-the-sabbat.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 3
replace until leaves_play
static { sect_rewrite(Camarilla, Independent) }
```

### starting_life

The ally or retainer's starting life is the amount (Homunculus \[PRO\]). Only in `static`.

```kotlin
starting_life(card: card, amount: int)
```

- `card`: a card
- `amount`: a number

As in [Raven Spy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101550-raven-spy.vtes) and [Vagabond Mystic](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102087-vagabond-mystic.vtes):

```kotlin
mode [ani] {
  static { intercept(bearer, +1) }
}
mode [ANI] {
  static {
    starting_life(self, 2)
    intercept(bearer, +1)
  }
}
```

### sterile

The vampire is sterile: it cannot take actions to put vampires into play (LSJ 20060815).

```kotlin
sterile(minion: minion)
```

- `minion`: a minion

As in [Effie Lowery](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200404-effie-lowery.vtes) and [Juanita Santiago](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200730-juanita-santiago.vtes):

```kotlin
static { sterile(self) }
```

### unmet_power

Each imbued can have and use one power card whose requirements it doesn't meet (Edge Explosion). Only in `static`.

```kotlin
unmet_power()
```

As in [Edge Explosion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100612-edge-explosion.vtes):

```kotlin
tags gehenna
requires gehenna_cards() > 0
effect { put_in_play(self) }
static { unmet_power() }
ability "conviction" {
  when after_resolution if action.successful and action.acting.is_imbued
  by action.acting.controller
  limit 1 per turn per minion
  effect { gain_conviction(action.acting, ash_heap: true) }
}
```

### unusable_equipment

The equipment cannot be used (Gift of Bellona \[VAL\]: its strike is not offered; Lucian's stolen equipment: nor its abilities).

```kotlin
unusable_equipment(equipment: card)
```

- `equipment`: a card

As in [Lucian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200870-lucian.vtes) and [Spider](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201308-spider.vtes):

```kotlin
strike "steal equipment" {
  effect {
    choose e: card where e.bearer == opponent and e.card_type == Equipment and self.may_hold(e) {
      put_on(e, self)
      lasting round { unusable_equipment(e) }
    }
  }
}
```

## Values

For conditions and numbers: they change nothing.

### count_vampires

How many vampires in play match: ready, titled, with that title (Anastasz di Zagreb: "any other justicars"), not controlled by `other_than` (Gerald Windham: "each ready titled vampire controlled by other Methuselahs").

```kotlin
count_vampires(other_than: methuselah?, ready: bool?, titled: bool?, title: title?, black_hand: bool?) -> a number
```

- `other_than`: a player, can be left out
- `ready`: true or false, can be left out
- `titled`: true or false, can be left out
- `title`: a title, can be left out
- `black_hand`: true or false, can be left out

As in [Anastasz di Zagreb](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200078-anastasz-di-zagreb.vtes) and [Fall of the Sabbat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100696-fall-of-the-sabbat.vtes):

```kotlin
static if count_vampires(ready: true, title: justicar) > 1 { standing_votes(self, -1) }
strike "steal 1 blood" {
  range ranged
  effect { steal_blood(opponent, self, 1) }
}
```

### diablerist

The diablerist of the diablerie whose victim would be burned (the `would_burn` window); none for a burn by damage (Crimson Fury: "only usable when this vampire is being diablerized").

```kotlin
diablerist() -> a minion
```

As in [Crimson Fury](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100447-crimson-fury.vtes):

```kotlin
requires diablerist().ready
let d = diablerist()
burn(diablerist())
```

### minion

The card as a minion: a card that has become one (`become_vampire`), or a crypt card out of play (the top card of a crypt: Soul Gem of Etrius).

```kotlin
minion(card: card) -> a minion
```

- `card`: a card

As in [Coroner's Contact](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100424-coroner-s-contact.vtes) and [Recruitment Exercise](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101570-recruitment-exercise.vtes):

```kotlin
effect {
  choose c: card in crypt(you) where minion(c).clan == Samedi {
    reveal(c)
    move_to_uncontrolled(c)
    add_blood(vampire(c), 1)
  }
  shuffle(crypt(you))
}
```

### oldest_ready_capacity

The highest capacity among the ready vampires of the clan in play (Haqim's Law: Leadership: "the oldest ready Assamites"); 0 with none.

```kotlin
oldest_ready_capacity(clan: clan) -> a number
```

- `clan`: a clan

As in [Haqim's Law: Leadership](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100885-haqim-s-law-leadership.vtes):

```kotlin
act other undirected { stealth(+1) }
effect {
  for each m: methuselah where m.oldest_capacity(clan: Assamite) >= 1
    and m.oldest_capacity(clan: Assamite) == oldest_ready_capacity(Assamite) { gain_pool(m, 2) }
}
```

### oldest_untitled_capacity

The capacity of the oldest ready untitled Laibon of the clan, 0 if there is none (the kholo titles: "not usable if there are any older ready untitled Laibon").

```kotlin
oldest_untitled_capacity(clan: clan) -> a number
```

- `clan`: a clan

As in [Osebo Kholo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101332-osebo-kholo.vtes) and [Guruhi Kholo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100874-guruhi-kholo.vtes):

```kotlin
tags title, usable_locked
requires this.sect == Laibon and this.clan == Osebo and not this.titled
  and this.capacity >= oldest_untitled_capacity(Osebo)
when polling
effect { put_on(self, this) }
static { title(bearer, kholo) }
on state_check if not (bearer.ready and bearer.sect == Laibon and bearer.clan == Osebo)
    or oldest_untitled_capacity(Osebo) > bearer.capacity {
  choose v: vampire where v.ready and v.sect == Laibon and v.clan == Osebo and not v.titled and v != bearer
      and v.capacity == oldest_untitled_capacity(Osebo) { put_on(self, v) }
}
```

### random_monster

A ready monster the Methuselah controls, at random (Muse of Flame); none if they control none.

```kotlin
random_monster(methuselah: methuselah) -> a minion
```

- `methuselah`: a player

As in [Muse of Flame](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101257-muse-of-flame.vtes):

```kotlin
act other directed at p: methuselah where p == you.prey { stealth(+2) }
effect {
  let m = random_monster(you.prey)
  enter_combat(this, m)
}
```

### ready_region

A Methuselah's ready region (Sermon of Caine).

```kotlin
ready_region(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Sermon of Caine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101726-sermon-of-caine.vtes) and [Poacher's Hunting Ground](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101404-poacher-s-hunting-ground.vtes):

```kotlin
target v: vampire where v.ready and v.controller == you
effect { distribute_blood(v, v.blood, ready_region(you)) }
```

### ready_regions

Every Methuselah's ready region, to choose several minions in play (Command the Legion: "lock X-1 allies or younger vampires", with select).

```kotlin
ready_regions() -> a place for cards, as hand(you)
```

As in [Expulsion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102276-expulsion.vtes) and [My Kin Against the World](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101260-my-kin-against-the-world.vtes):

```kotlin
requires this.title == primogen or this.title == prince
terms {
  for each c: card in select(ready_regions(), 2) where minion(c).ready { mark(minion(c), self) }
}
passes {
  for each m: minion where m.marked_card == self {
    lasting turn {
      cannot_play_reactions(m)
      cannot_block(m)
      cannot_vote(m)
    }
  }
}
```

### red_list_count

The Red List minions in play (Trumped-Up Charges).

```kotlin
red_list_count() -> a number
```

As in [Trumped-Up Charges](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102042-trumped-up-charges.vtes):

```kotlin
gain_votes(t.controller, 2 * red_list_count())
```

### torpor

Every torpor region at the table.

```kotlin
torpor() -> a place for cards, as hand(you)
```

As in [Chantry](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100329-chantry.vtes) and [Siphon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101784-siphon.vtes):

```kotlin
tags unique, location
ability {
  when master_phase(you)
  target t: vampire in torpor() where t.clan == Tremere
  cost {
    lock(self)
    either { burn_pool(you, 1) }
    or { choose p: vampire where p.ready and p.controller == you and p.clan == Tremere { burn_blood(p, 1) } }
  }
  effect { move_to_ready(t) }
}
```

### uncontrolled

A Methuselah's uncontrolled region.

```kotlin
uncontrolled(player: methuselah) -> a place for cards, as hand(you)
```

- `player`: a player

As in [Zillah's Valley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102207-zillah-s-valley.vtes) and [Unholy Sacrament](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102345-unholy-sacrament.vtes):

```kotlin
target v: vampire in uncontrolled(you) where v.capacity >= 8
effect { add_blood(v, 4) }
```

### vampire

The card as a vampire, for a card a condition has already shown to be one (Nosferatu Performance Art: a target that is a Toreador or a location).

```kotlin
vampire(card: card) -> a vampire
```

- `card`: a card

As in [Redeem the Lost Soul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101577-redeem-the-lost-soul.vtes) and [Coroner's Contact](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100424-coroner-s-contact.vtes):

```kotlin
effect {
  choose v: card in ash_heap(you) where not v.library_card {
    gain_pool(you, vampire(v).capacity / 2)
    remove_from_game(v)
  }
}
```
