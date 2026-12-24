# How cards are written

A card's script says two things: what is **printed** on the card, and what the card **does**. The form writes the first part for you. The second part is a few short lines, in words close to those on a real card. This page shows them with cards that work: *Make a card of it* under an example gives you a card of your own that begins as that one.

Nothing you write can break anything. While something is wrong with a script, a line under it says what and where, and the card is not used anywhere.

## The first card: a bleed with +1 bleed

Press *New card*, choose *Action*, give it a name. That is already this card:

```vtes
card 1000000 "Whispered Offer" {
  traits {
    type: [ACTION]
    text: """(D) Bleed with +1 bleed."""
  }
  act bleed directed { bleed(+1) }
}
```

- `card`, a number and the name. The number is given to you; leave it as it is.
- `traits { … }` is what is printed: the type and the text, later also costs and Disciplines. Change them in the form.
- `act bleed directed { bleed(+1) }` is what it does. Read it as: *using this card is an action; it is a bleed; it is directed at somebody; it has +1 bleed from the start*.

To make it +2 bleed, change `bleed(+1)` to `bleed(+2)`, and the text with it. To make it cost 1 blood, set *Blood cost* in the form. To give it +1 stealth too, write `{ bleed(+1) stealth(+1) }`.

Then press *Test it*. A line such as "Prey: pool 20 → 18" is the card at work: 1 for the vampire's own bleed, and 1 of yours.

## Other actions

An action that is no bleed begins with `act other`. It is `directed` when the text has (D) and `undirected` when it hasn't. What happens when the action succeeds stands in `effect`.

