---
label: The card text
order: 55
---

# The card text

The text is written in the form, or in the script between `"""` and `"""`. The two are the same text. It does two jobs: it is printed, and the script is compared with it: icons, keywords and "Do not replace" have to be found in both.

## Icons

An icon is written in square brackets. *Icons* beside the text puts one in, and in the script the editor offers them when you type `[`.

| Written | Icon |
|---|---|
| `[obf]`, `[OBF]` | the basic and the superior level of a Discipline (Obfuscate) |
| `[ACTION MODIFIER]`, `[REACTION]` and the other types | the card type |
| `(D)` or `[D]` | a directed action |
| `[1 CONVICTION]` | conviction |
| `[MERGED]` | on advanced vampires |

The three letters of a Discipline are those of its icon in deck lists: `[aus]`, `[dom]`, `[pre]`, `[tha]`. A line that begins with a Discipline's icon needs its `mode`: [Modes](script.md#modes).

## Bold and italic

What a real card has in bold or italic is drawn so by itself: a line that only says what the card is, a short first line, the line of a superior Discipline, a reminder in brackets. To choose for yourself, put marks into the text:

| Written | Drawn |
|---|---|
| `[B]Unique[b] location` | **Unique** location |
| `[I]Knock twice.[i]` | *Knock twice.* |
| `[N]Unique location.[n]` | neither bold nor italic, whatever would be drawn by itself |

In a line with something marked bold, only that is bold. The buttons **B**, *I* and N put the marks around what you have selected, and so do Ctrl (or Cmd) with B and I. The marks are for the picture only: what the card does and what the search finds stay the same.

## Lines

A line break in the text is one on the card. Longer lines are broken by themselves, and the text gets smaller until it fits. When it can't be made to fit, a line under the picture says so, and the card can't be published yet.

## The first line

The first line says what the card is, and the script says it with tags. When one is missing, a message asks for it:

<!-- wrong -->
```kotlin
card 1000000 "Contested Pier" {
  traits {
    type: [MASTER]
    text: """Unique location.
Lock this card to gain 1 pool."""
  }
  tags location
  ability "pool" {
    when any_time
    cost { lock(self) }
    effect { gain_pool(you, 1) }
  }
}
```

```text
the card text says "Unique location.": add tag unique
```

| On the card | Tag |
|---|---|
| Unique | `unique` |
| location, hunting ground | `location`, `hunting_ground` |
| Trifle, Out-of-turn | `trifle`, `out_of_turn` |
| Weapon, Weapon: gun, Melee weapon | `weapon`, with `gun` or `melee` |
| (limited) | `limited` |
| Gehenna, Inconnu, Government | `gehenna`, `inconnu`, `government` |
| Black Hand, Seraph, Infernal, Red List | `black_hand`, `seraph`, `infernal`, `red_list` |

## Common words

Cards of today say *lock* and *unlock*, *ready region*, *ash heap*, *Methuselah*. To make your text sound like a real one, look for an official card that does nearly the same with *Find a card* and take over its sentences.
