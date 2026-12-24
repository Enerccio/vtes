---
label: Of a minion
order: 99
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a minion

Vampires, allies and imbued: `this`, `bearer`, `opponent`, `action.acting`. A minion also has everything that a card has.

## actions_this_turn

Actions the minion announced this turn (Loner).

```kotlin
this.actions_this_turn -> a number
```

As in [Tori Longwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201383-tori-longwood.vtes) and [Loner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101121-loner.vtes):

```kotlin
on minion_phase_ends if whose_turn() == you and self.actions_this_turn == 0 { lock(self) }
```

## advanced

The vampire's card is an advanced vampire (Epiphany: "requires an unmerged base vampire").

```kotlin
this.advanced -> true or false
```

As in [Legacy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101085-legacy.vtes) and [Epiphany](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100655-epiphany.vtes):

```kotlin
requires this.advanced and not this.merged
act other undirected { stealth(+2) }
effect {
  unlock(this)
  merge_from_crypt(this, anywhere: true)
}
```

## any_circle

The vampire counts as a member of any circle (Angelo), so it chooses one where a card needs a circle (Unwholesome Bond \[SAN\], ANK 20211113).

```kotlin
this.any_circle -> true or false
```

As in [Unwholesome Bond](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102082-unwholesome-bond.vtes):

```kotlin
if this.any_circle {
```

## as_any_clan

Its controller may play cards as if it were of any clan and sect (Mata Hari), so a card choosing a vampire of a clan as it is played may choose it (LSJ 20070708).

```kotlin
this.as_any_clan -> true or false
```

As in [Dirty Contract](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100546-dirty-contract.vtes):

```kotlin
tags contract
target m: minion where m.ready and m.clan != Nosferatu and m.clan != Giovanni
effect {
  choose s: vampire where s.ready and (s.clan == Samedi or s.as_any_clan and s.controller == you) { mark(self, s) }
  put_on(self, m)
}
ability "enter combat" {
  act other directed { stealth(+1) }
  requires this == self.marked and bearer.ready
  effect { enter_combat(this, bearer) }
}
```

## being_burned

Being burned at the end of this round of combat.

```kotlin
this.being_burned -> true or false
```

As in [Amaranth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100043-amaranth.vtes) and [Tortured Confession](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101996-tortured-confession.vtes):

```kotlin
requires this.is_vampire and this.can_diablerise and not this.going_to_torpor and not this.being_burned
when torpor_replacement if vampire == opponent
effect { diablerize(opponent) }
```

## being_diablerized

The vampire would be burned by a diablerie (Consume the Dead: "by any means except diablerie").

```kotlin
this.being_diablerized -> true or false
```

As in [Consume the Dead](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100417-consume-the-dead.vtes):

```kotlin
when would_burn if not vampire.being_diablerized and this.clan == Nagaraja
```

## black_hand

A Black Hand minion (Rulebook p. 41, a trait: the tag `black_hand`, or a card's `gains_black_hand` while the vampire is Sabbat, LSJ 20070322).

```kotlin
this.black_hand -> true or false
```

As in [Dominion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100574-dominion.vtes) and [Watch Commander](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102154-watch-commander.vtes):

```kotlin
target v: vampire where v.black_hand and v.controller == you
holding_limit 1
effect { put_on(self, v) }
static { block_cost(bearer, 1) }
```

## bled_since_turn_of

The minion has successfully bled the Methuselah since that Methuselah's last turn (The Treatment; G00010). `more_than`: for more than that many pool (Retribution).

```kotlin
this.bled_since_turn_of(player: methuselah, more_than: int?) -> true or false
```

- `player`: a player
- `more_than`: a number, can be left out

As in [Retribution](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101619-retribution.vtes) and [Public Enemy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101512-public-enemy.vtes):

```kotlin
limit 1 per game per player
target m: minion where m.in_play and m.bled_since_turn_of(you, more_than: 1)
effect { damage(m, 3, unpreventable: true) }
```

## bled_this_turn

The minion bled successfully this turn (Song of Pan).

```kotlin
this.bled_this_turn -> true or false
```

As in [Song of Pan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101826-song-of-pan.vtes):

```kotlin
and not k.bled_this_turn { damage(k, 1, unpreventable: true) }
```

## bleed

The minion's current bleed amount, with the modifiers in effect now: its bleed as it would attempt to bleed its prey (Justicar Retribution, RTR 19980623).

```kotlin
this.bleed -> a number
```

As in [Justicar Retribution](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101031-justicar-retribution.vtes):

```kotlin
requires this.sect == Camarilla
passes {
  for each v: vampire where v.ready and v.bleed >= 3 { burn(v) }
}
```

## blood

Blood, or life for an ally.

```kotlin
this.blood -> a number
```

As in [Danielle Diron](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200316-danielle-diron.vtes) and [Entrenching](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100653-entrenching.vtes):

```kotlin
on unlock_phase(you) if self.ready and self.blood == 0 { gain_blood(self, 2) }
```

## burned_vampire_of_since

The minion burned a non-Red List vampire of the Methuselah since that Methuselah's last turn, in combat, by diablerie or by a directed action (Rubicon).

```kotlin
this.burned_vampire_of_since(player: methuselah) -> true or false
```

- `player`: a player

As in [Rubicon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101657-rubicon.vtes):

```kotlin
requires this.titled
act other directed { stealth(+1) }
target v: vampire where v.ready and not v.titled and v.younger_than(this) and v.burned_vampire_of_since(you)
effect { burn(v) }
```

## can_diablerise

The vampire can commit diablerie: a vampire not under `cannot_diablerise`, not an ally playing as a vampire (G00011): Amaranth.

```kotlin
this.can_diablerise -> true or false
```

As in [Amaranth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100043-amaranth.vtes) and [Cloak of Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100360-cloak-of-blood.vtes):

```kotlin
requires this.is_vampire and this.can_diablerise and not this.going_to_torpor and not this.being_burned
when torpor_replacement if vampire == opponent
effect { diablerize(opponent) }
```

## capacity

Zone-dependent ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Capacity outside play).

