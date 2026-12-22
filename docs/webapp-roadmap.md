# Web app roadmap

What `vtes-app` still needs around the game: decks of your own, an editor, analysis, suggestions and an assistant to build
decks with. Playing (`/play`), replays (`/replay`), the models' strategies for the decks (`/strategy`) and the card images exist. Nothing else on this page is built yet. The
sizes are relative: S, M, L.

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
| Reading deck lists | `Deck.parse`: the precon format and VDB's text export | Amaranth, TWDA and Lackey lists; near names for a line it can't resolve; writing a list |
| Cards | `CardRegistry`: 4,209 scripted cards | Banned cards and sets are only in the CSVs, not in the scripts |
| Card text as the engine plays it | `CardRules` | |
| Draw chances | `DeckCount.chance` | |
| Simulation | `Tournament` | Compares bots, not decks: it needs a run for one deck against a field, with pool, ousts and unplayed cards |
| Tools for a model | `PlayerTools`, `McpToolServer`, `ClaudeCli` | The server and the client take only the player's tools |
| The evaluator's prompt and tools, designed | `docs/llm-deck-evaluator-prompt.md` | All of the code |
| Users, permissions, trash, tags, jobs, AI settings, charts, model calls | the platform | |
| A chat to start from | LingoLLM's `FreeChatComponent` | It belongs to that application |

## Steps

### 0. Platform 1.0.0 to 1.1.0 (S)

1.1.0 is on the library's `master`, still under "Unreleased" and without a tag; Vaadin stays at 25.2.3.

- `V3` migration of the app: the platform's `V5__gpu_card_arbiter.sql` and `V6__webhooks.sql`; the new entities in
  `vtes-persistence.xml`.
- Declare `VaadinSessionScope`: the live game and the assistant both push from worker threads, where session beans
  otherwise don't resolve.
- Use `PageHistory` (Back and Forward inside the deck page), `UIUpdateThrottle` (streamed answers) and pausable runs (long
  simulations).
- Leave out webhooks, the OAuth login of clients and the GPU parts until something needs them.
- Check: log in with an existing `~/.vtes` copy, play, replay, image download.

### 1. Decks in the database (M)

- `Deck`: owner, name, author, description, tags, and whether it is shared. `DeckVersion`: the cards at each save, so an
  edit can be compared and undone. Both hold VEKN card ids.
- The bundled decks stay files, shown read-only with "Copy to my decks".
- `/play` and `/replay` choose from both. A saved game keeps the list it was played with, so a later edit doesn't change a
  replay.
- Bot plans (`data/decks/plans`) attach to a deck in the same way.

### 2. Import and export (S to M)

- Paste text or upload a file; the format is recognised. First VDB and the precon format, then Amaranth, TWDA and Lackey,
  each with real samples as tests.
- A preview before saving: what was read, and each unknown line with the nearest card names to pick from. Nothing is dropped
  silently.
- Several decks in one upload.
- Export as text that VDB reads back.
- Later: import from a VDB or Amaranth link. To check first: whether their addresses may be called by another site's server.

### 3. Deck viewer (S)

Crypt and library with images or as a list, grouped by type, the card's text and rulings on hover, legality, and whether
the engine can play it. Export, copy, and "Play this deck". This is the middle and right part of the deck page.

### 4. Editor and collection (L)

- Card search in memory: name, text, type, clan, Discipline and level, capacity, group, title, cost, set, tag. The same
  search becomes the assistant's `search_cards`.
- Adding, removing and swapping cards, with undo and saving as you go. Keyboard: type a name, Enter adds it.
- Legality as you edit: at least 12 crypt cards, 60 to 90 library cards, one group or two consecutive ones
  (Rulebook p. 3), no banned card. Banned cards and sets first have to reach the app from the CSVs.
