---
label: Of a combat
order: 96
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a combat

The combat under way: `combat`.

## acting

The acting minion of the action the combat is part of.

```kotlin
combat.acting -> a minion
```

As in [Primal Instincts](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101485-primal-instincts.vtes) and [Erick "Shophet125" Franco](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200432-erick-shophet125-franco.vtes):

```kotlin
mode [aus] { strike { effect { dodge() } } }
mode [AUS] {
  when after_strikes if combat.acting == this
  effect { rechoose_strike(this) }
}
```

## additional

The strikes being chosen are additional strikes (Stutter-Step \[CEL\]: "not usable as an additional strike").

```kotlin
combat.additional -> true or false
```

As in [Stutter-Step](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101889-stutter-step.vtes) and [Shadow of the Wolf](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101741-shadow-of-the-wolf.vtes):

```kotlin
mode [cel] { strike { effect { dodge() } } }
mode [CEL] {
  strike {
    range close
    requires not combat.additional
    effect {
      dodge()
      hand_strike()
      lasting round { no_additional_strikes(this) }
    }
  }
}
```

## aggravated_dealt_by

The aggravated damage the combatant dealt the other this round, before prevention.

```kotlin
combat.aggravated_dealt_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Revelation of Wrath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101626-revelation-of-wrath.vtes):

```kotlin
limit 1 per round per minion
when round_ends if combat.damage_dealt_by(opponent) >= 2 or combat.aggravated_dealt_by(opponent) >= 1
mode [ser] {
  effect { add_counters(opponent, 1, kind: "corruption", owner: you) }
}
mode [SER] {
  effect {
    add_counters(opponent, 1, kind: "corruption", owner: you)
    if combat.damage_dealt_by(opponent) >= 3 or combat.aggravated_dealt_by(opponent) >= 2 {
      add_counters(opponent, 1, kind: "corruption", owner: you)
    }
  }
}
```

## aim_of

The damage an aim played on the minion's strike adds (Target Vitals: 2), 0 with none: a strike whose damage comes after combat adds it there (Riposte, ANK 20170111).

```kotlin
combat.aim_of(minion: minion) -> a number
```

- `minion`: a minion

As in [Riposte](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101637-riposte.vtes):

```kotlin
let aim = combat.aim_of(this)
let aim = combat.aim_of(this)
```

## blocker_had

The card was on the blocker when it blocked (not equipped afterwards, LSJ 20021028).

```kotlin
combat.blocker_had(card: card) -> true or false
```

- `card`: a card

As in [Sniper Rifle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101816-sniper-rifle.vtes):

```kotlin
tags weapon, gun
strike "2R damage" {
  range ranged
  requires combat.range == long_range
  effect { damage(opponent, 2) }
  ability "set long range" {
    when before_range if combat.round == 1 and combat.involves(bearer) and combat.from_block_by(bearer)
      and combat.blocker_had(self)
    effect { set_range(long_range) }
  }
}
```

## blood_lost_to_damage

The blood (life, for an ally) the minion lost to damage this round (Taste of Vitae).

```kotlin
combat.blood_lost_to_damage(minion: minion) -> a number
```

- `minion`: a minion

As in [Taste of Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101945-taste-of-vitae.vtes) and [Imposing Phantasm](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100962-imposing-phantasm.vtes):

```kotlin
limit 1 per round per minion
when round_ends if opponent.is_vampire
requires not this.going_to_torpor and not this.being_burned
effect { gain_blood(this, combat.blood_lost_to_damage(opponent)) }
```

## burned

The minion was burned in this combat: its opponent burned it (Soul Stealing \[NEC\], LSJ 20090922).

```kotlin
combat.burned(minion: minion) -> true or false
```

- `minion`: a minion

As in [Soul Stealing](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101836-soul-stealing.vtes) and [Sword of the Archangel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102261-sword-of-the-archangel.vtes):

```kotlin
mode [nec] [ACTION MODIFIER] {
  when vampire_burned if burner == this and burned.is_vampire and burned.controller == you.prey
  effect { gain_blood(this, burned.capacity / 2) }
}
mode [NEC] [COMBAT] {
  when round_ends if combat.burned(combat.opponent_of(this)) and combat.opponent_of(this).is_vampire
    and combat.opponent_of(this).controller == you.prey
  effect { gain_blood(this, combat.opponent_of(this).capacity / 2) }
}
```

## damage_dealt_by

The damage the combatant dealt the other this round, before prevention, environmental damage aside (Revelation of Wrath).

```kotlin
combat.damage_dealt_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Revelation of Wrath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101626-revelation-of-wrath.vtes):

