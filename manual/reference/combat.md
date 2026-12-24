---
label: Combat
order: 77
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Combat

Range, strikes, damage and its prevention, presses, and what a minion can't do in combat.

Used most: [damage](#damage), [strength](#strength), [enter_combat](#enter_combat), [grant_optional_press](#grant_optional_press), [grant_optional_maneuver](#grant_optional_maneuver), [prevent](#prevent), [end_combat](#end_combat), [maneuver](#maneuver), [press](#press), [dodge](#dodge).

## Effects

Something happens, once.

### about_to_end

Marks that an effect usable when combat is about to end was used (Hunting the Quarry \[cel\]): no effect that starts a new round as combat would end can follow it (ANK 20191219). `queue_combat` marks it too.

```kotlin
about_to_end()
```

As in [Hunting the Quarry](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102329-hunting-the-quarry.vtes):

```kotlin
about_to_end()
about_to_end()
```

### additional_strike

The minion gets additional strikes this round (Rulebook p. 31). limited: it counts against the one source of additional strikes per round ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Limited effects); a limited one when the limit is used already gives none (a weapon struck with again). weapon: only usable to strike with that weapon (Kpist m/45).

```kotlin
additional_strike(minion: minion, amount: int, limited: bool?, dodge_only: bool?, hand_only: bool?, weapon: card?)
```

- `minion`: a minion
- `amount`: a number
- `limited`: true or false, can be left out
- `dodge_only`: true or false, can be left out
- `hand_only`: true or false, can be left out
- `weapon`: a card, can be left out

As in [Nimble Feet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101288-nimble-feet.vtes) and [Pursuit](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101523-pursuit.vtes):

```kotlin
tags limited
mode [cel] { effect { press() } }
mode [CEL] { effect { additional_strike(this, 1, limited: true) } }
```

### aim

Aim (Target Vitals): if any damage of the minion's strike this round is inflicted on the opposing minion, it takes amount more damage of the same type (RTR 19970630), and it cannot press this round.

```kotlin
aim(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Target Retainer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101941-target-retainer.vtes) and [Target Head](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101939-target-head.vtes):

```kotlin
tags aim, discard_two_combat_to_cancel
limit 1 per round per minion shared aim
when strike_chosen
effect {
  either { aim(this, 1) }
  or {
    choose r: card where r.card_type == Retainer and r.bearer == combat.opponent_of(this) { strike_at_retainer(this, r) }
  }
}
```

### borrow_strike

Play a strike card from hand as part of this strike card (Blood of the Cobra \[QUI\]: "play a non-ranged strike that requires Quietus from your hand"): its mode requiring the Discipline that the minion can play (superior first), its blood cost paid, set aside with the round's strike cards and replaced. Its strike is then used by `use_borrowed_strike`. It can be a cost.

```kotlin
borrow_strike(card: card, minion: minion, discipline: discipline)
```

- `card`: a card
- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Blood of the Cobra](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100205-blood-of-the-cobra.vtes):

```kotlin
mode [qui] { strike { range ranged effect { damage(opponent, 1) } } }
mode [QUI] {
  requires this.can_borrow_strike([qui])
  cost { choose c: card in hand(you) where c.borrowable_strike(this, [qui]) { borrow_strike(c, this, [qui]) } }
  strike { range ranged effect { use_borrowed_strike() } }
}
```

### close_range_next_round

If another round of this combat occurs, it is at close range: the determine range step is skipped (Immortal Grapple \[POT\]).

```kotlin
close_range_next_round()
```

As in [Immortal Grapple](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100959-immortal-grapple.vtes) and [Grasp of the Python](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100850-grasp-of-the-python.vtes):

```kotlin
tags grapple
limit 1 per round per minion
when before_strikes if combat.range == close_range
mode [pot] {
  effect { lasting round { only_hand_strikes() } }
}
mode [POT] {
  effect {
    lasting round { only_hand_strikes() }
    grant_optional_press(this, 1)
    close_range_next_round()
  }
}
```

### damage

Inflict damage (a strike's damage when used in a strike). unpreventable: no prevention step; environmental: not inflicted by a minion (glossary): it can't be dodged and isn't reduced by effects keyed on the opposing minion (Nephandus, PIB 20111017). Outside combat the target may be a retainer (Cryptic Mission). `never_aggravated`: a strike's damage no effect makes aggravated (Psychic Assault).

```kotlin
damage(
    target: minion,
    amount: int,
    aggravated: bool?,
    unpreventable: bool?,
    environmental: bool?,
    only_preventable_by: discipline?,
    or_by: discipline?,
    never_aggravated: bool?)
```

- `target`: a minion
- `amount`: a number
- `aggravated`: true or false, can be left out
- `unpreventable`: true or false, can be left out
- `environmental`: true or false, can be left out
- `only_preventable_by`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `or_by`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `never_aggravated`: true or false, can be left out

As in [Aurora Van Brande, Paladin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200150-aurora-van-brande-paladin.vtes) and [Lazarus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200820-lazarus.vtes):

```kotlin
strike "1R damage" {
  range ranged
  effect { damage(opponent, 1) }
}
```

### damage_retainer

Inflict damage on a retainer: it loses that much life (aggravated damage is normal damage to it, Rulebook glossary) and is burned at 0 life. Resolved at once, with no prevention (Body of Sun).

```kotlin
damage_retainer(retainer: card, amount: int, aggravated: bool?)
```

- `retainer`: a card
- `amount`: a number
- `aggravated`: true or false, can be left out

As in [Bloodstorm of Chorazin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100224-bloodstorm-of-chorazin.vtes) and [Ritual Scalpel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101643-ritual-scalpel.vtes):

```kotlin
requires this.clan == Baali
when blocked_before_resolution if action.blocker == this
  and (action.acting.is_ally or action.acting.is_vampire and action.acting.younger_than(this))
effect {
  lock(this)
  damage(action.acting, 1, unpreventable: true)
  for each r: card where r.bearer == action.acting and r.card_type == Retainer { damage_retainer(r, 1) }
  end_action()
}
```

### dodge

Strike: dodge.

```kotlin
dodge()
```

As in [Dodge](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100567-dodge.vtes) and [Bronwen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200220-bronwen.vtes):

```kotlin
replace until combat_ends
strike { effect { dodge() } }
```

### end_combat

Combat ends. In a strike it is a combat-ends strike: it resolves before all others and at any range (Rulebook p. 33). abort: pending strikes are dropped (Rötschreck). `after_resolution`: combat ends right after this strike's resolution instead; the strike is not a combat-ends strike, its damage is prevented and mended as normal, and a dodge does not stop combat from ending (Anesthetic Touch, LSJ 20011210). replaceable: an abort that a "combat would end" effect may still replace, or a queued combat follow (Rötschreck, RTR 20020501). `unless_dodged`: with `after_resolution`, a dodged strike does not end combat (Autonomic Mastery \[DOM\]).

```kotlin
end_combat(abort: bool?, after_resolution: bool?, replaceable: bool?, unless_dodged: bool?)
```

- `abort`: true or false, can be left out
- `after_resolution`: true or false, can be left out
- `replaceable`: true or false, can be left out
- `unless_dodged`: true or false, can be left out

As in [Spiritual Intervention](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101852-spiritual-intervention.vtes) and [Staredown](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101859-staredown.vtes):

```kotlin
mode [nec] { strike { effect { dodge() } } }
mode [NEC] { strike { effect { end_combat() } } }
```

### enter_combat

The minion enters combat with the other. acting: that minion is considered the acting minion during that combat (Deep Song \[ANI\]).

```kotlin
enter_combat(minion: minion, other: minion, acting: minion?)
```

- `minion`: a minion
- `other`: a minion
- `acting`: a minion, can be left out

As in [Muse of Flame](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101257-muse-of-flame.vtes) and [Glycon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200526-glycon.vtes):

```kotlin
act other directed at p: methuselah where p == you.prey { stealth(+2) }
effect {
  let m = random_monster(you.prey)
  enter_combat(this, m)
}
```

### forced_press

The minion gets 1 press that it must use, only to continue combat, in the first round (Talbot's Chainsaw).

```kotlin
forced_press(minion: minion)
```

- `minion`: a minion

As in [Adrino Manauara](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201664-adrino-manauara.vtes) and [Talbot's Chainsaw](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101931-talbot-s-chainsaw.vtes):

```kotlin
on combat_begins if combat.involves(self) { forced_press(self) }
```

### grant_optional_maneuver

The minion gets optional maneuvers for the current or resulting combat. `next_round`: only during the next round, if there is one (Circle). `long_only`: only usable to get to long range (Repulsion \[pre\]); `close_only`: only usable to get to close range, this round (Angel's Gift).

```kotlin
grant_optional_maneuver(minion: minion, count: int, next_round: bool?, this_round: bool?, long_only: bool?, close_only: bool?)
```

- `minion`: a minion
- `count`: a number
- `next_round`: true or false, can be left out
- `this_round`: true or false, can be left out
- `long_only`: true or false, can be left out
- `close_only`: true or false, can be left out

As in [Nehsi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201045-nehsi.vtes) and [Tammy Walenski](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201338-tammy-walenski.vtes):

```kotlin
on combat_begins if combat.involves(self) { grant_optional_maneuver(self, 1) }
```

### grant_optional_press

The minion gets optional presses for the current combat. `continue_only`: only usable to continue combat (Mighty Grapple \[POT\]).

```kotlin
grant_optional_press(minion: minion, count: int, continue_only: bool?, end_only: bool?)
```

- `minion`: a minion
- `count`: a number
- `continue_only`: true or false, can be left out
- `end_only`: true or false, can be left out

As in [Aidan Lyle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200025-aidan-lyle.vtes) and [Julian Sanders](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200735-julian-sanders.vtes):

```kotlin
on combat_begins if combat.involves(self) { grant_optional_press(self, 1) }
```

### hand_strike

Strike: a hand strike, damage equal to the minion's strength, at close range (Rulebook p. 33). bonus: at +X damage. `unpreventable_by`: its damage can't be prevented by cards requiring that discipline (Bollix \[tha\]: Fortitude). aggravated: its damage is aggravated (Donnybrook \[pro\]).

```kotlin
hand_strike(bonus: int?, unpreventable_by: discipline?, aggravated: bool?)
```

- `bonus`: a number, can be left out
- `unpreventable_by`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `aggravated`: true or false, can be left out

As in [The Khabar: Honor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101044-khabar-honor-the.vtes) and [Channeling the Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100328-channeling-the-beast.vtes):

```kotlin
strike {
  requires opponent.contract_for(this)
  effect { hand_strike(bonus: 3) }
}
```

### mandatory_press

The minion gets 1 press it must use to continue combat this round, if combat would not go on otherwise (Conquer the Beast \[ani\]).

```kotlin
mandatory_press(minion: minion)
```

- `minion`: a minion

As in [Save Face](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101684-save-face.vtes) and [Lorrie Dunsirn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200859-lorrie-dunsirn.vtes):

```kotlin
when press
tags bystander, from_torpor
requires this.is_vampire and not this.locked and not combat.involves(this)
limit 1 per combat per name
target v: vampire where combat.involves(v) and v.ready and combat.opponent_of(v).ready and v.clan == this.clan
  and v.younger_than(this)