- **Inventory:** the cards you own, one count per card, shown and edited in the same card list. Filters "owned" and
  "missing for this deck". Optional: with no inventory, the column is hidden.
  - **Import from VDB:** its inventory page exports the whole inventory as a file, in the formats of its deck export (Text,
    TWD, Lackey, JOL, Excel). The Text file has the layout of a deck, so step 2's reader takes it; the Excel one also has the
    wishlist and isn't needed.
  - An import replaces the inventory or adds to it (asked each time), with the preview of step 2.
  - Also "Add a precon" and "Add this deck" for cards bought together.
  - Whether several decks may count the same copy is a setting, as in VDB: shared between decks, or each deck its own.

### 5. Analysis (M)

- At once, on every edit: capacities, Disciplines of the crypt against what the library needs, cards by type, blood and
  pool costs, cards that few or none of the vampires can play, and the chance to open with a given vampire, Discipline or
  capacity.
- **On request, simulation:** the deck against a field of decks, 5 seats and 12 rounds, as a job in the background. It
  shows victory points, ousts by round, the pool curve and the cards most often stuck in hand.
- **Comparing two versions** on the same seeds, with the error of the difference.
- The page says what it measures: how the *bots* play the deck. Deals and table talk are not in it.

### 6. Suggestions (M)

In order of cost, each with its reason written next to it:

1. **Fit:** cards the crypt can play, for a gap the analysis found (little pool gain, no wakes, few ways to block).
2. **Played together:** cards that tournament winning decks with a similar crypt play and this deck doesn't. Source: KRCG's
   copy of the winning deck archive (`static.krcg.org/data/twda.json`, about 30 MB), downloaded from the administration
   like the images.
3. **Measured:** "Test this swap" runs the comparison of step 5. Only this one may claim an improvement.

### 7. The assistant (L)

A chat in the deck page that sees the deck as it is now.

- **It proposes, you accept.** A change appears as a list of cards in and out with Apply and Discard; it never edits by
  itself, and an applied change can be undone like any other edit.
- **Its tools** are those of steps 2, 4, 5 and 6: read the deck, read a card and its rulings, search, stats, draw chances,
  suggestions, simulate, compare, propose a change. Rules in the prompt: no card or rule from memory, no claimed
  improvement that wasn't measured.
- **Ready questions:** "What is this deck's plan?", "What should I cut?", "Only cards I own", "Why does it lose?"
- **A full review** is the evaluator of `docs/llm-deck-evaluator-prompt.md`, a longer job with a report kept at the deck.
- **The model** is one of the platform's AIs, chosen by the user (the local server included). Claude through `claude -p`
  uses the login of whoever runs the server, so it is for administrators only.
- The clients take any tool set (`Toolbox`); `DeckTools` are the first tools for a deck outside a game, used by `/strategy`.
- **TODO:** see whether Marginalia's agent framework (its `AgentRunner`, `manual/developer/agents.md` there; the platform has its file tools) can carry `DeckStudy` and this chat for
  the platform's AIs, instead of the loop in `PlatformModels.Client`: it persists every round, counts budgets and shows the run.

## Order

0 → 1 → 2 → 3 gives a first useful release: bring a deck, look at it, play it. Then 4, and the instant part of 5. After
that 6 and 7 can go in either order; the assistant gets better with every tool that exists before it.

## Open decisions

| Question | Suggested |
|---|---|
| Who sees a deck? | Private, with a switch to share it with every user |
| Edited decks: every save a version, or named versions? | Every save, with names for the ones that matter |
| May the assistant run simulations by itself? | Yes, within a budget of games per conversation |
| Where does the shared chat belong? | Built in the app first; moved to the platform when a second application wants it |

## Later

Custom cards in decks (`docs/design.md`, Technology and modules), a statistics page over the saved games of a deck, and
decks shared by link.

**Player entities:** a computer player with a name, a model and a memory of its own, seated at a table like a person. It keeps the notes
that belong to a deck today (`DeckNotes`: strategies and lessons) and also what a deck's file can't hold: the opposing decks it has met (what they
do, how to recognize them, which piece to stop; shown in a game only once the opponent has revealed enough), and how other players keep their
deals.