```kotlin
limit 1 per round per minion
when round_ends if combat.damage_dealt_by(opponent) >= 2 or combat.aggravated_dealt_by(opponent) >= 1
mode [ser] {
  effect { add_counters(opponent, 1, kind: "corruption", owner: you) }
}
mode [SER] {
  effect {
    add_counters(opponent, 1, kind: "corruption", owner: you)
    if combat.damage_dealt_by(opponent) >= 3 or combat.aggravated_dealt_by(opponent) >= 2 {
      add_counters(opponent, 1, kind: "corruption", owner: you)
    }
  }
}
```

## damage_inflicted_by

The damage the minion's strikes inflicted this round, after prevention (Disarm: "successfully inflicted more damage").

```kotlin
combat.damage_inflicted_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Shoulder Drop](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101771-shoulder-drop.vtes) and [Street Cred](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101882-street-cred.vtes):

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

## damage_last_round

The damage the combatant took in the previous round of this combat, after prevention (Ecstatic Agony).

```kotlin
combat.damage_last_round(minion: minion) -> a number
```

- `minion`: a minion

As in [Seren Sukardi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201265-seren-sukardi.vtes) and [Ecstatic Agony](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100611-ecstatic-agony.vtes):

```kotlin
strike "torpor" {
  requires combat.round >= 2 and combat.previous_range == long_range and combat.damage_last_round(self) == 0
    and opponent.is_vampire
  effect { send_to_torpor(vampire(opponent)) }
}
```

## damage_taken_by

The damage the minion took in this combat so far, after prevention (Transfusion \[THN\]: "successfully inflicted any damage on the opposing minion during that combat").

```kotlin
combat.damage_taken_by(minion: minion) -> a number
```

- `minion`: a minion

No official card uses it.

## damage_this_round

The damage the combatant has taken in this round, after prevention (Ecstatic Agony).

```kotlin
combat.damage_this_round(minion: minion) -> a number
```

- `minion`: a minion

As in [Backstep](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100125-backstep.vtes) and [Sympathetic Agony](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101923-sympathetic-agony.vtes):

```kotlin
effect {
  maneuver(long_only: true)
  let me = this
  on press_step if combat.involves(me) and combat.damage_this_round(me) >= 1 { grant_optional_press(combat.opponent_of(me), 1) }
}
```

## from_action

The combat is part of an action of that kind (Shadow Body \[OBT\]: "blocked while performing a non-bleed non-political action").

```kotlin
combat.from_action(kind: action_kind) -> true or false
```

- `kind`: a kind of action, one of `bleed`, `hunt`, `political` (a political action), `equip`, `recruit` (recruiting an ally), `employ` (employing a retainer), `burn` (an action that burns a card in play, as its text gives it), `other` (every action that has no name of its own), `leave_torpor` (a vampire in torpor leaves it), `rescue` (rescuing a vampire from torpor), `diablerise` (diablerie of a vampire in torpor)

As in [Mirror Image](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101222-mirror-image.vtes) and [Shadow Body](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101735-shadow-body.vtes):

```kotlin
mode [chi] [ACTION MODIFIER] { effect { stealth(+1) } }
mode [CHI] [COMBAT] {
  strike {
    effect {
      end_combat()
      if combat.acting == this {
        on combat_ends if not combat.from_action(bleed) { continue_as_unblocked(this, 0) }
      }
    }
  }
}
```

## from_bleed_against

The combat is part of a bleed action directed at that Methuselah (The Spawning Pool: "if a minion you control blocks a bleed against you").

```kotlin
combat.from_bleed_against(player: methuselah) -> true or false
```

- `player`: a player

As in [The Spawning Pool](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101839-spawning-pool-the.vtes):

```kotlin
tags unique, location
ability "store blood" {
  when unlock_phase(you)
  target t: vampire where t.controller == you and t.clan == Nosferatu and t.ready and t.blood > 0
  limit 1 per turn
  effect { move_blood_to_card(t, self, 1) }
}
ability "lock" {
  when before_range if combat.round == 2 and combat.from_bleed_against(you)
    and combat.opponent_of(combat.acting).controller == you and combat.from_block_by(combat.opponent_of(combat.acting))
  cost { lock(self) }
  effect { damage(combat.acting, self.counters, unpreventable: true) }
}
```

## from_block_by

The combat began because the minion blocked: the combat of that block only, not a later one (Psyche!, LSJ 20010814), and not when another minion entered combat in its place (Slave, ANK 20200115).

```kotlin
combat.from_block_by(minion: minion) -> true or false
```

- `minion`: a minion

As in [Kazimir Savostin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200766-kazimir-savostin.vtes) and [Padraic Conroy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201812-padraic-conroy.vtes):

```kotlin
tags black_hand, seraph
on combat_begins if combat.involves(self) and combat.from_block_by(self) { grant_optional_press(self, 1) }
```

## from_directed_action

The combat is part of a directed action (Corpse Balloon).

```kotlin
combat.from_directed_action -> true or false
```

As in [Michael diCarlo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200981-michael-dicarlo.vtes) and [Corpse Balloon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100427-corpse-balloon.vtes):

```kotlin
ability "long range" {
  when before_range if combat.round == 1 and combat.involves(self) and combat.from_directed_action
    and not combat.from_block_by(combat.opponent_of(self))
  limit 1 per combat
  effect { set_range(long_range) }
}
```

## inflicted_in_combat_by

The damage the minion's strikes inflicted in this combat so far, after prevention, environmental damage aside (Transfusion \[THN\], ANK 20200517).

```kotlin
combat.inflicted_in_combat_by(minion: minion) -> a number
```

- `minion`: a minion

As in [Transfusion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102011-transfusion.vtes):

```kotlin
when after_combat if this.ready and combat.involves(this) and combat.inflicted_in_combat_by(this) >= 1
```

## inflicting

The damage the minion's strike is inflicting on its opponent, as it resolves, before prevention (Twisting the Knife: "if this vampire inflicts 3 or more damage").

```kotlin
combat.inflicting(minion: minion) -> a number
```

- `minion`: a minion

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

## involves

The minion is one of the two in the combat.

```kotlin
combat.involves(minion: minion) -> true or false
```

- `minion`: a minion

As in [Daliah](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200308-daliah.vtes) and [Caique](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201792-caique.vtes):

```kotlin
on combat_begins if combat.involves(self) { may { gain_blood(self, 1) } }
```

## mend_blood_of

The blood the combatant burned this round to mend damage or to prevent its destruction (Ossian).

```kotlin
combat.mend_blood_of(minion: minion) -> a number
```

- `minion`: a minion

As in [Ossian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101333-ossian.vtes):

```kotlin
and combat.mend_blood_of(combat.opponent_of(self)) >= 1 {
gain_blood(self, combat.mend_blood_of(combat.opponent_of(self)))
```

## minion_of

The combatant the Methuselah controls (The Diamond Thunderbolt).

```kotlin
combat.minion_of(player: methuselah) -> a minion
```

- `player`: a player

As in [The Diamond Thunderbolt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100543-diamond-thunderbolt-the.vtes) and [Giulia Giovanni Abruzzina](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100832-giulia-giovanni-abruzzina.vtes):

```kotlin
tags out_of_turn, keeps_control
when before_range if combat.round == 1 and combat.minion_of(you).is_vampire
effect { gain_blood(combat.minion_of(you), 1) }
```

## opponent_of

The other minion in the combat.

```kotlin
combat.opponent_of(minion: minion) -> a minion
```

- `minion`: a minion

As in [Harold Tanner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200571-harold-tanner.vtes) and [Uriel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201416-uriel.vtes):

```kotlin
static during combat if combat.involves(self) { open_hand(combat.opponent_of(self).controller) }
```

## pending_combat

A combat begun by an effect in this one waits for it to end (Blissful Agony \[VAL\]): no other combat can be queued (LSJ 19971003), though the combat may still go on (Telepathic Tracking, RTR 20020501).

```kotlin
combat.pending_combat -> true or false
```

As in [Psyche!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101507-psyche.vtes) and [Haven Hunting](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100896-haven-hunting.vtes):

```kotlin
mode [cel] { effect { press() } }
mode [CEL] {
  when combat_would_end
  requires not combat.queued and not combat.pending_combat
  effect { queue_combat() }
}
```

## played_named

How many cards of that name were played in this combat so far, by either combatant (Groaning Corpse: "X is the number of Groaning Corpses already played this combat"); by: only those that minion played this round (The Oath: "a vampire gains blood from a Taste of Vitae").

```kotlin
combat.played_named(name: string, by: minion?) -> a number
```

- `name`: the name of a card, exactly as it is printed
- `by`: a minion, can be left out

As in [Groaning Corpse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100859-groaning-corpse.vtes) and [The Oath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101307-oath-the.vtes):

```kotlin
when before_range
requires X == combat.played_named("Groaning Corpse")
mode [thn] {
  effect { lasting combat { damage_at_strike_resolution(opponent, 1, close_only: true) } }
}
mode [THN] {
  limit 1 per combat per minion
  effect { lasting combat { damage_at_strike_resolution(opponent, 2, close_only: true) } }
}
```

## previous_range

The range of the previous round (Seren Sukardi).

```kotlin
combat.previous_range -> a range
```

As in [Seren Sukardi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201265-seren-sukardi.vtes):

```kotlin
strike "torpor" {
  requires combat.round >= 2 and combat.previous_range == long_range and combat.damage_last_round(self) == 0
    and opponent.is_vampire
  effect { send_to_torpor(vampire(opponent)) }
}
```

## queued

A combat is queued after this one (Psyche! \[CEL\]): no other can be (RTR 20020501), and no "would end" replacement can be played after it (ANK 20191219).

```kotlin
combat.queued -> true or false
```

As in [Psyche!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101507-psyche.vtes) and [Telepathic Tracking](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101950-telepathic-tracking.vtes):

```kotlin
mode [cel] { effect { press() } }
mode [CEL] {
  when combat_would_end
  requires not combat.queued and not combat.pending_combat
  effect { queue_combat() }
}
```

## range

The range of the current round: `close_range` or `long_range`.

```kotlin
combat.range -> a range
```

As in [Backflip](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100123-backflip.vtes) and [Smoke Grenade](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101814-smoke-grenade.vtes):

```kotlin
strike {
  requires combat.range == long_range
  effect {
    dodge()
    grant_optional_press(this, 1)
  }
}
```

## range_set

An effect has set the current round's range (G00127).

```kotlin
combat.range_set -> true or false
```

As in [Shadow Step](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101744-shadow-step.vtes) and [Cailean](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200232-cailean.vtes):

```kotlin
mode [obt] { effect { maneuver() } }
mode [OBT] {
  when before_range
  requires not combat.range_set
  cost { burn_blood(this, 2) }
  effect { either { set_range(close_range) } or { set_range(long_range) } }
}
```

## ready_at_end

The minion was ready as the combat ended, before what follows its end (Yawp Court with Rötschreck: combat ends, then the acting vampire goes to torpor, LSJ 20080821).

```kotlin
combat.ready_at_end(minion: minion) -> true or false
```

- `minion`: a minion

As in [Haven Hunting](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100896-haven-hunting.vtes) and [Flames of Insurrection](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100740-flames-of-insurrection.vtes):

```kotlin
requires this.sect == Anarch
act other undirected { stealth(+1) }
effect { put_in_play(self) }
on combat_ends if not combat.queued and not combat.pending_combat and combat.ready_at_end(combat.acting) and combat.ready_at_end(combat.opponent_of(combat.acting))
    and ((combat.acting.sect == Anarch and combat.acting.controller == you)
      or (combat.opponent_of(combat.acting).sect == Anarch and combat.opponent_of(combat.acting).controller == you)) {
  may {
    let a = combat.acting
    let o = combat.opponent_of(combat.acting)
    burn(self)
    enter_combat(a, o)
  }
}
```

## round

Which round it is, 1 for the first.

```kotlin
combat.round -> a number
```

As in [Lisa Noble](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200839-lisa-noble.vtes) and [Behind You!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100149-behind-you.vtes):

```kotlin
static during combat if combat.involves(self) and combat.round == 1 { strength(self, -1) }
```

## stole_from

This round, the thief stole blood or life from the victim with a strike (The Oath).

```kotlin
combat.stole_from(thief: minion, victim: minion) -> true or false
```

- `thief`: a minion
- `victim`: a minion

As in [The Oath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101307-oath-the.vtes):

```kotlin
when round_ends if combat.stole_from(combat.opponent_of(this), this)
```

## strike_of

The minion's pending (declared) strike this round.

```kotlin
combat.strike_of(minion: minion) -> a strike
```

- `minion`: a minion

As in [Armor of Vitality](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100089-armor-of-vitality.vtes) and [Scattershot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101689-scattershot.vtes):

```kotlin
when damage_prevention if damage.target == this
mode [for] {
  effect { prevent(damage, 3) }
}
mode [FOR] {
  effect {
    if damage.from_strike and damage.weapon_has(#melee) { burn(combat.strike_of(opponent).weapon) }
    prevent(damage, 3)
  }
}
```

## used_discipline

The combatant played a card requiring the Discipline in the action the combat is part of, a cancelled one too (Ossian).

```kotlin
combat.used_discipline(minion: minion, discipline: discipline) -> true or false
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Ossian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101333-ossian.vtes):

```kotlin
and combat.used_discipline(combat.opponent_of(self), [aus]) {
```
