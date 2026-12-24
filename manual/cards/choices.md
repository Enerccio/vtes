---
label: Targets and choices
order: 85
---

# Targets and choices

## Targets

"Choose a vampire", "a ready minion you control", "another Methuselah": what is chosen **as the card is played** is a `target`. It has a name, a kind and, behind `where`, what fits.

<!-- in MASTER -->
```kotlin
target v: vampire where v.ready and v.controller == you
target p: methuselah where p != you
effect {
  gain_blood(v, 1)
  burn_pool(p, 1)
}
```

If nothing fits, the card can't be played. The kinds you need most are `vampire`, `minion`, `card`, `methuselah` and `int` (a number); all of them are in [Names](../reference/names.md#kinds-of-value).

A target is looked for in play. Elsewhere, say where with `in`:

<!-- in ACTION -->
| Chosen from | Written |
|---|---|
| your hand | `target c: card in hand(you)` |
| your ash heap | `target c: card in ash_heap(you)` |
| your library | `target c: card in library(you)` |
| your uncontrolled region | `target v: vampire in uncontrolled(you)` |
| torpor | `target v: vampire in torpor()` |
| a number of your choice | `target n: int where n >= 1 and n <= 3` |

`hidden` at the end keeps the choice from being shown to the others, as with a card in the uncontrolled region: `target v: vampire in uncontrolled(you) hidden`.

A (D) action at a Methuselah names him or her with `at`: `act bleed directed at p: methuselah where p != you`. See [Actions](kinds/action.md).

## Choices on the way

What is chosen **while the card resolves** stands in the effect.

<!-- in ACTION effect -->
```kotlin
choose v: vampire where v.ready and v.controller == you {
  gain_blood(v, 1)
}
may { draw(you, 1) }
either { gain_pool(you, 1) } or { gain_blood(this, 2) }
```

- `choose` has to be done if anything fits. If nothing does, nothing happens, and the effect goes on.
- `may` asks yes or no. For "you may choose a vampire", put the `choose` into a `may`.
- `either … or …` makes the player take one. There can be more than two.

The player of the card chooses. Somebody else does with `by`: `choose v: vampire where v.controller == p by p { … }`, `may by p { … }`, `either by p { … } or { … }`.

## Each

`for each` does it for all that fit, at the same time. Nobody chooses.

<!-- in ACTION effect -->
```kotlin
for each v: vampire where v.ready and v.sect == Sabbat { burn_blood(v, 1) }
for each p: methuselah where p != you { burn_pool(p, 1) }
```

"Each other Methuselah" is `for each p: methuselah where p != you`.

## Counting

An amount that is counted is written where the number would stand: `gain_pool(you, you.ready_vampires())`.

<!-- in ACTION if -->
| Counted | Written |
|---|---|
| ready vampires you control | `you.ready_vampires()` |
| ready vampires of a clan you control | `you.ready_vampires(clan: Toreador)` |
| ready titled vampires in play | `count_vampires(ready: true, titled: true)` |
| Methuselahs in the game | `methuselah_count()` |
| cards in your hand | `count(hand(you))` |
| cards in your ash heap | `count(ash_heap(you))` |
| locations you control | `you.controls_tagged(#location)` |
| retainers you control | `you.controls_type(Retainer)` |
| Gehenna events in play | `gehenna_events()` |
| counters on this card | `self.counters` |
| half of it, rounded down | `this.blood / 2` |

What has no word of its own is done once for each instead of counted: "gain 1 pool for each vampire your prey has in torpor".

<!-- in ACTION effect -->
```kotlin
for each v: vampire where v.in_torpor and v.controller == you.prey { gain_pool(you, 1) }
```
