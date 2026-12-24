---
label: Votes and referendums
order: 65
---

# Votes and referendums

## Votes

<!-- in ACTION MODIFIER -->
| The card says | Written |
|---|---|
| Only usable during a referendum. +2 votes | `when polling effect { votes(+2) }` |
| This vampire gets +1 vote (always, on a card in play) | `effect { put_on(self, this) } static { standing_votes(bearer, +1) }` |
| A vampire you choose cannot vote | `when polling target v: vampire where v.ready effect { lasting referendum { cannot_vote(v) } }` |

## Successful referendum means

<!-- in POLITICAL ACTION -->
| The card says | Written |
|---|---|
| … each Methuselah burns 1 pool | `passes { for each p: methuselah { burn_pool(p, 1) } }` |
| Choose a Methuselah. … that Methuselah burns 3 pool | `terms { choose p: methuselah } passes { burn_pool(p, 3) }` |
| Choose a vampire. … that vampire is burned | `terms { choose v: vampire where v.ready } passes { burn(v) }` |
| Allocate 4 points among two or more Methuselahs | `terms { let points = allocate(4, min_recipients: 2) } passes { for each p: methuselah { burn_pool(p, points.of(p)) } }` |
| … put this card in play | `passes { put_in_play(self) } static { every_hand_size(-1) }` |
| … put this card on the acting vampire | `passes { put_on(self, this) } static { bleed(bearer, +1) }` |

## A title

<!-- in POLITICAL ACTION -->
| The card says | Written |
|---|---|
| … to represent the title of Prince of Brno | `tags title passes { put_on(self, this) } static { title(bearer, prince, city: "Brno") }` |
| … to represent the title of primogen | `tags title passes { put_on(self, this) } static { title(bearer, primogen) }` |

## If the referendum passes

<!-- in EQUIPMENT -->
| The card says | Written |
|---|---|
| When a referendum this vampire called passes, … | `on referendum_resolved if referendum.passed and referendum.caller == bearer { gain_pool(you, 1) }` |
