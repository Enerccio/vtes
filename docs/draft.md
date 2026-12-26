# Draft

A plan, of which the sets of custom cards, the rarities, the draft effects, the products (cubes and boosters), the tournaments of existing decks
the test of a product, which bots draft and play, and the draft of one or several people with computer players are built. Left is a table for several people: the game itself can have them.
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
2. **The table** (built, `Draft` in `engine.draft`): seats for people and computer players, boosters opened from a seed, one pick at a time, the rest passed on, the direction turning with each booster. A pick has an
   optional time limit. The draft is saved after each pick and can be carried on.
3. **Computer players' picks** (built): early on the strength of a card; later how it fits what they hold (clans and Disciplines of the crypt, roles, costs). They pick and build for a player that a model plays, too.
4. **The deck** (built): the deck editor over the drafted cards only, with the rules of limited play (below) and a suggestion for a deck. Computer players build theirs by the same one.
5. **The games** (built): the drafters' decks at one table, or as a tournament, with draft effects on, the decks kept under "Drafts" and playable again.

`/drafts` (from *Draft*, the play page and the home page) lists the user's drafts, `/drafts/new` begins one (*Draft it* on the page of a product has it chosen), `/drafts/<uuid>` is one of them.

- **Who plays**: the user and 3 to 19 others, as many as can be seated at tables of five and four: rule, search or lookahead bots, and computer players with a name. The seats are drawn. All computer players
  pick and build by the same judgement (`Drafter`, `DeckMaker`); the choice is who plays their decks.
- **Picking**: the pack as large images, the card pointed at beside it with its text and its draft text, what the user has by type, clan, Discipline, cost or booster, to whom the pack goes and how many wait. A click chooses a card,
  *Take* or a double click takes it. On a phone the pack, one's cards and the card are tabs, and *Look* shows the chosen card large.
