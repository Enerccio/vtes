---
label: Testing
order: 50
---

# Testing

Four steps, each slower than the one before and closer to a real game.

## 1. No message under the script

While you type, the script is read and compared with the text. A red message is an error: the card isn't used anywhere until it is gone. The others are hints. What to do about each: [Messages](messages.md).

## 2. Test it

*Test it* plays the card at a table made for it, in the seconds it takes to look: four players, a minion of yours that can use the card, and something of most things to aim it at. It tries every way to use the card at every time it knows: your turn, a bleed by you
and against you, blocks, combat at both ranges, a referendum, while a cost is paid.

| It says | It means |
|---|---|
| **It works at the test table.** | Every part of the card was used, and something came of each. |
| **It works in part.** | It could be used, but not every part of it was seen at work. The lines below say which. |
| **Not all of it was seen at work.** | The same, for a vampire: nothing of what the card can do came up. |
| **It could not be used.** | Nobody could play it. The line below says why, as far as that can be found out. |
| **It stopped the test** | The card did something without end. Look for two parts that set each other off. |

Below stands each use with what it changed: "Prey: pool 20 → 18". *What the game said* opens the log of that moment. *As long as it is in play* is what a `static` does.

Read it against your text. "It works" says that something happened, not that it was the right thing: whether "Prey: pool 20 → 18" is what you meant only you know.

## What the table can't show

The test is a hint and no verdict, and a card can be published all the same. It doesn't see what needs a rare situation: a vampire of a certain clan as a target, a third copy of the card, a player close to being ousted.

| It says | Look at |
|---|---|
| "Nobody at the test table can play it: it needs …" | `requires`. If that is what the card asks for, all is well. |
| "… there is nothing it could be aimed at" | the `where` of a `target`: perhaps two conditions exclude each other. |
| "It is never the moment to play it at the test table" | the condition behind `when … if` |
| "Its ability … was never offered" | the same, in that ability |
| "… can be used, but nothing comes of it" | an effect whose target or amount was empty |

To find out which condition is in the way, take one out, test, and put it back.

## 3. Watch a game

Bots play a game, one of them with the card in its deck and in the first hand. It opens at the step where the card is used for the first time. If none of the bots ever uses it, the page says so: then it may be weak or hard to use, and not wrong.

## 4. Play a game

You play against bots and have the card from the start. This is where you find out whether the card is any fun.

## Publish

*Publish* makes a version that decks play with. You can go on changing the card: decks use the last published version until you publish again.
