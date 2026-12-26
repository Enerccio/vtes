# Web app roadmap

What `vtes-app` has around the game (`/play`), the replays (`/replay`) and the models' strategies (`/strategy`): decks of your own with an editor,
analysis, tests, suggestions and an assistant (`/decks`), and a collection (`/collection`). Steps 0 to 11 are built; each names what is left for later.

## The idea

**One page for a deck: `/decks/<id>`.** Finding cards, the deck, its numbers and the assistant are side by side, so
building a deck never means switching pages:

| Left: cards | Middle: the deck | Right: tabs |
|---|---|---|
| Search and filters over every card; each row shows how many are in the deck and how many you own. `+` / `-` change the deck from here. | Crypt and library by type, counts changed in place, problems marked on the card they concern. | **Card** (image, text, rulings), **Analysis**, **Suggestions**, **Assistant** |

The same page without the left part is the deck viewer. On a phone the three parts are tabs.

**The numbers come from code, not from the language model.** Analysis, legality, draw chances and simulations are plain Java
(`DeckTools`), used by the page and offered to the assistant as tools. Without a model the page loses only the chat.

## What exists already

| Piece | Where | Missing |
|---|---|---|
| Deck lists read and written, legality | `DeckList` (VDB, Amaranth, the tournament archive, Lackey, JOL, the precons), `CardNames`, `DeckRules` | |
| Decks with versions | `decks` in the app: `DeckService`, `DeckShelf` | |
| Cards | `CardRegistry`: 4,209 scripted cards | |
| Card search, sets, the lists of every precon | `CardSearch`, `CardSets` (`sets.txt`, written by `scripts/sets.py`) | |
| Card text as the engine plays it | `CardRules` | |
| Draw chances | `DeckCount.chance` | |
| The numbers of a deck, who can play what, what the cards are for | `DeckAnalysis` (records, no UI) | |
| Simulation of a deck, comparison of two versions, or of a version with an unsaved change | `DeckTrial`, `TrialReport` (no UI); `Trials` in the app | |
| Suggestions with their reasons, the archive of winning decks | `DeckAdvisor`, `Suggestions`, `WinningDecks` (records, no UI); `WinningDeckArchive` in the app | |
| Tools for a model | `Toolbox`: `PlayerTools`, `DeckTools`, `AssistantTools` in the app; `McpToolServer`, `ClaudeCli`, `PlatformModels` | |
| The assistant and the full review | `Assistant`, `AssistantTools` in the app; `docs/llm-deck-evaluator-prompt.md` | |
| A model that writes a card's script | `CardWriter`, `CardWriterTools` in the app; `help/card-writer-prompt.md` | |
| Users, permissions, trash, tags, jobs, AI settings, charts, model calls | the platform | |

## Steps

### 0. Platform 1.1.0 (built)

The app is on the library's 1.1.0: the migration `V5__platform_1_1.sql`, the session beans on worker threads, and the
browser's Back and Forward on the pages; how it works is in `docs/design.md` → Technology and modules. Left for later:

- Webhooks, the login of clients and the card arbiter of a GPU, until something needs them.

### 1 to 3. Decks: kept, imported and exported, looked at (built)

`/decks` and `/decks/<id>`; how they work is in `docs/design.md` → Technology and modules → The users' decks. Left for later:

- Import from a link that only says where a deck is (`vdb.im/decks/<id>`, Amaranth). VDB's `robots.txt` allows every page and its server answers other sites, but neither its documentation nor
  its source offers the address of a deck to other programs or says on what terms, and for Amaranth nothing at all was found. So neither is asked until their makers say that
  it is welcome; a VDB link that carries the whole deck ("Deck-in-URL") is read, since that asks nobody.
- The trash is not emptied by age.

### 4. Editor and collection (built)

"Edit the cards" on a deck's page, and `/collection`; how they work is in `docs/design.md` → The deck editor and the collection. Left for later:

- `/play` has no layout of its own for a phone (`/replay` and `/strategy` have: `docs/design.md` → On a narrow window). Its parts could open over the table in the same way (`ui.Panels`).

### 5. Analysis (built)

The *Analysis* and *Test* tabs of a deck's page; how they work is in `docs/design.md` → The numbers of a deck, and → The tests of a
deck. Left for later:

- Whom a card can be put on ("Put this card on a Toreador") is not checked against the crypt.
- The field is a group of decks (the precons, the tournament decks, your own), not a list of decks picked one by one.

### 6. Suggestions (built)

The *Suggestions* tab of a deck's page; how it works is in `docs/design.md` → The suggestions for a deck. Left for later:

- Each suggestion is a swap of one card for one other. Two cards that need each other (a combo, a Discipline with its masters) are not suggested as a package.
- The archive says how often a card is played, not why: the bots' test is the only measure, and it knows no deals and few combos.
- The archive is downloaded by hand; nothing says that a newer one exists.
- A test of a swap is against the precons; the *Test* tab can choose the decks, but only for kept versions.

### 7. The assistant (built)

The *Assistant* tab of a deck's page; how it works is in `docs/design.md` → The assistant of the deck pages, and the full review in
`docs/llm-deck-evaluator-prompt.md`. Left for later:

