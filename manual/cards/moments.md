---
label: Moments and conditions
order: 90
---

# Moments and conditions

Two different things decide whether a card can be used.

A **moment** is a time at which something happens or can be done. It stands behind `when` (the player can use it then) or `on` (it happens by itself then).
A **condition** is something that is true or false. It stands behind `if`, `where` and `requires`.

<!-- in MASTER -->
```kotlin
tags location
ability "pool" {
  when master_phase(you) if you.has_edge and not self.locked
  cost { lock(self) }
  effect { gain_pool(you, 1) }
}
```

Read: *when* it is your master phase, *if* you have the Edge and this card isn't locked.

## The usual moments

| Written | When |
|---|---|
| `when any_time` | whenever its player could do something |
| `when unlock_phase(you)`, `when master_phase(you)`, `when discard_phase(you)` | in that phase of yours. With `any: true` in the brackets: in anybody's. |
| `when during_action` | while an action is under way: action modifiers and reactions |
| `when block_attempted` | somebody tries to block |
| `when blocks_declined` | nobody blocks any more, before the action resolves |
| `when after_resolution` | after the action: "Only usable after resolution" |
| `when before_range`, `when maneuver`, `when before_strikes`, `when damage_prevention`, `when press`, `when round_ends` | the steps of a round of combat, in their order |
| `when polling` | in a referendum, while votes are cast |
| `when as_played` | a card is being played: to cancel it. `played` is that card. |
| `when paying_cost` | a cost is being paid: to make it less |

After `on`: `on successful_bleed`, `on blocked`, `on enters_play`, `on unlock_phase(you)`, `on combat_ends`, `on turn_ends`. All of them, with the names each one knows, are in [Moments](../reference/moments.md).

An action modifier can be played in your own actions and a reaction in others' without saying so. Write `when during_action if …` when there is more to it.

## Phases as conditions

`master_phase` is a moment and stands only behind `when` and `on`. To ask whether it *is* the master phase, use `in_phase` with the phase in quotes:

<!-- in MASTER -->
```kotlin
tags location
static if in_phase("master", you) { hand_size(you, +1) }
```

<!-- in MASTER if -->
| Asked | Written |
|---|---|
| Is it your master phase? | `in_phase("master", you)` |
| Is it the minion phase of whoever has the turn? | `in_phase("minion", whose_turn())` |
| Is it your turn? | `whose_turn() == you` |
| Is it another Methuselah's turn? | `whose_turn() != you` |
| Is an action under way? | `in_action()` |
| Is a combat under way? | `in_combat()` |
| Is a referendum under way? | `referendum_under_way()` |

The phases are `"unlock"`, `"master"`, `"minion"`, `"influence"` and `"discard"`.

## Conditions

| Sign | Asks |
|---|---|
| `==` | is it the same? Two equals signs: one alone gives a name to something. |
| `!=` | is it something else? |
| `<`, `<=`, `>`, `>=` | less, at most, more, at least |
| `in { … }` | is it one of these? |

Clans, sects, titles, types and kinds of action are written without quotes: `v.clan == Toreador`, `this.title in {prince, justicar}`. The names are in [Names](../reference/names.md).

What is true or false already needs no sign: `v.ready`, `v.locked`, `you.has_edge`. Behind the dot it belongs to something: `ready` alone says nothing.

## Combining conditions

- `and`: both have to be true. `or`: one is enough. `not`: the opposite.
- `and` binds closer than `or`: `a or b and c` is "a, or both b and c". When you mix the two, use brackets, and there is no doubt.
- `not` turns the whole comparison behind it around, up to the next `and` or `or`. Brackets make it easier to read: `not (v.title in {prince, justicar})`.

<!-- in MASTER if -->
| The card says | Written |
|---|---|
| a ready vampire you control | `v.ready and v.controller == you` |
| a locked vampire with capacity 4 or less | `v.locked and v.capacity <= 4` |
| a Toreador or Ventrue vampire | `v.clan == Toreador or v.clan == Ventrue` |
| a ready Toreador or Ventrue | `v.ready and v.clan in {Toreador, Ventrue}` |
| a ready vampire who is locked or has no blood | `v.ready and (v.locked or v.blood == 0)` |
| a vampire who is not a prince or justicar | `not (v.title in {prince, justicar})` |
| a vampire with Auspex | `v.has([aus])` |
| a vampire with superior Auspex | `v.has([AUS])` |
| a vampire younger than another | `v.younger_than(m)` |
| a minion controlled by another Methuselah | `m.controller != you` |
| if you have more pool than your prey | `you.pool > you.prey.pool` |

You can also put several conditions one below the other: with two `if`, one inside the other, both have to be true.

## Requirements

`requires` is for the minion that plays the card or uses the ability. The form's clan and Disciplines need no `requires`, but a title, a sect or a capacity does.

<!-- in ACTION -->
| The card says | Written |
|---|---|
| Requires a prince or justicar | `requires this.title in {prince, justicar}` |
| Requires a titled vampire | `requires this.titled` |
| Requires a Camarilla vampire | `requires this.sect == Camarilla` |
| Requires a ready anarch | `requires this.sect == Anarch` |
| Requires a vampire with capacity 7 or more | `requires this.capacity >= 7` |
| Only usable by a locked vampire | `requires this.is_vampire and this.locked` |
| Requires a Black Hand vampire | `requires this.has_tag(#black_hand)` |

On a master card there is no `this`. Ask for what the player has, with the words of [a player](../reference/things/of-methuselah.md):

<!-- in MASTER -->
```kotlin
requires you.ready_vampires(clan: Toreador) >= 1
effect { gain_pool(you, 1) }
```

`if` behind `when` and `requires` are both asked before the card can be played. Use `if` for the situation ("during a bleed") and `requires` for the minion: when nobody can play the card, *Test it* tells you which of them was in the way.
