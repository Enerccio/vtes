---
label: Blood, pool and the Edge
order: 76
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Blood, pool and the Edge

Gaining, burning and moving blood and pool; hunting, transfers, victory points, conviction.

Used most: [burn_blood](#burn_blood), [gain_blood](#gain_blood), [burn_pool](#burn_pool), [gain_pool](#gain_pool), [add_blood](#add_blood), [move_blood](#move_blood), [steal_blood](#steal_blood), [burn_edge](#burn_edge), [burn_conviction](#burn_conviction), [blood_to_pool](#blood_to_pool).

## Effects

Something happens, once.

### add_blood

Add blood from the bank to a vampire in an uncontrolled region (or counters to an imbued there: Travis "Traveler72" Miller).

```kotlin
add_blood(vampire: minion, amount: int)
```

- `vampire`: a minion
- `amount`: a number

As in [Svadharma](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101912-svadharma.vtes) and [Zillah's Valley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102207-zillah-s-valley.vtes):

```kotlin
target v: vampire where v.ready and v.clan == Ravnos
effect { add_blood(v, 2) }
```

### blood_to_pool

Move blood from a minion to a pool (default: its controller's); as much as it has, up to the amount.

```kotlin
blood_to_pool(minion: minion, amount: int, to: methuselah?)
```

- `minion`: a minion
- `amount`: a number
- `to`: a player, can be left out

As in [Tribute to the Master](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102023-tribute-to-the-master.vtes) and [Minion Tap](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101217-minion-tap.vtes):

```kotlin
effect { for each v: vampire where v.ready and v.controller == you { blood_to_pool(v, 1) } }
```

### burn_blood

Burn blood (or life, for an ally) from a minion. It can be a cost.

```kotlin
burn_blood(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Rabble Razing](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101535-rabble-razing.vtes) and [Dónal O'Connor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200364-donal-o-connor.vtes):

```kotlin
passes { for each v: vampire where v.capacity < 4 { burn_blood(v, 1) } }
```

### burn_controlled_blood

The Methuselah burns that much blood from vampires they control, choosing the vampire for each point ("for each counter, burn 1 blood from a vampire they control").

```kotlin
burn_controlled_blood(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Smiling Jack, The Anarch](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101811-smiling-jack-the-anarch.vtes):

```kotlin
burn_controlled_blood(turn_player, self.counters - n)
```

### burn_conviction

Burn conviction cards from an imbued (\[1 CONVICTION\]: the VEKN imbued appendix); as a cost, payable only with that many. It can be a cost.

```kotlin
burn_conviction(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Peter "Outback295" Rophail](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201115-peter-outback295-rophail.vtes) and [Earl "Shaka74" Deams](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200397-earl-shaka74-deams.vtes):

```kotlin
ability "maneuver" {
  when maneuver if combat.involves(self) and combat.opponent_of(self).monster
  cost { burn_conviction(self, 1) }
  effect { maneuver() }
}
```

### burn_edge

The Methuselah burns the Edge (it returns to the central area, uncontrolled). As a cost, only the Methuselah holding the Edge can pay it. It can be a cost.

```kotlin
burn_edge(player: methuselah)
```

- `player`: a player

As in [Leverage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101098-leverage.vtes) and [Isouda de Blaise](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200646-isouda-de-blaise.vtes):

```kotlin
when during_action if action.kind == bleed
cost { burn_edge(you) }
effect {
  bleed(+1)
  lasting action { cannot_gain_edge(you) }
}
```

### burn_pool

A Methuselah burns pool. It can be a cost.

```kotlin
burn_pool(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Dr. Solomon Grey](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200383-dr-solomon-grey.vtes) and [Hasina Kesi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200577-hasina-kesi.vtes):

```kotlin
on enters_play if entering == self { burn_pool(you, 1) }
```

### distribute_blood

Move up to max blood from the minion, point by point, onto vampires in the zone (of the clan, if given), the controller choosing each point (Erlik as he enters play).

```kotlin
distribute_blood(from: minion, max: int, zone: zone, clan: clan?)
```

- `from`: a minion
- `max`: a number
- `zone`: a place for cards, as `hand(you)`
- `clan`: a clan, can be left out

As in [Sermon of Caine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101726-sermon-of-caine.vtes) and [Erlik](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200434-erlik.vtes):

```kotlin
target v: vampire where v.ready and v.controller == you
effect { distribute_blood(v, v.blood, ready_region(you)) }
```

### gain_blood

The minion gains blood from the blood bank.

```kotlin
gain_blood(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Melissa Barton](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200973-melissa-barton.vtes) and [Assad Salhoum](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200147-assad-salhoum.vtes):

```kotlin
on edge_burned_for_vote { gain_blood(self, 1) }
```

### gain_conviction

The imbued may gain a conviction card from the zones named (its controller's hand, ash heap or library, the library shuffled afterwards): an optional choice of its controller. Beyond five it is burned instead.

```kotlin
gain_conviction(minion: minion, hand: bool?, ash_heap: bool?, library: bool?)
```

- `minion`: a minion
- `hand`: true or false, can be left out
- `ash_heap`: true or false, can be left out
- `library`: true or false, can be left out

As in [Leaf "Potter116" Pankowski](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200825-leaf-potter116-pankowski.vtes) and [Xian "DziDzat155" Quan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201481-xian-dzidzat155-quan.vtes):

```kotlin
ability "conviction" {
  when discard_phase(you)
  cost { lock(self) }
  effect { gain_conviction(self, hand: true, ash_heap: true, library: true) }
}
```

### gain_edge

The Methuselah takes the Edge (Jazz Wentworth: from the central area).

```kotlin
gain_edge(player: methuselah)
```

- `player`: a player

As in [Regaining the Upper Hand](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101583-regaining-the-upper-hand.vtes) and [Esteem](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100664-esteem.vtes):

```kotlin
terms { choose m: methuselah }
passes { gain_edge(m) }
```

### gain_pool

A Methuselah gains pool.

```kotlin
gain_pool(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Ascendance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100104-ascendance.vtes) and [Art Scam](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100099-art-scam.vtes):

```kotlin
effect { gain_pool(you, 1) }
```

### lift_blood_curse

Until the end of the game, the Blood Curse no longer prevents Assamites from committing diablerie (Tajdid).

```kotlin
lift_blood_curse()
```

As in [Tajdid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101927-tajdid.vtes):

```kotlin
limit 1 per game per name
effect { lift_blood_curse() }
```

### lose_victory_point

The Methuselah loses 1 victory point (Gambit Accepted).

```kotlin
lose_victory_point(player: methuselah)
```

- `player`: a player

As in [Gambit Accepted](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100799-gambit-accepted.vtes):

```kotlin
requires you.victory_points >= 1
effect {
  lose_victory_point(you)
  put_in_play(self)
}
on unlock_phase(you) { move_pool(you.prey, you, 1) }
static { gambit(you) }
```

### move_blood

Move blood from a minion to another minion (as much as it has, up to the amount); excess over capacity drains.

```kotlin
move_blood(from: minion, to: minion, amount: int)
```

- `from`: a minion
- `to`: a minion
- `amount`: a number

As in [Paulo de Castille](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201104-paulo-de-castille.vtes) and [Kassiym Malikhair](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200760-kassiym-malikhair.vtes):

```kotlin
on enters_play if in_phase("influence", you) and self.blood >= 1 {
  may { choose v: vampire in uncontrolled(you) where v.clan == Lasombra { move_blood(self, v, 1) } }
}
```

### move_blood_from_card

Move that much blood from a card to a vampire (Darkness Within's blood after combat); excess drains.

```kotlin
move_blood_from_card(card: card, minion: minion, amount: int)
```

- `card`: a card
- `minion`: a minion
- `amount`: a number

As in [Cooler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100422-cooler.vtes) and [Retain the Quick Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101618-retain-the-quick-blood.vtes):

```kotlin
effect { add_counters(self, 4) }
ability "move blood" {
  when unlock_phase(you) if bearer.ready and self.counters >= 1
  limit 1 per turn
  effect { move_blood_from_card(self, bearer, 1) }
}
on state_check if self.in_play and self.counters == 0 and self.counters_of("filled") >= 1 { burn(self) }
on enters_play if entering == self { add_counters(self, 1, kind: "filled") }
```

### move_blood_to_card

Move blood from a minion onto a card as counters.

```kotlin
move_blood_to_card(from: minion, to: card, amount: int)
```

- `from`: a minion
- `to`: a card
- `amount`: a number

As in [Hunger Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100944-hunger-moon.vtes) and [Inveraray, Scotland](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101002-inveraray-scotland.vtes):

```kotlin
effect { put_in_play(self) }
on successful_hunt if action.hunt_gain >= 1 { move_blood_to_card(action.acting, self, 1) }
on state_check if self.counters >= 5 { burn(self) }
```

### move_pool

Move pool between Methuselahs.

```kotlin
move_pool(from: methuselah, to: methuselah, amount: int)
```

- `from`: a player
- `to`: a player
- `amount`: a number

As in [Transfer of Power](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102010-transfer-of-power.vtes) and [Gambit Accepted](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100799-gambit-accepted.vtes):

```kotlin
passes { for each m: methuselah where m.pool > you.pool { move_pool(m, you, 1) } }
```

### next_influence_transfers

The Methuselah gets that many more transfers at the start of their next influence phase (The Capuchin).

```kotlin
next_influence_transfers(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [The Capuchin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200242-capuchin-the.vtes):

```kotlin
static { bleed(self, +1); hand_size(you, +2); intercept(self, +1) }
on minion_burned if minion == self {
  move_to_uncontrolled(self)
  next_influence_transfers(former_controller, 3)
}
```

### pool_to_blood

Move pool to a minion (default: from its controller's pool).

```kotlin
pool_to_blood(minion: minion, amount: int, from: methuselah?)
```

- `minion`: a minion
- `amount`: a number
- `from`: a player, can be left out

As in [Gird Minions](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100831-gird-minions.vtes) and [Raphael Catarari](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201164-raphael-catarari.vtes):

```kotlin
effect {
  for each v: vampire where v.controller == you {
    choose n: int where n >= 0 and n <= you.pool { pool_to_blood(v, n) }
  }
}
```

### replace_gain

In the `blood_would_gain` window, the gain is replaced: the vampire gains that much less, all of it with no amount (Final Loosening \[aus\]: "Instead, the acting vampire and this reacting Anarch each gain 1 blood"; Azrael: "move 1 of the blood he would gain from a hunt to another vampire you control instead"). Blood a steal would take is still taken from its source.

```kotlin
replace_gain(amount: int?)
```

- `amount`: a number, can be left out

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

### slake

The vampire gains the amount of blood another one gained, from one gain of the current combat (`in_combat`) or action: its player chooses which when there are several (Slake the Thirst, LSJ 20100203); the same gain may be answered again (LSJ 20100206-2).

```kotlin
slake(vampire: minion, from: minion, in_combat: bool?)
```

- `vampire`: a minion
- `from`: a minion
- `in_combat`: true or false, can be left out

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

### spend_transfers

Use transfers of the current influence phase. It can be a cost.

```kotlin
spend_transfers(amount: int)
```

- `amount`: a number

As in [Solomon Batanea](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201305-solomon-batanea.vtes) and [Whispers of the Nictuku](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102176-whispers-of-the-nictuku.vtes):

```kotlin
ability "drain" {
  when influence_phase(you) if self.ready and count(uncontrolled(you.prey)) >= 1
  cost { spend_transfers(2) }
  target v: vampire in uncontrolled(you.prey) where v.blood >= 1
  effect { blood_to_pool(v, 1, to: you.prey) }
}
```

### steal_blood

Steal blood, or life from an ally (becoming blood). Moves counters; it is not damage.

```kotlin
steal_blood(from: minion, to: minion, amount: int)
```

- `from`: a minion
- `to`: a minion
- `amount`: a number

As in [Lord Leopold Valdemar](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201517-lord-leopold-valdemar.vtes) and [Goratrix](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200528-goratrix.vtes):

```kotlin
strike "steal 2 blood or life" {
  range ranged
  effect { steal_blood(opponent, self, 2) }
}
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### cannot_gain_blood

The minion cannot gain blood or life: what it would gain goes to the blood bank (Blood Clots, Ex Nihilo).

```kotlin
cannot_gain_blood(minion: minion)
```

- `minion`: a minion

As in [The Eldest Command Undeath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100623-eldest-command-undeath-the.vtes) and [Punish](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101518-punish.vtes):

```kotlin
requires this.sect == Laibon
terms {
  choose v: vampire where v.ready and v.controller == you.prey and v.capacity < X
  lasting action { cannot_gain_blood(this) }
}
passes { burn(v) }
```

### cannot_gain_edge

The Methuselah cannot gain the Edge: if they would, it is burned instead (Leverage).

```kotlin
cannot_gain_edge(player: methuselah)
```

- `player`: a player

As in [Leverage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101098-leverage.vtes):

```kotlin
when during_action if action.kind == bleed
cost { burn_edge(you) }
effect {
  bleed(+1)
  lasting action { cannot_gain_edge(you) }
}
```

### cannot_hunt

The vampire cannot take the hunt action (Restricted Vitae: unless it must hunt). Only in `static`.

```kotlin
cannot_hunt(minion: minion)
```

- `minion`: a minion

As in [Kyoko Shinsegawa](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200798-kyoko-shinsegawa.vtes) and [Antithesis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100075-antithesis.vtes):

```kotlin
static { cannot_hunt(self) }
ability "steal" {
  act hunt directed { stealth(+1) }
  requires this == self
  target y: vampire where y != self and y.ready
  effect { steal_blood(y, self, 1) }
}
```

### edge_from_bleed

If the Methuselah's predator would get the Edge for successfully bleeding them, they get it instead (Edge Vitiation \[SER\]). Only in `static`.

```kotlin
edge_from_bleed(player: methuselah)
```

- `player`: a player

As in [Edge Vitiation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100614-edge-vitiation.vtes):

```kotlin
static if self.in_play { edge_from_bleed(you) }
```

### edge_pool_to

The minion's controller, gaining pool from the Edge, may move it to the minion as 1 blood instead (Heather Florent). Only in `static`.

```kotlin
edge_pool_to(minion: minion)
```

- `minion`: a minion

As in [Heather Florent, The Opportunist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200579-heather-florent-the-opportunist.vtes):

```kotlin
static { edge_pool_to(self) }
```

### expiate

If two consecutive rounds of combat occur at close range and the imbued is still ready, it burns 5 conviction in the press step of the second round to burn itself and the opposing monster; otherwise it burns 1 conviction when combat ends (Expiate).

```kotlin
expiate(minion: minion)
```

- `minion`: a minion

As in [Expiate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100674-expiate.vtes):

```kotlin
when before_range if combat.round == 1
requires this.conviction >= 5
effect { lasting combat { expiate(this) } }
```

### gambit

If the Methuselah is ousted, the predator gains 1 more victory point; at the end of the game, if not ousted, the Methuselah gains 1 victory point (Gambit Accepted). Only in `static`.

```kotlin
gambit(player: methuselah)
```

- `player`: a player

As in [Gambit Accepted](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100799-gambit-accepted.vtes):

```kotlin
requires you.victory_points >= 1
effect {
  lose_victory_point(you)
  put_in_play(self)
}
on unlock_phase(you) { move_pool(you.prey, you, 1) }
static { gambit(you) }
```

### hunt_bonus

"+1 hunt": the minion's basic hunt gains that much more blood (Aaron's Feeding Razor), and a hunt from a card that gains blood takes that much more from its target (Amadeo).

```kotlin
hunt_bonus(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Amadeo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200064-amadeo.vtes) and [Aaron's Feeding Razor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100003-aaron-s-feeding-razor.vtes):

```kotlin
static { hunt_bonus(self, 1) }
```

### hunt_only

The minion can take no action but hunting (Nosferatu Bestial). Only in `static`.

```kotlin
hunt_only(minion: minion)
```

- `minion`: a minion

As in [Nosferatu Bestial](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101297-nosferatu-bestial.vtes):

```kotlin
hunt_only(minion(self))
```

### hunt_stealth

Every vampire's hunt actions are at +X stealth (Sunset Strip, Hollywood).

```kotlin
hunt_stealth(amount: int)
```

- `amount`: a number

As in [Sunset Strip, Hollywood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101904-sunset-strip-hollywood.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability "hunt stealth" {
  when any_time
  cost { lock(self) }
  effect { lasting next_unlock { hunt_stealth(1) } }
}
ability "reduce cost" {
  when paying_cost if played.controller == you and (played.card_type == Ally or played.card_type == Retainer)
    and played.of_kind("mortal")
  cost { lock(self) }
  effect { reduce_cost(played, 1) }
}
```

### must_hunt

The vampire must hunt if it can: it takes no other action until it has (Rulebook p. 20).

```kotlin
must_hunt(minion: minion)
```

- `minion`: a minion

As in [The Embrace](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100633-embrace-the.vtes) and [XTC-Laced Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102198-xtc-laced-blood.vtes):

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

### no_hunt_blood

The minion cannot gain blood by hunting (Vampiric Disease): a hunt gains none, so it is not a successful hunt, though the action succeeds.

```kotlin
no_hunt_blood(minion: minion)
```

- `minion`: a minion

As in [Vampiric Disease](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102088-vampiric-disease.vtes):

```kotlin
for each w: vampire where w.counters_of("disease") >= 1 { no_hunt_blood(w) }
```

### no_pool_gain_own_turn

A Methuselah cannot gain pool during their own turn unless they have the Edge or at least 1 victory point; the pool goes to the blood bank instead (The Rising). Only in `static`.

```kotlin
no_pool_gain_own_turn()
```

As in [The Rising](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101640-rising-the.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 2
replace until methuselah_ousted(you.prey)
effect { put_in_play(self) }
static { no_pool_gain_own_turn() }
```

### no_uncontrolled_transfers

The Methuselah cannot use transfers to move counters to or from their uncontrolled minions (King's Rising). Only in `static`.

```kotlin
no_uncontrolled_transfers(player: methuselah)
```

- `player`: a player

As in [King's Rising](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101059-king-s-rising.vtes):

```kotlin
effect {
  if you.pool <= 5 { gain_pool(you, 3) } else { gain_pool(you, 1) }
  put_in_play(self)
}
static { no_uncontrolled_transfers(you) }
on unlock_phase(you) if you.has_edge { burn(self) }
```

### redirect_victory_points

Victory points the from Methuselah would gain go to the to Methuselah instead, half points included, until to has gained amount from this card, which is then burned; not while to is being ousted (Life Boon, RTR 19991206, RTR 19951017). Only in `static`.

```kotlin
redirect_victory_points(from: methuselah, to: methuselah, amount: int)
```

- `from`: a player
- `to`: a player
- `amount`: a number

As in [Life Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101103-life-boon.vtes):

```kotlin
static { redirect_victory_points(self.linked, you, 1) }
```

### spent_blood_to_card

Blood the minion spends to play cards requiring either Discipline goes onto the card instead of the blood bank (Retain the Quick Blood).

```kotlin
spent_blood_to_card(minion: minion, card: card, discipline: discipline, or: discipline?)
```

- `minion`: a minion
- `card`: a card
- `discipline`: a Discipline, as \[aus\] or \[AUS\]
- `or`: a Discipline, as \[aus\] or \[AUS\], can be left out

As in [Retain the Quick Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101618-retain-the-quick-blood.vtes):

```kotlin
static { spent_blood_to_card(bearer, self, [cel], [qui]) }
```

### torpor_instead_of_hunt

The vampire, when it must hunt, goes to torpor instead (Pulled Fangs: "cannot hunt; if they must hunt, they go to torpor instead"). Only in `static`.

```kotlin
torpor_instead_of_hunt(minion: minion)
```

- `minion`: a minion

As in [Antithesis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100075-antithesis.vtes) and [Pulled Fangs](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101515-pulled-fangs.vtes):

```kotlin
act other directed { stealth(+3) }
target v: vampire where v.ready and v.sect != Sabbat and v.capacity < 8
effect { put_on(self, v) }
static {
  cannot_hunt(bearer)
  torpor_instead_of_hunt(bearer)
}
on discard_phase(bearer.controller) { burn(self) }
```

### transfers

The Methuselah gets more (or fewer) transfers in their influence phase (Information Highway).

```kotlin
transfers(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Tarbaby Jack](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201343-tarbaby-jack.vtes) and [Len Konopka](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201622-len-konopka.vtes):

```kotlin
tags black_hand
static if self.ready { transfers(you, 1) }
```

## Values

For conditions and numbers: they change nothing.

### edge_holder

The Methuselah who has the Edge (none while it is in the central area): "a Methuselah can burn the Edge to ..." is an ability `by edge_holder()` (Tragic Love Affair).

```kotlin
edge_holder() -> a player
```

As in [Tragic Love Affair](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102006-tragic-love-affair.vtes) and [419 Operation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100002-419-operation.vtes):

```kotlin
by edge_holder()
cost { burn_edge(edge_holder()) }
```

### edge_uncontrolled

The Edge is in the central area, controlled by no Methuselah.

```kotlin
edge_uncontrolled() -> true or false
```

As in [Jazz Wentworth](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200684-jazz-wentworth.vtes) and [Instability](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100993-instability.vtes):

```kotlin
ability "take the Edge" {
  act other undirected { stealth(+1) }
  requires this == self and edge_uncontrolled()
  effect { gain_edge(you) }
}
```
