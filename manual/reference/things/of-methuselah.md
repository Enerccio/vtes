---
label: Of a player
order: 98
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a player

A player: `you`, `you.prey`, `v.controller`.

## action_modifiers_in_hand

Action modifier cards in the Methuselah's hand (Glare of Lies \[AUS\]\[OBE\]).

```kotlin
you.action_modifiers_in_hand -> a number
```

As in [Glare of Lies](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100835-glare-of-lies.vtes):

```kotlin
when during_action if action.kind == bleed and action.target == you
mode [aus][obe] {
  effect { look_at_hand(you, action.acting.controller) }
}
mode [AUS][OBE] {
  effect {
    look_at_hand(you, action.acting.controller)
    bleed(0 - action.acting.controller.action_modifiers_in_hand)
  }
}
```

## actions_this_turn

Actions the Methuselah's minions announced this turn (Loner).

```kotlin
you.actions_this_turn -> a number
```

As in [Loner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101121-loner.vtes) and [NSA Trio](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101306-nsa-trio.vtes):

```kotlin
tags archetype
target v: vampire where v.controller == you and v.ready and not v.has_tagged(#archetype)
effect { put_on(self, v) }
on influence_phase(you) if bearer.ready and bearer.succeeded_this_turn and you.actions_this_turn == bearer.actions_this_turn {
  gain_blood(bearer, 1)
}
```

## allies_and_retainers

Allies and retainers the Methuselah controls (War Ghoul).

```kotlin
you.allies_and_retainers -> a number
```

As in [The Vozhd of Sofia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102267-vozhd-of-sofia-the.vtes) and [The Vozhd of Gravesend](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102363-vozhd-of-gravesend-the.vtes):

```kotlin
if you.allies_and_retainers <= 1 { burn(self) } else {
```

## bleeds_blocked

How many bleed actions of the Methuselah's minions have been blocked this game (Dream World \[PRE\]: "until a bleed action is blocked", compared with the count as it was played).

```kotlin
you.bleeds_blocked -> a number
```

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

## contests_with

