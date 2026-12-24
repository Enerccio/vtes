---
label: Costs
order: 80
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Costs

What makes cards, actions, strikes and blocks cost more or less.

Used most: [blood_cost_change](#blood_cost_change), [reduce_cost](#reduce_cost), [block_cost](#block_cost), [kind_cost](#kind_cost), [action_cost](#action_cost), [rescue_cost](#rescue_cost), [directed_action_cost](#directed_action_cost), [acting_reaction_cost](#acting_reaction_cost), [blocker_cost](#blocker_cost), [strike_cost](#strike_cost).

## Effects

Something happens, once.

### reduce_cost

The card being played costs less pool or blood (the player chooses which, within its cost): The Shard.

```kotlin
reduce_cost(card: card, amount: int)
```

- `card`: a card
- `amount`: a number

As in [Guillermo Arsuaga](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200546-guillermo-arsuaga.vtes) and [Regina Blake](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201648-regina-blake.vtes):

```kotlin
ability "reduce" {
  when paying_cost if played.has_tag(#haven) and played.played_by == self and played.pool_cost + played.blood_cost >= 1
  effect { reduce_cost(played, 1) }
}
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### acting_reaction_cost

Reaction cards requiring the discipline cost more blood while the minion is acting (Orb of Ulain); several of one card add it once. With no discipline, every reaction card (Nergal); `intercept_only`: only reactions that grant intercept (Din of the Damned).

```kotlin
acting_reaction_cost(minion: minion, blood: int, discipline: discipline?, intercept_only: bool?)
```

- `minion`: a minion
- `blood`: a number
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `intercept_only`: true or false, can be left out

As in [Strohmann](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201320-strohmann.vtes) and [Kduva's Mask](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101037-kduva-s-mask.vtes):

```kotlin
static {
  acting_reaction_cost(self, 1, [aus])
  bleed(self, +1)
}
```

### action_cost

The minion's actions cost more blood (Torpid Blood: vampires in torpor). kind: only actions of that kind (Marciana Giovanni: "bleed actions cost Marciana 1 additional blood"); directed: only its directed actions (Kaymakli Barrier, Talons of the Dead); `non_hunt`: every action but a hunt (Black Annis), with pool: paid in pool instead (Lorrie Dunsirn). Paid as the action succeeds. Only in `static`.

```kotlin
action_cost(minion: minion, blood: int, kind: action_kind?, directed: bool?, non_hunt: bool?, pool: bool?)
```

- `minion`: a minion
- `blood`: a number
- `kind`: a kind of action, can be left out, one of `bleed`, `hunt`, `political` (a political action), `equip`, `recruit` (recruiting an ally), `employ` (employing a retainer), `burn` (an action that burns a card in play, as its text gives it), `other` (every action that has no name of its own), `leave_torpor` (a vampire in torpor leaves it), `rescue` (rescuing a vampire from torpor), `diablerise` (diablerie of a vampire in torpor)
- `directed`: true or false, can be left out
- `non_hunt`: true or false, can be left out
- `pool`: true or false, can be left out

As in [Zhara](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201505-zhara.vtes) and [Torpid Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101994-torpid-blood.vtes):

```kotlin
static { action_cost(self, -1, kind: leave_torpor) }
```

### announce_cost

The minion burns that much blood as it announces an action ("burns 1 additional blood when attempting an action": Seeds of Corruption), paid even if the action is blocked, and can't announce one without it; kind: only actions of that kind; against: only directed at that Methuselah (Tainted Vitae); `except_hunt_and_combat`: not for hunts and actions to enter combat (Enrage \[PRE\]). Only in `static`.

```kotlin
announce_cost(minion: minion, blood: int, kind: action_kind?, against: methuselah?, except_hunt_and_combat: bool?)
```

- `minion`: a minion
- `blood`: a number
- `kind`: a kind of action, can be left out, one of `bleed`, `hunt`, `political` (a political action), `equip`, `recruit` (recruiting an ally), `employ` (employing a retainer), `burn` (an action that burns a card in play, as its text gives it), `other` (every action that has no name of its own), `leave_torpor` (a vampire in torpor leaves it), `rescue` (rescuing a vampire from torpor), `diablerise` (diablerie of a vampire in torpor)
- `against`: a player, can be left out
- `except_hunt_and_combat`: true or false, can be left out

As in [Tainted Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101926-tainted-vitae.vtes) and [Lock](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101118-lock.vtes):

```kotlin
tags still_controlled
when blocks_declined if action.kind == hunt and action.acting.controller == you.predator
effect {
  lasting action { hunt_bonus(action.acting, 2) }
  put_on(self, action.acting)
}
static { announce_cost(bearer, 1, kind: bleed, against: self.controller) }
```

### become_anarch_cost

The action to become Anarch costs the Methuselah's vampires that much blood (Brunhilde: 0), in place of the rulebook's 2, or 1 with another ready Anarch. Only in `static`.

```kotlin
become_anarch_cost(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Brunhilde](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200224-brunhilde.vtes):

```kotlin
static { become_anarch_cost(you, 0) }
ability "enter combat" {
  act other directed
  requires this == self and self.merged
  target t: vampire where t.ready and t.sect != Anarch
  effect { enter_combat(self, t) }
}
```

### bleed_reduce_cost

In an act block: during the action, minion cards that reduce the bleed or change its target cost that much more blood or life (Suspension of Disbelief \[CHI\]). Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
bleed_reduce_cost(amount: int)
```

- `amount`: a number

As in [Suspension of Disbelief](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101911-suspension-of-disbelief.vtes):

```kotlin
mode [chi] { act bleed directed { bleed(+1) } }
mode [CHI] {
  act bleed directed {
    bleed(+1)
    bleed_reduce_cost(1)
  }
}
```

### block_cost

Vampires must burn that much blood to attempt to block the minion's action (Neutral Guard \[for\]); `younger_only`: only vampires younger than the minion (Ferox). `what_they_can`: a vampire with too little blood still attempts, burning what it has (Archon, Camarilla Exemplary: "vampires attempting to block burn 1 blood", LSJ 19970707); otherwise one that can't pay can't attempt. sect: only vampires of the sect (Hafsa, The Watcher: "Camarilla vampires must burn 1 blood to attempt to block Hafsa"). without: minions with that Discipline pay nothing, and an ally without it can't attempt (Tenebrous Form \[OBT\]). `corrupted_by`: only minions with that Methuselah's corruption counters, allies paying in life (Sergio Bueno).

```kotlin
block_cost(
    minion: minion,
    blood: int,
    younger_only: bool?,
    what_they_can: bool?,
    without: discipline?,
    below_capacity: int?,
    sect: sect?,
    allies_too: bool?,
    corrupted_by: methuselah?)
```

- `minion`: a minion
- `blood`: a number
- `younger_only`: true or false, can be left out
- `what_they_can`: true or false, can be left out
- `without`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `below_capacity`: a number, can be left out
- `sect`: a sect, can be left out
- `allies_too`: true or false, can be left out
- `corrupted_by`: a player, can be left out

As in [Jürgen, The Libertine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201758-jurgen-the-libertine.vtes) and [Sergio Bueno](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201662-sergio-bueno.vtes):

```kotlin
static { block_cost(self, 1, allies_too: true) }
```

### block_library_cost

Minions must burn the top card of their Methuselah's library to attempt to block the minion; one whose library is empty cannot (Parijat, the Dark Oracle). Only in `static`.

```kotlin
block_library_cost(minion: minion)
```

- `minion`: a minion

As in [Parijat, the Dark Oracle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201726-parijat-the-dark-oracle.vtes):

```kotlin
static if self.ready {
  for each a: minion where a.is_ally and (a.of_kind("wraith") or a.of_kind("zombie")) { block_library_cost(a) }
}
```

### blocker_cost

The minion burns that much more blood to attempt to block any action (Giovanni Discrimination); one that can't pay can't attempt. `older_only`: only against an acting vampire older than the minion (Angela Preston). `vampires_only`: only to block a vampire (Muhandis).

```kotlin
blocker_cost(minion: minion, blood: int, older_only: bool?, vampires_only: bool?)
```

- `minion`: a minion
- `blood`: a number
- `older_only`: true or false, can be left out
- `vampires_only`: true or false, can be left out

As in [Janet Langer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200672-janet-langer.vtes) and [Muhandis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201019-muhandis.vtes):

```kotlin
static { blocker_cost(self, 1) }
```

### blood_cost_change

Cards the minion plays cost more or less blood: only cards of `card_type`, and only cards requiring the discipline, if given (Una: combat cards requiring Fortitude, -1); strike: only strike cards (Antoinette DuChamp: "strike cards that require Celerity"); `maneuver_press`: only cards providing maneuvers or presses (Wave of Lethargy). An increase applies to a card costing nothing too. `costing_blood`: only cards that cost blood (Jenna Cross).

```kotlin
blood_cost_change(
    minion: minion,
    amount: int,
    card_type: card_type?,
    discipline: discipline?,
    strike: bool?,
    maneuver_press: bool?,
    without: discipline?,
    any_discipline: bool?,
    costing_blood: bool?)
```

- `minion`: a minion
- `amount`: a number
- `card_type`: a card type, can be left out
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `strike`: true or false, can be left out
- `maneuver_press`: true or false, can be left out
- `without`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `any_discipline`: true or false, can be left out
- `costing_blood`: true or false, can be left out

As in [Badr, Shadow of Granada](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200160-badr-shadow-of-granada.vtes) and [Horrock](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200606-horrock.vtes):

```kotlin
static { blood_cost_change(self, -1, discipline: [obt]) }
```

### clan_blood_cost_change

Cards requiring the Discipline cost vampires of the clan more or less blood (The Path of Bone: "cards requiring Necromancy cost Giovanni 1 fewer blood"); player: only those that Methuselah controls (Angelique: "Harbingers of Skulls you control"). Only in `static`.

```kotlin
clan_blood_cost_change(clan: clan, amount: int, discipline: discipline?, player: methuselah?)
```

- `clan`: a clan
- `amount`: a number
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `player`: a player, can be left out

As in [Angelique](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200093-angelique.vtes) and [The Path of Paradox](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101366-path-of-paradox-the.vtes):

```kotlin
static if self.ready { clan_blood_cost_change(Harbinger_of_Skulls, -1, discipline: [nec], player: you) }
```

### clan_requirement_cost

Cards requiring the clan cost the minion that much more or fewer blood or pool, off each cost the card has (Chalcedony: "cards requiring a Gargoyle cost Chalcedony 1 fewer blood or pool", ENGINE-CONV-027). `or_discipline`: cards requiring the clan or that Discipline, once for both; `blood_only`: the blood cost only (Roger de Camden: "cards requiring Hecata and/or Oblivion cost Roger -1 blood"). Only in `static`.

```kotlin
clan_requirement_cost(minion: minion, clan: clan, amount: int, or_discipline: discipline?, blood_only: bool?)
```

- `minion`: a minion
- `clan`: a clan
- `amount`: a number
- `or_discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `blood_only`: true or false, can be left out

As in [Roger de Camden](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201732-roger-de-camden.vtes) and [Chalcedony](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200264-chalcedony.vtes):

```kotlin
static { clan_requirement_cost(self, Hecata, -1, or_discipline: [obl], blood_only: true) }
ability "maneuver" {
  when combat if self.ready and combat.minion_of(you).ready
  limit 1 per turn
  target c: card in hand(you) where c.requires_discipline([obl])
  cost { discard(c) }
  effect { grant_optional_maneuver(combat.minion_of(you), 1, this_round: true) }
}
```

### contest_cost

A Methuselah contesting a card with the player pays that much more pool each unlock phase to go on contesting it (Democritus: 1 extra). Only in `static`.

```kotlin
contest_cost(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Democritus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200335-democritus.vtes):

```kotlin
static if self.ready { contest_cost(you, +1) }
static { bleed(self, +1) }
```

### cost_change

Cards named `card_name` cost more or less pool to play (for player, or on target). Only in `static`.

```kotlin
cost_change(card_name: string, pool: int, player: methuselah?, target: minion?, blood: int?)
```

- `card_name`: the name of a card, exactly as it is printed
- `pool`: a number
- `player`: a player, can be left out
- `target`: a minion, can be left out
- `blood`: a number, can be left out

As in [Tarautas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201342-tarautas.vtes) and [Villein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102121-villein.vtes):

```kotlin
static if self.ready {
  cost_change("Blood Doll", 1)
  cost_change("Minion Tap", 1)
}
```

### directed_action_cost

Another Methuselah's directed actions that name the minion among their targets cost that much more pool, paid with the action's cost as it succeeds (Ambrosio Luis Monçada; an action of the minion's own controller is not directed at it, LSJ 20030214-2). blood: the cost is in blood, paid by the acting minion (Étienne Fauberge). `except_clan`: not for an acting vampire of that clan (Hazimel). `or_life`: blood or life, so an ally pays life (François "Warden" Loehr); `monsters_only`: only an acting monster pays (Lock). `younger_and_allies`: only an acting younger vampire or ally pays (Transcendent Laibon). Only in `static`.

```kotlin
directed_action_cost(minion: minion, pool: int, blood: bool?, except_clan: clan?, or_life: bool?, monsters_only: bool?, younger_and_allies: bool?)
```

- `minion`: a minion
- `pool`: a number
- `blood`: true or false, can be left out
- `except_clan`: a clan, can be left out
- `or_life`: true or false, can be left out
- `monsters_only`: true or false, can be left out
- `younger_and_allies`: true or false, can be left out

As in [François "Warden" Loehr](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200479-francois-warden-loehr.vtes) and [Hazimel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200578-hazimel.vtes):

```kotlin
static { directed_action_cost(self, 1, blood: true) }
```

### discard_action_cost

The Methuselah pays that much pool to discard a card as a discard phase action (Camarilla Threat). Only in `static`.

```kotlin
discard_action_cost(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Camarilla Threat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100285-camarilla-threat.vtes):

```kotlin
passes { put_in_play(self) }
static { for each m: methuselah { discard_action_cost(m, 1) } }
ability "burn" {
  act political undirected
  requires this.is_vampire
  passes { burn(self) }
}
```

### discipline_card_cost

Cards requiring a Discipline that the minion plays cost more blood; `superior_only`: only cards requiring a Discipline at the superior level (The Slow Withering). Only in `static`.

```kotlin
discipline_card_cost(minion: minion, blood: int, superior_only: bool?)
```

- `minion`: a minion
- `blood`: a number
- `superior_only`: true or false, can be left out

As in [The Slow Withering](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101807-slow-withering-the.vtes) and [Mundane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101253-mundane.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 1
replace until diablerie
static {
  for each m: minion where not m.diablerist_since_gehenna { discipline_card_cost(m, +1, superior_only: true) }
}
```

### double_blood_costs

Cards that cost blood cost the minion twice as much, before additions and subtractions (Thin-Blooded Seer, PIB 20150917).

```kotlin
double_blood_costs(minion: minion)
```

- `minion`: a minion

As in [Thin-Blooded Seer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101971-thin-blooded-seer.vtes):

```kotlin
static if self.became_vampire { sterile(minion(self)); double_blood_costs(minion(self)) }
```

### half_blood_cost

Cards costing blood that the minion plays cost half as much blood, rounded down, applied before other cost changes (The Ankara Citadel, RTR 20070707); not cards of `except_card_type`. Only in `static`.

```kotlin
half_blood_cost(minion: minion, except_card_type: card_type?)
```

- `minion`: a minion
- `except_card_type`: a card type, can be left out

As in [The Ankara Citadel, Turkey](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100071-ankara-citadel-turkey-the.vtes):

```kotlin
tags unique, location
static { half_blood_cost(bearer, except_card_type: Action_Modifier) }
```

### hold_cost

The cards with the name of a card stored on this card cost its controller's vampires 1 more blood (Chiram's Hold, Cold Amber's Hold, Elder Michaelis's Hold, Regarhagan's Hold). Only in `static`.

```kotlin
hold_cost(card: card)
```

- `card`: a card

As in [Elder Michaelis's Hold](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100621-elder-michaelis-s-hold.vtes) and [Regarhagan's Hold](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101584-regarhagan-s-hold.vtes):

```kotlin
static { hold_cost(self) }
```

### influence_surcharge

Moving a vampire from the uncontrolled region to the ready region costs that much more pool, burned as it moves (Masquerade Enforcement). Only in `static`.

```kotlin
influence_surcharge(amount: int)
```

- `amount`: a number

As in [Masquerade Enforcement](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101184-masquerade-enforcement.vtes):

```kotlin
requires this.title in {prince, justicar}
passes { put_in_play(self) }
static { influence_surcharge(1) }
ability "burn" {
  act political undirected
  requires this.is_vampire and this.sect == Camarilla
  passes { burn(self) }
}
```

### kind_cost

Allies and retainers of the kind ("wraith", "mage") cost the minion more or less blood or pool (Erebus: -1, "blood or pool": off each of the two costs the card has, ENGINE-CONV-027); of: "pool" or "blood" when the card names one (Grimgroth: "2 fewer pool", so a blood cost stays); `actions_only`: only on a recruit or employ action, not on an ally or retainer put in play outside an action (Charisma, Erichtho: G00131); `any_of_yours`: every minion of the minion's controller (Winterlich: "changelings cost you 1 fewer pool"). Only in `static`.

```kotlin
kind_cost(minion: minion, kind: string, amount: int, of: string?, except_tag: tag?, actions_only: bool?, any_of_yours: bool?)
```

- `minion`: a minion
- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`, `"ally"` (any ally), `"retainer"` (any retainer), `"equipment"` (any equipment), `"weapon"` (equipment that is a weapon)
- `amount`: a number
- `of`: one of the costs, can be left out, one of `"pool"`, `"blood"`
- `except_tag`: a tag, as #gun, can be left out
- `actions_only`: true or false, can be left out
- `any_of_yours`: true or false, can be left out

As in [Kuyén](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201574-kuyen.vtes) and [Erebus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200428-erebus.vtes):

```kotlin
static { kind_cost(self, "animal", -1) }
```

### location_burn_cost

Actions aimed at a location the Methuselah controls cost that much more blood, paid as the action succeeds (Hiram "Hide" DeVries: "actions to burn a location you control cost 1 additional blood"). Only in `static`.

```kotlin
location_burn_cost(player: methuselah, blood: int)
```

- `player`: a player
- `blood`: a number

As in [Hiram "Hide" DeVries](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200599-hiram-hide-devries.vtes):

```kotlin
static if self.ready { location_burn_cost(you, 1) }
```

### master_cost

Master cards cost the Methuselah more pool to play (Walks-With-Might). Only in `static`.

```kotlin
master_cost(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Walks-With-Might](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102141-walks-with-might.vtes):

```kotlin
tags unique
static during during_action if action.acting.clan == Follower_of_Set { intercept(self, +1) }
static { master_cost(you, 1) }
static { damage_reduction(self, 1) }
```

### master_disciplines_trifles

Master: Discipline cards the Methuselah plays are trifles (Reiner Stoschka). Only in `static`.

```kotlin
master_disciplines_trifles(player: methuselah)
```

- `player`: a player

As in [Reiner Stoschka](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201177-reiner-stoschka.vtes):

```kotlin
static if self.ready { master_disciplines_trifles(you) }
```

### opposing_discipline_cost

Cards requiring the discipline (or `or_discipline`) cost other minions more blood (life, for an ally) while the minion is acting, attempting to block or in combat (Libertas); not once its block attempt has failed (LSJ 20080818). Only in `static`.

```kotlin
opposing_discipline_cost(minion: minion, blood: int, discipline: discipline, or_discipline: discipline?)
```

- `minion`: a minion
- `blood`: a number
- `discipline`: a Discipline, as \[aus\] or \[AUS\]
- `or_discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out

As in [Libertas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101100-libertas.vtes) and [Trainer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102007-trainer.vtes):

```kotlin
requires you.ready_vampires(sect: Anarch) >= 1
target v: vampire where v.controller == you and v.sect == Anarch
effect { put_on(self, v) }
static {
  cannot_be_blocked(bearer, by: allies)
  opposing_discipline_cost(bearer, 1, [dom], or_discipline: [pre])
}
```

### own_title_contest_cost

Contesting a title costs the vampire that much more blood (Vasily: "+1 blood unless you have the Edge"). Only in `static`.

```kotlin
own_title_contest_cost(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

No official card uses it.

### plain_equipment_cost

Non-electronic, non-vehicle, non-weapon equipment cards (by their type in hand, a location too: ANK 20220824) cost the Methuselah's minions that much more or less blood or pool to equip, never below 0 (The British Museum, London). Only in `static`.

```kotlin
plain_equipment_cost(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [The British Museum, London](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102236-british-museum-london-the.vtes):

```kotlin
plain_equipment_cost(you, -1)
```

### press_cost

The minion's presses, to continue or to end combat, cost it that much blood or life more (Decompose \[THN\]); it cannot press without it. Only in `static`.

```kotlin
press_cost(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Decompose](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100512-decompose.vtes):

```kotlin
static if self.counters_of("superior") >= 1 { press_cost(bearer, 1) }
```

### press_to_continue_cost

A vampire burns that much blood after using a press to continue combat with the minion (Petra). Only in `static`.

```kotlin
press_to_continue_cost(minion: minion, blood: int)
```

- `minion`: a minion
- `blood`: a number

As in [Petra](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201116-petra.vtes):

```kotlin
static during combat if combat.involves(self) and combat.opponent_of(self).clan == Baali {
  aggravated_hand_strikes(self)
  aggravated_melee_strikes(self)
}
static { press_to_continue_cost(self, 1) }
```

### requirement_cost

Allies and retainers requiring the clan or the Discipline cost the minion that much more or fewer blood or pool, off each cost the card has (Little Tailor of Prague, ENGINE-CONV-027). `clan_only`: the clan alone, the Discipline left out; `allies_only`: allies, not retainers (Inyanga: "allies requiring a Gangrel"). Only in `static`.

```kotlin
requirement_cost(minion: minion, clan: clan, discipline: discipline, amount: int, clan_only: bool?, allies_only: bool?)
```

- `minion`: a minion
- `clan`: a clan
- `discipline`: a Discipline, as \[aus\] or \[AUS\]
- `amount`: a number
- `clan_only`: true or false, can be left out
- `allies_only`: true or false, can be left out

As in [Dr. Oliver Genet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200382-dr-oliver-genet.vtes) and [Máddji, Mistress of Szlachtas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201784-maddji-mistress-of-szlachtas.vtes):

```kotlin
static {
  requirement_cost(self, Giovanni, [nec], -1)
}
```

### rescue_cost

Rescuing a vampire from torpor costs more blood; `older_only`: only rescuing a vampire older than the rescuer (Torpid Blood); rescuer: only for that rescuer (Frondator: 1 fewer, group G00075); rescued: only rescuing that vampire (Mitchell, The Headhunter); `non_tremere`: only rescuing a non-Tremere vampire (Saulot's Healing Touch). Only in `static`.

```kotlin
rescue_cost(blood: int, older_only: bool?, rescuer: minion?, rescued: minion?, non_tremere: bool?)
```

- `blood`: a number
- `older_only`: true or false, can be left out
- `rescuer`: a minion, can be left out
- `rescued`: a minion, can be left out
- `non_tremere`: true or false, can be left out

As in [Frondator](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200485-frondator.vtes) and [Mitchell, The Headhunter](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201000-mitchell-the-headhunter.vtes):

```kotlin
static { rescue_cost(-1, rescuer: self) }
```

### retarget_cost

Minion cards that change the target of a bleed action cost more blood (life, for an ally): Narrow Minds; `bleed_modifiers`: action modifiers that increase the bleed too (its draft effect). Only in `static`.

```kotlin
retarget_cost(blood: int, bleed_modifiers: bool?)
```

- `blood`: a number
- `bleed_modifiers`: true or false, can be left out

As in [Narrow Minds](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101265-narrow-minds.vtes):

```kotlin
tags inconnu
replace until unlock_phase(you)
effect { put_in_play(self) }
static { retarget_cost(1) }
```

### sect_requirement_cost

Cards requiring the sect cost the Methuselah, and the vampires of that sect they control, that much more or fewer blood or pool, off each cost the card has (Salvador Garcia, ENGINE-CONV-027). Only in `static`.

```kotlin
sect_requirement_cost(player: methuselah, sect: sect, amount: int)
```

- `player`: a player
- `sect`: a sect
- `amount`: a number

As in [Salvador Garcia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201226-salvador-garcia.vtes):

```kotlin
static if self.ready { sect_requirement_cost(you, Anarch, -1) }
```

### strike_cost

The minion's strikes cost more blood (life, for an ally), paid when the strike is chosen. against: only its strikes against that minion, not those aimed at cards on it (Lucian, LSJ 20090528-2). A minion committed to a strike that it cannot pay for gets no strike (ENGINE-CONV-012).

```kotlin
strike_cost(minion: minion, amount: int, against: minion?, cards_only: bool?)
```

- `minion`: a minion
- `amount`: a number
- `against`: a minion, can be left out
- `cards_only`: true or false, can be left out

As in [Djeneba](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201782-djeneba.vtes) and [Algirdas, The Solar Prophet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201738-algirdas-the-solar-prophet.vtes):

```kotlin
static { stealth(self, +1) }
static during combat if combat.involves(self) { strike_cost(combat.opponent_of(self), 1, cards_only: true) }
```

### strike_tax

The minion's strikes other than strikes to end combat cost it that much more blood or life, paid as the strike is chosen; a strike it can't pay for is not usable (Imprison).

```kotlin
strike_tax(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Imprison](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100963-imprison.vtes):

```kotlin
when before_range
effect {
  if opponent.monster {
    lasting combat {
      cannot_maneuver_to_long(opponent)
      cannot_maneuver_to_close(opponent)
      cannot_press_to_continue(opponent)
      strike_tax(opponent, 1)
    }
  }
}
```

### tag_pool_cost

Cards with the tag cost every Methuselah that much more pool to play (Guarded Rubrics: Gehenna cards cost an additional pool while its bearer is ready). player: only that Methuselah (Therbold Realty: "locations cost you 1 less blood or pool"). blood: the blood cost changes too, each cost never below 0 (Therbold Realty on Palatial Estate, LSJ 20080107; ENGINE-CONV-027). Only in `static`.

```kotlin
tag_pool_cost(tag: tag, amount: int, player: methuselah?, blood: bool?)
```

- `tag`: a tag, as #gun
- `amount`: a number
- `player`: a player, can be left out
- `blood`: true or false, can be left out

As in [Therbold Realty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101968-therbold-realty.vtes) and [Guarded Rubrics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100865-guarded-rubrics.vtes):

```kotlin
tags unique, location
static { tag_pool_cost(#location, -1, player: you, blood: true) }
```

### tag_targeting_cost

Cards with the tag played on the minion cost more pool (Lord Aaron Wesley Wilkshire: "frenzy cards played on Aaron cost +1 blood or pool"; the pool is always offered). Only in `static`.

```kotlin
tag_targeting_cost(minion: minion, tag: tag, pool: int)
```

- `minion`: a minion
- `tag`: a tag, as #gun
- `pool`: a number

As in [Lord Aaron Wesley Wilkshire](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200852-lord-aaron-wesley-wilkshire.vtes):

```kotlin
tags black_hand
static { tag_targeting_cost(self, #frenzy, 1) }
```

### targeting_cost

Cards of the type that target the minion cost more pool (Secure Haven: master cards, +1; the bleeding vampire counts, LSJ 20010817); player: only the cards that Methuselah plays (Walker Grimes: "cost you 1 additional pool", LSJ 20081124-1). Only in `static`.

```kotlin
targeting_cost(minion: minion, card_type: card_type, pool: int, player: methuselah?)
```

- `minion`: a minion
- `card_type`: a card type
- `pool`: a number
- `player`: a player, can be left out

As in [Walker Grimes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201462-walker-grimes.vtes) and [Secure Haven](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101711-secure-haven.vtes):

```kotlin
static { targeting_cost(self, Master, 1, player: you) }
```

### title_contest_cost

Vampires contesting the minion's title pay that much more blood each unlock phase (Wilhelm Waldburg). Only in `static`.

```kotlin
title_contest_cost(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Wilhelm Waldburg](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201468-wilhelm-waldburg.vtes) and [Vasily](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201430-vasily.vtes):

```kotlin
static { title_contest_cost(self, 1) }
```

### unlock_blood_cost

The minion burns that much blood to unlock in its controller's unlock phase; one that can't stays locked (Whispers of the Nictuku: "every Nosferatu burns 1 additional blood to unlock"). Only in `static`.

```kotlin
unlock_blood_cost(minion: minion, blood: int)
```

- `minion`: a minion
- `blood`: a number

As in [Whispers of the Nictuku](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102176-whispers-of-the-nictuku.vtes) and [Detection](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100533-detection.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
static { for each v: vampire where v.clan == Nosferatu { unlock_blood_cost(v, 1) } }
ability "burn" {
  when influence_phase(any: true)
  by turn_player
  limit 1 per turn
  cost {
    burn_pool(turn_player, 1)
    spend_transfers(4)
  }
  effect { burn(self) }
}
```

### unlock_cost_off_turn

While it is not its controller's turn, an effect that unlocks the minion or lets it block as if unlocked costs its user that much more pool (Burden the Mind).

```kotlin
unlock_cost_off_turn(minion: minion, pool: int)
```

- `minion`: a minion
- `pool`: a number

As in [Burden the Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100268-burden-the-mind.vtes):

```kotlin
target m: minion where m.ready
effect { put_on(self, m) }
static { unlock_cost_off_turn(bearer, 1) }
ability "burn" {
  act other directed
  requires this == bearer
  effect {
    burn(self)
    unlock(this)
  }
}
```

### vampire_action_cost

Action cards that put a vampire in play (`become_vampire`: The Embrace) cost the minion more or less blood (Azaneal: -1), never below 0. Only in `static`.

```kotlin
vampire_action_cost(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Azaneal](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200154-azaneal.vtes):

```kotlin
tags infernal
static { vampire_action_cost(self, -1) }
```

### votes_against_cost

Vampires burn that much blood to cast votes and ballots against referendums the minion calls; one without the blood cannot vote against (De Sade). `younger_only`: only vampires younger than the minion (Mithras). Only in `static`.

```kotlin
votes_against_cost(minion: minion, blood: int, younger_only: bool?)
```

- `minion`: a minion
- `blood`: a number
- `younger_only`: true or false, can be left out

As in [De Sade](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200327-de-sade.vtes) and [Alexander Silverson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201530-alexander-silverson.vtes):

```kotlin
static { votes_against_cost(self, 1) }
```

### weapon_cost

Weapons cost that much more pool (Centralized Background Check). Only in `static`.

```kotlin
weapon_cost(amount: int)
```

- `amount`: a number

As in [Centralized Background Check](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100315-centralized-background-check.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
static { weapon_cost(1) }
```

### younger_reaction_cost

Reaction cards cost vampires younger than the minion more blood while the minion is acting (Conrad Adoula). Only in `static`.

```kotlin
younger_reaction_cost(minion: minion, blood: int)
```

- `minion`: a minion
- `blood`: a number

As in [Conrad Adoula](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200288-conrad-adoula.vtes):

```kotlin
static during during_action if action.acting == self { younger_reaction_cost(self, 1) }
```