```kotlin
this.capacity -> a number
```

As in [Rabble Razing](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101535-rabble-razing.vtes) and [Zillah's Valley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102207-zillah-s-valley.vtes):

```kotlin
passes { for each v: vampire where v.capacity < 4 { burn_blood(v, 1) } }
```

## capacity_or_cost

A vampire's capacity, else the card's cost as paid (an ally's X as recruited, ANK 20170716).

```kotlin
this.capacity_or_cost -> a number
```

As in [Khobar Towers, Al-Khubar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101048-khobar-towers-al-khubar.vtes) and [Corruption](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100430-corruption.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability {
  when unlock_phase(you)
  cost { lock(self) }
  target m: minion where m.ready and m.controller == you
  effect {
    let x = m.capacity_or_cost
    together {
      remove_from_game(m)
      gain_pool(you, x)
    }
  }
}
```

## clan

Layered attribute.

```kotlin
this.clan -> a clan
```

As in [Childling Muse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100338-childling-muse.vtes) and [Igoli's Loyalty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100950-igoli-s-loyalty.vtes):

```kotlin
requires this.clan == Malkavian
static { bleed(bearer, +1) }
```

## combat_opponent

The minion's opponent in the current combat (The Path of Lilith).

```kotlin
this.combat_opponent -> a minion
```

As in [Asguresh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200145-asguresh.vtes) and [Madeleine Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200897-madeleine-giovanni.vtes):

```kotlin
tags scarce
ability "cancel" {
  when as_played if self.in_combat and played.played_by == self.combat_opponent and played.card_type == Combat
  limit 1 per combat
  effect { cancel(played, cost_paid: false) }
}
```

## conviction

The conviction cards on an imbued.

```kotlin
this.conviction -> a number
```

As in [Expiate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100674-expiate.vtes) and [The Rose Foundation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101653-rose-foundation-the.vtes):

```kotlin
when before_range if combat.round == 1
requires this.conviction >= 5
effect { lasting combat { expiate(this) } }
```

## copies_on

Copies of the card (by name) on the minion.

```kotlin
this.copies_on(card: card) -> a number
```

- `card`: a card

As in [Enforcer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100642-enforcer.vtes) and [Blooding by the Code](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100221-blooding-by-the-code.vtes):

```kotlin
requires this.clan == Osebo and this.copies_on(self) == 0
act other undirected { stealth(+1) }
effect { put_on(self, this) }
static { strength(bearer, +1) }
```

## count_named_on

Cards of that name on the minion, those that count as one too (`counts_as`); unlocked: only unlocked ones (Aye, Orun). `or_named`: cards of that other name too, one that is both only once.

```kotlin
this.count_named_on(name: string, unlocked: bool?, or_named: string?) -> a number
```

- `name`: the name of a card, exactly as it is printed
- `unlocked`: true or false, can be left out
- `or_named`: the name of a card, exactly as it is printed, can be left out

As in [Luanda Magere](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200864-luanda-magere.vtes) and [Arriette Sylla](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200141-arriette-sylla.vtes):

```kotlin
static { strength(self, self.count_named_on("Orun")) }
```

## diablerist_since_gehenna

The vampire committed diablerie since the last Gehenna event was played (Blood Weakens, The Slow Withering: such vampires ignore the card).

```kotlin
this.diablerist_since_gehenna -> true or false
```

As in [Blood Weakens](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100217-blood-weakens.vtes) and [The Slow Withering](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101807-slow-withering-the.vtes):

```kotlin
tags gehenna
replace until diablerie
static {
  for each m: minion where not m.diablerist_since_gehenna { delayed_discipline_replacement(m) }
}
```

## diablerized_clan_since_turn_of

The vampire diablerised a vampire of the other minion's clan since the Methuselah's last turn (Community Justice).

```kotlin
this.diablerized_clan_since_turn_of(other: minion, player: methuselah) -> true or false
```

- `other`: a minion
- `player`: a player

As in [Community Justice](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100387-community-justice.vtes):

```kotlin
act other directed { stealth(+1) }
requires this.sect == Independent or this.sect == Anarch
target v: vampire where v.in_play and v.diablerized_clan_since_turn_of(this, you)
effect { burn(v) }
```

## diablerized_since_turn_of

The vampire committed diablerie since the Methuselah's last turn.

```kotlin
this.diablerized_since_turn_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Sixth Tradition: Destruction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101788-sixth-tradition-destruction.vtes) and [Rogue](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101647-rogue.vtes):

```kotlin
requires this.title in {prince, justicar}
act other directed at m: methuselah where m != you { stealth(+1) }
target v: vampire where v.controller == m and v.diablerized_since_turn_of(you)
effect { burn(v) }
```

## enslaved_to

The Gargoyle is a slave of the clan (its text: "Tremere slave", "Tremere antitribu slave"), not freed (Potio Martyrium: "a Gargoyle enslaved to this vampire's clan").

```kotlin
this.enslaved_to(clan: clan) -> true or false
```

- `clan`: a clan

As in [Voices of the Castle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102130-voices-of-the-castle.vtes) and [Potio Martyrium](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101425-potio-martyrium.vtes):

```kotlin
mode [tha] {
  cost { burn_blood(this, 1) }
  effect { intercept(+1) }
}
mode [vis] {
  effect {
    either { intercept(+1) } or { choose v: vampire where v.ready and v != this and this.enslaved_to(v.clan) { intercept(v, +1) } }
  }
}
mode [VIS] {
  when during_action if action.kind == bleed and action.target == you
  effect { bleed(-2) }
}
```

## entered_ready_last_influence

The vampire entered its controller's ready region during their last influence phase (not by merging, LSJ 20030519-2).

```kotlin
this.entered_ready_last_influence -> true or false
```

As in [Legendary Vampire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101091-legendary-vampire.vtes) and [Paragon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101351-paragon.vtes):

```kotlin
tags unique
target v: vampire where v.capacity >= 7 and v.controller == you and v.entered_ready_last_influence
effect { put_on(self, v) }
static {
  bleed(bearer, +2)
  standing_votes(bearer, 2)
}
ability "burn" {
  act political undirected
  requires this.is_vampire
  passes { burn(self) }
}
```

## equipped

The minion has an equipment card on it (Canine Horde \[ANI\]: no equipment, no strike).

```kotlin
this.equipped -> true or false
```

As in [Durga Syn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200393-durga-syn.vtes) and [Fractured Armament](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100784-fractured-armament.vtes):

```kotlin
strike "steal equipment" {
  requires combat.opponent_of(self).equipped
  cost { burn_blood(self, 1) }
  effect { choose e: card where e.bearer == opponent and e.card_type == Equipment and self.may_hold(e) { put_on(e, self) } }
}
tags first_strike
static during during_action if action.acting.is_ally or action.acting.is_vampire and action.acting.capacity <= 4 {
  no_block_lock(self)
}
```

## first_round_strikes

The minion may play strikes not usable in the first round (Shotgun Ritual).

```kotlin
this.first_round_strikes -> true or false
```

As in [Eldritch Glimmer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100624-eldritch-glimmer.vtes):

```kotlin
requires combat.round >= 2 or this.first_round_strikes
requires combat.round >= 2 or this.first_round_strikes
```

## follows

The vampire follows the Sabbat Path ("Cathari", "Death and the Soul", ...): a Sabbat vampire with that path printed or taken (Forward Momentum).

```kotlin
this.follows(path: string) -> true or false
```

- `path`: a Sabbat Path, one of `"Caine"`, `"Cathari"`, `"Death and the Soul"`, `"Power and the Inner Voice"`

As in [Terrifying Visage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102343-terrifying-visage.vtes) and [Absolute Tyranny](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102308-absolute-tyranny.vtes):

```kotlin
holding_limit 1
target v: vampire where v.controller == you and v.ready and v.follows("Cathari")
effect { put_on(self, v) }
on blocked if action.acting == bearer { burn_pool(blocker.controller, 1) }
```

## freed

The slave was freed (`free_slave`, Virstania): it is no longer a slave.

```kotlin
this.freed -> true or false
```

As in [Virstania, The Great Mother](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201454-virstania-the-great-mother.vtes) and [Toy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201385-toy.vtes):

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

## gained_blood_in_action

The vampire gained blood during the current action, after its resolution included (Slake the Thirst \[SAN\], LSJ 20100325).

```kotlin
this.gained_blood_in_action -> true or false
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

## gained_blood_in_combat

The vampire gained blood in the current combat (Slake the Thirst).

```kotlin
this.gained_blood_in_combat -> true or false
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

## gehenna_immune

Gehenna events do not affect it (Karen Suadela, `immune_to_gehenna`): a Gehenna event's trigger leaves it out (Veil of Darkness).

```kotlin
this.gehenna_immune -> true or false
```

As in [Recalled to the Founder](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101566-recalled-to-the-founder.vtes) and [Veil of Darkness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102095-veil-of-darkness.vtes):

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

## going_to_torpor

Going to torpor at the end of this round of combat ("not usable by a vampire going to torpor").

```kotlin
this.going_to_torpor -> true or false
```

As in [Amaranth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100043-amaranth.vtes) and [Tortured Confession](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101996-tortured-confession.vtes):

```kotlin
requires this.is_vampire and this.can_diablerise and not this.going_to_torpor and not this.being_burned
when torpor_replacement if vampire == opponent
effect { diablerize(opponent) }
```

## has

Has the discipline at least at that level (\[aus\]: any level, \[AUS\]: superior).

```kotlin
this.has(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Patrol](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101374-patrol.vtes) and [Soar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101818-soar.vtes):

```kotlin
requires this.has([fli])
effect { intercept(+1) }
```

## has_card_requiring_discipline

A card requiring a Discipline is on the minion (Aniel).

```kotlin
this.has_card_requiring_discipline -> true or false
```

As in [Aniel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201666-aniel.vtes):

```kotlin
ability "burn" {
  act other directed at m: methuselah where m != you { stealth(+1) }
  requires this == self
  target t: minion where t.controller == m and t.ready
    and (t.counters_of("corruption") >= 1 or t.has_card_requiring_discipline)
  cost { burn_blood(self, 1) }
  effect {
    either {
      choose p: methuselah where t.counters_of("corruption", owner: p) >= 1 { remove_counters(t, 1, kind: "corruption", owner: p) }
    } or {
      choose c: card where c.bearer == t and c.requires_any_discipline { burn(c) }
    }
  }
}
```

## has_equipment_tagged

The minion has an equipment card with the tag (Car Bomb: a vehicle).

```kotlin
this.has_equipment_tagged(tag: tag) -> true or false
```

- `tag`: a tag, as #gun

As in [Suppressing Fire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101907-suppressing-fire.vtes) and [Castiel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200255-castiel.vtes):

```kotlin
requires this.ready and not this.locked and this != action.acting and this.has_equipment_tagged(#gun)
when during_action if action.attempting
effect { intercept(action.blocker, -1) }
```

## has_named

A card of that name is on the minion (Aura of Invincibility: only one).

```kotlin
this.has_named(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Cadet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100275-cadet.vtes) and [Servitor of Irad](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101729-servitor-of-irad.vtes):

```kotlin
tags trifle, stays_in_play
target v: vampire where v.in_uncontrolled and v.controller == you and v.sect == Sabbat and not v.black_hand
  and not v.has_named("Cadet")
effect { put_on(self, v) }
static { gains_black_hand(bearer) }
```

## has_retainer

The minion has a retainer.

```kotlin
this.has_retainer -> true or false
```

As in [Carna, The Princess Witch](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200248-carna-the-princess-witch.vtes) and [Donnybrook](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100576-donnybrook.vtes):

```kotlin
ability "burn a retainer" {
  when unlock_phase(you) if self.ready and self.has_retainer
  limit 1 per turn
  cost { choose r: card where r.bearer == self and r.card_type == Retainer { burn(r) } }
  effect { gain_blood(self, 2) }
}
static { intercept(self, +1) }
```

## has_superior_discipline

The vampire has some Discipline at the superior level (Field Training).

```kotlin
this.has_superior_discipline -> true or false
```

As in [Field Training](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100725-field-training.vtes):

```kotlin
holding_limit 1
requires this.sect == Anarch and this.has_superior_discipline
act other undirected { stealth(+1) }
target v: vampire where v.ready and v.controller == you and v != this and not v.titled
effect {
  unlock(this)
  put_on(self, v)
  imprint_sect(self, Anarch)
  choose_discipline(self, superior_of: this)
}
static { chosen_discipline_level(bearer, self) }
on state_check if self.in_play and bearer.sect != Anarch { burn(self) }
```

## has_tagged

A card with the tag is on the minion (an archetype).

```kotlin
this.has_tagged(tag: tag) -> true or false
```

- `tag`: a tag, as #gun

As in [Lupe "Cabbie22" Droin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200886-lupe-cabbie22-droin.vtes) and [Conniver](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100407-conniver.vtes):

```kotlin
ability "stealth or intercept" {
  when during_action
  requires self.has_tagged(#vehicle)
  limit 1 per action
  cost { burn_conviction(self, 1) }
  effect { either { stealth(self, +1) } or { intercept(self, +1) } }
}
```

## hunted_successfully_this_turn

The vampire took a successful hunt action this turn (The Ankou).

```kotlin
this.hunted_successfully_this_turn -> true or false
```

No official card uses it.

## hunted_this_phase

The vampire took a hunt action during the current (or just ended) minion phase.

```kotlin
this.hunted_this_phase -> true or false
```

As in [César Holfield](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200261-cesar-holfield.vtes) and [Thirst](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101974-thirst.vtes):

```kotlin
on minion_phase_ends(you) if self.ready and gehenna_events() >= 1 and not self.hunted_this_phase { burn_blood(self, 1) }
```

## in_combat

In a combat that is under way.

```kotlin
this.in_combat -> true or false
```

As in [Dancin' Dana](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200314-dancin-dana.vtes) and [Henri Lavenant](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200589-henri-lavenant.vtes):

```kotlin
static if self.merged and self.in_combat { hand_size(you, +1) }
```

## in_torpor

In the torpor region.

```kotlin
this.in_torpor -> true or false
```

As in [Vulnerability](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102134-vulnerability.vtes) and [Faithful Servant](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100692-faithful-servant.vtes):

```kotlin
target v: vampire where v.in_torpor
effect { burn(v) }
```

## incapacitated

An imbued in the incapacitated region.

```kotlin
this.incapacitated -> true or false
```

As in [Bond](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100234-bond.vtes) and [Jennie "Cassie247" Orne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200689-jennie-cassie247-orne.vtes):

```kotlin
act other undirected { stealth(+1) }
target i: minion where i.incapacitated
effect { recover(i) }
```

## infernal

An infernal minion (Rulebook p. 41: the tag infernal on its card).

```kotlin
this.infernal -> true or false
```

As in [Knotted Cord](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101064-knotted-cord.vtes) and [Righteous Endeavor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201191-righteous-endeavor.vtes):

```kotlin
requires this.infernal
when polling if referendum.political
target v: vampire where v.ready and v.younger_than(this)
effect { abstain(v) }
```

## intercept

The minion's intercept now, its cards and effects counted (Legwork: "not usable by a vampire with more than 0 intercept").

```kotlin
this.intercept -> a number
```

As in [Legwork](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101093-legwork.vtes) and [Coterie Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100432-coterie-tactics.vtes):

```kotlin
replace until unlock_phase(you)
requires this.intercept <= 0
effect { intercept(this, +1) }
```

## is_ally

An ally.

```kotlin
this.is_ally -> true or false
```

As in [Permanent Vacation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101390-permanent-vacation.vtes) and [Alfred Benezri](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200051-alfred-benezri.vtes):

```kotlin
terms { choose a: minion where a.is_ally and a.ready }
passes { remove_from_game(a) }
```

## is_imbued

An imbued (Nights of Reckoning's hunters).

```kotlin
this.is_imbued -> true or false
```

As in [Béatrice "Oracle171" Tremblay](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200181-beatrice-oracle171-tremblay.vtes) and [Paul "Sixofswords29" Moreton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201103-paul-sixofswords29-moreton.vtes):

```kotlin
static { bleed(self, +1) }
on unlock_phase(you) {
  choose m: minion where m != self and m.is_imbued and m.ready and m.controller == you { damage(m, 1, unpreventable: true) }
}
```

## is_vampire

A vampire.

```kotlin
this.is_vampire -> true or false
```

As in [Dónal O'Connor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200364-donal-o-connor.vtes) and [David Morgan, The Scourge](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200326-david-morgan-the-scourge.vtes):

```kotlin
on blocked if action.acting == self and blocker.is_vampire { burn_blood(blocker, 1) }
```

## lacks_discipline_for

The card requires a Discipline level the minion does not have of its own (Infernal Familiar: "a card that requires a Discipline he or she does not have").

```kotlin
this.lacks_discipline_for(card: card) -> true or false
```

- `card`: a card

As in [Infernal Familiar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100978-infernal-familiar.vtes):

```kotlin
mode [tha] {
  static { any_discipline_basic(bearer) }
  on card_played if played.played_by == bearer and bearer.lacks_discipline_for(played) { add_counters(self, 1, kind: "investment") }
  on state_check if self.counters_of("investment") > bearer.capacity { burn(bearer) }
}
```

## may_hold

The minion may have the card on it: not a second copy of a unique card, nor more than its holding limit (Lucian's steal: LSJ 19980206).

```kotlin
this.may_hold(card: card) -> true or false
```

- `card`: a card

As in [Jayakumar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200682-jayakumar.vtes) and [Kostantin, Baro of the Caravan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200792-kostantin-baro-of-the-caravan.vtes):

```kotlin
ability "steal equipment" {
  act other directed
  requires this == self
  target e: card where e.card_type == Equipment and e.in_play and e.bearer.controller != you and self.may_hold(e)
  cost { burn_blood(self, 2) }
  effect { put_on(e, self) }
}
```

## may_steal_tagged

The other minion has an equipment card with the tag that this minion may have (Fast Hands: no strike to steal a weapon that Helen Fairchild, who cannot have equipment, could not take).

```kotlin
this.may_steal_tagged(from: minion, tag: tag) -> true or false
```

- `from`: a minion
- `tag`: a tag, as #gun

As in [Fast Hands](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100704-fast-hands.vtes):

```kotlin
mode [cel] {
  strike "steal weapon" {
    requires this.may_steal_tagged(opponent, #weapon)
    effect { choose e: card where e.bearer == opponent and e.has_tag(#weapon) and this.may_hold(e) { put_on(e, this) } }
  }
}
mode [CEL] {
  tags first_strike
  strike "steal weapon" {
    requires this.may_steal_tagged(opponent, #weapon)
    effect { choose e: card where e.bearer == opponent and e.has_tag(#weapon) and this.may_hold(e) { put_on(e, this) } }
  }
}
```

## meets_requirements

The minion could play the card (its requirements and costs).

```kotlin
this.meets_requirements(card: card) -> true or false
```

- `card`: a card

As in [Bujo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100265-bujo.vtes) and [Antonio d'Erlette](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200116-antonio-d-erlette.vtes):

```kotlin
requires this.clan == Ravnos
act political undirected { stealth(+1) }
target pa: card in ash_heaps() where pa.card_type == Political_Action and pa.owner != you and this.meets_requirements(pa)
terms { lasting referendum { votes(this, +3) } }
```

## merged

The advanced vampire is merged with its base version (Rulebook p. 36): its \[MERGED\] text applies.

```kotlin
this.merged -> true or false
```

As in [Dancin' Dana](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200314-dancin-dana.vtes) and [Louis Fortier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200863-louis-fortier.vtes):

```kotlin
static if self.merged and self.in_combat { hand_size(you, +1) }
```

## monster

"Any vampire or non-mortal, non-animal ally or retainer" (the VEKN imbued appendix).

```kotlin
this.monster -> true or false
```

As in [Discern](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100551-discern.vtes) and [Xian "DziDzat155" Quan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201481-xian-dzidzat155-quan.vtes):

```kotlin
ability "intercept" {
  when during_action if action.acting.monster
  cost { lock(self) }
  effect { intercept(bearer, +1) }
}
```

## mortal

A mortal ally or retainer; an imbued counts as a mortal ally.

```kotlin
this.mortal -> true or false
```

As in [Harry Reese](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200574-harry-reese.vtes) and [Leech](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101083-leech.vtes):

```kotlin
static during combat if combat.involves(self) and combat.opponent_of(self).is_ally
    and not combat.opponent_of(self).mortal { strike_damage(self, +1) }
```

## must_hunt

The vampire must hunt this turn (Rulebook p. 20: a vampire with no blood, or a card).

```kotlin
this.must_hunt -> true or false
```

As in [Restricted Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101614-restricted-vitae.vtes):

```kotlin
tags gehenna
replace until successful_hunt
static {
  for each v: vampire where not v.must_hunt { cannot_hunt(v) }
}
ability "steal" {
  act hunt directed
  requires this.is_vampire and this.must_hunt
  target y: vampire where y.younger_than(this)
  effect { steal_blood(y, this, 1) }
}
```

## put_in_play_since_turn_of

The minion entered the ready region from outside play since that Methuselah's last turn (Toy Chest Test).

```kotlin
this.put_in_play_since_turn_of(methuselah: methuselah) -> true or false
```

- `methuselah`: a player

As in [Toy Chest Test](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102002-toy-chest-test.vtes) and [New in Town](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101278-new-in-town.vtes):

```kotlin
requires you.ready_vampires(sect: Sabbat, min_capacity: 5) >= 1
target v: vampire where v.sect == Sabbat and v.capacity < 4 and v.put_in_play_since_turn_of(you) and not v.was_contested
effect { burn(v) }
```

## ready

In the ready region.

```kotlin
this.ready -> true or false
```

As in [André the Manipulator](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200081-andre-the-manipulator.vtes) and [Christanius Lionel, The Mad Chronicler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200272-christanius-lionel-the-mad-chronicler.vtes):

```kotlin
static if self.ready { hand_size(you, +2) }
```

## recruited

A minion's recruit action put the ally in play, and that minion is still in play.

```kotlin
this.recruited -> true or false
```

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

## recruited_by

The minion whose recruit action put the ally in play (Hexaped: "the Tremere antitribu who recruited it"); unbound for one put in play otherwise (test with recruited).

```kotlin
this.recruited_by -> a minion
```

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

## recruited_this_turn

The minion has taken a recruit ally action this turn (Marlena: "only 1 recruit ally action each turn").

```kotlin
this.recruited_this_turn -> true or false
```

As in [Marlena](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200939-marlena.vtes):

```kotlin
static { no_action_lock(self, kind: recruit) }
static if self.recruited_this_turn { cannot_recruit(self) }
```

## red_list

A Red List minion (Rulebook p. 41): the tag `red_list` on its card, or `becomes_red_list`, and no `not_red_list`.

```kotlin
this.red_list -> true or false
```

As in [Echo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200399-echo.vtes) and [Priority Shift](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101488-priority-shift.vtes):

```kotlin
static during combat if combat.involves(self) and combat.opponent_of(self).red_list { strength(self, +1) }
```

## same_circle

Both minions belong to the same Blood Brother circle (Rulebook p. 41: a vampire with no circle is its own circle, so it shares one with nobody but itself).

```kotlin
this.same_circle(other: minion) -> true or false
```

- `other`: a minion

As in [Pavlo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201105-pavlo.vtes) and [Thicker than Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101969-thicker-than-blood.vtes):

```kotlin
static { circle(self, "Kiev"); sterile(self) }
ability "move blood" {
  when unlock_phase(you)
  limit 1 per turn
  target v: vampire where v.ready and v != self and v.clan == Blood_Brother and v.same_circle(self)
  effect { move_blood(self, v, 1) }
}
```

## scarce_paid

The pool burned for the scarce penalty as the vampire was influenced (The Path of Tears).

```kotlin
this.scarce_paid -> a number
```

As in [The Path of Tears](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101369-path-of-tears-the.vtes):

```kotlin
tags out_of_turn, any_turn, path
holding_limit 1 tag path
when influenced if vampire.clan == Salubri
effect {
  put_on(self, vampire)
  if vampire.scarce_paid >= 3 { gain_pool(you, 3) }
}
static { blood_cost_change(bearer, -1, discipline: [obe]) }
ability "burn" {
  act burn directed
  requires this.ready
  effect { burn(self) }
}
```

## sect

Layered attribute (Fall of the Camarilla rewrites it).

```kotlin
this.sect -> a sect
```

As in [Unholy Sacrament](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102345-unholy-sacrament.vtes) and [Code of Milan Suspended](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100371-code-of-milan-suspended.vtes):

```kotlin
target v: vampire in uncontrolled(you) where v.sect == Sabbat and v.titled
effect { add_blood(v, 3) }
```

## seraph

A Seraph (the tag seraph, or a card's `gains_seraph`).

```kotlin
this.seraph -> true or false
```

As in [Emergency Powers](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100635-emergency-powers.vtes) and [Seraph's Second](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101724-seraph-s-second.vtes):

```kotlin
act other undirected { stealth(+1) }
tags unique
requires this.seraph
effect { put_on(self, this) }
static during polling if referendum.political { standing_votes(bearer, gehenna_cards()) }
on state_check if gehenna_events() == 0 { burn(self) }
```

## starting_life

An ally's or retainer's starting life (Vagabond Mystic: "fewer life than its starting life").

```kotlin
this.starting_life -> a number
```

As in [Vagabond Mystic](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102087-vagabond-mystic.vtes) and [Sri Sansa](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201652-sri-sansa.vtes):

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

## sterile

The vampire is sterile.

```kotlin
this.sterile -> true or false
```

As in [The Embrace](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100633-embrace-the.vtes) and [Revelation of the Sire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101625-revelation-of-the-sire.vtes):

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

## strength

The minion's strength, with every modifier.

```kotlin
this.strength -> a number
```

As in [Bang Nakh — Tiger's Claws](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100130-bang-nakh-tiger-s-claws.vtes) and [Bastard Sword](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100139-bastard-sword.vtes):

```kotlin
tags weapon, melee
strike "strength+2 damage" {
  effect { damage(opponent, bearer.strength + 2) }
}
```

## succeeded_this_turn

The minion took a successful action this turn (Loner).

```kotlin
this.succeeded_this_turn -> true or false
```

As in [Mustajib](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101258-mustajib.vtes) and [Loner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101121-loner.vtes):

```kotlin
requires this.black_hand
act other undirected { stealth(+1) }
target v: vampire where v.ready and v.sect == Sabbat and not v.black_hand and v.capacity < this.capacity
  and v.succeeded_this_turn
effect {
  put_on(self, v)
  unlock(v)
}
static { gains_black_hand(bearer) }
```

## successful_recruits_this_turn

The successful recruit ally actions the minion has taken this turn, this one included once its ally is in play (Nocturn: "their first successful recruit ally action this turn").

```kotlin
this.successful_recruits_this_turn -> a number
```

As in [Nocturn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101293-nocturn.vtes) and [Spectral Servitor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102296-spectral-servitor.vtes):

```kotlin
tags acts_when_recruited
static {
  play_as_vampire(self, [obt], not_card_type: Ally)
}
on unlock_phase(you) { burn(self) }
mode [obt] { }
mode [OBT] { tags repeatable_costlier }
on enters_play if in_action() and acting_minion().successful_recruits_this_turn == 1 { unlock(acting_minion()) }
```

## title

The title of the vampire.

```kotlin
this.title -> a title
```

As in [Victor Gerard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201439-victor-gerard.vtes) and [Kindred Restructure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101052-kindred-restructure.vtes):

```kotlin
static { play_as_sect(self, Camarilla) }
static if self.title == baron { play_as_title(self, prince) }
```

## title_contested

The vampire holds a title another vampire in play claims (Ephor).

```kotlin
this.title_contested -> true or false
```

As in [Ephor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100654-ephor.vtes):

```kotlin
tags unique
target v: vampire where v.ready and v.clan == Ventrue and v.capacity >= 8
effect { put_on(self, v) }
static {
  intercept(bearer, +1)
  standing_votes(bearer, +1)
}
ability "yield" {
  act other directed { stealth(+1) }
  requires this == bearer
  target t: vampire where t.ready and t.title_contested
  effect { lose_title(t) }
}
```

## titled

Has an active title.

```kotlin
this.titled -> true or false
```

As in [Ryszard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201216-ryszard.vtes) and [Bret Stryker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201538-bret-stryker.vtes):

```kotlin
static during during_action if action.acting.titled { cannot_block(self) }
```

## used_shared_this_turn

The minion has used a card of that shared limit this turn ("A vampire can gain blood from only one hunting ground card each turn": limit 1 per turn per minion shared `hunting_ground`).

```kotlin
this.used_shared_this_turn(tag: tag) -> true or false
```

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

## votes

The votes the vampire has now: its title's and those from cards (Island of Yiaros: "a prince gets +2 strength").

```kotlin
this.votes -> a number
```

As in [Island of Yiaros](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101013-island-of-yiaros.vtes) and [King's Favor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101058-king-s-favor.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability "strength" {
  when after_strikes
  cost { lock(self) }
  target v: vampire where v.in_combat and v.controller == you and v.votes >= 1
  effect { lasting round { strength(v, v.votes) } }
}
```

## votes_cast_since_turn_of

The votes the vampire cast in the most recent referendum, if it was since that Methuselah's last turn, else 0 (Tribunal Judgment).

```kotlin
this.votes_cast_since_turn_of(player: methuselah) -> a number
```

- `player`: a player

As in [Tribunal Judgment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102022-tribunal-judgment.vtes):

```kotlin
requires this.sect == Sabbat
terms {
  choose v: vampire where v.votes_cast_since_turn_of(you) >= 1 {
    mark(self, v)
    set_counters(self, v.votes_cast_since_turn_of(you), kind: "tribunal")
  }
}
passes { damage(self.marked, self.counters_of("tribunal")) }
```

## was_contested

The minion has been contested since it entered play (Toy Chest Test).

```kotlin
this.was_contested -> true or false
```

As in [Toy Chest Test](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102002-toy-chest-test.vtes):

```kotlin
requires you.ready_vampires(sect: Sabbat, min_capacity: 5) >= 1
target v: vampire where v.sect == Sabbat and v.capacity < 4 and v.put_in_play_since_turn_of(you) and not v.was_contested
effect { burn(v) }
```

## younger_than

A vampire younger than the other (an imbued by its starting life, as blind crypt effects read it); false for allies.

```kotlin
this.younger_than(other: minion) -> true or false
```

- `other`: a minion

As in [Marta](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200941-marta.vtes) and [Sandra White](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201232-sandra-white.vtes):

```kotlin
on diablerie if diablerist == self and self.younger_than(victim) { may { gain_blood(self, 1) } }
```