The Methuselah is contesting a card with the other: each has a contested copy of the same card (Clio's Kiss: "a Methuselah who is contesting a card with you"). vampire: a vampire.

```kotlin
you.contests_with(other: methuselah, vampire: bool?) -> true or false
```

- `other`: a player
- `vampire`: true or false, can be left out

As in [Clio's Kiss](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100359-clio-s-kiss.vtes):

```kotlin
act other directed at m: methuselah where m != you and m.contests_with(you) { stealth(+1) }
act other directed at m: methuselah where m != you and m.contests_with(you, vampire: true) { stealth(+1) }
```

## controls_named

The Methuselah controls a vampire of that name, ready or in torpor (Betrayer); ready: in the ready region only (Edith Blount: "if Enid Blount is in your ready region").

```kotlin
you.controls_named(name: string, ready: bool?) -> true or false
```

- `name`: the name of a card, exactly as it is printed
- `ready`: true or false, can be left out

As in [Rose Abawi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201650-rose-abawi.vtes) and [Tegyrius, Vizier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201654-tegyrius-vizier.vtes):

```kotlin
static if you.controls_named("Mithras") { bleed(self, +1) }
```

## controls_prince_of

The Methuselah controls the prince of the city, a ready vampire holding that title uncontested (The Louvre, Paris: "if you control the Prince of Paris").

```kotlin
you.controls_prince_of(city: string) -> true or false
```

- `city`: the name of a city

As in [The Louvre, Paris](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101127-louvre-paris-the.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability "lock" {
  when any_time
  cost { lock(self) }
  target v: minion where v.ready and not v.locked and (v.clan == Toreador or you.controls_prince_of("Paris"))
  effect { lock(v) }
}
ability "steal" {
  act other directed
  requires this.controller != self.controller
  effect { take_control(self, this.controller) }
}
```

## controls_tagged

Cards with the tag in play that the Methuselah controls ("while you control no locations": Neserian).

```kotlin
you.controls_tagged(tag: tag) -> a number
```

- `tag`: a tag, as #gun

As in [Neserian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201678-neserian.vtes) and [Can't Take it with You](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100289-can-t-take-it-with-you.vtes):

```kotlin
static if you.controls_tagged(#location) == 0 { bleed(self, -1) }
static if you.controls_tagged(#location) >= 1 { standing_votes(self, 1) }
```

## controls_type

Cards of the type in play that the Methuselah controls (Can't Take it with You: equipment, retainers).

```kotlin
you.controls_type(type: card_type) -> a number
```

- `type`: a card type

As in [Preston Varrick](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201133-preston-varrick.vtes) and [Can't Take it with You](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100289-can-t-take-it-with-you.vtes):

```kotlin
static during during_action if action.acting == self and action.kind == bleed
    and action.target.controls_type(Ally) >= 1 { bleed(self, +1) }
```

## copies_controlled

Copies of the card (by name) the Methuselah controls in play.

```kotlin
you.copies_controlled(card: card) -> a number
```

- `card`: a card

As in [Creeping Sabotage](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102213-creeping-sabotage.vtes) and [Visit from the Capuchin](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102126-visit-from-the-capuchin.vtes):

```kotlin
requires X == you.copies_controlled(self)
act other undirected { stealth(+1) }
effect { put_in_play(self) }
on unlock_phase(you) { burn_pool(you.prey, 1) }
ability "burn" {
  act other directed
  requires this.controller != self.controller
  effect { burn(self) }
}
```

## exempt_from

The Methuselah ignores the card's effects (exempt).

```kotlin
you.exempt_from(card: card) -> true or false
```

- `card`: a card

As in [Recalled to the Founder](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101566-recalled-to-the-founder.vtes):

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

## failed_bleed_since_turn_of

A minion the Methuselah controlled attempted a bleed action that was not a successful bleed (blocked, ended, or for 0) since the other Methuselah's last turn (Donatien).

```kotlin
you.failed_bleed_since_turn_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Donatien](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200367-donatien.vtes):

```kotlin
static { bleed(self, +1) }
ability "bleed" {
  act bleed directed at m: methuselah where m != you and m.failed_bleed_since_turn_of(you)
  requires this == self
}
```

## hand_size

Hand size with every modifier.

```kotlin
you.hand_size -> a number
```

As in [Jara Drory](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200677-jara-drory.vtes):

```kotlin
ability "look" {
  when unlock_phase(you) if you.predator.hand_size >= 1
  limit 1 per turn
  effect {
    let c = random_card(hand(you.predator))
    look_at(you, c)
    may {
      burn_blood(self, 1)
      choose d: card in ash_heap(you.predator) {
        together { move_to_ash_heap(c); move_to_hand(d) }
      }
    }
  }
}
```

## has_edge

The Methuselah has the Edge.

```kotlin
you.has_edge -> true or false
```

As in [Urraca](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201417-urraca.vtes) and [Anxo Vilela](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201740-anxo-vilela.vtes):

```kotlin
static if you.has_edge { bleed(self, +1) }
```

## hunted_since_turn_of

A vampire the Methuselah controls hunted successfully since that Methuselah's last turn (Songs of the Distant Vitae \[QUI\]).

```kotlin
you.hunted_since_turn_of(player: methuselah) -> true or false
```

- `player`: a player

As in [Songs of the Distant Vitae](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101828-songs-of-the-distant-vitae.vtes):

```kotlin
mode [qui] {
  act other directed { stealth(+1) }
  target v: vampire where v.ready and v.diablerized_since_turn_of(you)
  effect { send_to_torpor(v); burn_blood(v, 2) }
}
mode [QUI] {
  act bleed directed { stealth(+1) }
}
static during during_action if action.card == self and action.kind == bleed
  and action.target.hunted_since_turn_of(you) { bleed(action.acting, +1) }
```

## imbued_in_play

1 if any Methuselah controls a ready imbued, else 0 (Blood Cult Awareness Network: "requires a ready imbued in play"); the same for every Methuselah.

```kotlin
you.imbued_in_play -> a number
```

As in [Blood Cult Awareness Network](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100198-blood-cult-awareness-network.vtes):

```kotlin
tags inquisition
requires you.imbued_in_play > 0
effect { put_in_play(self) }
static during during_action if action.brings_vampire and you.imbued_in_play > 0 {
  stealth(action.acting, -1)
  action_cost(action.acting, 1)
}
```

## infernal_vampires

Infernal vampires the Methuselah controls, ready or in torpor (Infernal Servitor: "if you control no infernal vampires").

```kotlin
you.infernal_vampires -> a number
```

As in [Infernal Servitor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100981-infernal-servitor.vtes):

```kotlin
tags unique, demon, acts_when_recruited
requires this.infernal
on action_resolved if action.acting == self and action.successful { remove_from_game(self) }
on minion_burned if you.infernal_vampires == 0 { remove_from_game(self) }
mode [dai] {
}
mode [DAI] {
  static {
    play_as_vampire(self, [dai])
    play_as_vampire(self, [obf])
  }
}
```

## locked_minions

Locked minions the Methuselah controls, ready or in torpor (Elen Kamjian).

```kotlin
you.locked_minions -> a number
```

As in [Elen Kamjian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201585-elen-kamjian.vtes):

```kotlin
static if you.locked_minions >= 1 { must_bleed(self, basic: true) }
static during during_action if action.acting == self and action.kind == bleed and you.locked_minions >= 1 { bleed(self, +1) }
```

## marked_by_named

A card of that name in play has the Methuselah marked (`mark_player`): "a Methuselah may be chosen for only one Hand Intervention at a time".

```kotlin
you.marked_by_named(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Hand Intervention](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100881-hand-intervention.vtes) and [Shatter the Gate](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101757-shatter-the-gate.vtes):

```kotlin
requires this.titled and this.sect == Sabbat
terms { choose m: methuselah where not m.marked_by_named("Hand Intervention") }
passes {
  put_in_play(self)
  mark_player(self, m)
}
static { hand_size(self.marked_player, -1) }
ability "burn" {
  when any_time
  by self.marked_player
  cost { burn_edge(self.marked_player) }
  effect { burn(self) }
}
```

## minion_count

Minions the Methuselah controls.

```kotlin
you.minion_count -> a number
```

As in [Anarchist Uprising](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100059-anarchist-uprising.vtes) and [Ancilla Empowerment](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100065-ancilla-empowerment.vtes):

```kotlin
passes {
  for each m: methuselah { burn_pool(m, m.minion_count) }
}
```

## oldest_capacity

The highest capacity among the ready vampires the Methuselah controls (of the clan, if given); 0 with none (Brujah Debate: "one of the oldest Brujah they control").

```kotlin
you.oldest_capacity(clan: clan?) -> a number
```

- `clan`: a clan, can be left out

As in [Haqim's Law: Leadership](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100885-haqim-s-law-leadership.vtes) and [Benedict Giovanni, Agent](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200189-benedict-giovanni-agent.vtes):

```kotlin
act other undirected { stealth(+1) }
effect {
  for each m: methuselah where m.oldest_capacity(clan: Assamite) >= 1
    and m.oldest_capacity(clan: Assamite) == oldest_ready_capacity(Assamite) { gain_pool(m, 2) }
}
```

## others_control_kind

Another Methuselah controls a minion of the kind (Glass Walker Pact: a werewolf).

```kotlin
you.others_control_kind(kind: string) -> true or false
```

- `kind`: a kind of ally or retainer, as the first sentence of its text names it, such as `"animal"`, `"changeling"`, `"demon"`, `"dhampir"`, `"gargoyle creature"`, `"ghoul"`, `"mage"`, `"mortal"`, `"mummy"`, `"werewolf"`, `"wraith"`, `"zombie"`

As in [Glass Walker Pact](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100837-glass-walker-pact.vtes):

```kotlin
on state_check if you.others_control_kind("werewolf") { burn(self) }
```

## ousted

The Methuselah has been ousted.

```kotlin
you.ousted -> true or false
```

As in [Lutz von Hohenzollern](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200890-lutz-von-hohenzollern.vtes) and [The Return to Innocence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101620-return-to-innocence-the.vtes):

```kotlin
static { bleed(self, +2) }
on referendum_resolved if self.ready and referendum.political and referendum.passed {
  if not you.ousted { burn_pool(you.prey, 1) }
}
```

## played_master_from_hand

The Methuselah played a master card from hand in their master phase this turn (Winchester Mansion).

```kotlin
you.played_master_from_hand -> true or false
```

As in [Winchester Mansion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102184-winchester-mansion.vtes):

```kotlin
tags unique, location, not_equipment_in_play
static { discipline(bearer, [DEM]) }
on master_phase_ends if not you.played_master_from_hand { burn_blood(bearer, 1) }
```

## played_named_last_turn

The Methuselah played a card of that name during their previous turn (Hanging Fermata).

```kotlin
you.played_named_last_turn(name: string) -> true or false
```

- `name`: the name of a card, exactly as it is printed

As in [Hanging Fermata](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100883-hanging-fermata.vtes):

```kotlin
tags out_of_turn, any_turn
requires not you.played_named_last_turn("Hanging Fermata")
when influence_phase(you)
effect { for each c: card where c.name == "Choir" and c.controller == you and c.in_play { add_counters(c, 1, kind: "fermata") } }
```

## pool

The Methuselah's pool.

```kotlin
you.pool -> a number
```

As in [Devorah](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201748-devorah.vtes) and [Branimira](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201667-branimira.vtes):

```kotlin
static if you.pool <= 5 { stealth(self, +1) }
```

## predator

The Methuselah's predator.

```kotlin
you.predator -> a player
```

As in [Khin Aye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201760-khin-aye.vtes) and [Donald Cargill](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200365-donald-cargill.vtes):

```kotlin
static if you.predator.ready_minions > you.ready_minions { hand_size(you, +1) }
```

## prey

The Methuselah's prey.

```kotlin
you.prey -> a player
```

As in [Agaitas, The Scholar of Antiquities](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200019-agaitas-the-scholar-of-antiquities.vtes) and [Üresség](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201775-uresseg.vtes):

```kotlin
static { replacement_source(you, you.prey, face_up: true) }
```

## ready_clans

The number of clans the Methuselah's ready vampires belong to (Diversity).

```kotlin
you.ready_clans -> a number
```

As in [Diversity](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100564-diversity.vtes):

```kotlin
passes { for each m: methuselah { gain_pool(m, m.ready_clans) } }
```

## ready_imbued

Ready imbued the Methuselah controls ("Requires a ready imbued").

```kotlin
you.ready_imbued -> a number
```

As in [Earl "Shaka74" Deams](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200397-earl-shaka74-deams.vtes) and [The Church of Vindicated Faith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100348-church-of-vindicated-faith-the.vtes):

```kotlin
static during during_action if action.acting == self and not action.enters_combat { stealth(self, +1) }
on unlock_phase(you) if you.ready_imbued > 2 { burn_conviction(self, 1) }
```

## ready_minions

Ready minions the Methuselah controls (Shahid).

```kotlin
you.ready_minions -> a number
```

As in [Khin Aye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201760-khin-aye.vtes) and [Shahid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201273-shahid.vtes):

```kotlin
static if you.predator.ready_minions > you.ready_minions { hand_size(you, +1) }
```

## ready_unlocked_minions

Ready unlocked minions the Methuselah controls (Codex of the Edenic Groundskeepers).

```kotlin
you.ready_unlocked_minions -> a number
```

As in [Codex of the Edenic Groundskeepers](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100374-codex-of-the-edenic-groundskeepers.vtes):

```kotlin
tags unique
static during during_action if action.acting == bearer and action.kind == bleed { stealth(bearer, -2) }
ability "bleed" {
  act bleed directed {
    if action.target.ready_unlocked_minions == 0 { bleed(+3) }
  }
  requires this == bearer
  cost { burn_blood(bearer, 1) }
}
```

## ready_vampires

Ready vampires the Methuselah controls, of the clan, sect and title if given, unique ones only if unique is true ("Requires a ready Anarch"); titled: only titled ones (Vasantasena: "controlling no ready titled vampire"); `younger_than`: only vampires younger than that one (Stravinsky); `black_hand`, seraph: only those (Black Hand cards); `min_capacity`: only those of that capacity or more (Leadership Vacuum); infernal: only infernal ones (Xeper); path: only Sabbat vampires following that Path (Privileged Position); torpor: those in torpor too (Marijava Thuggee: "the number of Black Hand vampires you control").

```kotlin
you.ready_vampires(
    clan: clan?,
    sect: sect?,
    title: title?,
    unique: bool?,
    titled: bool?,
    younger_than: minion?,
    black_hand: bool?,
    seraph: bool?,
    min_capacity: int?,
    unlocked: bool?,
    infernal: bool?,
    path: string?,
    torpor: bool?) -> a number
```

- `clan`: a clan, can be left out
- `sect`: a sect, can be left out
- `title`: a title, can be left out
- `unique`: true or false, can be left out
- `titled`: true or false, can be left out
- `younger_than`: a minion, can be left out
- `black_hand`: true or false, can be left out
- `seraph`: true or false, can be left out
- `min_capacity`: a number, can be left out
- `unlocked`: true or false, can be left out
- `infernal`: true or false, can be left out
- `path`: a Sabbat Path, can be left out, one of `"Caine"`, `"Cathari"`, `"Death and the Soul"`, `"Power and the Inner Voice"`
- `torpor`: true or false, can be left out

As in [Damian](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201747-damian.vtes) and [Fabrizia Contreraz](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200452-fabrizia-contreraz.vtes):

```kotlin
static if you.ready_vampires(title: cardinal) >= 1 { bleed(self, +1) }
```

## torpor_vampires

Vampires in torpor the Methuselah controls (Dragonbound, Augury of Doom).

```kotlin
you.torpor_vampires -> a number
```

As in [Perpetual Care](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101391-perpetual-care.vtes) and [Dragonbound](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100581-dragonbound.vtes):

```kotlin
passes {
  for each m: methuselah { burn_pool(m, 2 * m.torpor_vampires) }
}
```

## used_discard_action

It is the Methuselah's turn and they have used a discard phase action this discard phase (Count Jocalo).

```kotlin
you.used_discard_action -> true or false
```

As in [Count Jocalo](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200294-count-jocalo.vtes):

```kotlin
static { bleed(self, +1); hand_size(you, +1) }
on discard_phase_ends(any: true) if self.ready and (turn_player == you.prey or turn_player == you.predator)
  and turn_player.used_discard_action {
  may { look_at_hand(you, turn_player) }
}
```

## vampire_count

Vampires the Methuselah controls, ready or in torpor (of the clan, if given; not of the sect `not_sect`: Judgment: Camarilla Segregation's "a non-Camarilla vampire").

```kotlin
you.vampire_count(clan: clan?, not_sect: sect?) -> a number
```

- `clan`: a clan, can be left out
- `not_sect`: a sect, can be left out

As in [Treaty of Tyre Enforced](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102019-treaty-of-tyre-enforced.vtes) and [Al-Muntathir, God's Witness](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200038-al-muntathir-god-s-witness.vtes):

```kotlin
passes { for each m: methuselah { burn_pool(m, m.vampire_count(Assamite) + 1) } }
```

## vampires_with

Vampires the Methuselah controls with capacity at least `min_capacity` and at most `max_capacity`, ready ones only if `ready_only`.

```kotlin
you.vampires_with(min_capacity: int?, max_capacity: int?, ready_only: bool?, sect: sect?) -> a number
```

- `min_capacity`: a number, can be left out
- `max_capacity`: a number, can be left out
- `ready_only`: true or false, can be left out
- `sect`: a sect, can be left out

As in [Political Stranglehold](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101417-political-stranglehold.vtes) and [Tithings](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101986-tithings.vtes):

```kotlin
limit 1 per game per name
passes {
  for each m: methuselah { gain_pool(m, 3 * m.vampires_with(min_capacity: 8)) }
}
```

## vampires_with_counters

The Methuselah's vampires with counters of that kind (The Path of Lilith).

```kotlin
you.vampires_with_counters(kind: string) -> a number
```

- `kind`: the name of the counters: any word, the same wherever the card speaks of them

As in [The Path of Lilith](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101363-path-of-lilith-the.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
on goes_to_torpor if vampire.combat_opponent.controller == you
  and vampire.combat_opponent.is_vampire and vampire.combat_opponent.sect != Camarilla and not self.locked {
  may { lock(self); add_counters(vampire, 1, kind: "torture") }
}
on unlock_phase(you) {
  for each m: methuselah where m.vampires_with_counters("torture") >= 1 { burn_pool(m, 1) }
}
ability "burn" {
  act other directed
  effect { burn(self) }
}
on leaves_play { for each v: vampire where v.counters_of("torture") >= 1 { set_counters(v, 0, kind: "torture") } }
```

## victory_points

The Methuselah's whole victory points.

```kotlin
you.victory_points -> a number
```

As in [The Bitter and Sweet Story](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100163-bitter-and-sweet-story-the.vtes) and [Gambit Accepted](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100799-gambit-accepted.vtes):

```kotlin
static { for each m: methuselah { hand_size(m, 2 * m.victory_points) } }
```

## vp_since_turn_of

The Methuselah gained a victory point since the other's last turn (Lextalionis: "since your last turn"): from the end of that one's previous turn to now.

```kotlin
you.vp_since_turn_of(methuselah: methuselah) -> true or false
```

- `methuselah`: a player

As in [Lextalionis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101099-lextalionis.vtes):

```kotlin
terms { choose m: methuselah where m.vp_since_turn_of(you) }
passes {
  for each n: minion where n.controller == m {
    lock(n)
    lasting next_unlock { does_not_unlock(n) }
  }
}
```
