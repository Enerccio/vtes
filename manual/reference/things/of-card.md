---
label: Of a card
order: 100
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a card

Every card, a minion too: `self`, or a name you gave it.

## attached

The card is on another card (Frozen Object \[tem\] on its vampire, \[TEM\] in play on its own).

```kotlin
self.attached -> true or false
```

As in [Frozen Object](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100795-frozen-object.vtes):

```kotlin
on action_resolved if self.in_play and not self.attached and action.kind == bleed and action.target == you
```

## bearer

The minion the card is on, if any.

```kotlin
self.bearer -> a minion
```

As in [Hesha Ruhadze](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201591-hesha-ruhadze.vtes) and [Violation of Trust](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102122-violation-of-trust.vtes):

```kotlin
static {
  for each e: card where e.bearer == self and e.card_type == Equipment and e.unique { bleed(self, +1) }
}
```

## became_ally

The library card has become an ally (`become_ally`: Set's Curse).

```kotlin
self.became_ally -> true or false
```

As in [Set's Curse](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101731-set-s-curse.vtes):

```kotlin
static if self.became_ally {
```

## became_vampire

The library card has become a vampire (`become_vampire`: Call the Great Beast).

```kotlin
self.became_vampire -> true or false
```

As in [Thin-Blooded Seer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101971-thin-blooded-seer.vtes) and [The Becoming](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100147-becoming-the.vtes):

```kotlin
static if self.became_vampire { sterile(minion(self)); double_blood_costs(minion(self)) }
when unlock_phase(you) if self.became_vampire and not minion(self).locked
```

## bleeds

An action card that can be used to bleed: one of its modes is a bleed (Scrying of Secrets \[AUS\]).

```kotlin
self.bleeds -> true or false
```

As in [Scrying of Secrets](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101702-scrying-of-secrets.vtes):

```kotlin
when after_resolution if action.acting == this and action.kind == bleed and action.bleed_successful
mode [aus] { effect { for each c: card in top_cards(library(action.target), 7) { look_at(you, c) } } }
mode [AUS] {
  effect {
    for each c: card in top_cards(library(action.target), 7) { look_at(you, c) }
    choose c: card in top_cards(library(action.target), 7) where c.card_type == Action and c.bleeds { move_to_ash_heap(c) }
  }
}
```

## blood_cost

The card's printed blood cost, 0 if none or X (Tara: "gains blood equal to the cost of the equipment").

```kotlin
self.blood_cost -> a number
```

As in [New Management](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101280-new-management.vtes) and [Guillermo Arsuaga](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200546-guillermo-arsuaga.vtes):

```kotlin
replace until action_resolved
act other directed
target l: card where l.in_play and l.has_tag(#location) and l.pool_cost + l.blood_cost <= 1
effect { take_control(l, you) }
```

## borrowable_strike

The card has a non-ranged strike in a mode requiring the Discipline that the minion can play (Blood of the Cobra \[QUI\]).

```kotlin
self.borrowable_strike(minion: minion, discipline: discipline) -> true or false
```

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

## burned_from_play

The card is in an ash heap, burned from play (a controlled region or a card in play), not from an uncontrolled region or a contest (Blessed Resilience, ANK 20210813).

```kotlin
self.burned_from_play -> true or false
```

As in [Blessed Resilience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100181-blessed-resilience.vtes) and [Pressing Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101481-pressing-flesh.vtes):

```kotlin
target v: card in ash_heap(you) where v.card_type == Vampire and v.burned_from_play and minion(v).has([FOR])
    and minion(v).has([NEC])
effect { move_to_ready(minion(v)) }
```

## burned_since_turn_of

The card was burned from play since the Methuselah's last turn and is in an ash heap (Compel the Spirit; G00010, RTR 19980928).

```kotlin
self.burned_since_turn_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Augustus Giovanni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200149-augustus-giovanni.vtes) and [Ghost-Eater](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100816-ghost-eater.vtes):

```kotlin
ability "return" {
  act other undirected
  requires this == self
  target v: card in ash_heap(you) where v.card_type == Vampire and v.burned_since_turn_of(you)
  cost { burn_pool(you, 1) }
  effect { move_to_ready(minion(v)) }
}
static {
  bleed(self, +1)
}
```

## can_borrow_strike

The minion's controller holds a card with a `borrowable_strike` for it.

```kotlin
self.can_borrow_strike(discipline: discipline) -> true or false
```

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

## card_type

Its type: Equipment, Ally, Action_Modifier.

```kotlin
self.card_type -> a card type
```

As in [Joseph DiGiaccomo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200722-joseph-digiaccomo.vtes) and [Hesha Ruhadze](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201591-hesha-ruhadze.vtes):

```kotlin
on enters_play if entering.has_tag(#location) and entering.card_type == Master and self.locked { unlock(self) }
```

## chosen_clan

The clan named on the card (`choose_clan` with named: Trophy: Clan Respect).

```kotlin
self.chosen_clan -> a clan
```

As in [Trophy: Clan Respect](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102028-trophy-clan-respect.vtes):

```kotlin
tags trophy
effect { put_in_play(self) }
on awarded { choose_clan(self, named: true) }
static { cannot_be_blocked_by_clan(bearer, self.chosen_clan) }
```

## chosen_discipline

The Discipline chosen for the card (`choose_discipline`: Infernal Pact).

```kotlin
self.chosen_discipline -> a Discipline, as [aus] or [AUS]
```

As in [Trophy: Discipline](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102030-trophy-discipline.vtes) and [Infernal Pact](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100979-infernal-pact.vtes):

```kotlin
tags trophy
effect { put_in_play(self) }
on awarded { choose_discipline(self) }
static { discipline_as_superior(bearer, self.chosen_discipline) }
```

## city

A city set on the card (`set_city`), else the city of the title the minion claims (a prince's or baron's, printed or from a card); null if none.

```kotlin
self.city -> text in quotes
```

As in [Zane](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201501-zane.vtes) and [Anarch Secession](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100057-anarch-secession.vtes):

```kotlin
ability "take the title" {
  act political undirected
  requires this == self and self.title != prince
  terms { choose p: vampire where p.ready and p.title == prince }
  passes { lasting game { title(self, prince, city: p.city) } }
}
```

## combat_damage

The damage the weapon has inflicted in the current combat, after prevention, environmental damage aside (Wooden Stake: "if more than 1 damage is inflicted ... by this weapon in a given combat").

```kotlin
self.combat_damage -> a number
```

As in [Wooden Stake](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102192-wooden-stake.vtes):

```kotlin
tags weapon, melee
strike "strength damage" {
  effect { damage(opponent, bearer.strength) }
}
on weapon_inflicted if weapon == self and self.combat_damage > 1 {
  for each v: vampire where v == victim and v.ready {
    send_to_torpor(v)
    lasting torpor { does_not_unlock(v) }
    put_on(self, v)
  }
}
```

## combat_uses

How many times the weapon has been used for a strike in the current combat, the strike just declared included (Glaser Rounds: "not usable the first time the gun is used in a given combat").

```kotlin
self.combat_uses -> a number
```

As in [Glaser Rounds](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100836-glaser-rounds.vtes):

```kotlin
tags ammo
limit 1 per combat per minion shared ammo
requires combat.strike_of(this).weapon.has_tag(#gun) and not combat.strike_of(this).weapon.has_tag(#no_ammo) and combat.strike_of(this).weapon.combat_uses >= 2
effect {
  let gun = combat.strike_of(this).weapon
  lasting combat { weapon_damage(gun, 2) }
}
```

## contract_for

The minion has a contract on it for which the vampire was chosen (The Khabar: Honor: "this Assamite has been chosen for a contract on the opposing minion").

```kotlin
self.contract_for(assassin: minion) -> true or false
```

- `assassin`: a minion

As in [The Khabar: Honor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101044-khabar-honor-the.vtes) and [Open Dossier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101322-open-dossier.vtes):

```kotlin
strike {
  requires opponent.contract_for(this)
  effect { hand_strike(bonus: 3) }
}
```

## controller

Derived on read ([design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Ownership vs control).

```kotlin
self.controller -> a player
```

As in [Aelswith, The Irresistible](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201735-aelswith-the-irresistible.vtes) and [Faithful Servant](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100692-faithful-servant.vtes):

```kotlin
on blocked if action.acting == self { burn_pool(blocker.controller, 1) }
```

## copies_in_play

Copies of the card by name in play, whoever controls them, this one included.

```kotlin
self.copies_in_play -> a number
```

As in [Parmenides](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201095-parmenides.vtes) and [Spell of Life](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101845-spell-of-life.vtes):

```kotlin
on enters_play if self.copies_in_play == 1 {
  take_control(self, you.predator, until_unlock_of: you)
}
static { cannot_diablerise(self) } // blood cursed (Rulebook glossary: cannot commit diablerie)
static {
  strength(self, +1)
}
```

## cost_reduced

How much the card's cost is reduced so far as it is paid (`reduce_cost` in its `paying_cost` window; Alan Sovereign: "some or all of the pool cost").

```kotlin
self.cost_reduced -> a number
```

As in [Alan Sovereign](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200041-alan-sovereign.vtes):

```kotlin
and played.pool_cost - played.cost_reduced >= 1
```

## counters

The card's own counters (not blood on a minion).

```kotlin
self.counters -> a number
```

As in [Hunger Moon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100944-hunger-moon.vtes) and [Wormwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102194-wormwood.vtes):

```kotlin
effect { put_in_play(self) }
on successful_hunt if action.hunt_gain >= 1 { move_blood_to_card(action.acting, self, 1) }
on state_check if self.counters >= 5 { burn(self) }
```

## counters_of

The card's counters of a kind (`add_counters` with kind), only the owner's if given.

```kotlin
self.counters_of(kind: string, owner: methuselah?) -> a number
```

- `kind`: the name of the counters: any word, the same wherever the card speaks of them
- `owner`: a player, can be left out

As in [Mugur Sabau](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201018-mugur-sabau.vtes) and [Kahina the Sorceress](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200742-kahina-the-sorceress.vtes):

```kotlin
on diablerie if diablerist == self { add_counters(self, 1, kind: "diablerie") }
static { bleed(self, self.counters_of("diablerie")) }
```

## crypt_capacity

A crypt card's capacity, wherever it is (its printed one; Bear-Baiting: "compare the costs of the top cards of your crypt").

```kotlin
self.crypt_capacity -> a number
```

As in [Tubarão](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201821-tubarao.vtes) and [The Eternals of Sirius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100667-eternals-of-sirius-the.vtes):

```kotlin
ability "reveal" {
  when polling if self.ready
  limit 1 per referendum
  effect {
    let t = top(crypt(you))
    reveal(t)
    move_to_crypt(t, bottom: true)
    if t.crypt_capacity > self.capacity { votes(self, 1) }
  }
}
```

## directed_at

The action card, as it is played, is directed at the Methuselah (Esprit de Corps).

```kotlin
self.directed_at(player: methuselah) -> true or false
```

- `player`: a player

As in [Esprit de Corps](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100663-esprit-de-corps.vtes):

```kotlin
and played.played_by_player != self.controller and (played.targets_card_of(self.controller) or played.directed_at(self.controller))
```

## discarded_this_phase

The card was discarded as a discard phase action in this turn's discard phase and is still in the ash heap (Rachel Brandywine).

```kotlin
self.discarded_this_phase -> true or false
```

As in [Rachel Brandywine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201148-rachel-brandywine.vtes) and [Lady Constancia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200804-lady-constancia.vtes):

```kotlin
static { bleed(self, +1) }
on discard_phase_ends(you) if self.ready {
  may {
    for each c: card in ash_heap(you) where c.discarded_this_phase { move_to_library(c) }
    shuffle(library(you))
  }
}
```

## face_down

The card is turned face down, out of play, by a `face_down` modifier.

```kotlin
self.face_down -> true or false
```

As in [Cleave](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100358-cleave.vtes) and [Baal's Bloody Talons](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100121-baal-s-bloody-talons.vtes):

```kotlin
if w.name != "Living Wood Staff" { on action_resolved { if not w.face_down { burn(w) } } }
```

## first_copy

The earliest of the copies of this card its controller has in play: "you can burn only 1 pool each turn with Army of Rats cards" is the first copy's trigger alone.

```kotlin
self.first_copy -> true or false
```

As in [Army of Rats](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100093-army-of-rats.vtes) and [Marijava Thuggee](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101165-marijava-thuggee.vtes):

```kotlin
act other undirected { stealth(+1) }
mode [ani] {
  effect { put_in_play(self) }
  on unlock_phase(you) if self.first_copy { burn_pool(you.prey, 1) }
  ability "burn" {
    act burn directed
    effect { burn(self) }
  }
}
```

## first_named_on_bearer

The card is the earliest card of its name on its bearer: an effect counted once for all copies (Orun's votes and burn).

```kotlin
self.first_named_on_bearer -> true or false
```

As in [Orun](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101331-orun.vtes) and [Aye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100120-aye.vtes):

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

## first_of_name_in_play

The card is the earliest copy of its name in play (Illuminate: "not cumulative with any other Illuminate in play").

```kotlin
self.first_of_name_in_play -> true or false
```

As in [Illuminate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100953-illuminate.vtes):

```kotlin
static during during_action if not named_in_play("The Unmasking") and self.first_of_name_in_play {
  for each i: minion where i.is_imbued { intercept(i, +1, against: monsters) }
}
ability "combat" {
  act other directed at m: methuselah where m == bearer.controller and m != this.controller
  requires this.monster
  effect { enter_combat(this, bearer) }
}
on unlock_phase(bearer.controller) { burn(self) }
on state_check if not bearer.ready { burn(self) }
```

## from_uncontrolled

The card last entered play from an uncontrolled region ("when you put a vampire in play from your uncontrolled region": Jack Drake, Twilight Camp).

```kotlin
self.from_uncontrolled -> true or false
```

As in [Jack Drake](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200655-jack-drake.vtes) and [Twilight Camp](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102049-twilight-camp.vtes):

```kotlin
static { strength(self, +1) }
on enters_play(any: true) if entering.controller == you and entering.from_uncontrolled
    and vampire(entering).is_vampire and vampire(entering).younger_than(self) and vampire(entering).blood >= 1 {
  may {
    burn_blood(vampire(entering), 1)
    set_sect(vampire(entering), Anarch)
  }
}
```

## goes_by

The card has that name, or counts as a card of that name (`counts_as`): "search your library for an Aye".

```kotlin
self.goes_by(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Nkishi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101289-nkishi.vtes) and [Umdava](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201406-umdava.vtes):

```kotlin
choose c: card in library(you) where c.goes_by("Aye") or c.goes_by("Orun") { put_on(c, bearer) }
effect { choose c: card in ash_heap(you) where c.goes_by("Aye") or c.goes_by("Orun") { put_on(c, bearer) } }
```

## had_tagged

The card had a card with the tag on it as it was last burned (Husamettin: "a vampire with a contract on them").

```kotlin
self.had_tagged(tag: tag) -> true or false
```

- `tag`: a tag, as #gun

As in [Husamettin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200614-husamettin.vtes) and [The Black Throne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100172-black-throne-the.vtes):

```kotlin
static { cannot_diablerise(self) } // blood cursed (Rulebook glossary: cannot commit diablerie)
on burned_in_combat if minion != self and combat.involves(self) and minion.had_tagged(#contract) {
  may {
    choose c: card in library(you) where c.master_discipline and self.may_hold(c) { put_on(c, self) }
    shuffle(library(you))
  }
}
```

## has_tag

It has that tag: `has_tag(#location)`.

```kotlin
self.has_tag(tag: tag) -> true or false
```

- `tag`: a tag, as #gun

As in [Unnatural Disaster](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102080-unnatural-disaster.vtes) and [Jesse Menks](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200698-jesse-menks.vtes):

```kotlin
target l: card where l.has_tag(#location)
effect { burn(l) }
```

## held_locked

The minion does not unlock as normal (Rötschreck, Sensory Deprivation): Fata Amria can't be burned then (LSJ 20020109).

```kotlin
self.held_locked -> true or false
```

As in [Fata Amria](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100706-fata-amria.vtes):

```kotlin
when unlock_phase(bearer.controller) if not bearer.held_locked
```

## holds_copy_of

A card stored on this card has the name of that card (the Holds).

```kotlin
self.holds_copy_of(card: card) -> true or false
```

- `card`: a card

As in [Elder Michaelis's Hold](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100621-elder-michaelis-s-hold.vtes) and [Chiram's Hold](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100343-chiram-s-hold.vtes):

```kotlin
choose c: card in hand(you) where self.holds_copy_of(c) { discard(c) }
```

## in_ash_heap

In its owner's ash heap: an ability of such a card is offered only if its condition checks this (Emerald Legionnaire).

```kotlin
self.in_ash_heap -> true or false
```

As in [Epikasta Rigatos](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200427-epikasta-rigatos.vtes) and [Qetu the Evil Doer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101527-qetu-the-evil-doer.vtes):

```kotlin
ability "recycle" {
  when after_resolution if action.acting == self and action.card.in_ash_heap
  limit 1 per action
  effect {
    move_to_library(action.card)
    shuffle(library(you))
  }
}
```

## in_play

In play (a ready, torpor or uncontrolled region excluded for crypt cards: see minions).

```kotlin
self.in_play -> true or false
```

As in [Political Seizure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101416-political-seizure.vtes) and [The Art of Love](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100096-art-of-love-the.vtes):

```kotlin
target l: card where l.in_play and l.has_tag(#location) and l.controller != you
effect {
  put_in_play(self)
  seize(self, l)
}
```

## in_uncontrolled

The card is in an uncontrolled region.

```kotlin
self.in_uncontrolled -> true or false
```

As in [Cadet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100275-cadet.vtes) and [Founders of the Ebony Kingdom](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100780-founders-of-the-ebony-kingdom.vtes):

```kotlin
tags trifle, stays_in_play
target v: vampire where v.in_uncontrolled and v.controller == you and v.sect == Sabbat and not v.black_hand
  and not v.has_named("Cadet")
effect { put_on(self, v) }
static { gains_black_hand(bearer) }
```

## last_bearer

The minion the card was last on (Eye of Hazimel: "if this equipment is burned").

```kotlin
self.last_bearer -> a minion
```

As in [Vial of Zapathasura's Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102391-vial-of-zapathasura-s-vitae.vtes) and [Eye of Hazimel](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100678-eye-of-hazimel.vtes):

```kotlin
tags unique, unmovable
requires this.clan == Ravnos
effect {
  put_on(self, this)
  choose_discipline(self)
}
static {
  strength(bearer, +1)
  chosen_discipline_level(bearer, self)
}
on leaves_play if self.last_bearer.is_vampire { send_to_torpor(vampire(self.last_bearer)) }
```

## library_card

A library card, not a crypt card.

```kotlin
self.library_card -> true or false
```

As in [Redeem the Lost Soul](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101577-redeem-the-lost-soul.vtes) and [Schuyler](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201252-schuyler.vtes):

```kotlin
effect {
  choose v: card in ash_heap(you) where not v.library_card {
    gain_pool(you, vampire(v).capacity / 2)
    remove_from_game(v)
  }
}
```

## linked

The Methuselah the card refers to (link).

```kotlin
self.linked -> a player
```

As in [Life Boon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101103-life-boon.vtes) and [Spying Mission](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101857-spying-mission.vtes):

```kotlin
on unlock_phase(any: true) if turn_player == self.linked {
static { redirect_victory_points(self.linked, you, 1) }
```

## locked

The card or minion is locked.

```kotlin
self.locked -> true or false
```

As in [Wake with Evening's Freshness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102137-wake-with-evening-s-freshness.vtes) and [Joseph DiGiaccomo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200722-joseph-digiaccomo.vtes):

```kotlin
tags wake
requires this.locked
replace until unlock_phase(you)
effect { wake(this) }
```

## marked

The minion the card refers to (mark).

```kotlin
self.marked -> a minion
```

As in [Smudge the Ignored](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201301-smudge-the-ignored.vtes) and [Blood Bond](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100194-blood-bond.vtes):

```kotlin
on diablerie if diablerist == self and self.younger_than(victim) { mark(self, self) }
static if self.marked == self { strength(self, +1) }
```

## marked_by_named

A card of that name in play refers to the card (mark): "a location can have only one Haunt".

```kotlin
self.marked_by_named(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Haunt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100893-haunt.vtes):

```kotlin
target l: card where l.in_play and l.has_tag(#location) and l.controller == you and not l.marked_by_named("Haunt")
```

## marked_card

The card the card refers to (mark), a minion or not.

```kotlin
self.marked_card -> a card
```

As in [Thanks for the Donation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101964-thanks-for-the-donation.vtes) and [Expulsion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102276-expulsion.vtes):

```kotlin
act other undirected { stealth(+1) }
mode [dom] {
  effect {
    put_in_play(self)
    choose c: card in contested() where c.controller == you { mark(self, c) }
  }
}
static { contest_paid_by(self.marked_card, you.prey) }
ability "burn" {
  act burn directed
  effect { burn(self) }
}
```

## marked_player

The Methuselah the card refers to (`mark_player`).

```kotlin
self.marked_player -> a player
```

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

## master_discipline

A Master: Discipline card ("+1 level of X and +1 capacity"): its statics give `master_discipline`.

```kotlin
self.master_discipline -> true or false
```

As in [Bima](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100160-bima.vtes) and [Basir](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200175-basir.vtes):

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

## minion_card

A library card played by a minion (action, modifier, reaction, combat, political action, equipment, ally, retainer).

```kotlin
self.minion_card -> true or false
```

As in [Direct Intervention](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100545-direct-intervention.vtes) and [Mistress Fanchon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200999-mistress-fanchon.vtes):

```kotlin
tags out_of_turn, cancel_as_played
when as_played if played.minion_card
effect { cancel(played, cost_paid: false) }
```

## mummy

An ally card whose text names it a mummy (Sutekh: "recruit a mummy ally").

```kotlin
self.mummy -> true or false
```

As in [Still the Mortal Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101871-still-the-mortal-flesh.vtes) and [Sutekh, The Dark God](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201327-sutekh-the-dark-god.vtes):

```kotlin
requires combat.opponent_of(this).is_ally or combat.opponent_of(this).younger_than(this)
requires not (combat.opponent_of(this).mummy or combat.opponent_of(this).of_kind("wraith") or combat.opponent_of(this).of_kind("zombie"))
mode [dom] {
  effect {
    either { maneuver() }
    or { press() }
  }
}
mode [DOM] {
  strike "burn the ally" {
    effect { if opponent.is_ally { burn(opponent) } }
  }
}
```

## name

The card's name.

```kotlin
self.name -> text in quotes
```

As in [Elizabeth Dimitros](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200414-elizabeth-dimitros.vtes) and [Victor Donaldson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201438-victor-donaldson.vtes):

```kotlin
static { for each v: vampire where v.name == "Hesha Ruhadze" { cannot_block_minion(v, self) } }
```

## of_kind

An ally or retainer of that kind ("mage", "wraith", "mortal"): the first words of its text.

```kotlin
self.of_kind(kind: string) -> true or false
```

- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`

As in [Paolo Sardenzo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201092-paolo-sardenzo.vtes) and [Parijat, the Dark Oracle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201726-parijat-the-dark-oracle.vtes):

```kotlin
on enters_play(any: true) if entering.of_kind("wraith") { may { gain_blood(self, 1) } }
static { clan_intercept(self, Giovanni, +1) }
```

## owner

Fixed at deck load.

```kotlin
self.owner -> a player
```

As in [Adhiambo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200013-adhiambo.vtes) and [Bujo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100265-bujo.vtes):

```kotlin
static during during_action if action.acting == self
    and (action.kind == equip and action.card.has_tag(#weapon) and action.card.owner == you or action.enters_combat) {
  stealth(self, +1)
}
```

## paid_blood_cost

The blood cost of a card being played as its minion pays it, with the cost changes of cards in play (Dragos: none for combat cards; Watenda pays what the opposing minion would, LSJ 20091124).

```kotlin
self.paid_blood_cost -> a number
```

As in [Watenda](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201464-watenda.vtes):

```kotlin
ability "cancel" {
  when as_played if self.in_combat and played.card_type == Combat and played.played_by != self and played.played_by.in_combat
  limit 1 per combat
  cost { burn_blood(self, played.paid_blood_cost + played.pool_cost) }
  effect { cancel(played) }
}
```

## path

The Sabbat Path the library card requires, "" for none (Sakura: "an action requiring the Path of Death and the Soul").

```kotlin
self.path -> text in quotes
```

As in [Sakura, The Merciless](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201771-sakura-the-merciless.vtes):

```kotlin
ability "unlock" {
  when after_resolution if action.acting == self and action.successful and whose_turn() == you
    and action.card.path == "Death and the Soul" and self.locked
  limit 1 per action
  cost { burn_blood(self, 1) }
  effect { unlock(self) }
}
```

## played_as_combat_in_action_by

The card was played by the minion as a combat card during the current action: a strike card, or a card of two types played in combat, not as an action modifier (Henry Taylor, LSJ 20031221).

```kotlin
self.played_as_combat_in_action_by(minion: minion) -> true or false
```

- `minion`: a minion

As in [Henry Taylor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200590-henry-taylor.vtes) and [Marthe Dizier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200942-marthe-dizier.vtes):

```kotlin
on action_resolved {
  may {
    choose c: card in ash_heap(you) where c.card_type == Combat and c.played_as_combat_in_action_by(self) { move_to_library(c) }
  }
}
```

## played_by

The minion playing the card, as it is played.

```kotlin
self.played_by -> a minion
```

As in [Death Seeker](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100510-death-seeker.vtes) and [Guillermo Arsuaga](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200546-guillermo-arsuaga.vtes):

```kotlin
tags cancel_as_played
limit 1 per round per minion
when as_played if played.played_by == opponent and played.card_type == Combat
effect { cancel(played, cost_paid: false) }
```

## played_by_player

The Methuselah who played the card (Shadow of Taint: "a card played by another Methuselah").

```kotlin
self.played_by_player -> a player
```

As in [Victor Donaldson](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201438-victor-donaldson.vtes) and [Threading the Path of Orpheus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101977-threading-the-path-of-orpheus.vtes):

```kotlin
on card_cancelled if played.name == "Golconda: Inner Peace" and played.played_by_player == you {
  may {
    move_to_library(played)
    shuffle(library(you))
  }
}
```

## played_in_action_by

The card was played by the minion during the current action (Henry Taylor, The Art of Memory).

```kotlin
self.played_in_action_by(minion: minion) -> true or false
```

- `minion`: a minion

As in [The Art of Memory](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100097-art-of-memory-the.vtes) and [Massassi's Honor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101186-massassi-s-honor.vtes):

```kotlin
requires this.black_hand
when action_announced if action.acting == this
tags removed_after_play
effect {
  on action_resolved if action.successful {
    may {
      choose c: card in ash_heap(you) where c.played_in_action_by(this) { move_to_hand(c) }
    }
    discard_down(you)
  }
}
```

## played_requiring

The card, in the mode it is played in, requires the Discipline: Anesthetic Touch played with Obeah does not, though another mode does (Hide the Mind, PIB 20130704).

```kotlin
self.played_requiring(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Hide the Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100921-hide-the-mind.vtes) and [Iron Heart](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101009-iron-heart.vtes):

```kotlin
mode [obf][COMBAT] {
  when as_played if played.card_type == Combat and played.played_requiring([aus]) and played.played_by == opponent
  effect { cancel(played, cost_paid: false) }
}
mode [OBF][ACTION MODIFIER] {
  when as_played if played.card_type == Reaction and played.played_requiring([aus])
  effect { cancel(played, cost_paid: false) }
}
```

## pool_cost

The card's pool cost, after cost changes not limited to cards played (LSJ 20040701).

```kotlin
self.pool_cost -> a number
```

As in [Kindred Segregation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101053-kindred-segregation.vtes) and [Up Yours!](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102083-up-yours.vtes):

```kotlin
passes {
  for each a: minion where a.is_ally {
    either by a.controller { burn_pool(a.controller, a.pool_cost) } or { burn(a) }
  }
}
```

## printed_level

The crypt card's printed level of the Discipline: 0, 1 basic, 2 superior (Soul Scan: "a younger vampire without Obfuscate").

```kotlin
self.printed_level(discipline: discipline) -> a number
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Soul Scan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101835-soul-scan.vtes):

```kotlin
choose v: card in crypt(you) where v.crypt_capacity < this.capacity and v.printed_level([obf]) == 0 {
choose v: card in crypt(you) where v.crypt_capacity < this.capacity and v.printed_level([obf]) <= 1 {
```

## printed_life

The starting life printed on an ally or retainer card, wherever it is (Ghost-Eater).

```kotlin
self.printed_life -> a number
```

As in [Ghost-Eater](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100816-ghost-eater.vtes):

```kotlin
requires this.clan == Harbinger_of_Skulls
act hunt undirected { stealth(+1) }
target m: card in ash_heaps() where m.burned_since_turn_of(you)
  and (m.card_type == Vampire or m.card_type == Ally or m.card_type == Retainer)
effect {
  if m.card_type == Vampire { gain_blood(this, m.crypt_capacity) } else { gain_blood(this, m.printed_life) }
  remove_from_game(m)
}
```

## puts_itself_in_play

The card's effect puts it in play, where it may act on a vampire later (Form of Corruption: Resilient Mind is played as it is, LSJ 20031223).

```kotlin
self.puts_itself_in_play -> true or false
```

As in [Treat the Sick Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102016-treat-the-sick-mind.vtes) and [Resilient Mind](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101609-resilient-mind.vtes):

```kotlin
when as_played if played.played_by_player != you and played.puts_itself_in_play
```

## redirects

The card changes the target of a bleed (Terra Incognita: "a card that would retarget a bleed").

```kotlin
self.redirects -> true or false
```

As in [Two Wrongs](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102052-two-wrongs.vtes) and [Terra Incognita](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101959-terra-incognita.vtes):

```kotlin
tags out_of_turn, trifle
when blocks_declined if action.kind == bleed and action.target == you and action.acting.controller != you.predator
effect {
  change_target(action, action.acting.controller.prey)
  put_in_play(self)
}
on card_being_played if played.redirects {
  cancel(played)
  burn(self)
}
on action_resolved { burn(self) }
on turn_ends { burn(self) }
```

## requires_any_discipline

The card requires a Discipline, any (Veil of Darkness).

```kotlin
self.requires_any_discipline -> true or false
```

As in [Kaiser](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201802-kaiser.vtes) and [Reliquary: Biague](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101597-reliquary-biague.vtes):

```kotlin
ability "reduce" {
  when during_action if self.ready and action.kind == bleed and action.target == you
  limit 1 per action
  cost { choose c: card in hand(you) where c.requires_any_discipline { discard(c) } }
  effect { bleed(-1) }
}
```

## requires_clan

A library card requiring the clan (its clan trait: Nosferatu Performance Art's "a location that requires a Toreador"); with no clan, any clan: Al-Ashrad's "a location requiring a clan").

```kotlin
self.requires_clan(clan: clan?) -> true or false
```

- `clan`: a clan, can be left out

As in [Keegan](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201659-keegan.vtes) and [Maureen, Dark Priestess](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200964-maureen-dark-priestess.vtes):

```kotlin
ability "unlock" {
  when after_resolution if action.acting == self and action.successful and action.card.requires_clan(Gangrel)
  limit 1 per turn
  effect { unlock(self) }
}
```

## requires_discipline

The card requires the Discipline, at any level (Dr. John Dee: "a card requiring Thaumaturgy").

```kotlin
self.requires_discipline(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Alexa Draper](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201529-alexa-draper.vtes) and [Yewon Ong](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201716-yewon-ong.vtes):

```kotlin
ability "+1 vote" {
  when polling if self.ready
  limit 1 per referendum
  cost { choose c: card in hand(you) where c.requires_discipline([dom]) { discard(c) } }
  effect { votes(self, 1) }
}
```

## requires_imbued

The card requires an imbued, a creed or a virtue (Unity).

```kotlin
self.requires_imbued -> true or false
```

As in [Unity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102074-unity.vtes):

```kotlin
choose c: card in ash_heap(you) where c.requires_imbued {
choose d: card in ash_heap(you) where d.requires_imbued { move_to_library(d) }
```

## requires_sect

The card requires a minion of that sect ("requiring an Anarch").

```kotlin
self.requires_sect(sect: sect) -> true or false
```

- `sect`: a sect

As in [Gabriel Tremblay](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201527-gabriel-tremblay.vtes) and [Garibaldi-Meucci Museum](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100809-garibaldi-meucci-museum.vtes):

```kotlin
static { stealth(self, -1) }
ability "strength" {
  when combat if combat.involves(self)
  limit 1 per combat
  cost { choose c: card in hand(you) where c.requires_sect(Anarch) { discard(c) } }
  effect { lasting combat { strength(self, +1) } }
}
```

## requires_title

The card's text requires a titled vampire or a title (Confusion of the Eye \[OBF\]).

```kotlin
self.requires_title -> true or false
```

As in [Confusion of the Eye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100406-confusion-of-the-eye.vtes):

```kotlin
mode [obf] {
  when during_action if action.kind == bleed and action.target == you
    and (action.acting.is_ally or action.acting.is_vampire and action.acting.younger_than(this))
  effect { bleed(action.acting, -1) }
}
mode [OBF] {
  when before_votes_cast if not referendum.auto_pass
  effect {
    cannot_vote(action.acting)
    if referendum.card.requires_title { fail_referendum() }
  }
}
```

## strike_aggravated

A weapon's regular strike inflicts aggravated damage, unconditional effects only (LSJ 20020729).

```kotlin
self.strike_aggravated -> true or false
```

As in [Illegal Search and Seizure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100951-illegal-search-and-seizure.vtes) and [Concealed Weapon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100392-concealed-weapon.vtes):

```kotlin
target w: card where w.has_tag(#weapon) and (w.pool_cost > 2 or w.strike_aggravated or w.strike_damage > 3)
effect {
  let b = w.bearer
  burn(w)
  damage(b, 1, unpreventable: true)
}
```

## strike_card

The card, in the mode played, is a strike card: it has a strike (Evil Eye: "a strike card played by the opposing minion").

```kotlin
self.strike_card -> true or false
```

As in [Charismatic Aura](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100333-charismatic-aura.vtes) and [Hall of Mirrors](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100879-hall-of-mirrors.vtes):

```kotlin
mode [aus][pre] {
  limit 1 per round per minion
  when as_played if played.played_by == opponent and (played.strike_card or played.has_tag(#grapple))
  cost { burn_blood(this, 1) }
  effect { cancel(played, cost_paid: false) }
}
mode [AUS][PRE] {
  strike "combat ends" { effect { end_combat() } }
}
```

## strike_damage

A weapon's damage with a regular strike against a generic opponent: for a weapon on a minion, as its bearer would strike with it (strength+N, the weapon's bonuses in this combat: Illegal Search and Seizure, RTR 19980623); for one not in play, without strength or other bonuses (Concealed Weapon, LSJ 20020821).

```kotlin
self.strike_damage -> a number
```

As in [Illegal Search and Seizure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100951-illegal-search-and-seizure.vtes) and [Concealed Weapon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100392-concealed-weapon.vtes):

```kotlin
target w: card where w.has_tag(#weapon) and (w.pool_cost > 2 or w.strike_aggravated or w.strike_damage > 3)
effect {
  let b = w.bearer
  burn(w)
  damage(b, 1, unpreventable: true)
}
```

## takes_control

The card's effect takes control of a minion (React with Conviction).

```kotlin
self.takes_control -> true or false
```

As in [React with Conviction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101557-react-with-conviction.vtes):

```kotlin
ability "control" {
  when as_played if played.takes_control and played.targets(bearer)
  cost { burn(self) }
  effect { cancel(played, cost_paid: false) }
}
ability "cancel" {
  when as_played if (played.targets(bearer) or played.strike_card and bearer.in_combat and played.played_by != bearer)
    and (played.requires_discipline([chi]) or played.requires_discipline([dem]) or played.requires_discipline([dom])
    or played.requires_discipline([pre]) or played.requires_discipline([ser]))
    and (played.card_type == Action or played.card_type == Combat)
  cost { burn(self) }
  effect { cancel(played, cost_paid: false) }
}
```

## targetable

The current action may target the minion (Secure Haven, Veneficti): an action that acts on several has no effect on the ones it cannot target (Jaroslav Pascek, RTR 20080808).

```kotlin
self.targetable -> true or false
```

As in [Jaroslav Pascek](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200678-jaroslav-pascek.vtes) and [Edged Illusion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100615-edged-illusion.vtes):

```kotlin
static { intercept(self, +1) }
static { strike_damage(self, +2, melee_only: true) }
ability "damage" {
  act other directed at m: methuselah where m == you.prey
  requires this == self
  effect { for each v: vampire where v.controller == you.prey and v.ready and v.sect == Sabbat and v.targetable { damage(v, 1) } }
}
```

## targets

The card, as it is played, has the minion or card among its targets ("a frenzy card played on this vampire": Devil-Channel: Hands, Invoking the Beast).

```kotlin
self.targets(card: card) -> true or false
```

- `card`: a card

As in [Predator's Communion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101477-predator-s-communion.vtes) and [Devil-Channel: Back](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100537-devil-channel-back.vtes):

```kotlin
when as_played if played.has_tag(#frenzy) and played.targets(this)
```

## targets_card_of

The card, as it is played, has a card the Methuselah controls among its targets (Esprit de Corps: "that would target you (or a card you control)").

```kotlin
self.targets_card_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Meditative Grove](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102252-meditative-grove.vtes) and [Esprit de Corps](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100663-esprit-de-corps.vtes):

```kotlin
tags unique, location, hunting_ground
ability "blood" {
  when unlock_phase(you)
  limit 1 per turn
  limit 1 per turn per minion shared hunting_ground
  target v: vampire where v.controller == you and v.ready and v.clan == Salubri
  effect { gain_blood(v, 1) }
}
ability "cancel" {
  when as_played if played.has_tag(#frenzy) and played.targets_card_of(you)
  cost { lock(self) }
  effect { cancel(played, cost_paid: true) }
}
```

## targets_tagged_of

The card, as it is played, has a card the Methuselah controls with that tag among its targets (Mobile HQ, Operation Antigen).

```kotlin
self.targets_tagged_of(player: methuselah, tag: tag) -> true or false
```

- `player`: a player
- `tag`: a tag, as #gun

As in [Mobile HQ, Operation Antigen](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102242-mobile-hq-operation-antigen.vtes):

```kotlin
when as_played if played.card_type == Action and played.targets_tagged_of(you, #operation_antigen)
```

## unique

The card is unique (an attribute: [design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md), Unique cards and contests).

```kotlin
self.unique -> true or false
```

As in [Hesha Ruhadze](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201591-hesha-ruhadze.vtes) and [Dark Web Procurer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102235-dark-web-procurer.vtes):

```kotlin
static {
  for each e: card where e.bearer == self and e.card_type == Equipment and e.unique { bleed(self, +1) }
}
```

## unlocked_at_turn_start

The minion was ready and unlocked as its controller's turn began, before the unlock phase unlocked anything (Dr. Jest). Read in that turn.

```kotlin
self.unlocked_at_turn_start -> true or false
```

As in [Dr. Jest](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200375-dr-jest.vtes) and [Bartholomew](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200172-bartholomew.vtes):

```kotlin
ability "random discard" {
  when unlock_phase(you) if self.unlocked_at_turn_start
  limit 1 per turn
  effect { discard_random(hand(you.prey), 1) }
}
```

## was_placeholder

The card is in an ash heap, burned while it stood for something else (Khazar's Diary's wraith): no ally for Pressing Flesh (LSJ 20100325-2).

```kotlin
self.was_placeholder -> true or false
```

As in [Pressing Flesh](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101481-pressing-flesh.vtes):

```kotlin
target a: card in ash_heaps() where a.burned_from_play and not a.was_placeholder
target a: card in ash_heaps() where a.burned_from_play and not a.was_placeholder
```