effect {
  mandatory_press(v)
  on combat_ends if v.ready { gain_blood(v, 1) }
}
```

### maneuver

A maneuver. `close_only`: only usable to get to close range (Dance with the Devil); `long_only`: only to long range (Amria).

```kotlin
maneuver(close_only: bool?, long_only: bool?)
```

- `close_only`: true or false, can be left out
- `long_only`: true or false, can be left out

As in [Fake Out](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100693-fake-out.vtes) and [Form of the Ghost](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100772-form-of-the-ghost.vtes):

```kotlin
replace until combat_ends
effect { maneuver() }
```

### mend_for

Blood burned elsewhere mends that much of the damage at the mend step (Brother's Blood: "burn his own blood to heal or prevent destruction from damage taken by a member of this circle"): the damage is still inflicted, and the victim's own blood is used only for the rest.

```kotlin
mend_for(damage: damage, amount: int)
```

- `damage`: damage
- `amount`: a number

As in [Brother's Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100257-brother-s-blood.vtes):

```kotlin
mend_for(damage, n)
mend_for(damage, n)
```

### mirror

The minion may play the combat card, in an ash heap, as if from its controller's hand, for the rest of the current combat step: not replaced, back to the ash heap after; it meets a card's Discipline requirement with the basic level of one Discipline it lacks (Reality Mirror). Other requirements stand (LSJ 20020426). own: from the minion's controller's own ash heap, with its requirements as they are, and removed from the game when it would be burned (Spiritual Guidance).

```kotlin
mirror(card: card, minion: minion, own: bool?)
```

- `card`: a card
- `minion`: a minion
- `own`: true or false, can be left out

As in [Spiritual Guidance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101851-spiritual-guidance.vtes) and [Reality Mirror](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101561-reality-mirror.vtes):

```kotlin
limit 1 per combat per minion
when combat
target c: card in ash_heap(you) where c.card_type == Combat
effect { mirror(c, this, own: true) }
```

### new_round

Instead of ending, combat goes on with a new round (Telepathic Tracking \[AUS\]; only in `combat_would_end`).

```kotlin
new_round()
```

As in [Telepathic Tracking](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101950-telepathic-tracking.vtes) and [Relentless Reaper](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101595-relentless-reaper.vtes):

```kotlin
mode [aus] {
  effect {
    press(continue_only: true)
    grant_optional_maneuver(this, 1)
  }
}
mode [AUS] {
  when combat_would_end
  requires not combat.queued
  effect { new_round() }
}
```

### no_fortitude_prevention

This round's damage to the minion cannot be prevented by cards requiring Fortitude (Soul Burn); equipment: nor by equipment (Personal Scourge).

```kotlin
no_fortitude_prevention(minion: minion, equipment: bool?)
```

- `minion`: a minion
- `equipment`: true or false, can be left out

As in [Soul Burn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101829-soul-burn.vtes) and [Personal Scourge](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101395-personal-scourge.vtes):

```kotlin
no_fortitude_prevention(opponent)
no_fortitude_prevention(opponent)
```

### not_burned

The ally that would be burned in combat is not burned, with 1 life if it has none (Left for Dead).

```kotlin
not_burned()
```

As in [Left for Dead](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101084-left-for-dead.vtes) and [Charigger, The Axe](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100331-charigger-the-axe.vtes):

```kotlin
tags out_of_turn
when would_burn if vampire.is_ally and vampire.in_combat
effect {
  let a = vampire
  not_burned()
  end_combat(abort: true)
  put_on(self, a)
  lock(a)
}
static { does_not_unlock(bearer) }
on combat_begins if combat.involves(bearer) { burn(bearer) }
on unlock_phase(bearer.controller) { burn(self) }
```

### persist_until_combat_ends

Undead Persistence \[for\]: the vampire, about to go to torpor, doesn't until combat ends; it stays wounded (aggravated damage can burn it, Rulebook p. 32); combat ends after three rounds in a row with no card played; it goes to torpor once combat is over, if still ready.

```kotlin
persist_until_combat_ends(vampire: minion)
```

- `vampire`: a minion

As in [Undead Persistence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102060-undead-persistence.vtes) and [Undying Tenacity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102068-undying-tenacity.vtes):

```kotlin
mode [for] {
  when torpor_replacement if vampire == this
  effect {
    grant_optional_press(this, 1)
    persist_until_combat_ends(this)
  }
}
mode [FOR] {
  when damage_prevention if damage.target == this
  effect { prevent(damage, 2) }
}
```

### press

A press. `continue_only`: only usable to continue combat; `end_only`: only usable to end combat, against the opposing minion's press to continue (Open Grate). minion: the combatant who gets it, when the card giving it is not that minion's (Police Department, a location: "give a press to a minion you control").

```kotlin
press(continue_only: bool?, end_only: bool?, minion: minion?)
```

- `continue_only`: true or false, can be left out
- `end_only`: true or false, can be left out
- `minion`: a minion, can be left out

As in [Open Grate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101323-open-grate.vtes) and [Dead-End Alley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100504-dead-end-alley.vtes):

```kotlin
effect { press(end_only: true) }
```

### prevent

Prevent damage of a pending damage event.

```kotlin
prevent(damage: damage, amount: int)
```

- `damage`: damage
- `amount`: a number

As in [Omaya](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201079-omaya.vtes) and [Flak Jacket](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100739-flak-jacket.vtes):

```kotlin
ability "prevent" {
  when damage_prevention if damage.target == self
  limit 1 per combat
  effect { prevent(damage, 1) }
}
```

### prevent_only_by_equipment

This round, the minion's damage can be prevented only by equipment (Strike at the True Flesh: "non-aggravated damage from this weapon's strikes cannot be prevented except by equipment").

```kotlin
prevent_only_by_equipment(minion: minion)
```

- `minion`: a minion

As in [Strike at the True Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101885-strike-at-the-true-flesh.vtes):

```kotlin
when after_strikes if combat.strike_of(this).weapon.has_tag(#melee)
mode [qui] {
  effect { prevent_only_by_equipment(opponent) }
}
mode [QUI] {
  effect {
    let w = combat.strike_of(this).weapon
    prevent_only_by_equipment(opponent)
    lasting round { weapon_damage(w, +1) }
  }
}
```

### prevent_torpor

Minor Boon: the vampire, about to go to torpor, doesn't, and stays ready (wounded); combat still ends (RTR 19950509-2: played as the combat ends). Only in the `torpor_replacement` window.

```kotlin
prevent_torpor(vampire: minion)
```

- `vampire`: a minion

As in [Minor Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101219-minor-boon.vtes) and [Lorenzo Detuono](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200858-lorenzo-detuono.vtes):

```kotlin
tags out_of_turn, boon
when torpor_replacement if vampire.controller != you
effect {
  put_on(self, vampire)
  prevent_torpor(vampire)
}
static { cannot_bleed(bearer, you) }
on action_resolved if action.kind == rescue and action.acting == bearer and action.successful and action.target == you {
  burn(self)
}
```

### queue_combat

Queue a combat with the opposing minion, after this one ends (Psyche! \[CEL\]; only in `combat_would_end`). It is a new combat of the same action; the effects that end combat and then do something after it are lost, unlocks excepted (LSJ 19980109, RTR 20020501).

```kotlin
queue_combat()
```

As in [Psyche!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101507-psyche.vtes) and [Akram](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200033-akram.vtes):

```kotlin
mode [cel] { effect { press() } }
mode [CEL] {
  when combat_would_end
  requires not combat.queued and not combat.pending_combat
  effect { queue_combat() }
}
```

### rearrange

Move blood, equipment and retainers between two minions, the controller choosing each; a card only where it may be held, excess blood to the bank (Heidelberg Castle).

```kotlin
rearrange(a: minion, b: minion)
```

- `a`: a minion
- `b`: a minion

As in [Rave](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101549-rave.vtes) and [Heidelberg Castle, Germany](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100908-heidelberg-castle-germany.vtes):

```kotlin
act other undirected { stealth(+1) }
effect {
  for each b: vampire where b.ready and b.controller == you and b != this { rearrange(this, b) }
}
```

### rechoose_strike

The minion's strike is cancelled and it chooses a new one (Primal Instincts \[AUS\]); a strike card played for it stays played.

```kotlin
rechoose_strike(minion: minion)
```

- `minion`: a minion

As in [Primal Instincts](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101485-primal-instincts.vtes):

```kotlin
mode [aus] { strike { effect { dodge() } } }
mode [AUS] {
  when after_strikes if combat.acting == this
  effect { rechoose_strike(this) }
}
```

### round_press

"This round has a press, only usable to continue combat" (Frenzy): a press to continue made by no minion, applied before any other press (G00101, ANK 20200525-1); either combatant may press to end combat against it, and no other press to continue can be used while it stands.

```kotlin
round_press()
```

As in [Frenzy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100791-frenzy.vtes) and [Trap](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102012-trap.vtes):

```kotlin
tags out_of_turn, frenzy
when before_range
target v: vampire where combat.involves(v)
effect {
  lasting round {
    cannot_use_equipment(v)
    cannot_end_by_press(v)
  }
  round_press()
}
```

### set_next_range

Set the range of the next round of the current combat, if one comes (Target Head: "you may set the range for the next round").

```kotlin
set_next_range(range: range)
```

- `range`: a range of combat, one of `close_range`, `long_range`

As in [Target Head](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101939-target-head.vtes) and [Ananasi Vampirephile](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100051-ananasi-vampirephile.vtes):

```kotlin
may { either { set_next_range(close_range) } or { set_next_range(long_range) } }
```

### set_range

Set the range of the current round (G00127): the determine range step is skipped. The first effect to set a round's range wins, and once it is set no other effect can be used to reset it (a card or ability whose use would set it is unusable), though other pre-range effects still can (RTR 19970630, ANK 20180720, PIB 20120214). Order: [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Setting the range.

```kotlin
set_range(range: range)
```

- `range`: a range of combat, one of `close_range`, `long_range`

As in [Asanbonsam Ghoul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100103-asanbonsam-ghoul.vtes) and [Neebi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101269-neebi.vtes):

```kotlin
static during during_action if action.directed { intercept(self, +1) }
on blocked if blocker == self and action.directed { set_range(close_range) }
```

### strike_at_retainer

The minion's strike this round targets that retainer of the opposing minion instead of the minion (Target Retainer).

```kotlin
strike_at_retainer(minion: minion, retainer: card)
```

- `minion`: a minion
- `retainer`: a card

As in [Target Retainer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101941-target-retainer.vtes):

```kotlin
tags aim, discard_two_combat_to_cancel
limit 1 per round per minion shared aim
when strike_chosen
effect {
  either { aim(this, 1) }
  or {
    choose r: card where r.card_type == Retainer and r.bearer == combat.opponent_of(this) { strike_at_retainer(this, r) }
  }
}
```

### swap_combatant

The second minion becomes the combatant in place of the first, and combat continues (Ohoyo Hopoksia, Free Fight).

```kotlin
swap_combatant(old: minion, new: minion)
```

- `old`: a minion
- `new`: a minion

As in [Ohoyo Hopoksia (Bastet)](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101317-ohoyo-hopoksia-bastet.vtes) and [Free Fight](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100789-free-fight.vtes):

```kotlin
tags unique
on combat_begins if combat.involves(self) { grant_optional_maneuver(self, 1) }
on combat_begins if self.ready and not self.locked and combat.acting.controller != you
    and combat.opponent_of(combat.acting).controller == you and combat.opponent_of(combat.acting) != self {
  may {
    lock(self)
    swap_combatant(combat.opponent_of(combat.acting), self)
  }
}
on unlock_phase(you) if self.counters < 3 { gain_blood(self, 1) }
```

### swap_strike_order

In this round's choose-strike step the opposing minion chooses first (Rapid Thought \[CEL\]).

```kotlin
swap_strike_order()
```

As in [Rapid Thought](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101544-rapid-thought.vtes):

```kotlin
mode [cel] {
  effect {
    either { maneuver() }
    or { press() }
  }
}
mode [CEL] {
  when before_strikes if combat.acting == this
  effect { swap_strike_order() }
}
```

### torpor_at_mend

Ashes to Ashes \[thn\]: the vampire goes to torpor at this round's mend step, as a wounded vampire does, so the `torpor_replacement` window opens first (Decapitate \[POT\], Amaranth, Undead Persistence: LSJ 20011214-4, LSJ 20021122), and combat ends with it. Only in combat.

```kotlin
torpor_at_mend(vampire: minion)
```

- `vampire`: a minion

As in [Ashes to Ashes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100105-ashes-to-ashes.vtes):

```kotlin
torpor_at_mend(this)
torpor_at_mend(this)
```

### treat_as_normal

Up to the amount of the damage's aggravated damage is treated as normal (Merrill Molitor).

```kotlin
treat_as_normal(damage: damage, amount: int)
```

- `damage`: damage
- `amount`: a number

As in [Merrill Molitor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200979-merrill-molitor.vtes) and [Adaptability](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100021-adaptability.vtes):

```kotlin
ability "treat as normal" {
  when damage_prevention if damage.target == self and damage.aggravated >= 1
  limit 1 per combat
  effect { treat_as_normal(damage, 1) }
}
```

### use_borrowed_strike

In a strike: resolve the strike of the card played by `borrow_strike` as if it were ranged; a hand or melee weapon portion stays close range only (RTR 20010711).

```kotlin
use_borrowed_strike()
```

As in [Blood of the Cobra](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100205-blood-of-the-cobra.vtes):

```kotlin
mode [qui] { strike { range ranged effect { damage(opponent, 1) } } }
mode [QUI] {
  requires this.can_borrow_strike([qui])
  cost { choose c: card in hand(you) where c.borrowable_strike(this, [qui]) { borrow_strike(c, this, [qui]) } }
  strike { range ranged effect { use_borrowed_strike() } }
}
```

### weapon_strike

Strike: use a weapon strike of a weapon the minion has (melee: a melee weapon, not a gun), at +X damage (Decapitate); ranged: a ranged weapon's ranged strike, the gun it maneuvered with if it did (Projectile).

```kotlin
weapon_strike(bonus: int?, melee: bool?, ranged: bool?)
```

- `bonus`: a number, can be left out
- `melee`: true or false, can be left out
- `ranged`: true or false, can be left out

As in [Channeling the Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100328-channeling-the-beast.vtes) and [Lucky Blow](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101131-lucky-blow.vtes):

```kotlin
strike { effect { either { hand_strike(bonus: 1) } or { weapon_strike(bonus: 1, melee: true) } } }
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### additional_strike_each_round

Each round the minion gets additional strikes, with no choice (Abomination, High Top: G00134, the additional strike is mandatory); limited as `optional_additional_strike`.

```kotlin
additional_strike_each_round(minion: minion, amount: int, limited: bool?)
```

- `minion`: a minion
- `amount`: a number
- `limited`: true or false, can be left out

As in [Battle Frenzy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100141-battle-frenzy.vtes) and [Renegade Garou](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101602-renegade-garou.vtes):

```kotlin
tags out_of_turn, frenzy
when before_range
target o: vampire where combat.involves(o) and o.clan == Osebo
effect {
  lasting combat { additional_strike_each_round(o, 1, limited: false) }
  lasting combat { press_step_burn(o, 1) }
}
```

### aggravated_as_normal

The minion treats aggravated damage as normal damage (Skin of Night, in a lasting round).

```kotlin
aggravated_as_normal(minion: minion)
```

- `minion`: a minion

As in [Gotsdam, The Tired Warrior](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200530-gotsdam-the-tired-warrior.vtes) and [Skin of Night](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101790-skin-of-night.vtes):

```kotlin
strike "combat ends" {
  cost { burn_blood(self, 1) }
  effect { end_combat() }
}
static during combat if combat.involves(self) { aggravated_as_normal(self) }
static { immune_to_tag(self, #frenzy) }
```

### aggravated_combat_damage

All damage inflicted on vampires in the combat is aggravated, environmental and retainer damage too (Dawn Operation, PIB 20150603-1); not damage after combat (LSJ 20020314). minion: only the damage inflicted on that vampire by the opposing minion, environmental damage aside (Selena: "damage inflicted on Selena by a werewolf"; Tunnel Runner's stealing damage is environmental, RTR 19970630).

```kotlin
aggravated_combat_damage(minion: minion?)
```

- `minion`: a minion, can be left out

As in [Selena](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201261-selena.vtes) and [Domain of Evernight](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100571-domain-of-evernight.vtes):

```kotlin
tags black_hand
static during combat if combat.involves(self) and combat.opponent_of(self).of_kind("werewolf") { aggravated_combat_damage(self) }
```

### aggravated_hand_strikes

Damage from the minion's hand strikes is aggravated (Claws of the Dead).

```kotlin
aggravated_hand_strikes(minion: minion)
```

- `minion`: a minion

As in [Basilia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200174-basilia.vtes) and [Nizzam al-Latif](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201062-nizzam-al-latif.vtes):

```kotlin
static { aggravated_hand_strikes(self) }
```

### aggravated_melee_strikes

Damage from the minion's melee weapon strikes is aggravated (Blood Agony).

```kotlin
aggravated_melee_strikes(minion: minion)
```

- `minion`: a minion

As in [Petra](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201116-petra.vtes) and [Blood Agony](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100192-blood-agony.vtes):

```kotlin
static during combat if combat.involves(self) and combat.opponent_of(self).clan == Baali {
  aggravated_hand_strikes(self)
  aggravated_melee_strikes(self)
}
static { press_to_continue_cost(self, 1) }
```

### burn_after_strike

The weapon is burned after the resolution of a strike made with it (Dragon's Breath Rounds, in a lasting combat); not if combat ends before the strike resolves (LSJ 19981006).

```kotlin
burn_after_strike(weapon: card)
```

- `weapon`: a card

As in [Dragon's Breath Rounds](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100580-dragon-s-breath-rounds.vtes) and [Molotov Cocktail](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101235-molotov-cocktail.vtes):

```kotlin
tags ammo
limit 1 per combat per minion shared ammo
requires combat.strike_of(this).weapon.has_tag(#gun) and not combat.strike_of(this).weapon.has_tag(#no_ammo)
effect {
  let w = combat.strike_of(this).weapon
  lasting combat {
    weapon_damage(w, 2, aggravated: true)
    burn_after_strike(w)
  }
}
```

### burn_instead_of_torpor

If the vampire would go to torpor in combat, it is burned instead (Ahriman's Demesne \[OBT\], Hector Trelane).

```kotlin
burn_instead_of_torpor(minion: minion)
```

- `minion`: a minion

As in [Hector Trelane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200582-hector-trelane.vtes) and [Ahriman's Demesne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100027-ahriman-s-demesne.vtes):

```kotlin
static { first_round_strikes(self) }
static during combat if combat.involves(self) { burn_instead_of_torpor(self) }
on burned_in_combat if minion == self { gain_pool(combat.opponent_of(self).controller, 4) }
```

### burned_over_combat_damage

The minion is burned, without going to torpor, once it has taken more than that much damage in one combat (Franciscus), counted after prevention as each damage resolution's mend step comes. Only in `static`.

```kotlin
burned_over_combat_damage(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Franciscus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200477-franciscus.vtes):

```kotlin
static { burned_over_combat_damage(self, 3) }
```

### cancel_maneuvers

Once each round, the minion's controller may cancel a maneuver used by the minion opposing it in combat (Rigor Mortis \[THN\]).

```kotlin
cancel_maneuvers(minion: minion)
```

- `minion`: a minion

As in [Rigor Mortis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101636-rigor-mortis.vtes):

```kotlin
lasting combat { cancel_maneuvers(this) }
```

### cannot_dodge

The minion cannot use a dodge (Skin Trap).

```kotlin
cannot_dodge(minion: minion)
```

- `minion`: a minion

As in [Gabi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200487-gabi.vtes) and [Sanguine Entrapment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101679-sanguine-entrapment.vtes):

```kotlin
static { circle(self, "Budapest"); sterile(self) }
static during combat if combat.involves(self) and combat.round == 1 { cannot_dodge(combat.opponent_of(self)) }
```

### cannot_end_by_press

The minion cannot use presses to end combat (Frenzy, Drawing Out the Beast).

```kotlin
cannot_end_by_press(minion: minion)
```

- `minion`: a minion

As in [Mowgli](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201015-mowgli.vtes) and [Pedro Cortez](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201108-pedro-cortez.vtes):

```kotlin
static { cannot_maneuver_to_long(self) }
static { cannot_end_by_press(self) }
```

### cannot_enter_combat

The minion cannot enter or be involved in combat (Heaven's Gate): no effect starts one with it, and cards that would (Psyche!, Telepathic Tracking) are not played (ANK 20220429).

```kotlin
cannot_enter_combat(minion: minion)
```

- `minion`: a minion

As in [Heaven's Gate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100907-heaven-s-gate.vtes):

```kotlin
lasting turn { cannot_enter_combat(a) }
lasting turn { cannot_enter_combat(a) }
```

### cannot_enter_combat_with

The minion cannot enter combat with the other one (The Oath: "cannot block or enter combat with this vampire"): no effect starts one between them. Only in `static`.

```kotlin
cannot_enter_combat_with(minion: minion, other: minion)
```

- `minion`: a minion
- `other`: a minion

As in [The Oath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101307-oath-the.vtes):

```kotlin
cannot_enter_combat_with(t, bearer)
```

### cannot_have_ranged_weapons

The minion cannot have a weapon with a ranged strike (LSJ 20060825), but the one named (Anachronism: "except the Ivory Bow"). Only in `static`.

```kotlin
cannot_have_ranged_weapons(minion: minion, except: string?)
```

- `minion`: a minion
- `except`: the name of a card, exactly as it is printed, can be left out

As in [Anachronism](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100050-anachronism.vtes) and [Gargoyle Slave](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100808-gargoyle-slave.vtes):

```kotlin
target v: vampire where v.capacity > 6
effect {
  put_on(self, v)
  for each w: card where w.bearer == v and w.card_type == Equipment and not v.may_hold(w) { burn(w) }
}
static { cannot_have_ranged_weapons(bearer, except: "Ivory Bow") }
```

### cannot_maneuver_to_close

The minion cannot use maneuvers to maneuver to close range (Terror Frenzy \[ani\]).

```kotlin
cannot_maneuver_to_close(minion: minion)
```

- `minion`: a minion

As in [Olid Loa](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101319-olid-loa.vtes) and [Ysador the Foul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201491-ysador-the-foul.vtes):

```kotlin
when before_range
effect {
  lasting combat {
    retainers_lose_abilities(opponent)
    cannot_maneuver_to_close(opponent)
    cannot_press_to_continue(opponent)
  }
}
```

### cannot_maneuver_to_long

The minion cannot use maneuvers to maneuver to long range (Drawing Out the Beast).

```kotlin
cannot_maneuver_to_long(minion: minion)
```

- `minion`: a minion

As in [Mowgli](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201015-mowgli.vtes) and [Pedro Cortez](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201108-pedro-cortez.vtes):

```kotlin
static { cannot_maneuver_to_long(self) }
static { cannot_end_by_press(self) }
```

### cannot_play_strike_cards

The minion cannot play strike cards (a card whose effect is a strike, its maneuver included); a weapon's strike is still usable (Thoughts Betrayed \[DOM\], ANK 20210928-2).

```kotlin
cannot_play_strike_cards(minion: minion)
```

- `minion`: a minion

As in [Thoughts Betrayed](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101976-thoughts-betrayed.vtes) and [Coordinate Attacks](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100423-coordinate-attacks.vtes):

```kotlin
when before_range if combat.round == 1
mode [dom] {
  effect { lasting first_round { damage_at_strike_resolution(opponent, 1) } }
}
mode [DOM] {
  tags restricts_strikes
  effect { lasting combat { cannot_play_strike_cards(opponent) } }
}
```

### cannot_press

The minion cannot press (Shoulder Drop: "the opposing minion cannot press this round").

```kotlin
cannot_press(minion: minion)
```

- `minion`: a minion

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

### cannot_press_to_continue

The minion cannot use presses to continue combat (Terror Frenzy \[ani\]).

```kotlin
cannot_press_to_continue(minion: minion)
```

- `minion`: a minion

As in [Mukhtar Bey](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201021-mukhtar-bey.vtes) and [Olid Loa](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101319-olid-loa.vtes):

```kotlin
static { cannot_press_to_continue(self) }
on unlock_phase(you) if gehenna_events() >= 5 { burn(self) }
```

### cannot_strike

The minion cannot strike: no strike, not the maneuver or press that comes with one (G00093), though it may still gain additional strikes (One With the Land \[PRO\]).

```kotlin
cannot_strike(minion: minion)
```

- `minion`: a minion

As in [Bloodform](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100219-bloodform.vtes) and [Lapse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101072-lapse.vtes):

```kotlin
mode [vic] { strike { requires opponent.is_ally effect { end_combat() } } }
mode [VIC] {
  when before_range
  effect {
    lasting round {
      immune_to_normal_damage(this)
      cannot_strike(this)
    }
    grant_optional_press(this, 1, end_only: true)
  }
}
```

### cannot_use_combat_ends

The minion cannot choose a strike: combat ends (Dr. John Dee: "Ventrue in combat with John cannot strike: combat ends").

```kotlin
cannot_use_combat_ends(minion: minion)
```

- `minion`: a minion

As in [Dog Pack](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100568-dog-pack.vtes) and [Pedro Cortez](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201108-pedro-cortez.vtes):

```kotlin
static during combat if combat.involves(bearer) { cannot_use_combat_ends(combat.opponent_of(bearer)) }
```

### cannot_use_melee_weapons

The minion cannot use melee weapons: their strikes are not offered (Erosion).

```kotlin
cannot_use_melee_weapons(minion: minion)
```

- `minion`: a minion

As in [Erosion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100658-erosion.vtes):

```kotlin
cannot_use_melee_weapons(bearer)
```

### cannot_use_ranged_strikes

The minion cannot use ranged strikes: they are not offered (Shadowed Eyes).

```kotlin
cannot_use_ranged_strikes(minion: minion)
```

- `minion`: a minion

As in [Shadowed Eyes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101747-shadowed-eyes.vtes):

```kotlin
cannot_use_ranged_strikes(bearer)
```

### cannot_use_weapons

The minion cannot use weapons: their strikes, maneuvers and presses are not offered (Count Germaine's opponents).

```kotlin
cannot_use_weapons(minion: minion)
```

- `minion`: a minion

As in [Count Germaine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200292-count-germaine.vtes) and [Peacemaker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101381-peacemaker.vtes):

```kotlin
static during combat if combat.involves(self) { cannot_use_weapons(combat.opponent_of(self)) }
ability "enter combat" {
  act other directed
  requires this == self
  target t: vampire where t.ready and t.controller != you and t.clan == Toreador
  effect { enter_combat(self, t) }
}
```

### close_range_each_round

Each round of the minion's combats is at close range, the determine range step skipped (Storm Sewers); the first effect to set the range wins (PIB 20120214).

```kotlin
close_range_each_round(minion: minion)
```

- `minion`: a minion

As in [Gang Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100802-gang-tactics.vtes) and [Storm Sewers](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101878-storm-sewers.vtes):

```kotlin
when action_announced if action.acting == this
effect { lasting action { close_range_each_round(this) } }
```

### coin_dodge

For each strike made against the minion a coin is flipped: tails, the strike has no effect on it (as a dodge would); once heads comes up, no more (Gemini's Mirror \[OBF\], LSJ 20031118).

```kotlin
coin_dodge(minion: minion)
```

- `minion`: a minion

As in [Gemini's Mirror](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100814-gemini-s-mirror.vtes):

```kotlin
mode [obf] {
  strike {
    effect { dodge() }
    ability "optional maneuver" { when maneuver effect { maneuver() } }
  }
}
mode [OBF] {
  when before_range
  limit 1 per combat per minion
  effect { lasting combat { coin_dodge(this) } }
}
```

### combat_acting_swapped

While the minion is in combat, the opposing minion is considered the acting minion (Nar-Sheptha): it chooses first and is side 0 for the order of the steps. Only in `static`.

```kotlin
combat_acting_swapped(minion: minion)
```

- `minion`: a minion

As in [Nar-Sheptha](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101264-nar-sheptha.vtes):

```kotlin
tags unique
static if bearer.in_combat {
  hand_size(you, +2)
  combat_acting_swapped(bearer)
}
```

### damage_at_strike_resolution

The minion takes that much more damage, environmental, at the normal (not first strike) strike resolution of the round, even against a dodge; none if combat ends first or a combatant went to torpor from a first strike (Thoughts Betrayed \[dom\], RTR 19970630, RTR 19941109). `close_only`: only in a round at close range (Blissful Agony \[val\], Stone Dog). `or_burn_weapon`: the controller of the card giving it may burn a weapon the minion has instead (Duma Rafiki).

```kotlin
damage_at_strike_resolution(minion: minion, amount: int, close_only: bool?, or_burn_weapon: bool?)
```

- `minion`: a minion
- `amount`: a number
- `close_only`: true or false, can be left out
- `or_burn_weapon`: true or false, can be left out

As in [Razor Bat](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101556-razor-bat.vtes) and [Elephant Guardian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100626-elephant-guardian.vtes):

```kotlin
requires this.clan == Gargoyle
static { intercept(bearer, +1) }
static during combat if combat.involves(bearer) { damage_at_strike_resolution(combat.opponent_of(bearer), 1) }
```

### damage_before_range

Both combatants take that much unpreventable environmental damage before range is determined each round of the combat, the round it is made in too (Weather Control); increasing: 1 more each round after the first (\[THA\]). Resolved at once, mend and torpor (RTR 19970630: environmental). opposing: a static of a minion, only the minion in combat with it takes the damage, preventable (Petaniqua); `after_first`: from the second round.

```kotlin
damage_before_range(amount: int, increasing: bool?, opposing: minion?, after_first: bool?)
```

- `amount`: a number
- `increasing`: true or false, can be left out
- `opposing`: a minion, can be left out
- `after_first`: true or false, can be left out

As in [Petaniqua](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201112-petaniqua.vtes) and [Weather Control](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102164-weather-control.vtes):

```kotlin
tags infernal, red_list
static { bleed(self, +1); kind_cost(self, "ally", -1); kind_cost(self, "retainer", -1) }
static { damage_before_range(2, opposing: self, after_first: true) }
```

### damage_cap

Damage from any one effect to the minion above the amount is ignored (Remnant of the Endless Storm: "if any effect does more than 2 damage ... ignore the excess"). Only in `static`.

```kotlin
damage_cap(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Remnant of the Endless Storm](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101600-remnant-of-the-endless-storm.vtes):

```kotlin
tags unique
requires this.title == magaji
static { strength(self, self.blood) }
static { damage_cap(self, 2) }
on unlock_phase(you) if self.blood <= 4 { gain_blood(self, 1) }
ability "enter combat" {
  act other directed
  requires this == self
  target t: minion where t.ready and t != self
  effect { enter_combat(self, t) }
}
```

### damage_on_strike

The minion takes that much unpreventable damage when it strikes in combat (Putrefaction \[THN\]), at the strike's resolution.

```kotlin
damage_on_strike(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Putrefaction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101525-putrefaction.vtes):

```kotlin
damage_on_strike(bearer, 1)
```

### damage_once_each_round

Once a damage is inflicted on the minion in a round, any more that round is prevented (Flesh of Marble, in a lasting combat). aggravated: aggravated damage too (\[PRO\]), the vampire keeping a normal point rather than an aggravated one; else aggravated damage is never prevented this way.

```kotlin
damage_once_each_round(minion: minion, aggravated: bool?)
```

- `minion`: a minion
- `aggravated`: true or false, can be left out

As in [Flesh of Marble](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100749-flesh-of-marble.vtes):

```kotlin
when before_range
mode [pro] {
  effect { lasting combat { damage_once_each_round(this) } }
}
mode [PRO] {
  effect { lasting combat { damage_once_each_round(this, aggravated: true) } }
}
```

### damage_reduction

Each strike or damaging effect made by the opposing minion against the minion in combat inflicts that much less damage: once per strike, unpreventable damage included, environmental damage not (Nephandus; [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Damage pipeline and provenance).

```kotlin
damage_reduction(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Walks-With-Might](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102141-walks-with-might.vtes) and [Aiyana, The Wolfcatcher](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200032-aiyana-the-wolfcatcher.vtes):

```kotlin
tags unique
static during during_action if action.acting.clan == Follower_of_Set { intercept(self, +1) }
static { master_cost(you, 1) }
static { damage_reduction(self, 1) }
```

### damage_reduction_from_clan

Damage minions of the clan inflict on the minion is reduced to 0 (Saulot: Baali). Only in `static`.

```kotlin
damage_reduction_from_clan(minion: minion, clan: clan)
```

- `minion`: a minion
- `clan`: a clan

As in [Saulot, The Wanderer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201248-saulot-the-wanderer.vtes):

```kotlin
damage_reduction_from_clan(self, Baali)
```

### damage_taken_bonus

Each strike or damaging effect made against the minion in combat inflicts that much more damage, environmental damage and damage dealt after combat included (Dam the Heart's River \[qui\]: ANK 20181128, ANK 20170111).

```kotlin
damage_taken_bonus(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Dam the Heart's River](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100489-dam-the-heart-s-river.vtes):

```kotlin
tags frenzy, affects_opponent
limit 1 per combat per minion
when before_range
mode [qui] { effect { lasting combat { damage_taken_bonus(opponent, 1) } } }
mode [QUI] {
  effect {
    lasting combat {
      damage_taken_bonus(opponent, 1)
      strike_cost(opponent, 1)
      may_decline_strike(opponent)
    }
  }
}
```

### drain_at_strike_resolution

At the normal strike resolution of each round, even at long range, 1 blood or life (that much) moves from the minion to the card (Darkness Within); none if combat ends first.

```kotlin
drain_at_strike_resolution(minion: minion, card: card, amount: int)
```

- `minion`: a minion
- `card`: a card
- `amount`: a number

As in [Darkness Within](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100497-darkness-within.vtes):

```kotlin
lasting combat { drain_at_strike_resolution(combat.opponent_of(this), self, 1) }
lasting combat { drain_at_strike_resolution(combat.opponent_of(this), self, 1) }
```

### extra_striker

The minion strikes the opposing minion with a hand strike during normal strike resolution, as if at close range; a dodge avoids it (Winged Second).

```kotlin
extra_striker(minion: minion, opponent: minion)
```

- `minion`: a minion
- `opponent`: a minion

As in [Winged Second](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102186-winged-second.vtes):

```kotlin
mode [FLIGHT] {
  when before_range if combat.minion_of(you) != this and not combat.involves(this)
    and not combat.opponent_of(combat.minion_of(you)).has([fli]) and combat.round == 1
  effect {
    lock(this)
    lasting combat { extra_striker(this, combat.opponent_of(combat.minion_of(you))) }
  }
}
```

### first_round_strikes

The minion may play strikes that are not usable in the first round of combat during it (Shotgun Ritual), read as minion.first_round_strikes; discipline: only cards requiring it (Al-Ashrad).

```kotlin
first_round_strikes(minion: minion, discipline: discipline?)
```

- `minion`: a minion
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out

As in [Hector Trelane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200582-hector-trelane.vtes) and [Shotgun Ritual](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101770-shotgun-ritual.vtes):

```kotlin
static { first_round_strikes(self) }
static during combat if combat.involves(self) { burn_instead_of_torpor(self) }
on burned_in_combat if minion == self { gain_pool(combat.opponent_of(self).controller, 4) }
```

### first_strike

Every strike of the minion has first strike (Muddled Vampire Hunter: "strikes with first strike"), hand strikes too (Rulebook p. 33). `hand_melee`: only hand strikes and melee weapon strikes (Veil of Silence); `gun_only`: only strikes with a gun (Ruth McGinley).

```kotlin
first_strike(minion: minion, hand_melee: bool?, gun_only: bool?)
```

- `minion`: a minion
- `hand_melee`: true or false, can be left out
- `gun_only`: true or false, can be left out

As in [Ruth McGinley](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201212-ruth-mcginley.vtes) and [Elimelech the Twice-Damned](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200410-elimelech-the-twice-damned.vtes):

```kotlin
static { first_strike(self, gun_only: true) }
```

### gun_additional_strike

Once each round when the bearer strikes with this gun, it gets an optional additional strike (limited), only usable to strike with this gun (Caseless Rounds).

```kotlin
gun_additional_strike(weapon: card)
```

- `weapon`: a card

As in [Foldable Machine Gun](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100754-foldable-machine-gun.vtes) and [Caseless Rounds](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100304-caseless-rounds.vtes):

```kotlin
tags weapon, gun, limited
strike "1R damage" {
  range ranged
  effect { damage(opponent, 1) }
  ability "optional maneuver" {
    when maneuver if combat.round >= 2
    limit 1 per combat
    effect { maneuver() }
  }
}
static { gun_additional_strike(self) }
```

### immune_to_aggravated_damage

Aggravated damage does nothing to the minion (Ignore the Searing Flames \[DAI\]).

```kotlin
immune_to_aggravated_damage(minion: minion)
```

- `minion`: a minion

As in [Ignore the Searing Flames](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100949-ignore-the-searing-flames.vtes):

```kotlin
mode [ser] {
  when damage_prevention if damage.target == this and damage.aggravated >= 1 and damage.from_strike
  effect { treat_as_normal(damage, damage.aggravated) }
}
mode [dai] {
  when damage_prevention if damage.target == this and damage.aggravated >= 1 and damage.from_strike
  effect { prevent(damage, damage.aggravated) }
}
mode [DAI] {
  when before_range
  cost { burn_blood(this, 1) }
  effect { lasting round { immune_to_aggravated_damage(this) } }
}
```

### immune_to_damage_from

The retainer takes no damage from that minion (Charnas the Imp: "immune to damage from the employer"; it doesn't stop the employer's effects, RTR 19941109). Only in `static`.

```kotlin
immune_to_damage_from(retainer: card, minion: minion)
```

- `retainer`: a card
- `minion`: a minion

As in [Charnas the Imp](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100335-charnas-the-imp.vtes):

```kotlin
static { immune_to_damage_from(self, bearer) }
```

### immune_to_damage_from_kind

Damage from minions of that kind is not inflicted on the minion, unpreventable or outside combat too (Helena \[MERGED\]: demons; LSJ 20010627).

```kotlin
immune_to_damage_from_kind(minion: minion, kind: string)
```

- `minion`: a minion
- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`, `"ally"` (any ally), `"retainer"` (any retainer)

As in [Carolina Vález](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200249-carolina-valez.vtes) and [Helena](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200587-helena.vtes):

```kotlin
static {
  immune_to_damage_from_kind(self, "ally")
  immune_to_damage_from_kind(self, "retainer")
}
```

### immune_to_melee_weapons

Damage from melee weapons (a weapon whose strike isn't ranged) does nothing to the minion (Werewolf Pack: "not affected by damage from melee weapons"). Only in `static`.

```kotlin
immune_to_melee_weapons(minion: minion)
```

- `minion`: a minion

As in [Werewolf Pack](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102174-werewolf-pack.vtes):

```kotlin
tags unique
static { immune_to_melee_weapons(self) }
```

### immune_to_normal_damage

Damage that isn't aggravated does nothing to the minion (Ponticulus: "immune to non-aggravated damage").

```kotlin
immune_to_normal_damage(minion: minion)
```

- `minion`: a minion

As in [Bloodform](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100219-bloodform.vtes) and [Tye Cooper](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102053-tye-cooper.vtes):

```kotlin
mode [vic] { strike { requires opponent.is_ally effect { end_combat() } } }
mode [VIC] {
  when before_range
  effect {
    lasting round {
      immune_to_normal_damage(this)
      cannot_strike(this)
    }
    grant_optional_press(this, 1, end_only: true)
  }
}
```

### immune_to_retainers

Strikes and damage from retainers have no effect on the minion (Eyes of Blades \[AUS\]\[CEL\]).

```kotlin
immune_to_retainers(minion: minion)
```

- `minion`: a minion

As in [Eyes of Blades](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100681-eyes-of-blades.vtes):

```kotlin
immune_to_retainers(this)
```

### immune_to_weapons

Damage from weapons, ranged or melee, does nothing to the minion (Mictlantecuhtli). Only in `static`.

```kotlin
immune_to_weapons(minion: minion)
```

- `minion`: a minion

As in [Mictlantecuhtli](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200984-mictlantecuhtli.vtes):

```kotlin
static {
  immune_to_weapons(self)
  strength(self, +1)
}
on diablerie if diablerist == self {
  for each v: vampire where v.ready and v.controller == you and v != self { add_blood(v, 1) }
}
```

### inflicts_no_damage

The minion's strikes inflict no damage in combat (Ex Nihilo). Only in `static`.

```kotlin
inflicts_no_damage(minion: minion)
```

- `minion`: a minion

As in [Ex Nihilo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100669-ex-nihilo.vtes):

```kotlin
inflicts_no_damage(bearer)
```

### life_steal_backlash

A vampire that steals life from the minion takes 1 damage for each point stolen (Tunnel Runner). Only in `static`.

```kotlin
life_steal_backlash(minion: minion)
```

- `minion`: a minion

As in [Tunnel Runner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102047-tunnel-runner.vtes):

```kotlin
requires this.clan == Akunanse
static { play_as_vampire(self, [ani]) }
ability "stealth" {
  when during_action if action.acting == self
  limit 1 per action
  cost { burn_blood(self, 1) }
  effect { stealth(self, +1) }
}
on successful_bleed if action.acting == self { may { look_at_hand(you, action.target) } }
static { life_steal_backlash(self) }
on unlock_phase(you) if self.blood <= 2 { gain_blood(self, 1) }
```

### long_range_each_round

While the minion is in combat, each round is at long range: the determine range step is skipped (Neutral Guard \[obe\], G00127).

```kotlin
long_range_each_round(minion: minion)
```

- `minion`: a minion

As in [Neutral Guard](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101276-neutral-guard.vtes) and [Fear of the Void Below](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100711-fear-of-the-void-below.vtes):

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

### maneuvers_presses_only

The minion may use maneuvers and presses only from cards requiring Obfuscate, Thaumaturgy or flight (Target Leg).

```kotlin
maneuvers_presses_only(minion: minion)
```

- `minion`: a minion

As in [Target Leg](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101940-target-leg.vtes):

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

### may_decline_strike

The minion may choose not to strike (a decision when strikes are chosen). It releases a minion committed to a strike only if it came into effect after the commitment (LSJ 20071017, LSJ 20090528-2-2; ENGINE-CONV-012).

```kotlin
may_decline_strike(minion: minion)
```

- `minion`: a minion

As in [Lucian, the Perfect](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200871-lucian-the-perfect.vtes) and [Dam the Heart's River](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100489-dam-the-heart-s-river.vtes):

```kotlin
static during combat if combat.involves(this) {
  strike_cost(combat.opponent_of(this), 1, against: this)
  may_decline_strike(combat.opponent_of(this))
}
static { bleed(this, +3) }
```

### mend_aggravated

In combat, at the mend step, the vampire may burn that much blood to mend each point of aggravated damage (Repair the Undead Flesh: 3, or 2 with \[FOR\]). Only in `static`.

```kotlin
mend_aggravated(minion: minion, blood: int)
```

- `minion`: a minion
- `blood`: a number

As in [Repair the Undead Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101604-repair-the-undead-flesh.vtes):

```kotlin
mode [for] {
  act other undirected { stealth(+3) }
  effect { put_on(self, this) }
}
mode [FOR] {
  act other undirected { stealth(+3) }
  effect {
    put_on(self, this)
    add_counters(self, 1, kind: "superior")
  }
}
static { mend_aggravated(bearer, 3 - self.counters_of("superior")) }
on goes_to_torpor if vampire == bearer { burn(self) }
```

### mends_two_per_blood

At the mend step the vampire heals 2 non-aggravated damage for each blood it burns (Regenerative Blood), unpreventable damage too. Only in `static`.

```kotlin
mends_two_per_blood(minion: minion)
```

- `minion`: a minion

As in [Regenerative Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101586-regenerative-blood.vtes):

```kotlin
tags unique
target s: vampire where s.controller == you and s.clan == Samedi
effect { put_on(self, s) }
static { mends_two_per_blood(bearer) }
```

### must_strike_with

Each strike the minion makes at close range must be with that weapon if it can be (Sword of Troile).

```kotlin
must_strike_with(minion: minion, weapon: card)
```

- `minion`: a minion
- `weapon`: a card

As in [Sword of Troile](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101922-sword-of-troile.vtes) and [Joumlon's Axe](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101025-joumlon-s-axe.vtes):

```kotlin
tags weapon, melee, unique
requires this.clan == Brujah
strike "strength+2 damage" {
  effect { damage(opponent, bearer.strength + 2) }
}
static {
  discipline(bearer, [POT])
  discipline(bearer, [PRE])
  must_strike_with(bearer, self)
  cannot_maneuver_to_long(bearer)
}
```

### no_additional_strikes

The minion cannot use any additional strikes (Rigor Mortis); the ones it gained are lost.

```kotlin
no_additional_strikes(minion: minion)
```

- `minion`: a minion

As in [Stutter-Step](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101889-stutter-step.vtes) and [Blight](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100187-blight.vtes):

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

### only_hand_strikes

Strikes that are not hand strikes cannot be used this round, by either combatant (Immortal Grapple).

```kotlin
only_hand_strikes()
```

As in [Immortal Grapple](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100959-immortal-grapple.vtes) and [Grasp of the Python](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100850-grasp-of-the-python.vtes):

```kotlin
tags grapple
limit 1 per round per minion
when before_strikes if combat.range == close_range
mode [pot] {
  effect { lasting round { only_hand_strikes() } }
}
mode [POT] {
  effect {
    lasting round { only_hand_strikes() }
    grant_optional_press(this, 1)
    close_range_next_round()
  }
}
```

### optional_additional_strike

Each round the minion may take additional strikes (Black Metamorphosis); limited: it counts against the one source of additional strikes per round (Rulebook p. 31); `hand_only`: those strikes can only be hand strikes (Fractura \[str\]); discipline: only strikes from cards requiring it (Valerius Maior: "only usable to strike with a strike that requires Thaumaturgy").

```kotlin
optional_additional_strike(minion: minion, amount: int, limited: bool?, hand_only: bool?, discipline: discipline?)
```

- `minion`: a minion
- `amount`: a number
- `limited`: true or false, can be left out
- `hand_only`: true or false, can be left out
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out

As in [Maria Quitéria](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201808-maria-quiteria.vtes) and [Jacko](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200659-jacko.vtes):

```kotlin
tags limited
static during combat if combat.involves(self) { optional_additional_strike(self, 1, limited: true) }
```

### optional_press_each_round

While the minion is in combat, it gets 1 optional press each round (Fear of the Void Below); `end_only`: only usable to end combat.

```kotlin
optional_press_each_round(minion: minion, end_only: bool?)
```

- `minion`: a minion
- `end_only`: true or false, can be left out

As in [Fear of the Void Below](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100711-fear-of-the-void-below.vtes):

```kotlin
optional_press_each_round(this, end_only: true)
optional_press_each_round(this, end_only: true)
```

### press_step_burn

The minion burns that much blood in the press step of each round of combat (Battle Frenzy).

```kotlin
press_step_burn(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Battle Frenzy](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100141-battle-frenzy.vtes):

```kotlin
tags out_of_turn, frenzy
when before_range
target o: vampire where combat.involves(o) and o.clan == Osebo
effect {
  lasting combat { additional_strike_each_round(o, 1, limited: false) }
  lasting combat { press_step_burn(o, 1) }
}
```

### press_step_damage

The minion takes that much unpreventable environmental damage during the press step of each round (Drawing Out the Beast \[ANI\], RTR 19970630); none if combat ended before it (G00114).

```kotlin
press_step_damage(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Crawling Chamber](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100439-crawling-chamber.vtes) and [Necrosis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101268-necrosis.vtes):

```kotlin
mode [tha] {
  when maneuver
  effect { maneuver(long_only: true) }
}
mode [vis] {
  effect { either { maneuver() } or { press() } }
}
mode [VIS] {
  when before_range
  limit 1 per combat per minion
  effect { lasting combat { press_step_damage(combat.opponent_of(this), 1) } }
}
```

### prevention_bonus

When the equipment prevents damage in combat, it prevents that many more points (Blood Tempering: "it can prevent 1 additional point"). Only in `static`.

```kotlin
prevention_bonus(equipment: card, amount: int)
```

- `equipment`: a card
- `amount`: a number

As in [Blood Tempering](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100213-blood-tempering.vtes):

```kotlin
static { prevention_bonus(bearer, 1) }
```

### reflect_damage

The damage the opposing minion's strike successfully inflicts on the minion this round, environmental damage aside, is inflicted on the opposing minion too, as environmental damage, after the strikes' damage prevention, with a prevention of its own, all applied at once (Blood of Acid, ANK 20170427, ANK 20200517-2). inflict: the damage the opposing minion's hand strikes and melee weapon strikes inflict on it, even if prevented, inflicted on the striking minion too (Inflict; not yet a retainer's damage).

```kotlin
reflect_damage(minion: minion, aggravated: bool?, inflict: bool?)
```

- `minion`: a minion
- `aggravated`: true or false, can be left out
- `inflict`: true or false, can be left out

As in [Inflict](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100982-inflict.vtes) and [Blood of Acid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100203-blood-of-acid.vtes):

```kotlin
when before_range
effect { lasting combat { reflect_damage(this, inflict: true) } }
```

### reflect_hand_damage

If the opposing minion's hand strike deals damage this round, even if it is prevented, the opposing minion takes as much environmental damage at the same strike resolution (King of the Mountain \[FOR\], RTR 19970630).

```kotlin
reflect_hand_damage(minion: minion)
```

- `minion`: a minion

As in [King of the Mountain](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101057-king-of-the-mountain.vtes):

```kotlin
mode [for] {
  when damage_prevention if damage.target == this and damage.from_strike
  effect {
    prevent(damage, damage.amount)
    if combat.strike_of(combat.opponent_of(this)).melee { burn(combat.strike_of(combat.opponent_of(this)).weapon) }
  }
}
mode [FOR] {
  when before_strikes if combat.involves(this)
  effect { lasting round { reflect_hand_damage(this) } }
}
```

### retainer_damage

The retainer's damage at strike resolution is that much more, with the properties of its own damage: environmental, at close range only if its own is (Tainted Spring, TOM 19960225).

```kotlin
retainer_damage(retainer: card, amount: int)
```

- `retainer`: a card
- `amount`: a number

As in [Tainted Spring](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101925-tainted-spring.vtes):

```kotlin
if a.card_type == Retainer { lasting game { retainer_damage(a, +1) } } else { lasting game { strength(a, +1) } }
if a.card_type == Retainer { lasting game { retainer_damage(a, +1) } } else { lasting game { strength(a, +1) } }
```

### retainer_damage_reduction

Damage to the retainer is reduced by that much, each time it is damaged (Infection \[thn\]: "prevent all damage to a ghoul (ally or retainer) in combat"; Martyr's Resilience: "a minion or retainer in combat").

```kotlin
retainer_damage_reduction(retainer: card, amount: int)
```

- `retainer`: a card
- `amount`: a number

As in [Infection](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100977-infection.vtes) and [Martyr's Resilience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101175-martyr-s-resilience.vtes):

```kotlin
lasting round { retainer_damage_reduction(r, 99) }
```

### set_strength

The minion's base strength is this ("gets a strength of 2"), lower too; +X strength adds to it (Torn Signpost: PIB 20130303, LSJ 20100813).

```kotlin
set_strength(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Torn Signpost](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101993-torn-signpost.vtes) and [Erosion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100658-erosion.vtes):

```kotlin
when before_range
mode [pot] { effect { lasting combat { set_strength(this, 2) } } }
mode [POT] { effect { lasting combat { set_strength(this, 3) } } }
```

### sets_range

The minion's controller chooses the range of the round, before range is determined (Internal Recursion \[tem\], in a lasting `first_round`): a range setter as in G00127.

```kotlin
sets_range(minion: minion)
```

- `minion`: a minion

As in [Brick by Brick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100252-brick-by-brick.vtes) and [Internal Recursion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100998-internal-recursion.vtes):

```kotlin
effect { lasting round { sets_range(this) } }
```

### steal_bonus

When the minion steals blood with a strike from a card requiring the discipline, it steals that much more (Ardan Lane); `ranged_only`: with ranged strikes only (The Dracon). Only in `static`.

```kotlin
steal_bonus(minion: minion, amount: int, discipline: discipline?, ranged_only: bool?)
```

- `minion`: a minion
- `amount`: a number
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `ranged_only`: true or false, can be left out

As in [Ardan Lane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200128-ardan-lane.vtes) and [The Dracon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200385-dracon-the.vtes):

```kotlin
static { steal_bonus(self, 1, discipline: [tha]) }
```

### steals_burning_allies

An ally opposing the vampire in combat that would be burned is stolen and locked instead, with 1 life if it has none (The Book of Going Forth by Night).

```kotlin
steals_burning_allies(minion: minion)
```

- `minion`: a minion

As in [The Book of Going Forth by Night](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100239-book-of-going-forth-by-night-the.vtes):

```kotlin
tags unique
static {
  discipline(bearer, [SER])
  steals_burning_allies(bearer)
}
```

### strength

+X strength (Rulebook p. 4: a vampire's strength is 1 unless a card says otherwise).

```kotlin
strength(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Allanyan Serata](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200055-allanyan-serata.vtes) and [Angus the Unruled](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200095-angus-the-unruled.vtes):

```kotlin
static { strength(self, +1) }
```

### strike_damage

The minion's strikes inflict more (or less) damage; `at_long_range`: only in a round at long range (Mateusz Gryzbowsky); requires: only strikes from cards requiring the Discipline (Increased Strength); `hand_only`: hand strikes only (Skin of the Adder \[SER\]); `melee_only`: melee weapon strikes only (Wendell Delburton); `ranged_only`: ranged strikes only, at close range too (Casino Reeds); `gun_only`: strikes with a gun only (Joaquin Murietta); `weapon_only`: strikes with any weapon (Janni). A damage never goes below 0.

```kotlin
strike_damage(
    minion: minion,
    amount: int,
    at_long_range: bool?,
    discipline: discipline?,
    hand_only: bool?,
    melee_only: bool?,
    ranged_only: bool?,
    gun_only: bool?,
    weapon_only: bool?)
```

- `minion`: a minion
- `amount`: a number
- `at_long_range`: true or false, can be left out
- `discipline`: a Discipline, as \[aus\] or \[AUS\], can be left out
- `hand_only`: true or false, can be left out
- `melee_only`: true or false, can be left out
- `ranged_only`: true or false, can be left out
- `gun_only`: true or false, can be left out
- `weapon_only`: true or false, can be left out

As in [Noluthando](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201785-noluthando.vtes) and [Reverend Blackwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201182-reverend-blackwood.vtes):

```kotlin
static { strike_damage(self, 1, ranged_only: true) }
```

### strikes_from

The minion can use the strikes the card's mode gives (written as the mode's strike), for the scope, wherever the card is (Veiled Sight \[CHI\]: "this blocking vampire can strike: ...").

```kotlin
strikes_from(minion: minion, card: card)
```

- `minion`: a minion
- `card`: a card

As in [Menele](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200976-menele.vtes) and [Shroud of Absence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101774-shroud-of-absence.vtes):

```kotlin
static if ready_named("Helena") { blood_cost_change(self, -1) }
static if self.merged { strikes_from(self, self) }
strike "steal 2 blood or life" {
  range close
  effect { steal_blood(opponent, self, 2) }
}
```

### strikes_only_dodge_or_end

The minion cannot strike except to dodge or end combat (Tanginé against a Salubri). Only in `static`.

```kotlin
strikes_only_dodge_or_end(minion: minion)
```

- `minion`: a minion

As in [Tanginé](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201339-tangine.vtes):

```kotlin
static during combat if combat.involves(self) and combat.opponent_of(self).clan == Salubri { strikes_only_dodge_or_end(self) }
ability "1 damage" {
  act other directed at m: methuselah where m != you
  requires this == self
  target t: minion where t.ready and t.controller == m and not (t.is_vampire and t.clan == Salubri)
  effect { damage(t, 1) }
}
ability "1 damage to a retainer" {
  act other directed at m: methuselah where m != you
  requires this == self
  target r: card where r.card_type == Retainer and r.controller == m and r.in_play
  effect { damage_retainer(r, 1) }
}
```

### torpor_on_hand_damage

If any damage from the minion's hand strikes is successfully inflicted this round, the opposing vampire burns that much blood and goes to torpor, or the opposing ally is burned (Basilisk's Touch), at the mend step.

```kotlin
torpor_on_hand_damage(minion: minion, blood: int)
```

- `minion`: a minion
- `blood`: a number

As in [Basilisk's Touch](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100138-basilisk-s-touch.vtes):

```kotlin
when before_range
requires combat.opponent_of(this).is_ally or combat.opponent_of(this).is_vampire and combat.opponent_of(this).younger_than(this)
mode [pot] { effect { lasting combat { strength(this, +1) } } }
mode [myt] { effect { lasting round { torpor_on_hand_damage(this, 0) } } }
mode [MYT] { effect { lasting round { torpor_on_hand_damage(this, 1) } } }
```

### torpor_over_combat_damage

The vampire goes to torpor once it has taken more than that much damage in one combat (Kraken's Kiss: "4 or more"), counted after prevention as each mend step comes.

```kotlin
torpor_over_combat_damage(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Kraken's Kiss](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101066-kraken-s-kiss.vtes):

```kotlin
lasting combat { torpor_over_combat_damage(this, 3) }
torpor_over_combat_damage(this, 3)
```

### undodgeable_strikes

The minion's strikes cannot be dodged (Shadow Feint \[CEL\]\[OBF\]); `melee_only`: only its strikes with melee weapons (Elihu).

```kotlin
undodgeable_strikes(minion: minion, melee_only: bool?)
```

- `minion`: a minion
- `melee_only`: true or false, can be left out

As in [Elihu](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200409-elihu.vtes) and [Sanguinary Wind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101678-sanguinary-wind.vtes):

```kotlin
tags infernal
static { strike_damage(self, +2, melee_only: true); undodgeable_strikes(self, melee_only: true) }
```

### weapon_damage

Each strike made with the weapon inflicts that much more damage (aggravated: as aggravated damage), in a lasting block for the rest of the combat: ammo (Manstopper Rounds, Dragon's Breath Rounds).

```kotlin
weapon_damage(weapon: card, amount: int, aggravated: bool?)
```

- `weapon`: a card
- `amount`: a number
- `aggravated`: true or false, can be left out

As in [Poker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101408-poker.vtes) and [Strike at the True Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101885-strike-at-the-true-flesh.vtes):

```kotlin
tags weapon, melee, fortitude_burns
strike "strength+1" {
  effect { hand_strike(bonus: 1) }
}
static during combat if combat.involves(bearer) and combat.opponent_of(bearer).clan == Kiasyd {
  weapon_damage(self, 0, aggravated: true)
}
```

### weapon_damage_by_range

The weapon's strikes inflict close more damage at close range and long more at long range (Scattershot: +2, -2).

```kotlin
weapon_damage_by_range(weapon: card, close: int, long: int)
```

- `weapon`: a card
- `close`: a number
- `long`: a number

As in [Scattershot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101689-scattershot.vtes):

```kotlin
tags ammo
limit 1 per combat per minion shared ammo
requires combat.strike_of(this).weapon.has_tag(#gun) and not combat.strike_of(this).weapon.has_tag(#no_ammo)
effect {
  let gun = combat.strike_of(this).weapon
  lasting combat { weapon_damage_by_range(gun, 2, -2) }
}
```

### weapon_strikes_no_damage

The minion's strikes with weapons inflict no damage (Bollix \[tha\]). Only in an effect or in `lasting`, not in `static`.

```kotlin
weapon_strikes_no_damage(minion: minion)
```

- `minion`: a minion

As in [Mayaparisatya](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101188-mayaparisatya.vtes) and [Blood Rage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100208-blood-rage.vtes):

```kotlin
mode [chi] {
  effect { lasting combat { weapon_strikes_no_damage(combat.opponent_of(this)) } }
}
mode [CHI] {
  strike "1R unpreventable aggravated" {
    range ranged
    requires combat.range == long_range
    effect { damage(opponent, 1, aggravated: true, unpreventable: true) }
  }
}
```

## Values

For conditions and numbers: they change nothing.

### in_combat

A combat is under way (War Ghoul: "except during combat").

```kotlin
in_combat() -> true or false
```

As in [Madeleine Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200897-madeleine-giovanni.vtes) and [Matasuntha](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200956-matasuntha.vtes):

```kotlin
on goes_to_torpor if in_combat() and vampire.combat_opponent == self { burn_pool(vampire.controller, 1) }
on burned_in_combat if combat.involves(self) and minion != self { burn_pool(minion.controller, 1) }
```
