---
label: Of a referendum
order: 93
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a referendum

The referendum under way: `referendum`.

## auto_pass

The referendum passes automatically, with no polling (Vox Domini: "not usable on a referendum that is automatically passing").

```kotlin
referendum.auto_pass -> true or false
```

As in [Vox Domini](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102132-vox-domini.vtes) and [Confusion of the Eye](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100406-confusion-of-the-eye.vtes):

```kotlin
tags out_of_turn
limit 1 per game per player
when polling if referendum.political and not referendum.auto_pass
effect { fail_referendum() }
```

## blood_hunt_on

The diablerist a blood hunt is called on (The Hunt Club); unbound in a political action's referendum.

```kotlin
referendum.blood_hunt_on -> a vampire
```

As in [Ebony Fox Hunt](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100606-ebony-fox-hunt.vtes) and [Ilyana Ravidovich](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200629-ilyana-ravidovich.vtes):

```kotlin
tags out_of_turn, own_minion_phase
when polling if referendum.blood_hunt_on.black_hand and referendum.blood_hunt_on.controller == you
effect { cancel_blood_hunt() }
```

## called_by_card

A political action card was played to call it (not a basic political action or a blood hunt).

```kotlin
referendum.called_by_card -> true or false
```

As in [Telepathic Vote Counting](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101951-telepathic-vote-counting.vtes) and [Delaying Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100519-delaying-tactics.vtes):

```kotlin
mode [aus] {
  when polling if referendum.political
  effect {
    cancel_referendum()
    if referendum.called_by_card and referendum.card.owner == you { move_to_hand(referendum.card) }
  }
}
mode [AUS] {
  when polling if referendum.political
  target v: vampire where v.ready
  effect { abstain(v) }
}
```

## caller

The vampire that called the referendum, if any.

```kotlin
referendum.caller -> a minion
```

As in [Armin Brenner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200138-armin-brenner.vtes) and [Sybren van Oosten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201570-sybren-van-oosten.vtes):

```kotlin
on referendum_resolved if referendum.caller == self and referendum.passed { may { gain_pool(you, 1) } }
```

## card

The political action card that called the referendum.

```kotlin
referendum.card -> a card
```

As in [Telepathic Vote Counting](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101951-telepathic-vote-counting.vtes) and [Delaying Tactics](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100519-delaying-tactics.vtes):

```kotlin
mode [aus] {
  when polling if referendum.political
  effect {
    cancel_referendum()
    if referendum.called_by_card and referendum.card.owner == you { move_to_hand(referendum.card) }
  }
}
mode [AUS] {
  when polling if referendum.political
  target v: vampire where v.ready
  effect { abstain(v) }
}
```

## cast_against

The vampire cast votes or ballots against it.

```kotlin
referendum.cast_against(minion: minion) -> true or false
```

- `minion`: a minion

As in [Cheval de Bataille](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100337-cheval-de-bataille.vtes) and [Terrifisto](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201358-terrifisto.vtes):

```kotlin
requires this.ready and this.titled and this.sect == Sabbat
when polling
effect {
  on referendum_resolved {
    for each v: vampire where referendum.cast_against(v) { burn_blood(v, 1) }
  }
}
```

## cast_for

The vampire cast votes or ballots for it (Madrigal \[MEL\]).

```kotlin
referendum.cast_for(minion: minion) -> true or false
```

- `minion`: a minion

As in [Benefit Performance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100151-benefit-performance.vtes) and [Loyalist](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101130-loyalist.vtes):

```kotlin
passes {
  gain_pool(you, you.ready_vampires(clan: Daughter_of_Cacophony))
  for each v: vampire where v.ready and v.clan != Daughter_of_Cacophony and referendum.cast_for(v) { gain_blood(v, 1) }
}
```

## chose

The terms chose the card (Promise of 1528: "in the terms of which this Giovanni is chosen").

```kotlin
referendum.chose(card: card) -> true or false
```

- `card`: a card

As in [Promise of 1528](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101494-promise-of-1528.vtes):

