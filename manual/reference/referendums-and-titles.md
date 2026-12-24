---
label: Referendums, titles and contests
order: 79
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Referendums, titles and contests

Votes and ballots, what happens to a referendum, blood hunts, titles, and contested cards.

Used most: [title](#title), [votes](#votes), [standing_votes](#standing_votes), [cannot_vote](#cannot_vote), [gain_votes](#gain_votes), [abstain](#abstain), [lose_title](#lose_title), [no_blood_hunt](#no_blood_hunt), [coerce_votes](#coerce_votes), [cancel_blood_hunt](#cancel_blood_hunt).

## Effects

Something happens, once.

### abstain

The vampire abstains: its cast votes and ballots are cancelled.

```kotlin
abstain(minion: minion)
```

- `minion`: a minion

As in [Conflict of Interests](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100404-conflict-of-interests.vtes) and [Irregular Protocol](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101010-irregular-protocol.vtes):

```kotlin
when polling
target v: vampire where v.ready and v.clan == this.clan
effect { abstain(v) }
```

### call_blood_hunt

A blood hunt referendum is called on the vampire at once, as after a diablerie but with no diablerie (Abactor: "independent of the action, just as if they had committed diablerie").

```kotlin
call_blood_hunt(vampire: minion)
```

- `vampire`: a minion

As in [Abactor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100004-abactor.vtes):

```kotlin
act hunt undirected { stealth(+1) }
effect {
  let before = this.blood
  gain_blood(this, 5)
  if this.blood > before { call_blood_hunt(this) }
}
```

### cancel_blood_hunt

The passed blood hunt that would burn a vampire is cancelled: the vampire is not burned (Absolution of the Diabolist, in the `blood_hunt_burns` window).

```kotlin
cancel_blood_hunt()
```

As in [Count Zaroff](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200297-count-zaroff.vtes) and [Ebony Fox Hunt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100606-ebony-fox-hunt.vtes):

```kotlin
ability "cancel" {
  when blood_hunt_burns if vampire == self
  cost { burn_pool(you, 1) }
  effect {
    cancel_blood_hunt()
    move_to_uncontrolled(self)
  }
}
```

### cancel_referendum

The current referendum is cancelled: no votes are counted, it neither passes nor fails.

```kotlin
cancel_referendum()
```

As in [T.J.](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201334-t-j.vtes) and [Telepathic Vote Counting](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101951-telepathic-vote-counting.vtes):

```kotlin
ability "cancel" {
  when polling if referendum.caller.titled and referendum.caller.sect == Camarilla
  cost { together { lock(self); burn_blood(self, 2) } }
  effect { cancel_referendum() }
}
```

### change_votes

In a referendum, the votes and ballots of the vampire go the way its user chooses, cast already or not (Michael Luther); `cast_only`: only votes and ballots it has cast (Distant Friend \[dom\]\[pre\], where the superior version forces it to cast them).

```kotlin
change_votes(vampire: minion, cast_only: bool?)
```

- `vampire`: a minion
- `cast_only`: true or false, can be left out

As in [Neferu](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201043-neferu.vtes) and [Michael Luther](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200982-michael-luther.vtes):

```kotlin
ability "change votes" {
  when polling if self.ready
  limit 1 per referendum
  cost { burn_blood(self, 1) }
  target v: vampire where v.ready and v.counters_of("corruption", owner: you) >= 1
  effect { change_votes(v) }
}
```

### coalition_votes

In this referendum each Brujah antitribu that casts votes gets +1 vote, none of them counted if the vampire abstains or any Brujah antitribu casts votes against it (Unexpected Coalition).

```kotlin
coalition_votes(vampire: minion)
```

- `vampire`: a minion

As in [Unexpected Coalition](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102070-unexpected-coalition.vtes):

```kotlin
when polling if referendum.political
requires this.clan == Brujah_antitribu
effect { coalition_votes(this) }
```

### coerce_votes

In a referendum, the minion's controller picks that many ready vampires with votes, none older than the minion, one at a time; each abstains, its cast votes and ballots cancelled. change: they may instead make its votes go a way of their choice: cast ones are changed, and one that hasn't cast may only cast them that way or abstain (Kindred Coercion \[DOM\], RTR 19991001). younger: only vampires younger than the minion (Kindred Manipulation). sect: only vampires of that sect (Queen Anne). title: only vampires with that title, of any age (Ellison Humboldt: "force a ready prince to cast votes and ballots as Ellison's controller wishes"). only: that vampire alone (Mustafa, forced by an older Toreador's controller).

```kotlin
coerce_votes(minion: minion, count: int, change: bool?, younger: bool?, title: title?, any_age: bool?, not_acting: bool?, sect: sect?, only: minion?)
```

- `minion`: a minion
- `count`: a number
- `change`: true or false, can be left out
- `younger`: true or false, can be left out
- `title`: a title, can be left out
- `any_age`: true or false, can be left out
- `not_acting`: true or false, can be left out
- `sect`: a sect, can be left out
- `only`: a minion, can be left out

As in [Kindred Manipulation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101051-kindred-manipulation.vtes) and [Kindred Coercion](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101049-kindred-coercion.vtes):

```kotlin
when polling
effect { coerce_votes(this, 1, change: true, younger: true) }
```

### fail_referendum

The current referendum fails, whatever the votes (Fakir al Sidi: "to have the referendum fail"): polling stops and it is resolved as failed.

```kotlin
fail_referendum()
```

As in [Vox Domini](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102132-vox-domini.vtes) and [Fakir al Sidi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200455-fakir-al-sidi.vtes):

```kotlin
tags out_of_turn
limit 1 per game per player
when polling if referendum.political and not referendum.auto_pass
effect { fail_referendum() }
```

### gain_votes

The Methuselah gets that many votes in the current referendum, a source of their own (this card's), cast like the Edge's (Ventrue Headquarters). against: cast against the referendum at once (Loyalist).

```kotlin
gain_votes(player: methuselah, amount: int, against: bool?)
```

- `player`: a player
- `amount`: a number
- `against`: true or false, can be left out

As in [Vincent Day, Paladin and Paragon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201448-vincent-day-paladin-and-paragon.vtes) and [Ventrue Headquarters](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102109-ventrue-headquarters.vtes):

```kotlin
on edge_burned_for_vote if player == you and self.ready { gain_votes(you, 1) }
```

### igoli

Igoli's Loyalty: from the prey clockwise, each Methuselah with a ready titled vampire is offered pool to cast all their votes and ballots in favour; each decline raises the offer by 1, the Ishtarri burning 1 blood, until one accepts or the Ishtarri can't pay.

```kotlin
igoli(minion: minion)
```

- `minion`: a minion

As in [Igoli's Loyalty](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100950-igoli-s-loyalty.vtes):

```kotlin
requires this.clan == Ishtarri
when before_votes_cast
effect { igoli(this) }
```

### lock_voters

In the current referendum, each vampire is locked as it casts its votes (Disarming Presence; locking is not a cost, so a locked vampire still votes: RTR 19941109, RTR 19970425); except: not that Methuselah's vampires (\[PRE\]).

```kotlin
lock_voters(except: methuselah?)
```

- `except`: a player, can be left out

As in [Disarming Presence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100550-disarming-presence.vtes):

```kotlin
when before_votes_cast
mode [pre] {
  effect { lock_voters() }
}
mode [PRE] {
  effect { lock_voters(except: you) }
}
```

### lose_title

The vampire loses its title (Command of the Harpies, Wrath of the Inner Circle): as a yield, a title card burned, a printed title lost for the rest of the game.

```kotlin
lose_title(minion: minion)
```

- `minion`: a minion

As in [Excommunication](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100672-excommunication.vtes) and [Command of the Harpies](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100382-command-of-the-harpies.vtes):

```kotlin
requires this.sect == Sabbat
terms { choose t: vampire where t.ready and t.title == archbishop }
passes { lose_title(t) }
```

### loyal_votes

The vampire gains that many votes against the current referendum (Loyalist): its votes are now cast against, and must stay so (LSJ 20031119); the votes gained count only while its votes are not cast for, so a later change of its votes to for leaves them out (LSJ 20031115).

```kotlin
loyal_votes(vampire: minion, amount: int)
```

- `vampire`: a minion
- `amount`: a number

As in [Protected District](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102214-protected-district.vtes) and [Loyalist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101130-loyalist.vtes):

```kotlin
requires this.title == primogen
mode "bleed" {
  when during_action if action.kind == bleed and action.target == you
  effect { bleed(-3) }
}
mode "votes" {
  when polling if referendum.political
  effect { loyal_votes(this, 3) }
}
```

### make_liaison

The vampire receives the unique Independent title of Liaison, 4 votes; a younger vampire contesting it yields at once (Rise of the Nephtali).

```kotlin
make_liaison(minion: minion)
```

- `minion`: a minion

As in [Rise of the Nephtali](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101639-rise-of-the-nephtali.vtes):

```kotlin
tags gehenna
requires gehenna_events() >= 1
replace until becomes_liaison
effect { put_in_play(self) }
ability "liaison" {
  act other undirected
  requires this.is_vampire and this.sect == Independent
  effect { make_liaison(this) }
}
```

### pass_next_referendum

The next referendum a vampire of the Methuselah calls this turn passes automatically, with no polling (Cryptic Rider, LSJ 19980107). `any_turn`: the next one, whenever it is called (Malkavian Rider Clause). sect: the first one a vampire of that sect calls (Día de los Muertos). `until_next_turn`: the next one before the end of the Methuselah's next turn (Cryptic Rider's draft effect).

```kotlin
pass_next_referendum(player: methuselah, any_turn: bool?, sect: sect?, until_next_turn: bool?)
```

- `player`: a player
- `any_turn`: true or false, can be left out
- `sect`: a sect, can be left out
- `until_next_turn`: true or false, can be left out

As in [Día de los Muertos](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100541-dia-de-los-muertos.vtes) and [Malkavian Rider Clause](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101156-malkavian-rider-clause.vtes):

```kotlin
limit 1 per game per name
effect { pass_next_referendum(you, sect: Sabbat) }
```

### pass_next_referendum_any

The next referendum called by any vampire passes automatically, with no polling (Charming Lobby; PIB 20110719: another Methuselah's vampire too; not a blood hunt, TOM 19950921).

```kotlin
pass_next_referendum_any()
```

As in [Charming Lobby](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100334-charming-lobby.vtes):

```kotlin
mode [pre] {
  act political undirected { stealth(+1) }
  target pa: card in hand(you) where pa.card_type == Political_Action and this.meets_requirements(pa)
    and pa.blood_cost <= this.blood and pa.pool_cost < you.pool
  effect { on referendum_resolved if referendum.passed { pass_next_referendum_any() } }
}
mode [PRE] {
  act political undirected { stealth(+1) }
  target pa: card in hand(you) where pa.card_type == Political_Action and this.meets_requirements(pa)
    and pa.blood_cost <= this.blood and pa.pool_cost < you.pool
  effect { on referendum_resolved if referendum.passed { pass_next_referendum_any() } }
  terms { lasting referendum { votes(this, +2) } }
}
```

### pool_for_votes

In a referendum: each Methuselah, from you clockwise, may burn pool for votes, per votes for each pool (you: `you_per`), a vote source of their own named after the card (Business Pressure).

```kotlin
pool_for_votes(per: int, you_per: int)
```

- `per`: a number
- `you_per`: a number

As in [Business Pressure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100274-business-pressure.vtes):

```kotlin
when polling if referendum.political
mode [pre] { effect { pool_for_votes(2, 2) } }
mode [PRE] { effect { pool_for_votes(2, 3) } }
```

### seize

The card contests the location as if it were the same card, unique or not; both are turned face down (Political Seizure). If the location's last copy would be yielded, the card is burned instead and its controller takes control of the location, face up; if the card is yielded, the location stays its controller's (LSJ 19980223).

```kotlin
seize(card: card, location: card)
```

- `card`: a card
- `location`: a card

As in [Political Seizure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101416-political-seizure.vtes):

```kotlin
target l: card where l.in_play and l.has_tag(#location) and l.controller != you
effect {
  put_in_play(self)
  seize(self, l)
}
```

### set_city

Sets a city on the card, read by card.city (Blood Siege: the archbishop's city, taken from the prince before the prince loses the title).

```kotlin
set_city(card: card, city: string)
```

- `card`: a card
- `city`: the name of a city

As in [Anarch Secession](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100057-anarch-secession.vtes) and [Valerius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201653-valerius.vtes):

```kotlin
requires this.ready and this.titled and this.sect != Anarch
act other undirected {
  stealth(+1)
  cannot_be_blocked(this, by: untitled)
}
effect {
  set_sect(this, Anarch)
  if this.title in {prince, archbishop} {
    set_city(self, this.city)
    put_on(self, this)
  }
}
static { title(bearer, baron, city: self.city) }
```

### win_contest

The Methuselah's contested card of that name, if no other copy contests it any more, is turned face up and unlocked where it was (Clio's Kiss \[TEM\]).

```kotlin
win_contest(player: methuselah, name: string)
```

- `player`: a player
- `name`: the name of a card, exactly as it is printed

As in [Clio's Kiss](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100359-clio-s-kiss.vtes):

```kotlin
win_contest(you, n)
```

### yield_contests

Each of the cards still contested is yielded: burned (Praxis Solomon).

```kotlin
yield_contests(cards: zone)
```

- `cards`: a place for cards, as `hand(you)`

As in [Praxis Solomon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101473-praxis-solomon.vtes):

```kotlin
requires count(contested()) >= 1
terms { let yields = pick_yields() }
passes { yield_contests(yields) }
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### ballots

+X ballots in the prisci sub-referendum (Rulebook p. 40: each ready priscus has 1; Gratiano: "+1 ballot"), cast with the vampire's votes.

```kotlin
ballots(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Gratiano](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200534-gratiano.vtes) and [Eat the Rich](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100605-eat-the-rich.vtes):

```kotlin
static { bleed(self, +1) }
static { ballots(self, +1) }
```

### blood_hunt_votes_against

Blood hunt referendums get that many votes against (Urban Jungle); with minion, only when that vampire casts its votes against (Jason "Son" Newberry).

```kotlin
blood_hunt_votes_against(amount: int, minion: minion?)
```

- `amount`: a number
- `minion`: a minion, can be left out

As in [Urban Jungle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102085-urban-jungle.vtes) and [Jason "Son" Newberry](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201628-jason-son-newberry.vtes):

```kotlin
tags inconnu
static { blood_hunt_votes_against(2) }
```

### blood_hunt_votes_on

A blood hunt referendum on the vampire gets that many votes in favor (Styles Margs). Only in `static`.

```kotlin
blood_hunt_votes_on(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Styles Margs](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201321-styles-margs.vtes):

```kotlin
static { blood_hunt_votes_on(self, 2) }
```

### breaking_oath

An action to steal the minion that is successful burns it instead, and the acting minion takes 1 unpreventable damage (Sound of a Breaking Oath). Only in `static`.

```kotlin
breaking_oath(minion: minion)
```

- `minion`: a minion

As in [Sound of a Breaking Oath](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101837-sound-of-a-breaking-oath.vtes):

```kotlin
mode [aus][dom] [ACTION] {
  act other undirected { stealth(+1) }
  target m: minion where m.controller == you and m.in_play
  effect { put_on(self, m) }
}
mode [AUS][DOM] [REACTION] {
  tags keeps_control
  when during_action if false
  effect { put_on(self, this) }
}
static { breaking_oath(bearer) }
```

### burned_instead_of_contest

The card cannot be contested: if a second copy would enter play, the first copy in play is burned instead (Jimmy Dunn, San Nicolás de los Servitas). Only in `static`.

```kotlin
burned_instead_of_contest(card: card)
```

- `card`: a card

As in [Jimmy Dunn](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200705-jimmy-dunn.vtes) and [San Nicolás de los Servitas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101677-san-nicolas-de-los-servitas.vtes):

```kotlin
static { burned_instead_of_contest(self) }
```

### cannot_gain_title

The vampire cannot receive any title (Lena Rowe): a title card can't be put on it, and a title card's title gives it nothing. `except_anarch`: Anarch titles still come (Persona Non Grata). Only in `static`.

```kotlin
cannot_gain_title(minion: minion, except_anarch: bool?)
```

- `minion`: a minion
- `except_anarch`: true or false, can be left out

As in [Lena Rowe](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200830-lena-rowe.vtes) and [Persona Non Grata](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101393-persona-non-grata.vtes):

```kotlin
static { cannot_gain_title(self) }
```

### cannot_vote

The vampire cannot cast votes or ballots in the current referendum (Closed Session).

```kotlin
cannot_vote(minion: minion)
```

- `minion`: a minion

As in [Infamous Warlock](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100976-infamous-warlock.vtes) and [Legba](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200828-legba.vtes):

```kotlin
target v: vampire where v.clan == Tremere_antitribu and v.titled
effect { put_on(self, v) }
static { cannot_vote(bearer) }
```

### card_votes

A political action card the Methuselah discards for a vote is worth that many more votes (Fiorenza Savona).

```kotlin
card_votes(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Fiorenza Savona](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201616-fiorenza-savona.vtes):

```kotlin
static {
  edge_votes(1, player: you)
  card_votes(you, 1)
}
```

### contest_in_blood

The Methuselah may pay a vampire's contest with blood from the contested vampire or from the minion, 1 blood for each pool (Olugbenga). Only in `static`.

```kotlin
contest_in_blood(player: methuselah, minion: minion)
```

- `player`: a player
- `minion`: a minion

As in [Olugbenga](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201078-olugbenga.vtes):

```kotlin
static during during_action if action.kind == bleed { intercept(self, +1) }
static { contest_in_blood(you, self) }
```

### contest_paid_by

The cost of going on contesting the card is paid by that Methuselah, its controller still deciding whether to yield (Thanks for the Donation). Only in `static`.

```kotlin
contest_paid_by(card: card, player: methuselah)
```

- `card`: a card
- `player`: a player

As in [Thanks for the Donation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101964-thanks-for-the-donation.vtes):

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

### double_votes

The vampire's votes are doubled when the referendum is tallied (Hall of Hades' Court \[TEM\]).

```kotlin
double_votes(minion: minion)
```

- `minion`: a minion

As in [Hall of Hades' Court](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100878-hall-of-hades-court.vtes):

```kotlin
effect { lasting referendum { double_votes(action.acting) } }
```

### double_votes_of

The votes of the Methuselah's vampires are doubled when the referendum is tallied (Orlando Oriundus). Only in `static`.

```kotlin
double_votes_of(player: methuselah)
```

- `player`: a player

As in [Orlando Oriundus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201084-orlando-oriundus.vtes):

```kotlin
static { bleed(self, +1) }
static if self.ready { double_votes_of(you) }
```

### edge_votes

In the referendum, burning the Edge is worth that many more votes (Eat the Rich); with player, only that Methuselah's (Fiorenza Savona).

```kotlin
edge_votes(amount: int, player: methuselah?)
```

- `amount`: a number
- `player`: a player, can be left out

As in [Fiorenza Savona](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201616-fiorenza-savona.vtes) and [Eat the Rich](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100605-eat-the-rich.vtes):

```kotlin
static {
  edge_votes(1, player: you)
  card_votes(you, 1)
}
```

### every_methuselah_votes

Each Methuselah gets that many votes in each referendum, a source of their own named after the card (Vox Senis).

```kotlin
every_methuselah_votes(amount: int)
```

- `amount`: a number

As in [Vox Senis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102133-vox-senis.vtes):

```kotlin
tags unique
mode "in play" {
  effect { put_in_play(self) }
}
mode "votes" {
  tags out_of_turn
  when polling
  effect { gain_votes(you, 3) }
}
static { every_methuselah_votes(1) }
```

### ignore_votes_for_title

Votes and ballots cast in favour by vampires with the title are ignored (Overseer).

```kotlin
ignore_votes_for_title(title: title)
```

- `title`: a title

As in [Overseer](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101339-overseer.vtes):

```kotlin
tags title
requires this.sect == Laibon and this.capacity > 4
terms {
  lasting referendum {
    for each g: vampire where g.clan == Guruhi { votes(g, +1) }
    ignore_votes_for_title(magaji)
  }
}
passes { put_on(self, this) }
static { title(bearer, magaji) }
```

### loses_title_benefit

The vampire keeps its title but has none of its benefits: no title votes, and it counts as untitled for cards (No Confidence: "a vampire with two No Confidence cards loses the benefit of his or her title"). Only in `static`.

```kotlin
loses_title_benefit(minion: minion)
```

- `minion`: a minion

As in [No Confidence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101290-no-confidence.vtes):

```kotlin
when after_resolution if action.successful and action.requires_sect(Anarch)
target v: vampire where v.ready and v.titled and v.sect != Anarch
  and ((action.directed and v.controller == action.target)
    or (not action.directed and (v.controller == you.prey or v.controller == you.predator)))
effect {
  put_on(self, v)
  mark(self, action.acting)
}
static if bearer.count_named_on("No Confidence") >= 2 { loses_title_benefit(bearer) }
on goes_to_torpor if vampire == self.marked { burn(self) }
on leaves_play(card: self.marked) { burn(self) }
```

### no_blood_hunt

No blood hunt is called when the vampire commits diablerie; `younger_victim_only`: only when its victim is younger (Fueled by Heart's Blood).

```kotlin
no_blood_hunt(minion: minion, younger_victim_only: bool?)
```

- `minion`: a minion
- `younger_victim_only`: true or false, can be left out

As in [March Halcyon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200911-march-halcyon.vtes) and [Samat Ramal-Ra, Archon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201229-samat-ramal-ra-archon.vtes):

```kotlin
static { no_blood_hunt(self) }
```

### no_cards_requiring_title

Cards that require a title of another sect than `except_sect` cannot be played on the minion nor while it is acting (Hiding in the Open: "cards which require a non-Laibon title"). Only in `static`.

```kotlin
no_cards_requiring_title(minion: minion, except_sect: sect?)
```

- `minion`: a minion
- `except_sect`: a sect, can be left out

As in [Hiding in the Open](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100922-hiding-in-the-open.vtes):

```kotlin
requires this.sect == Laibon
holding_limit 1
passes { put_on(self, action.acting) }
static { bleed(bearer, +1) }
static { no_cards_requiring_title(bearer, except_sect: Laibon) }
```

### no_votes_against

The vampire cannot cast votes or ballots against a referendum called by a vampire with that title (Samira: a prince). Only in `static`.

```kotlin
no_votes_against(minion: minion, caller_title: title)
```

- `minion`: a minion
- `caller_title`: a title

As in [Samira](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201815-samira.vtes):

```kotlin
static { no_votes_against(self, prince) }
```

### no_votes_against_blood_hunt

The vampire cannot cast votes or ballots against blood hunt referendums (Troius). Only in `static`.

```kotlin
no_votes_against_blood_hunt(minion: minion)
```

- `minion`: a minion

As in [Troius](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201388-troius.vtes):

```kotlin
static {
  strength(self, +1)
  no_votes_against_blood_hunt(self)
}
```

### no_votes_against_with_counters

In the current referendum, vampires with any counters of the kind cannot cast votes or ballots against it (Khay'tall: corruption counters). Only in `static`.

```kotlin
no_votes_against_with_counters(kind: string)
```

- `kind`: the name of the counters: any word, the same wherever the card speaks of them

As in [Khay'tall, Snake of Eden](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200780-khay-tall-snake-of-eden.vtes):

```kotlin
static during during_action if action.acting == self and action.kind == political { stealth(self, +1) }
static during during_action if action.acting == self and action.kind == political {
  no_votes_against_with_counters("corruption")
}
```

### no_votes_for_blood_hunt

The vampire cannot cast votes or ballots in favor of blood hunt referendums (Warding the Beast \[VAL\], for the action).

```kotlin
no_votes_for_blood_hunt(minion: minion)
```

- `minion`: a minion

As in [Warding the Beast](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102146-warding-the-beast.vtes):

```kotlin
lasting action { for each w: vampire where w.clan != Baali and w.clan != Tremere and w.clan != Tremere_antitribu { no_votes_for_blood_hunt(w) } }
```

### standing_votes

The vampire has votes in every referendum while it is ready (Legendary Vampire), as a title's votes (Rulebook p. 28).

```kotlin
standing_votes(minion: minion, amount: int)
```

- `minion`: a minion
- `amount`: a number

As in [Üresség](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201775-uresseg.vtes) and [Fabrizia Contreraz](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200452-fabrizia-contreraz.vtes):

```kotlin
static if you.prey.pool <= 10 { bleed(self, +1); standing_votes(self, 1) }
```

### title

The vampire has the title (a card representing a title; city: a prince's or baron's city). A vampire holds one title: one gained replaces the one it had (Rulebook p. 39). Two vampires in play claiming the same city, or the same unique title, contest it and are treated as having no title (p. 18).

```kotlin
title(minion: minion, title: title, city: string?)
```

- `minion`: a minion
- `title`: a title
- `city`: the name of a city, can be left out

As in [Praxis Seizure: York](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102307-praxis-seizure-york.vtes) and [Praxis Seizure: Miami](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101465-praxis-seizure-miami.vtes):

```kotlin
tags title
requires this.sect == Camarilla
passes { put_on(self, this) }
static { title(bearer, prince, city: "York") }
```

### title_votes

Vampires with the title get amount votes in the current referendum (Maldavis: primogen). Only in `static`.

```kotlin
title_votes(title: title, amount: int)
```

- `title`: a title
- `amount`: a number

As in [Maldavis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200904-maldavis.vtes) and [Beyond Reproach](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100158-beyond-reproach.vtes):

```kotlin
static during polling if referendum.caller == self { title_votes(primogen, +1) }
static if self.merged { title(self, baron, city: "Chicago") }
```

### title_wins_contest

Any vampire contesting the vampire's title yields it in its unlock phase instead of paying (Hardestadt, Rafael de Corazon: "any vampire contesting his title must yield during their unlock phase"). Only in `static`.

```kotlin
title_wins_contest(minion: minion)
```

- `minion`: a minion

As in [Rafael de Corazon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201151-rafael-de-corazon.vtes) and [Hardestadt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200568-hardestadt.vtes):

```kotlin
static {
  bleed(self, +2)
  title_wins_contest(self)
}
```

### title_yields_contest

The vampire's title, if it would be contested, is yielded at once (Victor Pelletier). Only in `static`.

```kotlin
title_yields_contest(minion: minion)
```

- `minion`: a minion

As in [Victor Pelletier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201440-victor-pelletier.vtes):

```kotlin
title_yields_contest(self)
```

### torpor_instead_of_blood_hunt

A blood hunt that passes on the vampire sends it to torpor instead of burning it, before any card could be played as it would burn (Genina: no Lay Low, ANK 20220810).

```kotlin
torpor_instead_of_blood_hunt(minion: minion)
```

- `minion`: a minion

As in [Genina, The Red Poet](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200504-genina-the-red-poet.vtes):

```kotlin
tags red_list
static during during_action if action.acting == self and (action.kind == diablerise or action.undirected) { stealth(self, +1) }
static { torpor_instead_of_blood_hunt(self) }
```

### votes

The vampire gets votes in the current referendum. Only in an effect itself or in `act`, not in `static` or `lasting`.

```kotlin
votes(minion: minion?, amount: int)
```

- `minion`: a minion, can be left out
- `amount`: a number

As in [Surprise Influence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101909-surprise-influence.vtes) and [Ominous Chorus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102278-ominous-chorus.vtes):

```kotlin
when polling if referendum.political
effect { votes(this, 2) }
```

### votes_for_blood

In this referendum any ready vampire may burn blood for votes, 1 vote for each blood (Blood Siege), a source of its own cast with the vampire's votes. clan, sect: only those vampires (Tegyrius, Vizier; Rant!); `min_capacity`: only vampires with at least that capacity, and `double_above`: 2 votes for each blood above that capacity (Mob Rule).

```kotlin
votes_for_blood(clan: clan?, sect: sect?, min_capacity: int?, double_above: int?)
```

- `clan`: a clan, can be left out
- `sect`: a sect, can be left out
- `min_capacity`: a number, can be left out
- `double_above`: a number, can be left out

As in [Mob Rule](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101230-mob-rule.vtes) and [Tegyrius, Vizier](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201353-tegyrius-vizier.vtes):

```kotlin
when polling
limit 1 per action per name
effect { lasting referendum { votes_for_blood(min_capacity: 5, double_above: 7) } }
```

### votes_with

When the results are tallied, every ready vampire of the clan that cast votes casts them the way the minion did, if it cast its own (Astrid Thomas: "any Tremere who are not abstaining cast votes and ballots with Astrid (unless Astrid abstains)"). Only in `static`.

```kotlin
votes_with(minion: minion, clan: clan)
```

- `minion`: a minion
- `clan`: a clan

As in [Astrid Thomas](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200148-astrid-thomas.vtes):

```kotlin
static { votes_with(self, Tremere) }
```

## Values

For conditions and numbers: they change nothing.

### contested

The contested cards, every Methuselah's (face down, out of play, Rulebook p. 17).

```kotlin
contested() -> a place for cards, as hand(you)
```

As in [Praxis Solomon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101473-praxis-solomon.vtes) and [Thanks for the Donation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101964-thanks-for-the-donation.vtes):

```kotlin
requires count(contested()) >= 1
terms { let yields = pick_yields() }
passes { yield_contests(yields) }
```

### pick_yields

The player chooses, for each card contested by two or more copies, the copy that yields (Praxis Solomon).

```kotlin
pick_yields() -> a place for cards, as hand(you)
```

As in [Praxis Solomon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101473-praxis-solomon.vtes):

```kotlin
requires count(contested()) >= 1
terms { let yields = pick_yields() }
passes { yield_contests(yields) }
```

### referendum_under_way

A referendum is being conducted, its polling not yet over (Slag).

```kotlin
referendum_under_way() -> true or false
```

As in [Slag](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201298-slag.vtes) and [Diana Iadanza](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201694-diana-iadanza.vtes):

```kotlin
on card_drawn if self.ready and referendum_under_way() and drawer != you { look_at(you, drawn) }
```