```vtes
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

- `target v: vampire where …` lets the player choose a vampire as the card is played. `v` is the name you give it, to speak of it further down.
- After `where` stands what fits: `v.ready` (it is in the ready region) and `v.controller == you` (you control it). `==` asks whether two things are the same, `!=` whether they are not. There are `and`, `or` and `not`.
- `effect { gain_blood(v, 2) }`: that vampire gains 2 blood.

Words that are always there: `you` (who plays the card), `this` (the minion that plays it), `self` (the card itself), `opponent` (the other minion in a combat), `bearer` (the minion a card is on), `action` (the action under way).

## Disciplines

A line of the text that begins with an icon is a `mode`: one way to play the card. In the text field, write the icon as three letters in square brackets: `[obf]` for the basic one (older cards say inferior), `[OBF]` for the superior one. The script says it the same way.

```vtes
card 1000000 "Step Into Shade" {
  traits {
    type: [ACTION MODIFIER]
    disciplines: [obf]
    text: """[obf] +1 stealth.
[OBF] +2 stealth."""
  }
  mode [obf] { effect { stealth(+1) } }
  mode [OBF] { effect { stealth(+2) } }
}
```

An action modifier needs no more: the game knows that it is played during an action of your own. Every icon in the text needs its mode, and every mode its icon; the messages under the script say when one is missing.

## Bold, italic and icons

What a real card has in bold and in italics is drawn so by itself: a line that only says what the card is ("Unique.", "Master: unique location."), a short first line, the line of a superior Discipline, a reminder in brackets. To choose it yourself, put marks into the text:

- `[B]…[b]` is bold, `[I]…[i]` is italic. In a line with something marked bold, only that is bold.
- `[N]…[n]` is neither: nothing in it is bold or italic by itself.

The buttons **B**, *I* and N over the script and over the form's card text put them around what you select, and so do Ctrl (or Cmd) with B and I; once more takes them off. *Icons* beside them puts in the marker of a Discipline, of a card type or of a directed action, which you can write as `(D)` or `[D]`. The marks are only for the picture: nothing else on the card changes with them.

```vtes
card 1000000 "The Back Room" {
  traits {
    type: [MASTER]
    text: """[B]Unique[b] location.
Lock this card during your master phase to gain 1 pool. [I]Knock twice.[i]"""
  }
  tags unique, location
  ability "pool" {
    when master_phase(you)
    cost { lock(self) }
    effect { gain_pool(you, 1) }
  }
}
```

## Reactions

```vtes
card 1000000 "Sudden Noise" {
  traits {
    type: [REACTION]
    text: """+1 intercept. Only usable by a vampire with capacity 4 or more."""
  }
  requires this.capacity >= 4
  when during_action
  effect { intercept(+1) }
}
```

- `requires` is what has to be true of whoever plays it. `>=` is "at least", `<=` "at most".
- `when` is the time at which it can be used. `during_action` is any time while an action is under way.

## Combat

A strike has its own block. `range ranged` is one that works at both ranges; without it the strike is a close one.

```vtes
card 1000000 "Thrown Glass" {
  traits {
    type: [COMBAT]
    disciplines: [cel]
    text: """[cel] Strike: 1R damage.
[CEL] Strike: 1R damage, with 1 optional maneuver."""
  }
  mode [cel] {
    strike { range ranged effect { damage(opponent, 1) } }
  }
  mode [CEL] {
    strike {
      range ranged
      effect { damage(opponent, 1) }
      ability "optional maneuver" {
        when maneuver
        effect { maneuver() }
      }
    }
  }
}
```

What is no strike says when it is played: `when maneuver`, `when press`, `when before_range`, `when damage_prevention`. This one can be played in two ways that have no icon, so the modes have names:

```vtes
card 1000000 "Shoulder Through" {
  traits {
    type: [COMBAT]
    text: """Maneuver. Alternatively, press."""
  }
  mode "maneuver" { when maneuver effect { maneuver() } }
  mode "press" { when press effect { press() } }
}
```

## Master cards, and cards that stay in play

A master card that is used once is only its effect:

```vtes
card 1000000 "Old Money" {
  traits {
    type: [MASTER]
    text: """Gain 2 pool."""
  }
  effect { gain_pool(you, 2) }
}
```

Several things one after the other are several lines. When the text joins them with "and", put them in `together { … }`.

A location stays in play: its tags say that it is one. What it can do whenever its controller wants it is an `ability`. Each ability has a name and says when it can be used.

```vtes
card 1000000 "The Quiet Club" {
  traits {
    type: [MASTER]
    pool_cost: 1
    text: """Unique location.
Lock this card during your unlock phase to give a ready vampire you control 1 blood."""
  }
  tags unique, location
  ability "blood" {
    when unlock_phase(you)
    target v: vampire where v.ready and v.controller == you
    cost { lock(self) }
    effect { gain_blood(v, 1) }
  }
}
```

"Lock this card **to** do something" is a cost: it is paid first, and a locked card can't pay it. "Once each turn" is `limit 1 per turn`.

## Equipment, retainers and allies

The game knows how these come into play. You write what the minion gets. `static { … }` holds all the time while the card is in play, and `bearer` is the minion it is on.

```vtes
card 1000000 "Borrowed Coat" {
  traits {
    type: [EQUIPMENT]
    pool_cost: 1
    text: """The bearer can get +1 stealth when bleeding, once each action."""
  }
  ability "stealth" {
    when during_action if action.acting == bearer and action.kind == bleed
    limit 1 per action
    effect { stealth(bearer, +1) }
  }
}
```

```vtes
card 1000000 "Watchful Crow" {
  traits {
    type: [RETAINER]
    blood_cost: 1
    text: """Animal with 1 life.
The employer gets +1 intercept."""
  }
  static { intercept(bearer, +1) }
}
```

An ally has life, strength and bleed in the form, and a script only for what else it can do:

```vtes
card 1000000 "Night Porter" {
  traits {
    type: [ALLY]
    pool_cost: 2
    life: 2
    strength: 1
    bleed: 1
    text: """Mortal with 2 life. 1 strength, 1 bleed.
This ally gets +1 intercept while unlocked."""
  }
  static if not self.locked { intercept(self, +1) }
}
```

## Political actions

`terms` is what is chosen before the vote, `passes` what happens when the referendum passes. The game does the voting.

```vtes
card 1000000 "Shared Burden" {
  traits {
    type: [POLITICAL ACTION]
    text: """Successful referendum means each Methuselah burns 1 pool."""
  }
  passes {
    for each m: methuselah { burn_pool(m, 1) }
  }
}
```

## Vampires

What stands in the form is enough for a vampire without a text of its own. "+1 bleed" is a `static`; what the vampire can do is an `ability`; what happens by itself begins with `on`.

```vtes
card 1000000 "Ilse of the Towers" {
  traits {
    type: [VAMPIRE]
    clan: Toreador
    capacity: 6
    disciplines: [cel] [AUS] [PRE]
    sect: Camarilla
    group: 6
    text: """Camarilla: +1 bleed. When this vampire successfully bleeds, she gains 1 blood."""
  }
  static { bleed(self, +1) }
  on successful_bleed if action.acting == self { gain_blood(self, 1) }
}
```

## Things that last, and choices on the way

`lasting` is for what holds for a while: `lasting action`, `combat`, `round`, `turn`, `referendum`, `game`. `may` leaves it to the player, `if … else …` asks whether something is true.

```vtes
card 1000000 "Second Wind" {
  traits {
    type: [ACTION]
    text: """+1 stealth action.
This minion gets +1 strength for the rest of the game. If this minion has no blood, unlock this minion. You may draw a card."""
  }
  act other undirected { stealth(+1) }
  effect {
    lasting game { strength(this, +1) }
    if this.blood == 0 { unlock(this) }
    may { draw(you, 1) }
  }
}
```

## Finding the right word

You don't have to know the words. *Help* finds them two ways:

- Ask in plain words: "burn pool", "unlock", "block". You get the words of the language, each with what it means and how it is written.
- Or write what the card should say: the official cards whose text says that. Open one to see how it is written beside your own script, and put its lines into yours. Nearly everything a card can do is on one of them.

Put the caret on a word in a script, and the help shows what it means. While you type, the editor offers what fits there, and in the brackets of a word it shows its parts over the line, with the one you are at marked. Escape closes both; Ctrl and Space show what fits again.

*Find a card* opens any card by its name: the official ones, yours and those that others share. Copy its script or a part of it, or insert its rules into yours.

In the brackets of a word stand its parts, as in `damage(target: minion, amount: int, aggravated: bool?)`. Give them in that order. What has a question mark can be left out; give it by its name, `aggravated: true`, when it isn't next in line. An `int` is a number, a `bool` is `true` or `false`.

Some parts take only certain words. The help lists them under the word: `in_phase("master", you)` takes one of `"unlock"`, `"master"`, `"minion"`, `"influence"`, `"discard"`. Write the quotes where they stand there.

A moment (`master_phase`, `paying_cost`) stands after `when` or `on`. Whether something is so is asked after `if`: "during your master phase" as a condition is `if in_phase("master", you)`.

## When it doesn't work

- The messages under the script name the line. The first one is the one to look at: the others often go away with it.
- "The script has no rules, but the card text has": the card's text says something, and the script doesn't yet.
- A message that names another word ("did you mean") is about a slip: that is the word nearest to yours.
- *Test it* uses the card at a table made for it, and says what changed, or why nobody could play it.
- *Watch a game* lets bots play with it, *Play a game* lets you.
- *Publish* when it is good. Decks use the published version, so you can go on writing without changing them.