- **The time for a pick**, when there is one, runs while the draft is open on a page (with several people: on anybody's, and then for all of them). When it is up the chosen card is taken, else the one a bot would take.
- **What is not shown**: how many packs lie with whom is known to all, what others took and what is in other packs is not. *Everybody's picks* are there when the first game or tournament of the decks is over, or as soon as the user asks for them
  after the last pick: each player's deck and picks, and for every pick the pack it was taken from.
- **The deck** is built in the parts of the deck editor over the drafted cards, with the checks of limited play; *Suggest a deck* puts in what a bot would build, to be changed. Who drafted fewer cards of a kind than the least number plays all of them.
  *Save to my decks* copies it as an ordinary deck.
- **The games**: four or five play a single game, five to twenty a tournament of 2 to 8 rounds. The first time they sit as they drafted (7.5.1), after that the seats are drawn. The decks can play as often as the user likes, also after a change of theirs.

How it is made:

- `app.drafts`, table `drafts` (V17, V18), as JSON: a `DraftSheet` (the opened boosters, the pods, the seats, the custom cards as they were) and a `DraftProgress` (picks, decks and games). The boosters are kept and not opened again, so neither the product nor how it is
  opened can change a draft that goes on. A seat has the id of its user, null for a computer player, and picks, decks and clocks go by seat: people at other seats need no change of what is stored.
- `Drafts` holds what is being looked at. A pick is kept with the computer players' answers to it before the page sees it; one comes with the number of cards the user had, so a click that comes twice takes one card. A page is given `Seen`, which has only what the
  user knows; `DraftsTest` holds the pictures on the page against the packs they saw.
- Its games are tournaments (`app.tournaments`, `Sheet.drafted` and `Sheet.recursions`); one round at a single table is one game (`Event.Plan`). They are in the list of tournaments too, and only the games of a user's last 20 are kept; the picks and decks stay until the
  draft is deleted, which removes its games. A user can have ten drafts in which cards are still being picked.

### Several people in one draft

- **Sitting down.** With more than one under *People*, `/drafts/new` makes a draft that has not begun: its host gets a link, `/drafts/join/<token>` (192 random bits, `decks.Tokens`), to send to the others; the app sends nothing. Whoever is logged in and has it sees
  the settings and who sits there, and takes a seat or leaves it. The host can take somebody off (who can't come back with that link), withdraw the link or make a new one, and begins. Bots get the seats that are free. Until then a `DraftPlan` is kept; the boosters are
  opened when it begins, from a number that nobody chose or sees. The host needs the right to the product, the others see of its private custom cards what the draft shows, drawn plainly.
- **Picking.** Everybody picks when a pack lies in front of them, and sees who is waited for. A limited time runs for all as long as anybody has the page open, so one who left holds up nobody; when nobody is there it stands still. After a restart of the server the
  times begin anew.
- **A bot takes a seat for good** when its person gives it up, is deleted, or was warned by the host and did not go on within 2 minutes (10 for the deck). It picks on, and plays the deck that was ready or builds one. If it was the host's seat the next person is the host. Who
  lost a seat does not see the draft any more; games they have begun stay theirs.
- **Decks.** Each builds their own and says when it is ready; the others see only that. A change takes the word back.
- **Games together.** The host can begin a game or a tournament that all people of the draft play with each other, each with their own deck, once all decks are ready; the computer players of the draft are on their seats, a rule bot where a model would be. It is a tournament with several
  people (below), at tables with clocks; the draft's page has everybody's way to their table. It belongs to the host and goes with the draft when that is deleted.
- **Games of one's own.** Each person can also begin their own games and tournaments, with rule bots on the other people's seats, when all decks are ready. In the games of somebody who isn't the host a bot plays for the host's computer players with a name, for a model a rule bot.
  Who plays sees the others' decks, so from the first game of anybody on no deck can be changed, until everybody's picks are shown to all: when the first game or tournament of anybody is over, or when the host shows them after all decks are ready. After
  that a deck can be changed again; the others play against the last one that was said to be ready.
- **Rights.** Only who sits in a draft sees it; its host alone deletes it, for all, and the games that others have begun for themselves stay. A tournament of drafted decks with another user's private cards can't be shared with every user.

How it is made: `draft_people` (V18) has who sits in a draft, its owner is the host. All that happens in a draft happens in `Drafts` with the lock of its `Live`, is kept in one transaction and only then told to the pages; when it can't be kept the draft is read again as it
was. Every method asks the current user's seat there. A page follows with `ui.PageTask`: Vaadin runs the tasks of a page on whatever thread has its session at hand, also on another user's request; the platform's `VaadinSessionScope` has the page's own user there
(`SharedDraftsTest`).

### Several people at one table

Ordinary games with several people are at `/tables`, a table held on the server with an invitation, clocks and a page: `docs/shared-table.md`. The game itself is `play.LiveGame` (`docs/design.md`, Several people in one game). The games of a tournament or a draft that several people play with each
other are at such tables too (Tournaments → With several people).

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

*Test it* on the page of a cube or of boosters (`/products/<id>`) asks for the players (5 to 20, only numbers that can be seated), the boosters of each, the number of drafts (100 to begin with, 500 at most), and under
*More settings* the rounds, the time limit, the bot, draft effects and the number of the first boosters. The report has a page, `/product-tests/<uuid>`:

- **In short**: what is wrong with the product, in sentences, and the cards that stand out. **Cards**: every card with its numbers, the score as a line from the least to the most it is likely to be. **Clans and Disciplines**.
  **Drafts**: any run with its standings, decks, picks booster by booster, and its games in the replay. **Compare**: beside another test of the user's.
- **The score of a card** is the victory points a game of the decks with it, less those of players who saw it in a booster and don't have it in their deck. Both are first taken as differences from the average of their kind: players who
  pick by judgement are compared with their like, those who pick by fancy with theirs.
- **Uncertainty**: the players of one draft are not independent of each other, so the error is worked out from the drafts and not from the players (clustered by run), and the range holds the true value in 19 of 20 cases. With fewer than 12 players
  on either side, or fewer than 8 drafts, a card is "too few games".
- **Many comparisons**: of 300 cards about 15 would lie beyond their range by luck alone. So a card is called better or worse only when it passes the Benjamini-Hochberg procedure at 5 % over all cards that were judged: of the cards named so, about one
  in twenty is luck. Clans and Disciplines are judged the same way among themselves, and so are the changes between two tests. The page says so in plain words.
- **Two versions** of a product with the same settings open their boosters from the same numbers, and are compared draft by draft (paired); otherwise as two samples. Cards only in one are listed.
- The numbers say how the **bots** fare. They are good for cards nobody can use, clans without support and cards far too strong, less so for cards that need a plan or a deal at the table. The rule bots bleed rather than equip or call a
  referendum, never become Anarch by themselves, and play few combat cards: such cards look worse, or no better than nothing. "Played" shows it: a card that is in decks and hardly played says more of the bots than of itself.
- Decks of good cards lift all of their cards: the score is of the deck with the card, not of the card alone.

How it is made:

- **The draft** (`engine.draft.Draft`, plain Java): boosters for each seat, pods that are the tables of the first round (7.5.1), a pick at a time, passed to the left and turning with each booster (7.6). Its state is the picks: with them it carries on where it was.
  Seats don't wait for each other more than the cards make them, and the order in which they pick changes nothing.
- **What bots know of a card** (`bots.draft`): `CardWorth` gives it a number from its type, cost, roles, capacity; its weights come from a regression over 25,000 decks of cards picked at random from all official sets, played by the bots
  (`DraftBotsTest`, `-Ddraft.fit`). `CardFit` says which vampires can use which cards (`DeckAnalysis.use`), with the draft effects when these count.
- **Picks** (`Drafter`): a card counts by its worth and by the part of the vampires who can use it: at first those of the whole product, later more and more those held, and of these most the ones that fit the rest. It sees to it that there are vampires enough.
- **Decks** (`DeckMaker`): the smallest allowed, because then the best cards come more often. It begins with each Discipline and clan held, chooses library and crypt for each other in turns, and takes the best result; no more master cards than about one in five.
  Cards nobody can use come last.
- **Fancy**: one player in five picks and builds with a strong random factor on each card's worth, so that every card is in decks and measured, also one the bots think little of. The others have a small one.
- **What it is worth**: half of ten players picking by judgement, half at random, all decks built by the same builder, 200 drafts of 7 boosters each (`-Ddraft.measure`), victory points a game:

  | Set | By judgement | At random | Difference |
  |---|---|---|---|
  | Jyhad | 1.33 | 0.60 | +0.73 ± 0.07 |
  | Third Edition | 1.17 | 0.75 | +0.42 ± 0.09 |
  | Sabbat War | 1.17 | 0.83 | +0.34 ± 0.09 |
  | Lords of the Night | 1.21 | 0.79 | +0.43 ± 0.09 |
  | Keepers of Tradition | 1.05 | 0.85 | +0.21 ± 0.08 |
  | Ancient Hearts | 1.09 | 0.91 | +0.18 ± 0.09 |

  The weights were fitted on the same sets, with other boosters and picks. A set whose cards are for particular clans and Disciplines leaves less to choose.
- **A run** (`ProductRuns`) is a draft, its decks and a tournament (`Event`), all from one seed; `ProductReport` makes the report of any number of runs. Threads change nothing.
- **In the app** (`app.producttests`, table `product_tests`, V16): the sheet of a test has the product as it was with its custom cards, so that later changes don't touch it. `ProductTests` plays one test at a time on the
  server, on the threads of the trials of decks (half of the processors); the others wait, three at most for each user. A run is written as soon as it is over (`product-tests/<uuid>.runs.gz` in the data folder, 3.5 KB each: picks, decks,
  results), so stopping, or the server going down, loses only what is being played. Games are not kept: they are played again from the run when one is opened.
  The runs of a user's last 20 tests are kept, of older ones only the report.
- 100 drafts of 10 players (700 games) take about 40 seconds with rule bots on 5 threads.

## Tournaments

For decks that exist already: `/tournaments` (from the play page and the home page). A test of a product plays its own.

A tournament of 5 to 20 players: bots, named computer players, and one person or several (With several people, below). It follows the VEKN tournament rules in a simple form, without late arrivals, drop-outs, judges, byes or several decks.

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

### With several people

- **Coming together.** With *Another person* on a seat, `/tournaments/new` makes a tournament that has not begun: its host gets a link, `/tournaments/join/<token>`, as for a draft or a table. Whoever is logged in and has it takes a seat, brings one of their own decks or a bundled one, and can leave again;
  the host takes people off, renews or withdraws the link, chooses with how many players it begins, of those that can be seated, and begins it once everybody has a deck. Rule bots with bundled decks take what is free. The others see only that a deck is chosen, and which one when the
  tournament is over; at the table a person's deck has their name. A private custom card in it is lent to the tournament.
- **A round.** Every table with a person is a held table (`docs/shared-table.md`), also one with a single person among bots; the bots' tables are played in the background at the same time. The round ends when all are over, the next one is seated as ever. The page of the tournament
  has the way to one's table.
- **Time.** The table waits up to 5 minutes for its people, then the clocks run whether they are there or not. The time to react and for a decision (30 seconds, 1 or 2 minutes, with 5, 10 or 20 in reserve for a game; 1 and 10 as a rule) are chosen with the tournament; one without a clock is not to be had.
- **The final.** The people in it choose their places in their turn, from the fifth to the first, each within 2 minutes; then the place is drawn, as it is for bots.
- **Who leaves** a game or the tournament is out for good: a rule bot plays their seat, in the game that goes on and in the rounds to come, with their deck. They still see it. The same happens to the seat of a deleted user. If it was the host the next person is the host; a model on a seat, which
  used the first host's allowance, becomes a rule bot then. If nobody is left the bots play it to its end.
- **The host** can stop it, which has all tables stand still, carry it on, share it when it can be shared, and delete it, which removes it for everybody with its tables and games. The others can take it off their list when it is over or they have left.
- **Rights.** Only its people see it and its standings, and everybody can when it is shared. A game can be replayed when it is over, by all who see the tournament: that shows what was in the hands, and so much of the decks as was played.
- A tournament of several people waits for no other one on the server. It doesn't need anybody's page to be open.

How it is made: `Sheet.together` has the times and makes it one of several people, whose seats have a user (`Sheet.Player.user`); `tournament_people` (V20) has who sees it. Until it begins it is a `Signup` in the state GATHERING, looked after by `Signups`. What is to be done next is found by one method,
`Tournaments.advance`, from what is kept: results not yet taken from tables that are over, tables to be held (their uuid follows from the tournament, the round and the table, so none is held twice), bots' games to be played, a place to be chosen. It is asked after everything that happens, after a restart
and now and then, and does nothing twice. A game of a table is counted by playing its save again in the engine (`Scores`), as all others are. `Progress` has who is out (`gone`), the places in the final (`afters`) and whose was drawn.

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
- **A recursion** is a discard phase action: shuffle the library cards of one's ash heap into the library, whether or not cards are left in it (7.2.2). Who has one left has not exhausted their library and can't withdraw.
  In the engine it is a setting of the game beside draft effects (`Game.recursions`, saved with the game, 0 for others; ENGINE-CONV-048). `LimitedRules` has this table and checks a deck.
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
| 6 (built) | Limited play in the engine (recursions, any groups); bots draft and build decks; the test of a product with its report |
| 7 (built) | The draft for a person with computer players, saved after each pick; the deck from it; the games |
| 8 (built) | Several people in one draft, each with games of their own |
| 9 (built) | Several people at one table: the game and its saves, a table with an invitation and clocks (`docs/shared-table.md`), tournaments and games of a draft with them |

## Open

- Whether an empty draft effect is found only on master cards. Until a card shows otherwise it is allowed on masters only, where no inferior or superior mode has to be chosen.
- The current draft product: its cards and any draft effects of it are not in the list.
