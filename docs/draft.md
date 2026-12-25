# Draft

A plan, of which the sets of custom cards, the rarities, the draft effects, the products (cubes and boosters) and the tournaments of existing decks are built. Left is the **draft** itself in the web app.
It needs **sets with an order and rarities**, which official and custom cards have.

## Sets of custom cards

Built: `docs/custom-cards.md`, "Sets". A card's rarity in its set is common, uncommon, rare, vampire or none, as an official card's (`engine.Rarity`).

## Rarities of official cards

Built. The VEKN CSVs have them by set: `Jyhad:C, VTES:C` or `FN:U2` (common, uncommon, rare, vampire; the number is how often the card is on its sheet, `½` too; a card can be on two sheets, `U/R`).
3,430 of the 4,212 cards were in boosters of one of 25 sets; the other 782 are only in precons, promos and boxed sets. `scripts/sets.py` writes them into the engine's list of sets (`sets.txt`), which the
app carries, so the CSVs are not needed at run time; `CardSets.sheets(card, set)` has them, and `CardSearchTest` compares them with the CSV. The rarity stands with a card's details and is a filter of the search:
with a set chosen it means the rarity in that set. A card without one gets it from the cube or product it is put in.

## Draft effects

223 library cards of Third Edition, Sword of Caine, Lords of the Night, Twilight Rebellion, Keepers of Tradition, Ebony Kingdom and Heirs to the Blood were printed
with an additional text for limited play. The VEKN CSVs don't have it, so it comes from a list of its own, `data/draft/draft-effects.tsv` (its origin: the README
beside it), matched to the cards by id. `DraftEffectsTest` holds the scripts' `draft` blocks against it: every text of the list has its block.

**In the language**: a `draft` block in the card's script with its own `text` and further modes, so a card stays one file:

```text
draft {
  text: "[cel] As [aus] above."
  mode [cel] as [aus]
}
```

| Kind in the list | Texts | How it is written |
|---|---|---|
| `mode`: "[cel] As [aus] above." | 64 (built) | `mode [cel] as [aus]`: `as` names the mode it repeats, nothing is written twice |
| `above`: "As above." | 10 (built) | `mode as above`, with a clan or Discipline that takes the place of the printed one, or for anyone |
| `modes`: "[pro] or [ser] As [pro][ser] above." | 2 (built) | a mode for each |
| `requirement`: "As above, but requires only two Aye." | 12 (built) | `as` with `requires`, or `traits { pool_cost: 4 }` for a cost, life or bleed of the card |
| `time`: "As [dom] above, but do not replace until …" | 5 (built) | `as` with another `when`, `replace until`, or scope |
| `target`: "As above, but for any vampire." | 11 (built) | `as` with the target of that name again |
| `changed`: "As above, but remove only …" | 11 (built) | `as` with the effect or ability that is another one |
| `added`: "As above, and …" | 12 (built) | `as` with what comes to it |
| `own`: "+1 stealth action. Burn the Edge to gain 2 pool." | 96 (built) | an ordinary mode in the block, which takes nothing from the card but its type and cost |

What stands in the braces after `as` takes the place of the same part of the mode; `docs/dsl.md`, "Draft effects" has the rules. What a text requires in words stays in "As above"; its clan, Discipline and
path are those of the draft text (ENGINE-CONV-045). An effect of its own may be of another card type, which stands with its marker: `mode [Banu Haqim] [ACTION]` (Warrant, a political action card).

- *Nothing*: an empty `draft { }`, for a card with a draft marking and no text (the list has none). With draft effects on, the card is played as printed and its requirements (clan, Discipline, title, sect) are ignored; its cost and its targets stay.

