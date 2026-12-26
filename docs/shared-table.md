# Several people at one game table

`/tables`: a game with other people, each at a page of their own, bots and computer players on the other seats. The game itself, what a seat may know of it and its saves are `play.LiveGame` (`docs/design.md`, Several people in one game);
this is the table around it. The games of tournaments and drafts with several people are played at the same table (For another use of the table, below; `docs/draft.md`, With several people).

## For its people

- **Setting up** (`/tables/new`): 2 to 5 seats, each for the host, another person, a bot or a computer player with a name (one's own or a shared one); decks for all but the other people; draft effects; the time to react and for a decision; the seats in the order of
  the list, or drawn when the game begins. A model sits there only as a computer player with a name, with the host's right to it and the host's AI.
- **Coming together** (`/tables/<uuid>`, for others `/tables/join/<token>`): the host sends the link; the app sends nothing. Whoever is logged in and has it sees who sits there and takes a seat, chooses one of their own decks or a bundled one, and can leave. The host moves
  seats, takes somebody off (which makes the old link useless), renews or withdraws the link, and begins. Of a person's deck the others see that one is chosen; its name is not shown in the game either, where a person has their login. A free seat gets a rule bot with a bundled deck.
- **Custom cards** in anybody's deck are at this table for all, drawn plainly for those who have no right to them, and in its replay. Nobody can use them anywhere else.
- **Playing**: `PlayView` with a bar: who sits there, whom all wait for, the clocks, *Go on*, *Wait*, *Don't ask me*, *Talk*, *Pause*, *Leave*. Anybody can stop the clock and have it go on again, and it says who did: people who play together agree on it, and a host who alone could
  would have to be asked.
- **Closing the page** is not leaving. **Leaving** is for good: a rule bot plays on. If it was the host the next person is. When the last person leaves the game ends as not finished. An ousted person watches on from their seat. The seat of a deleted user goes to a bot.
- **The end**: all see the result. The game is in *Saved games* and *Tables* of those who sat there, also of who left, and of nobody else; only then can it be replayed. The host can end it earlier: its result is then "Not finished", and it can be replayed too. Each can take it off their own
  list; with the last one it is deleted. A deck's numbers count it for the owner of the deck, computer players learn from it as after an ordinary game of the user who began it.
- **Talk** is not kept with the game and is gone after a restart: 100 lines.

## What the waiting tells

A person who is asked something takes time, one who isn't does not. If the table waited only for those who can play a card, the wait would tell the others that somebody holds one. So it **rests** (`SharedGame`):

- When something happens that everybody sees (a card, an action, a block, a strike, the outcome, a phase) the table rests for the time to react: 2, 4 (the usual), 7 or 12 seconds. It rests as long when nobody can do anything.
- Whoever could play something is offered it during the rest, all at the same time; they choose, and what they choose happens when the rest is over, in the order of the rules: if somebody before them does something, the others are asked anew. Nobody is shown that somebody else has a choice. To know
  what each will be offered, the game is played on in a copy in which all pass, until something would happen (`LiveGame.ahead`).
- A question that comes only from a hand card (a block with a card that wakes, a strike card) belongs to these too, though the engine calls it a decision. It is offered in a rest and isn't waited for afterwards.
- After the rest the windows of the same moment go by without another one. So a turn has a rest for each thing that happens in it and none for each of the engine's windows.
- **Go on** says that one needs no more of it. When all have said so the rest is over, but never before 0.7 seconds: a table that goes on at once would tell that nobody had anything to think about. The others don't see who has said it.
- **Wait** has the table rest until one goes on, on one's own clock. Anybody can say it, with a card to play or without; the others read "Somebody needs more time". Without a clock it ends after 2 minutes.
- **Don't ask me** makes a game quick for oneself: nothing in this action, nothing in this turn, or never about a certain card in the hand or in play, or about offers of deals. Only oneself sees it. A person who isn't asked counts as one who goes on, no sooner than others who say it at once.

What is waited for openly are the questions that everybody can see are there: one's own phases, a choice that has to be made, a block, a vote or a strike with what lies on the table.

What still tells something: in a game of two people, that the other one needs time (*Wait*), which is why it can be said without a card; how fast somebody chooses in their own phase; and that a **model** thinks: it takes its time only when it has a choice, and nobody would want to rest that
long always. The page then says that somebody thinks, and names the model only when its question is one that all can see.

## The clocks

The time for a decision (30 seconds, 1 or 2 minutes) runs for the questions that are waited for openly and for *Wait*; when it is over the reserve of that person for the game does (5, 10 or 20 minutes). When both are used up they pass, or a rule bot chooses what has to be chosen, and the seat stays
theirs. Who let the time run out twice in a row is waited for only 8 seconds from then on, until they do something. "As long as one likes" has no clock: the host can then *hurry* somebody all wait for, who loses the seat to a bot when they don't answer within 2 minutes.

The server's clock counts (`SharedGame.Stage`); a page is told how much is left and counts down by itself (`vtes-clock.js`). It stands while the table is paused and while nobody has it open.

## How it is made

- `play.SharedGame` has one game on one thread, with the rests, the clocks and what each seat has said. It doesn't know users: `start`, `answer`, `goOn`, `hold`, `skip`, `mute`, `leave` take a seat, `view(seat)` is all that a page may have. `Keeper.keep` is called before anybody is shown
  anything; `Stage` is the clock and the thread, in tests one that is moved by hand (`TestStage`).
- `tables.Tables` holds the tables: a `Live` with a lock for each, whose methods all ask who the current user is there. What a stranger asks for is refused as if it were not there. Pages follow a table (`follow`, `call`) and are told through `ui.PageTask`; what they then read is `At`: the
  view of their seat, the people, and the pictures of the custom cards they can see.
- `StoredTable` (`game_tables`, V19) has the state, the token and a `TableSheet` (JSON: the seats with their decks, bots and players, the times, the seed, what the models at it need); `table_people` who sits there. The game is a save, `<data>/games` → the table's folder, `SavedGames.ofTable(uuid)`, with
  each answer. A table no page has open is dropped from memory after a while; it is read again, as after a restart, when somebody opens it. The rest and the time for the question then begin anew, the reserves are those that were kept.
- A save that can't be carried on (a new version of the app has other rules for a card) is told as such: the host can end it.
- `ui.play`: `TablesView`, `NewTableView`, `TableView` (`TableSetup` until the game begins, then `PlayView.table`), `SharedBar`, `Clock`. At 640 px and less the table fills the page and *Log* puts the log in its place.

### For another use of the table

`Tables.hold(uuid, name, sheet, host)` puts a game on a table that nobody has set up, under a uuid its owner gives (its page is `/tables/<uuid>`): a `TableSheet` with the decks of all seats, their people (the host is one), `turns` (the limit of a tournament's round),
`recursions` (limited play) and `of` ("<kind>:<what>", whose game it is). Holding a table that is there already changes nothing. It stands still until `wake(uuid)`, and again after `still(uuid)` and after a restart, so nothing is played before its owner is there to be told.

- **It begins** when all its people have the page open, or 5 minutes after it was woken. From then on its clocks run whether anybody is there or not, and a table without a clock can't be held: nobody can stop everybody. It can't be paused.
- **It belongs to its owner**: its host can't end it, nobody can hurry somebody, and it can't be taken off a list. It is among its people's *Tables* while it is played; when it is over the page of what it belongs to has it (*Overview*), and the lists of tables and saved games do not.
- **Leaving** (`leave`, or `giveUp(uuid, user)` by the owner) has a bot play on, as at any table. When no person plays there any more the table lets the game go: it is over without a result, and its owner has the bots finish it from the save (`SavedGames.ofTable(uuid)`).
- `Tables.owned(kind, owner)` names who is told: `over(of)` when a game has ended or was let go, `left(of, user)` when somebody left. Both come on a thread of their own with nothing locked. The server can stop just between, so an owner also asks: `state(uuid)`, `left(uuid)`.
- `drop(uuid)` removes the table and its game.

## Tests

`SharedGameTest`: what the length of a rest and the bar tell (whole games in which one of the people could play, compared with the same moments in which they couldn't), *Go on* and *Wait*, the clock, nothing hidden on any page (more: `-Dtable.games=100`). `TablesTest`: users, rights, late and doubled
clicks, many threads, a restart, leaving, the end, custom cards, tables held for something else. `TableViewsTest`: the pages. `SeveralPeopleTest`: what is sent to a seat.

## Left for later

- A model's thinking can be noticed (above).
- A person can't come back to a seat they have left, nor take a bot's in a running game.
- Decks can't be hidden from who replays the game.
- Watching a table without a seat.
