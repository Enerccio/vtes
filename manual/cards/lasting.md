---
label: What stays and what lasts
order: 75
---

# What stays and what lasts

## Which cards stay in play

| Card | Where it goes |
|---|---|
| Equipment, retainer, ally | into play by itself |
| Event | into play by itself |
| Master with the tag `location` | into play by itself |
| Master with an `ability`, a `static` or an `on` | into play by itself |
| Any other master | to the ash heap once it is used |
| Action, political action, modifier, reaction, combat card | to the ash heap, unless its effect keeps it |

A card that would go to the ash heap is kept by its effect:

- `put_in_play(self)`: "Put this card in play."
- `put_on(self, v)`: "Put this card on that vampire." The card is then *on* the minion, and `bearer` is that minion.

A political action does it in `passes`. When a script has something for a card in play, and nothing keeps the card there, a message says so:

<!-- wrong -->
```kotlin
card 1000000 "Lasting Favour" {
  traits {
    type: [ACTION]
    text: """+1 stealth action.
Put this card in play. During your unlock phase, gain 1 pool."""
  }
  act other undirected { stealth(+1) }
  on unlock_phase(you) { gain_pool(you, 1) }
}
```

```text
the card goes to the ash heap once it is used, so its 'on' never does anything: put_in_play(self) in its effect keeps it in play, put_on(self, this) puts it on the minion
```

With `effect { put_in_play(self) }` it works:

```kotlin
card 1000000 "Lasting Favour" {
  traits {
    type: [ACTION]
    text: """+1 stealth action.
Put this card in play. During your unlock phase, gain 1 pool."""
  }
  act other undirected { stealth(+1) }
  effect { put_in_play(self) }
  on unlock_phase(you) { gain_pool(you, 1) }
}
```

## All the time

What is so as long as the card is in play is a `static`. With `if` it is so only while the condition is true; the game looks again whenever it matters.

<!-- in EQUIPMENT -->
```kotlin
static { strength(bearer, +1) }
static if bearer.clan == Brujah { bleed(bearer, +1) }
```

A `static` that speaks of the action or the combat under way says so with `during`, or there is no `action` and no `combat` to speak of:

<!-- in EQUIPMENT -->
```kotlin
static during during_action if action.acting == bearer and action.kind == bleed { stealth(bearer, +1) }
static during combat if combat.involves(bearer) and combat.round == 1 { strength(bearer, +1) }
```

In a `static` stand *modifiers*: what makes something different. *Effects*, which happen once, don't belong there. The [reference](../reference/index.md) lists the two apart, and says which modifiers work only in a `static`.

<!-- wrong in MASTER -->
```kotlin
static { gain_pool(you, 1) }
```

```text
'gain_pool' is a one-shot effect; only modifiers are allowed here
```

## Abilities

What somebody can use again and again is an `ability`. It has a name in quotes, says when it can be used (`when`, or `act` if using it is an action), and has the same parts as a card: `target`, `cost`, `limit`, `requires`, `effect`.

<!-- in MASTER -->
```kotlin
tags location
ability "blood" {
  when unlock_phase(you)
  target v: vampire where v.ready and v.controller == you
  cost { lock(self) }
  effect { gain_blood(v, 1) }
}
```

The controller of the card uses it; `by` in the ability names somebody else.

## What `by` takes

`by` stands in three places, and means something else in each.

| Where | It takes | Example |
|---|---|---|
| in an `ability` | the player who may use it | `by bearer.controller`, `by anyone()` |
| behind `choose`, `may`, `either` | the player who decides | `may by p { … }` |
| in the brackets of a word, `by:` | what that word asks for: see its page | `cannot_be_blocked(this, by: allies)` |

For `cannot_be_blocked` it is a [kind of minion](../reference/names.md#kinds-of-minion), without quotes: `allies`, `vampires`, `untitled` and a few more. A clan or a capacity has a word of its own:
`cannot_be_blocked_by_clan`, `cannot_be_blocked_by_capacity`, `cannot_be_blocked_by_younger`.

## Triggers

What happens by itself begins with `on`: a moment, perhaps a condition, and what happens.

<!-- in EQUIPMENT -->
```kotlin
on successful_bleed if action.acting == bearer { gain_pool(you, 1) }
```

It is not the player's choice. For "you may", put a `may` inside; for "you can … to …", an `ability` is better.

Also in an effect: `on combat_ends { … }` waits for the end of the combat, once.

## For a while

`lasting` holds modifiers for some time: `lasting turn { bleed(v, +1) }`.

| The card says | Written |
|---|---|
| for the current action | `lasting action { … }` |
| this combat | `lasting combat { … }` |
| this round | `lasting round { … }` |
| until the end of the turn | `lasting turn { … }` |
| during this referendum | `lasting referendum { … }` |
| until its next unlock phase | `lasting next_unlock { … }` |
| for the rest of the game | `lasting game { … }` |

`stealth(+1)`, `intercept(+1)` and `bleed(+1)` straight in an effect need no `lasting`: they are for the action under way.

To give a minion something it can *use* for a while, put `grant` into the `lasting`:

<!-- in COMBAT -->
```kotlin
when before_range
effect {
  lasting combat {
    strength(this, +1)
    grant "prevent" {
      when damage_prevention if damage.target == this
      limit 1 per round
      effect { prevent(damage, 1) }
    }
  }
}
```

## How often

| The card says | Written |
|---|---|
| once each turn | `limit 1 per turn` |
| once each action | `limit 1 per action` |
| once each combat, once each round | `limit 1 per combat`, `limit 1 per round` |
| a vampire can play only one … each action | `limit 1 per action per minion` |
| you can play only one … each turn | `limit 1 per turn per player` |
| only one … can be played in a game | `limit 1 per game per name` |
| a minion can have only one … | `holding_limit 1` |

In an ability, `limit 1 per turn` counts for that card. "During your unlock phase, you can …" is once in that phase, so it needs `limit 1 per turn` or a cost that locks the card; a message reminds you.

`shared` counts several cards together, by a tag they have in common: a vampire can gain blood from only one hunting ground each turn, `limit 1 per turn per minion shared hunting_ground`.