**In the engine** (built): a game has a switch for draft effects, off by default and saved with the game. Off, the block does nothing and no game changes. On, its modes are offered
beside the card's own. The players' texts (a card large at the table, a model's prompt) show the draft text only when it is on.
The switch is the registry the game is played with: `CardRegistry.withDraft()` has the same cards with the modes of their blocks after their own (`Ir.CardProgram.withDraft`), so whatever goes through a card's
modes sees them, and a mode's number means the same in both. `ModeProgram.traits` is the card as it is in such a mode; `CardProgram.as(mode)` gives it, for the card being played and in play. In the app it is
"Draft effects" on the play page (off by default), a line `draft` in a save (a save without it is off), `SavedGame.registry` for whatever plays a save again.

**Checks**: the text is compared with the list as the card's text is with the CSV; each effect has a test, `as` modes one test per kind
(`DraftEffectsGameTest`), those of their own a scenario each or with others alike (`DraftOwnEffectsTest`), and `DraftCheckTest` plays each of them at the test table. `DraftGamesTest`: a game without them is the game it would be if no card had a block, and the bots' games with them. What a text leaves open is an engine convention (ENGINE-CONV-047).
Texts written for older rules (tapping, "damage" without a kind, cards replaced late) follow the current rules.

## The draft

1. **A product** (built): what is opened. For official sets, boosters by the rarities of the set; the others are made by users, see below. A new product needs only its list and, where
   it has them, its draft effects.
2. **The table**: seats for people and computer players, boosters opened from a seed, one pick at a time, the rest passed on, the direction turning with each booster. A pick has an
   optional time limit. The draft is saved after each pick and can be carried on.
3. **Computer players' picks**: early on the strength of a card; later how it fits what they hold (clans and Disciplines of the crypt, roles, costs). A model can pick too.
4. **The deck**: the deck editor over the drafted cards only, with the rules of limited play (below) and a suggestion for a deck. Computer players build theirs by the same one.
5. **The games**: the drafters' decks at one table with draft effects on, the decks kept under "Drafts" and playable again.

## Cubes and boosters of one's own

Built: `/products` ("Draft" in the header) lists the user's own, those that others share and the ready ones of the official sets; `/products/<uuid>` (`/products/official:<set>`) is one of them.

A page where a user makes products from official cards and custom ones, private or shared like decks:

- **A cube**: a list of cards with their numbers of copies, filled by the card search, from a set, a deck or a pasted list. Boosters are dealt from it without replacement.
- **Boosters**: slots (`7 common, 3 uncommon, 1 rare, 4 vampire`), each filled from a rarity, a set, a card type or a list of cards; a slot can have a chance (`1 in 8: a promo`).
  A card's rarity is the one of its set and can be changed for the product.
- **Checks as it is written**: enough cards for the number of seats; how many crypt cards a player sees, and whether their clans and Disciplines meet library cards that can use them.

How it is made:

- **The model** is plain Java in the engine (`engine.draft`), for the app and the bots: `ProductPlan` is what its maker wrote (a cube's copies, size and least crypt of a booster; the slots of boosters, each a
  `Pool` of a set, of the product's own cards or of a list, by rarity, crypt or library and type, with a chance and what stands there otherwise; rarities changed for the product). `CardStock` says which cards and sets
  there are for a user, custom ones too. `plan.product(name, stock)` is the `Product`: `open(boosters, seed)` gives lists of card ids, the same ones for the same seed on every machine (`Rng`), `table(seats, each, seed)` the
  boosters of each seat. A slot takes a card as often as the set's sheet has it, and a booster has no card twice while its pools have others.
- **Official boosters**: `boosters.txt` in the engine's resources, a line for each of the 25 sets with rarities, with where its composition is from and what of it is a guess; `OfficialBoosters` reads it. Cards without
  a script are never opened, and the page names them.
- **Checks**: `ProductCheck` (bots) on the numbers to be expected at the table, `LimitedRules` for the least numbers below. A library card that no crypt card of the product can use as printed is named with what it needs and
  with the cards that may give it; a switch says whether draft effects count.
- **Kept** by the app (`app.products`, table `draft_products`, V14) as JSON, with the lines of a pasted list that name no card. Rights are those of decks: private or shared with everybody, a trash. Who opens a shared product
  gets it without the custom cards they may not use, and is told how many; its maker is told which cards are not shared.
- **A list** is read by `CardLines` and `DeckImport`: a name on each line, with a number before or after it, or any deck list. A name that is not known, or that several vampires have, is shown to choose from, and else stays with the
  product as an unknown line.
- **A file** (`Contents.file`) has a product whole, for another copy of the app; "As text" writes its cards as a deck list.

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

Built for decks that exist already: `/tournaments` (from the play page and the home page). Drafted decks come with step 6.

A tournament of 5 to 20 players: bots, named computer players and at most one person. It follows the VEKN tournament rules in a simple form, without late arrivals, drop-outs, judges, byes or several decks.

- **Number of players**: only what divides into tables of five and four, with as many fives as possible (3.1.2): 5, 8, 9, 10 and 12 to 20. A choice of 6, 7 or 11 is rounded to the
  nearest one that does, up when both are as near.
- **Rounds**: three by default, two to eight, then a final of the five best. With fewer than 8 players there is no final: the rounds decide (3.1.6).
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
  36, 24, 12 by the place at the table, without the 36 at a table of four; tied players share theirs (3.7.3). Withdrawing gives half a victory point, and so does being in at the time limit (3.7.2).
- **Time**: a game ends after 12 rounds of its table (3 to 30 can be chosen), as the bots are measured. The turns of ousted Methuselahs are not made up for: it is a number of turns, five or four a round.
- **The final**: from the fifth to the first, each places themself in the row, and who plays first is drawn (3.1.3). Bots take a place at random; a person
  in the final chooses theirs. The three crypt cards that 3.1.3 reveals are not shown. The most victory points win; a tie goes to the better place before the final, and the others share the second place (3.7.5).
- **Shown**: the round being played, the standings (a lot that decided is marked), the seating of each round, and every game in the replay. It is saved after each game; it can be stopped and carried on, and goes
  on by itself after a restart of the server. Its user can share it: others see it and its games, and change nothing.
- **With a person**: their table is played in `/play`, the others are played by the bots; the round ends when both are done. Once the person is out, the others play on to the end, on their page or, when they leave it, on the server.
- **With models**: only named computer players, and only after a box is ticked under the number of games it means. They play with what they remembered when the tournament began and learn after each game. After a restart of the server such
  a tournament waits until its user carries it on.

Twenty players are 12 games in three rounds and the final: about 1 second with rule bots on 5 threads (2 on one), 10 with lookahead bots (20 on one).

How it is made:

- **The core** is plain Java in the bots (`bots.event`), for the app and for many runs of the test of a product. `Event` is a tournament: made of a `Plan` (players, rounds, time limit, seed) and the results so far, it says which games are open, who
  sits where, who chooses a place in the final and who stands where; nothing else has to be kept. `Seatings` seats and judges (`optimal-seatings.txt`: archon's table), `Scores` counts a table. `EventRun` plays the open games on
  given threads, round after round, until it is over, stopped, or only a game that is not its own is left; `EventGame` is a game of bots without the app. Every game has its own seed, made of the tournament's, so the threads change nothing.
- **In the app** (`app.tournaments`, table `tournaments`, V15): a `Sheet` (the decks, plans and custom cards as they were at the start) and a `Progress` (the results), as JSON. `Tournaments` plays one tournament at a time on the
  server, the others wait; its games run on the threads of the trials of decks (half of the processors, one at least, lowest priority), those with a model one after the other. One that waits for its person lets the others go first.
- **Its games** are saved like others (`SavedGames`), compressed, in `games/<uuid of the tournament>/`: 2 to 3 KB each. They are not in the lists of the play and replay pages, and the *Games* tab of a deck doesn't count them. The games of a user's last 20
  finished tournaments are kept; of older ones only the results are. Deleting a tournament removes its games.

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
| 0 (built) | Rarities of official cards in the list of sets, the card details and the search |
| 1 (built) | Sets of custom cards: name, order, rarity, symbol, the printed lines; import from the card maker |
| 2 (built) | `draft` in the language, the switch in the engine, the texts that repeat a mode |
| 3 (built) | The other draft effects: the 96 of their own |
| 4 (built) | Products: official boosters, cubes and boosters of one's own |
| 5 (built) | Tournaments: seating, rounds, final, standings; for decks that exist already |
| 6 | Limited play in the engine (recursions, any groups); bots draft and build decks; the test of a product with its report |
| 7 | The draft for a person with computer players, saved after each pick; the deck from it; the games |
| 8 | Several people in one draft |

## Open

- Whether an empty draft effect is found only on master cards. Until a card shows otherwise it is allowed on masters only, where no inferior or superior mode has to be chosen.
- The current draft product: its cards and any draft effects of it are not in the list.
- Several people in one draft need tables shared by users, which the app does not have.