```kotlin
tags usable_locked
requires this.clan == Giovanni
mode "target" {
  when during_action if action.acting.is_vampire and action.acting.sect == Camarilla and action.targets_minion(this)
  effect { end_action() }
}
mode "polling" {
  when polling if referendum.political and action.acting.is_vampire and action.acting.sect == Camarilla
    and referendum.chose(this)
  effect { end_action() }
}
```

## chose_minion_of

The terms chose a minion the Methuselah controls; clan: of that clan (Yoruba Shrine).

```kotlin
referendum.chose_minion_of(player: methuselah, clan: clan?) -> true or false
```

- `player`: a player
- `clan`: a clan, can be left out

As in [Yoruba Shrine](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102201-yoruba-shrine.vtes):

```kotlin
when before_votes_cast if referendum.chose_minion_of(you, clan: Assamite)
```

## declares_title

The referendum gives that title if it passes (a Praxis Seizure declares a prince: Jezebelle).

```kotlin
referendum.declares_title(title: title) -> true or false
```

- `title`: a title

As in [Jezebelle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200702-jezebelle.vtes):

```kotlin
static during polling if referendum.declares_title(prince) and referendum.caller != self
  and you.ready_vampires(title: prince) == 0 { standing_votes(self, 1) }
```

## has_cast

The vampire has cast votes or ballots in it.

```kotlin
referendum.has_cast(minion: minion) -> true or false
```

- `minion`: a minion

As in [Alvaro, The Scion of Angelica](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200063-alvaro-the-scion-of-angelica.vtes) and [Scalpel Tongue](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101686-scalpel-tongue.vtes):

```kotlin
static { bleed(self, +1) }
on referendum_resolved if referendum.political and not referendum.has_cast(self) and (self.ready or self.in_torpor) {
  may { gain_blood(self, 2) }
}
```

## margin

Votes for minus votes against.

```kotlin
referendum.margin -> a number
```

As in [Elder Kindred Network](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100619-elder-kindred-network.vtes) and [Voter Captivation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102131-voter-captivation.vtes):

```kotlin
when before_votes_cast
effect {
  on referendum_resolved if not referendum.passed { burn_pool(action.acting.controller, 1 - referendum.margin) }
}
```

## passed

The referendum has passed.

```kotlin
referendum.passed -> true or false
```

As in [Armin Brenner](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200138-armin-brenner.vtes) and [Sybren van Oosten](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201570-sybren-van-oosten.vtes):

```kotlin
on referendum_resolved if referendum.caller == self and referendum.passed { may { gain_pool(you, 1) } }
```

## political

Called by a political action, not by a blood hunt ("only usable during the polling step of a political action").

```kotlin
referendum.political -> true or false
```

As in [Surprise Influence](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101909-surprise-influence.vtes) and [Ominous Chorus](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102278-ominous-chorus.vtes):

```kotlin
when polling if referendum.political
effect { votes(this, 2) }
```

## voted_against

The Methuselah cast votes or ballots against it, through any source.

```kotlin
referendum.voted_against(methuselah: methuselah) -> true or false
```

- `methuselah`: a player

As in [Marcos Belegrad](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201702-marcos-belegrad.vtes) and [Scorn of Adonis](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101692-scorn-of-adonis.vtes):

```kotlin
on referendum_resolved if referendum.caller == self {
  for each m: methuselah where referendum.voted_against(m) { burn_pool(m, 1) }
}
```

## voted_for

The Methuselah cast votes or ballots for it, through any source (their vampires, the calling card, the Edge, a political action card): Bribes, Scorn of Adonis.

```kotlin
referendum.voted_for(methuselah: methuselah) -> true or false
```

- `methuselah`: a player

As in [Bribes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100251-bribes.vtes) and [Carlak](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200244-carlak.vtes):

```kotlin
when before_votes_cast
effect {
  gain_pool(you, 1)
  on referendum_resolved {
    for each m: methuselah where m != you and referendum.voted_for(m) and not referendum.voted_against(m) { gain_pool(m, 1) }
  }
}
```
