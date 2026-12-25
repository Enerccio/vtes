---
label: Parts and statements
order: 90
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Parts and statements

A card is made of **parts**: what is printed, how it can be played, what it does. Inside an `effect`, and wherever else something happens, stand
**statements**. How they go together is told in [How a script is built](../cards/script.md).

## Parts of a card

### traits

What is printed on the card: its type, its cost, its Disciplines, its text. The form beside the script writes them.

```kotlin
traits { … }
```

### tags

The words on the card's first line that mean something in the rules: unique, location, gun, trifle.

```kotlin
tags unique, location
```

### mode

One way to play the card: \[aus\] with the basic Discipline, \[AUS\] with the superior one, \[REACTION\] for a card of two types, or "a name" for a choice that has no icon.

```kotlin
mode [aus] { … }
```

### requires

What has to be true to play the card. "this" is the minion that plays it.

```kotlin
requires this.titled
```

### when

When it can be used, if its type doesn't say that already. Which times there are: look for "time" words.

```kotlin
when during_action
```

### target

Something that is chosen as the card is played. It gets a name, here v, and "where" says what fits.

```kotlin
target v: vampire where v.ready
```

### cost

What is paid to use it, beside the costs in the traits: "Lock this card to …", "Burn 1 blood to …".

```kotlin
cost { burn_blood(self, 1) }
```

### effect

What the card does. For an action: what it does when it succeeds. One line for each sentence of the text.

```kotlin
effect { gain_pool(you, 2) }
```

### act

Using it is an action: first its kind (bleed, hunt, political, equip, recruit, employ, other), then directed (the text has (D)) or undirected, then what the action has from the start.

```kotlin
act other undirected { stealth(+1) }
```

### terms

Political action: what is chosen before the vote.

```kotlin
terms { … }
```

### passes

Political action: what happens when the referendum passes.

```kotlin
passes { … }
```

### replace

"Do not replace until …": when the card is replaced in the hand.

```kotlin
replace until discard_phase(you)
```

### limit

How often it can be used: per action, combat, round, turn, game. "per minion" and "per name" behind it say for whom that is counted.

```kotlin
limit 1 per turn
```

### holding_limit

A minion can have only so many of this card.

```kotlin
holding_limit 1
```

### static

What holds all the time while the card is in play. "static if …" and "static during …" say when.

```kotlin
static { bleed(self, +1) }
```

### on

Something that happens by itself each time something else happens. In an effect: from then on, until the action or the combat is over.

```kotlin
on unlock_phase(you) { … }
```

### ability

Something a card in play can do when its controller wants it. It needs a "when" or an "act" of its own.

```kotlin
ability "name" { … }
```

### strike

A strike, of a combat card, a weapon or a minion.

```kotlin
strike { range ranged effect { damage(opponent, 1) } }
```

### range

Of a strike: close, ranged (usable at both ranges), long or any.

```kotlin
range ranged
```

### draft

What the card can do besides, in a game with draft effects. "as" repeats a mode of the card for another Discipline or clan; in braces behind it stands what is different.

```kotlin
draft { text: """[aus] As [cel] above.""" mode [aus] as [cel] }
```

## Statements

### together

What the text joins with "and": it happens at the same time.

```kotlin
together { … }
```

### if

Only when something is true.

```kotlin
if this.blood == 0 { … } else { … }
```

### choose

A choice in the middle of an effect.

```kotlin
choose v: vampire where v.ready
```

### for each

The same for everything that fits.

```kotlin
for each m: methuselah { burn_pool(m, 1) }
```

### let

Gives a value a name, to use it further down.

```kotlin
let n = you.pool
```

### may

"You may …": the player says whether.

```kotlin
may { draw(you) }
```

### either

The player takes one of them.

```kotlin
either { … } or { … }
```

### lasting

What holds for a while: for the action, combat, round, turn, referendum or game. An "on" stands beside it, not in it.

```kotlin
lasting turn { bleed(v, +1) }
```

### grant

Inside "lasting": gives something that can be done meanwhile, written like an ability.

```kotlin
grant "name" { … }
```

### where

What has to be true of something that is chosen.

```kotlin
where v.ready and v.clan == Toreador
```

### not

The opposite.

```kotlin
not this.locked
```

### by

In an `ability`: who may use it, when that isn't the controller of the card. `by anyone()` is every player; the one who uses it is called `user` then.

```kotlin
by bearer.controller
```

## Words for how long, how often and how far

### After `lasting`

| Word | Means |
|---|---|
| `action` | until the action under way is over |
| `combat` | until the combat is over |
| `round` | until the round of combat is over |
| `first_round` | during the first round of the next combat |
| `turn` | until the turn ends |
| `referendum` | until the referendum is over |
| `game` | for the rest of the game |
| `next_unlock` | through the minion's next unlock phase |
| `torpor` | as long as the minion stays in torpor |

### After `limit 1 per`

| Word | Means |
|---|---|
| `action` | each action |
| `combat` | each combat |
| `round` | each round of combat |
| `turn` | each turn, whoever's it is |
| `game` | once in the game |
| `unlock_cycle` | between two unlock phases of the player |
| `referendum` | each referendum |

### After that, for whom it counts: `limit 1 per turn per`

| Word | Means |
|---|---|
| `card` | counts for this one card (so it is without a word here) |
| `minion` | counts for the minion that uses it: "a vampire can play only one ... each action" |
| `player` | counts for the player who uses it |
| `name` | counts every copy of the card, whoever plays it: "only one ... can be played each turn" |
| `mode` | counts every mode of the card by itself: "only one ... can be played at a given Discipline each combat" |

### After `range`, in a `strike`

| Word | Means |
|---|---|
| `close` | usable at close range only |
| `ranged` | usable at close and at long range, a ranged strike |
| `long` | usable at long range only |
| `any` | usable at both ranges, and no ranged strike |

### Kinds of action

After `act`: `bleed`, `burn`, `employ`, `equip`, `hunt`, `leave_torpor`, `other`, `political`, `recruit`. An action of no kind of its own is `other`.

### After the kind of action

| Word | Means |
|---|---|
| `directed` | the text has (D) |
| `undirected` | the text has no (D) |
