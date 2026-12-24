---
label: The first card
order: 100
---

# The first card

Open **Card designer** in the menu, press **New card**, choose *Action* and give it the name Whispered Offer. The script is there already:

```kotlin
card 1000000 "Whispered Offer" {
  traits {
    type: [ACTION]
    text: """(D) Bleed with +1 bleed."""
  }
  act bleed directed { bleed(+1) }
}
```

| Line | What it says |
|---|---|
| `card 1000000 "Whispered Offer" {` | The number and the name. The app gives each card its number, and it keeps it: leave it as it is. Yours is another one than here. |
| `traits { … }` | What is printed. The form writes this part: change it there or here, both follow each other. |
| `act bleed directed { bleed(+1) }` | What it does: playing it is an action, a bleed, directed at somebody, and it begins with +1 bleed. |
| `}` | Every `{` needs its `}`. |

## Change it

1. Make it +2 bleed: write `bleed(+2)`, and change the text in the form to "(D) Bleed with +2 bleed."
2. Let it cost 1 blood: in the form, *Blood cost* 1. The line `blood_cost: 1` appears in `traits`.
3. Give it +1 stealth as well. Two things stand in the braces one after the other, with a space between them:

```kotlin
card 1000000 "Whispered Offer" {
  traits {
    type: [ACTION]
    blood_cost: 1
    text: """+1 stealth action.
(D) Bleed with +2 bleed."""
  }
  act bleed directed { bleed(+2) stealth(+1) }
}
```

While something is wrong, a line under the script says what and where. Such a card isn't used anywhere, so you can try whatever you like.

## Test it

Press **Test it**. The card is played at a table made for it, and the result says what changed: "Prey: pool 20 → 17" is the vampire's own bleed of 1 and your 2.

*Watch a game* shows bots with the card in one of their decks. *Play a game* gives it to you. *Publish* makes it a card that decks can hold.

## A second card

An action that is no bleed is `act other`. What happens when it succeeds stands in `effect`.

```kotlin
card 1000000 "Quiet Evening" {
  traits {
    type: [ACTION]
    text: """+1 stealth action.
A ready vampire you control gains 2 blood."""
  }
  act other undirected { stealth(+1) }
  target v: vampire where v.ready and v.controller == you
  effect { gain_blood(v, 2) }
}
```

- `target v: vampire` lets the player choose a vampire. `v` is a name you give it, to speak of it in the lines below. Any name will do.
- `where …` says which ones can be chosen: ready ones that you control.
- `gain_blood(v, 2)`: that vampire gains 2 blood.

You didn't have to know the word `gain_blood`. Ask *Help* beside the script for "gain blood", look at the [wordings](wordings/index.md), or find an official card that does the same.

Next: [How a script is built](script.md).
