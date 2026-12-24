---
label: Reference
icon: book
order: 700
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Reference

Every word of the card language, with what it means, what stands in its brackets, and an official card that uses it. To learn the language, start with
[Cards of your own](../cards/index.md); to find a word for a sentence of a card, with [Wordings](../cards/wordings/index.md).

| Page | What is there |
|---|---|
| [Parts and statements](parts.md) | `traits`, `mode`, `when`, `effect`, `if`, `may` and the others that hold a script together |
| [All words, A to Z](all-words.md) | the index |
| [Costs](costs.md) | What makes cards, actions, strikes and blocks cost more or less. |
| [Referendums, titles and contests](referendums-and-titles.md) | Votes and ballots, what happens to a referendum, blood hunts, titles, and contested cards. |
| [Cards and where they are](cards.md) | Hand, library, crypt and ash heap; putting cards in play or on others; counters, names and tags; what may be played. |
| [Combat](combat.md) | Range, strikes, damage and its prevention, presses, and what a minion can't do in combat. |
| [Blood, pool and the Edge](blood-and-pool.md) | Gaining, burning and moving blood and pool; hunting, transfers, victory points, conviction. |
| [Actions, bleeds and blocks](actions-and-blocks.md) | Stealth and intercept, bleeding, who may act, block and react, locking and unlocking. |
| [Vampires and other minions](minions.md) | Disciplines, capacity, clan and sect, torpor and diablerie, control, allies and retainers. |
| [Players, turns and chance](players-turns-and-chance.md) | Phases, seats, choosing and allocating among players, auctions, coins and dice. |
| [What things have](things/index.md) | what can be asked of a card, a minion, a player, an action, a combat: `v.blood`, `you.prey` |
| [Moments](moments.md) | what stands after `when` and `on` |
| [Tags](tags.md) | keywords, and what is special about a card |
| [Names](names.md) | clans, sects, titles, card types, kinds of minion and of value |

## How to read an entry

```kotlin
damage(target: minion, amount: int, aggravated: bool?)
```

In the brackets stand the parts, in this order, each with its name and what kind of value it is ([the kinds](names.md#kinds-of-value)). A question mark means that
the part can be left out. What must be there is given in order, `damage(opponent, 1)`; what can be left out is best given by its name, `damage(opponent, 1, aggravated: true)`.

`-> a number` behind a word is what it gives.

Card names in an explanation are the cards the word was made for. Letters and a date (LSJ 20020612, ANK 20171225, PIB, RTR) name an official ruling, and
ENGINE-CONV a decision of the simulator where the rules leave something open; those are listed in the
[design notes](https://github.com/Enerccio/vtes/blob/master/docs/design.md).
