# Draft

A plan, nothing of it is built. Two parts that can be built apart: **draft effects** in the engine, and the **draft** itself in the web app. Both need
**sets with an order and rarities**, which custom cards get too.

## Sets of custom cards

A designer groups cards into sets of their own. A set has a name, an abbreviation, an own symbol (an uploaded picture) and the format in which the number is printed;
a card in it has a position and a rarity (common, uncommon, rare, vampire, or none).

- The picture can show, each switched on by itself: the number and the size of the set (`12/211`, or a format with `{position}` and `{total}`), the set's symbol, the artist
  with or without "Illus.", the copyright line, "NOT FOR LEGAL PLAY", and a clan symbol of one's own. The line that says a card is custom always stays.
- The size is counted, not typed: moving a card renumbers the others.
- A set is a list in the designer, reordered by dragging, exported and imported whole.
- A published version keeps the look it was published with; numbers that changed since are offered as a new version.
- Schema: a new migration (sets, and the card's set, position and rarity).

## Rarities of official cards

The VEKN CSVs have them, by set: `Jyhad:C, VTES:C` or `FN:U2` (common, uncommon, rare, vampire; the number is how often the card is on its sheet). 3,430 of the 4,212 cards were in
boosters of one of 24 sets; the other 782 are only in precons, promos and boxed sets. `scripts/sets.py` writes them into the engine's list of sets, which the app carries, so the
CSVs are not needed at run time. The rarity is shown with a card's details and can be searched, and boosters are built from it. A card without one gets it from the cube or product it is put in.

## Draft effects

About 220 library cards of Third Edition, Sword of Caine, Lords of the Night, Twilight Rebellion, Keepers of Tradition, Ebony Kingdom and Heirs to the Blood were printed
with an additional text for limited play. The VEKN CSVs don't have it, so it comes from a list of its own and is matched to the cards by name.

**In the language**: a `draft` block in the card's script with its own `text` and further modes, so a card stays one file:

```text
draft {
  text: "[cel] As [aus] above."
  mode [cel] as [aus]
}
```

- *As another mode, with another Discipline* (about a third of the texts): `as` names the mode it repeats, nothing is written twice.
- *As above, but …* (about a quarter): `as` with a changed requirement, cost, target or limit.
- *An effect of its own*: an ordinary mode.
- *Nothing*: an empty `draft { }`, for a card with a draft marking and no text. With draft effects on, the card is played as printed and its requirements (clan, Discipline, title, sect) are ignored; its cost and its targets stay.

**In the engine**: a game has a switch for draft effects, off by default and saved with the game. Off, the block does nothing and no game changes. On, its modes are offered
beside the card's own. The players' texts (card details, a model's prompt) show the draft text only when it is on.

**Checks**: the text is compared with the list as the card's text is with the CSV; each effect has a test, `as` modes one test per kind. What a text leaves open is an engine convention.
Texts written for older rules (tapping, "damage" without a kind, cards replaced late) follow the current rules.

## The draft

1. **A product**: what is opened. For official sets, boosters by the rarities of the set; the others are made by users, see below. A new product needs only its list and, where
   it has them, its draft effects.
2. **The table**: seats for people and computer players, boosters opened from a seed, one pick at a time, the rest passed on, the direction turning with each booster. A pick has an
   optional time limit. The draft is saved after each pick and can be carried on.
3. **Computer players' picks**: early on the strength of a card; later how it fits what they hold (clans and Disciplines of the crypt, roles, costs). A model can pick too.
4. **The deck**: the deck editor over the drafted cards only, with the rules of limited play (below) and a suggestion for a deck. Computer players build theirs by the same one.
5. **The games**: the drafters' decks at one table with draft effects on, the decks kept under "Drafts" and playable again.

## Cubes and boosters of one's own

A page where a user makes products from official cards and custom ones, private or shared like decks:

- **A cube**: a list of cards with their numbers of copies, filled by the card search, from a set, a deck or a pasted list. Boosters are dealt from it without replacement.
- **Boosters**: slots (`7 common, 3 uncommon, 1 rare, 4 vampire`), each filled from a rarity, a set, a card type or a list of cards; a slot can have a chance (`1 in 8: a promo`).
  A card's rarity is the one of its set and can be changed for the product.
- **Checks as it is written**: enough cards for the number of seats; how many crypt cards a player sees, and whether their clans and Disciplines meet library cards that can use them.

## Testing a product

*Test it* lets bots draft it and play, many times over, in the background and stoppable, like the trials of decks. One run is a tournament (below) whose players draft at their first table, build decks and play them with draft effects on; each run has its
own seed, and any of them can be opened: its picks, its decks, its standings, its games in the replay.

What it reports:

| About | Numbers |
|---|---|
| Cards | how early a card is picked, how often it gets into a deck, how often it is played, the score of the decks with it beside those that saw it and did not have it |
| Clans and Disciplines | how often drafted, how they score, which find too few cards |
| The product | decks that come out short of playable cards, length of the games, ousts, games that end by time |

- Differences are shown with their uncertainty, and cards with too few games as unknown.
- The numbers say how the **bots** fare. They are good for cards nobody can use, clans without support and cards far too strong, less so for cards that need a plan or a deal at the table.
- The same picks can be repeated after a change of the product, so that two versions are compared on the same seeds.
- A draft with a model at some seats is possible by hand, for few games: it uses the allowance.
- A bot must pick by more than the results themselves show, or a card it never picks is never measured: part of the seats pick with some randomness.

## Tournaments

A tournament of 5 to 20 players, for drafted decks and for ordinary ones: bots, or named computer players. Its tables are played one after another (bots alone: several at once,
as many as the machine has threads to spare). It follows the VEKN tournament rules in a simple form, without late arrivals, drop-outs, judges, byes or several decks.

- **Number of players**: only what divides into tables of five and four, with as many fives as possible (3.1.2): 5, 8, 9, 10 and 12 to 20. A choice of 6, 7 or 11 is rounded to the
  nearest one that does, up when both are as near.
- **Rounds**: three by default, two at least, then a final of the five best. With fewer than 8 players there is no final: the rounds decide (3.1.6).
- **Seating**: as in `archon` (github.com/vtes-biased/archon, MIT, its notice kept with what is taken from it). The players are shuffled for the first round. The second and third are
  read from its table of optimal seatings for the number of players; further rounds are searched for by simulated annealing. A seating is judged by its nine rules, an earlier one
  weighing more than all later ones:
  1. nobody has the same predator or prey twice;
  2. no two players meet in every round;
  3. the victory points to be had (tables of four and five) are spread evenly;
  4. no two players meet twice;
  5. nobody sits fifth twice;
  6. no two players are in the same relation to each other twice;
  7. nobody sits in the same seat twice;
  8. the transfers of the first turn are spread evenly;
  9. no two players are neighbours twice, or non-neighbours twice.
- **Scores**: game wins, then victory points, then tournament points, then a draw (3.1). A game win needs 2 victory points and more than anyone else (3.7.1). Tournament points are 60, 48,
  36, 24, 12 by the place at the table, without the 36 at a table of four; tied players share theirs (3.7.3).
- **The final**: from the fifth to the first, each places themself in the row, and who plays first is drawn (3.1.3). Bots take a place at random at first. The most victory
  points win; a tie goes to the better place before the final (3.7.5).
- **Shown**: the round being played, the standings, the seating of each round, and every game in the replay. It is saved after each game and can be carried on.
- **With a person**: their table is played in `/play`, the others are played by the bots.

Twenty players are 12 games in three rounds and the final.

## Rules of limited play

From the VEKN tournament rules, section 7. They count boosters of 11 cards; for others, all the cards together are divided by 11.

| Boosters | Least crypt | Least library | Recursions |
|---|---|---|---|
| 12 or more | 12 | 40 | 0 |
| 8 to 11 | one a booster | 40 | 0 |
| 7 | 7 | 35 | 1 |
| 6 | 6 | 30 | 1 |
| 5 | 5 | 25 | 1 |
| 4 | 4 | 20 | 2 |
| 3 | 3 | 15 | 3 |
| 2 | 2 | 10 | 5 |
| 1 | 1 | 5 | 11 |

- At most 90 library cards. The crypt may mix all groups. Only drafted cards, and those the organizer gives to all.
- **A recursion** is a discard phase action: shuffle the library cards of one's ash heap into the library. Who has one left has not exhausted their library and can't withdraw. The
  engine needs it, as a setting of the game beside draft effects.
- Packs go to the left, and the direction turns with each pack (7.6). Players draft in pods, which can be the tables of the first round (7.5.1).

## Order

| Step | What |
|---|---|
| 0 | Rarities of official cards in the list of sets, the card details and the search |
| 1 | Sets of custom cards: name, order, rarity, symbol, the printed lines; import from the card maker |
| 2 | `draft` in the language, the switch in the engine, the texts that repeat a mode |
| 3 | The other draft effects, in batches by set |
| 4 | Products: official boosters, cubes and boosters of one's own |
| 5 | Tournaments: seating, rounds, final, standings; for decks that exist already |
| 6 | Limited play in the engine (recursions, any groups); bots draft and build decks; the test of a product with its report |
| 7 | The draft for a person with computer players, saved after each pick; the deck from it; the games |
| 8 | Several people in one draft |

## Open

- Whether an empty draft effect is found only on master cards. Until a card shows otherwise it is allowed on masters only, where no inferior or superior mode has to be chosen.
- The current draft product: its cards and any draft effects of it are not in the list.
- Five names of the list are spelled differently from the cards: Command of the Beast, Mantle of the Bestial Majesty, Khazar's Diary (Endless Night), Therbold Realty, Trophy: No Questions.
- Several people in one draft need tables shared by users, which the app does not have.