- A review is of one version and can't be asked about: a question about it goes to a conversation, which doesn't see the review.
- The assistant tests against one group of decks (the precons, the tournament decks, your own), as the *Test* tab does.
- The strategies of `/strategy` are read by it, not written.

**Marginalia's agent framework** is not used: its `AgentRunner` is built on that application's own entities, commands and files and is not in the platform library, and Claude (`claude -p`) runs a
loop of its own beside it. The loop in `PlatformModels.Client` stays, with the rounds bounded by the tools and the run shown by the platform's `Runs`; when the platform gets a runner of its own, this is the place to change.

### 8. The saved games of a deck (built)

The *Games* tab of a deck's page; how it works is in `docs/design.md` → The saved games of a deck. Left for later:

- Only games saved on `/play` count: the bot games of `/replay` are not kept, and those of the tests have their own numbers.
- A save doesn't say who played it: "a person" is any user.
- When every save is of the present format, the search by name and cards for those that don't name their decks can go.

### 9. Decks shared by link (built)

"Links" on a deck of one's own, and `/linked/<token>`; how it works is in `docs/design.md` → Decks shared by link. Left for later:

- A link shows the deck as it is now; it can't be made to one version.
- A visitor without a login sees no card images: the art is for signed-in users only.
- A link can't be changed, only revoked and made anew.

### 10. Computer players (built)

A named player with a model (or a bot) and a memory of its own, made at `/computer-players` and given a seat on `/play`; how it works is in `docs/design.md` → Computer players,
and what a model is told and writes in `docs/llm-player-prompt.md` → Computer players. Left for later:

- A player sits at one seat of a table, and only on `/play`: not in the bot games of `/replay` or the tests of a deck.
- What it knows of the decks it met is in its prompt from the start of the game: a seat goes by its deck's name, so it knows a deck before a card of it is shown. Holding that back until enough cards are seen needs seats that go by another name.
- Whether the memory makes a player better is open: eight paired games on 2026-12-24 show that it is followed, not that it helps (`docs/llm-player-prompt.md` → Computer players). Stronger opponents than the rule bots would show more.
- At a table with several people a player has what it remembers of the user who began the game, and learns about that user only.
- A person can't be named to a player otherwise than by the login.

### 11. A server that updates itself (built)

The image, `rebuild.sh`, the update watcher and *Update* in the administration of the home page: `docs/deploy.md`. Left for later:

- An update can't be started through an HTTP API: the platform has the call (`/api/v1/admin/update`), but the app has no API and no page for its keys.
- The app makes a copy of its database only before a migration: the platform's backups by hand and on a schedule have no page here.

### 12. The manual of the card language (built)

A Retype site for people who design cards (`manual/`, published by the workflow `manual.yml` to `https://enerccio.github.io/vtes`): lessons, the kinds of card, wordings with their scripts, messages, and a reference made from the
catalog; how it is kept right is in `docs/dsl.md` → The manual. `/card-guide` and *Help* link to it. Left for later:

- It is about the language and the card designer only: decks, games and computer players have no pages yet.
- The help shows a word's explanation in the app and has no link to its place in the reference.
- An example in the manual can't be made a card with one press, as those of `/card-guide` can.

### 13. Several people at one table (built)

`/tables`: a game with other people at pages of their own, held on the server: a link to take a seat, clocks, rests that don't tell who holds a card, bots for those who leave, a phone layout, the replay for those who sat there: `docs/shared-table.md`. The games of tournaments and drafts with several people are at such tables: `docs/draft.md`, Tournaments. Left for later:

- Watching without a seat, coming back to a seat one has left.
- `/play` with one person has no phone layout of its own; the table with several has one.

## Open decisions

| Question | Suggested |
|---|---|
| Where does the shared chat belong? | It is in the app; moved to the platform when a second application wants it |

## Later

Custom cards are built (`docs/custom-cards.md`: the card designer at `/cards`, whose parts each user arranges, their use in decks, games and saves, the help and `/card-guide`, a model that drafts a script, sets with an order, rarities and printed numbers, the import of the card maker's files); what is left of them are the later choices under its open decisions.

The draft is planned in `docs/draft.md`. Built of it are the draft effects and `/products`: cubes and boosters, one's own and those of the official sets, with checks and boosters opened to look at, `/tournaments`: rounds and a final by the VEKN's rules
for 5 to 20 players with decks that exist already, and the test of a product, `/product-tests/<uuid>`: bots draft it, build decks and play tournaments with them, many times over, with a report,
and `/drafts`: a person drafts with computer players, builds a deck of what they took and plays it against theirs, as a game or a tournament. Several people draft together:
the host sends a link (`/drafts/join/<token>`), bots take the free seats, and they play the games of the draft with each other or each on their own. A tournament can have several people, who come by a link (`/tournaments/join/<token>`).

Left for later of the drafts: picks by a model; cards that the organizer gives to all.

Left for later of the tests: a model at some seats of a draft, and bots that equip and become Anarch when a drafted deck lives by it. Left for later of the tournaments:

- The *Games* tab of a deck doesn't count the games of tournaments.
- Bots take a random place in the final; they could look at who sits where.
- In a tournament of one person they can't give up a game or have a bot play it for them: the round waits for them.
- A person can't come back to a tournament they have left, nor join one that has begun.