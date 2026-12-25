# A language model playing VTES: tools, prompt and agent

A seat can be played by a language model. It plugs into the engine through `Agent.choose(PlayerView, Question)`, the same
interface the rule bot and the search bot use. The deck evaluator (`docs/llm-deck-evaluator-prompt.md`) reuses the rules part
of its prompt. The engine is always rules-correct: it offers only
legal options, so the model never has to check legality. It decides; it never adjudicates.

## Tools

Each tool reads the seat's `PlayerView`, so hidden information stays hidden. Only `answer` changes the game. They are in
`PlayerTools` (`vtes-bots`, package `llm`), with the descriptions and schemas the model sees.

| Tool | Input | Returns |
|---|---|---|
| `get_table` | none | Turn, phase, who has the Edge, and the seats clockwise from you: pool, victory points, card counts, votes, every minion (blood or life, locked, clan, sect, title, Disciplines, bleed and strength when not 1, the cards on it), the cards in play; your own hand and uncontrolled region, and the blood on the others' face-down cards. |
| `get_card` | `iid` or `name`, `rulings` (default false) | The card's data and exact text, then how the engine plays it (below), with the catalog's explanation of each call it makes. |
| `get_action` | none | The action under way: acting minion, target, stealth, bleed, blocker and intercept, the cards played in it; the combat (round, range, step) and the referendum (votes so far, terms), when there is one. |
| `get_deck` | `filter`, `draws` (default 1), `crypt` (default false) | What is left of your own deck, counted (below). |
| `get_ash_heap` | `seat` | A Methuselah's ash heap, counted: what they have spent. |
| `get_log` | `lines` (default 30) | The latest log lines, as the table saw them. |
| `get_plan` | none | The deck's plan as written: the model's own strategy for the deck, else the bots' plan (`data/decks/plans/<deck>.yaml`), and the lessons of earlier games. |
| `note` | `text` | Writes to a notepad kept across the game, shown at the top of each turn's first message. |
| `answer` | `option_id`, `reason`, `then`, `pass_action` | Answers the question with one of its option ids. `reason` is one line for the log. `then` names options to take next if they are offered right after (the rest of a turn's transfers); `pass_action` also passes on what is offered now for the rest of the action. |

An id that is not among the options is refused, and the model is told the ids again.

### Counting the deck

A player knows their deck list and sees every card that has left it, so what is left is no secret to them; only the order is.
`get_deck` does that counting (`PlayerView.unseen`, `DeckCount`): the copies left of each card, and the exact chance that a
card is the next one or that at least one copy is among the next n draws,

    1 - C(N - k, n) / C(N, n)      for k copies among N cards left

`filter` narrows it to a part of a name, a card type, a Discipline or a clan, and gives the chance for all of those together
("any reaction within 3 draws"). `crypt: true` does the same for the crypt. If some of the player's cards lie face down
elsewhere (stolen or stored where they can't look), those can't be told from the cards in the library: N counts them too, and
the answer says how many there are. When a card lets the player look at the top card, it is named. In a discard question the
message itself says how many copies of each card in hand are left and the chance to draw one within 5.

### How the engine plays a card

After the exact text come lines written from the card's compiled script (`CardRules`), not by hand: when the engine offers
the card, its modes by Discipline level, what it requires, its costs, targets, limits, when it is replaced, and what it does.
So they cannot disagree with the game, or go stale on errata. Effects and conditions are in a short notation of the script's
own names in words:

    Lost in Crowds (action modifier, [obf], costs 1 blood): ...
      engine: [obf]: effect: stealth(1)
      engine: [OBF]: effect: stealth(2)

`get_card` adds what each call means, from its doc in `Catalog`. `LlmAgentTest` renders every scripted card. How to use a card
well depends on the deck, so it belongs in the deck plan, not here.

## The prompt

The system prompt is `vtes-bots/src/main/resources/llm/player-prompt.md`: the rules (summarized from the V5 rulebook, pp.
4-38), how to play well, and how to answer. `LlmAgent` adds the seat's own deck, each card with its text and engine lines, and
the deck's plan. That stays the same for a whole game, so the model's client can cache it, and the model needs no tool to know
its own cards.

In a game with recursions (limited play, `docs/draft.md`) a paragraph says what they are, and `get_table` shows how many each Methuselah has left; in any other game neither is there.

## The agent

`LlmAgent` (`vtes-bots`) is an `Agent` like the other bots.

- **A message is one question:** what it remembers, what is left to draw, the table, the action under way, the text of cards
  that come up and are not in its deck, and the options. Most questions need one call, `answer`.
- **Every question is a conversation of its own** (`Config.STORY`, the app's way), and what the model remembers is written into it
  (`llm.Story`): the public log since its last turn began, with its own decisions and reasons in place, and its summaries of the
  three rounds before that. As its turn begins it writes the summary of the round gone by, in at most 110 words
  (`llm/summary-prompt.md`): its plan, who threatens it, what the others have shown, promises. `Config.DEFAULT` instead keeps
  one conversation a turn, with what the model wants to keep in its notes.
- **Everything sent and answered is kept** (`llm.Chat`, `LlmAgent.recorder`): the system prompt, each question whole, what it
  looked up, the answer with its reason and time, the summaries, the lessons and the failed calls. The app saves it beside the
  game (`<game>.chat.gz`, one JSON object a line, gzipped) and `/replay` shows it in the *Model chat* tab. A game carried on
  gives the model its story back from it.
- **What it is not asked:** a question with one option; routine ones, which a `RuleBot` answers (`Config.routine`, the
  Edge in the unlock phase, a truce while it has no ready minion); what it named in `then`; and passes: a truce when
  the prey has no unlocked minion (there are no blocks to sell), a wake during an action it may not block, or after an
  action has resolved with no card in hand that is played then, and what it
  declined: after `pass_action`, or once it declined something in an action that is neither its own nor at it, it is
  asked again in that action only when a new option is offered.
- **When the model fails** (no valid answer in three tries, no answer in time, more than 60 questions in a turn), the rule bot
  answers that question. When asking again can't help (no login, the allowance is used up), the rule bot plays on for the rest
  of the game, and `gone()` says why.
- **Replays:** answers are recorded by option id, so a game with a model's seat replays without the model.

`LlmClient` carries the messages. In the app `play.Models` makes the clients: `Models.CLAUDE`, or `PlatformModels` for a local model
(below). `ClaudeCli` runs `claude -p` with a stream of messages, on the login
Claude Code has on this machine, `claude-sonnet-5-6` at low effort by default. The process gets the seat's tools and nothing else: no
built-in tools, no settings, memory or other MCP servers, and an empty folder. The tools reach it over MCP: `McpToolServer`
serves each seat's at an unguessable path on the loopback address. With a conversation a question,
the process ends with its answer and the next one is started ahead of time. With a conversation a turn, the reply to `answer` is
held back up to 45 seconds until the next question comes, and is that question.

### Local models: a cache for each seat

`PlatformModels` (`vtes-app`) plays seats with an AI set up in the app: any OpenAI-compatible server, a local one above all. It
goes through the platform (`InferenceServices.round`): one request at a time by default, with the platform's limits and usage
counts. The model's calls are run here and their results sent back until it answers.

Five seats taking turns on one GPU would push each other's prompts out of the server's cache. So every request is started in an
`InferenceSession` whose scope is **the game, the seat, its deck and the AI** (`Models.Seat.key`), and the platform sends a hash of it and of
the user as `X-Session-ID`. A server that keeps a prompt cache for each value (a proxy that saves and restores the slot of
llama.cpp; Marginalia's manual, *Prompt cache and session id*, has one) has the seat's prompt ready when its turn comes.

- **The game** is told by a hash of its seed and all its decks, so a game carried on finds its caches again if the server still
  has them, and two seats with the same deck don't share one.
- **Summaries, strategies and lessons** have a kind of their own (`vtes-notes`), or each summary would drive out the seat's prompt.
- **The message is ordered for the cache:** the system prompt never changes in a game, and in a message what only grows comes first
  (summaries, the log since the last turn, whose old lines are left out 40 at a time) and what changes with every question last
  (notes, draw chances, the table, the question).
- **One model a game:** all local seats of a game, and what they write for themselves, use the one AI chosen for the game. Swapping
  models on one GPU would take longer than the answers.
- The model's own strategies and lessons are kept in `local` in the notes folder, apart from Claude's.
- **The AI's settings:** a context of at least 32,000 tokens (a seat sends 14,000 to 20,000), and max response tokens of 8,192 or
  more when the model thinks: its thinking counts, and a deck's strategy that doesn't fit is not kept. With thinking off it answers faster.

## Playing

- **In the app:** in `/play`, choose *Claude Sonnet* or *Local model* for a seat; for the latter pick the AI below the
  seats, or add one there (its address, model and key). With no seat yours the game is automatic: it plays itself
  while you watch, all cards face up, the model's reasons in the log, with a speed and a pause.
- **From the command line**, each decision written to a file with its reason, and the seat's statistics (questions by kind,
  tool calls, input tokens) at the end:

```bash
mvn test -pl vtes-bots -am -Dtest=LlmGameTest -Dsurefire.failIfNoSpecifiedTests=false \
    -Dllm=llm,rules,rules,rules,rules -Dllm.seed=7 -Dllm.rounds=12 -Dllm.out=target/llm-game.txt
```

A question takes about 3 seconds when nothing is looked up.

Measured with one Claude seat against four rule bots (2026-12-22, the five V5 precons, seeds 21 and 22, 12 rounds): a conversation a question
and a conversation a turn both took 4 VP in both games, with no failed or refused answer. A conversation a question took 2.8 to 3.2 s
a question against 2.2 s, and wrote 591k to 942k tokens to the cache against 307k to 368k. Two games don't tell which plays better.

### What a game costs

A whole game of five Sonnet 5.6 seats (2026-12-22, the five V5 precons, seed 11, 12 rounds, low effort): 956 questions, 64 minutes, the
tokens priced as the API bills them (per million: input $2, 1-hour cache write $4, cache read $0.10, output $10).

| | Tokens | Cost |
|---|---|---|
| Written to the cache | 5,343,105 | $21.37 |
| Read from the cache | 16,183,244 | $1.62 |
| Output, thinking included | 425,146 | $4.25 |
| Plain input | 2,068 | $0.00 |
| **Game** | | **$27.25** |

$3.49 to $6.92 a seat, about 2.7 cents a question; the 55 summaries are $1.16 of it and the lessons of the five seats $0.66. Strategies are not in
it (once a deck).

A second whole game (the same day, five of the user's decks: 25th Anniversary (Stanislava), Agaitas, Arika Turbo, Bedlam Asylum, Carna with Guns, seed
895527, each by a strategy the model worked out first) ended on turn 36, when Bedlam Asylum had ousted all four others: 548 questions, 32 minutes,
$14.82, and $1.04 for the five strategies.

A third (Unnamed with snakes, Taste of the bitter rose, Nephando events V5, Magebabes, Carna with Guns, seed 101) went to a duel and turn 54: Unnamed with snakes
won with 3 VP; 1,105 questions, 65 minutes, $31.04. What a game costs goes by its decisions, about 2.8 cents and 3.5 seconds each: a swarm of allies
that each bleed for 1 asks everybody about every one of them.

The same table with Taste of the bitter rose played by Opus 5.6 (low effort, a strategy of its own; the others with Sonnet's notes from before the third game):
Unnamed with snakes won again with 3 VP, Opus's seat was the first out, on turn 51 instead of 36, with its prey at 1 pool. 1,041 questions, 62 minutes, about $31 for the
decisions; the Opus seat $6.24 for 116, twice Sonnet's price a decision. The engine of this game had intercept from the blocker's other minions and the truce's
clause on votes, the third game's did not, so the two compare loosely; one game each way proves nothing about the models.

Seven more games with one Opus seat among four Sonnets, every strategy but four written by Opus (the first: Magebabes at the same table; the others: six
tables mixed by `scripts/deck_tables.py`, 26 decks, one game each, 12 rounds, story memory): 44 to 60 turns, 558 to 1,123 questions, 36 to 67
minutes, $20 to $38 a game at the API's prices with the lessons and summaries, no failed answer. A decision by Opus cost $0.054, one by Sonnet
$0.025; a game took 16 to 26% of a 5-hour window of the Max plan. At the six tables the Opus seats took 9 VP (1.5 a seat), the Sonnet seats 17
(0.7 a seat), too few games to tell the player from the deck. 2 of 32 pleas for a rescue were granted, and none of 25 truces was broken.

Most of it is the way `claude -p` works: it writes every question to the cache whole, and adds about 800 tokens of its own. A client of the
API's own could cache the system prompt for an hour and the story up to its last line, and send the rest as plain input. Computed from the same game's chat
(an estimate, no such client exists): about $12 a game, about $16 with only the system prompt cached, and about $48 with no cache.

## Traitors

`LlmAgent.Config.traitor(true)` lets a seat break its promises (`-Dllm.traitor=all`, or the seats' numbers from 1). The engine never stops anybody from doing so; what
changes is the prompt: an honest seat is told to keep every promise (`llm/honest-prompt.md`), a traitor when breaking one is worth it, which is rarely
(`llm/traitor-prompt.md`: it decides something, it has been counted, and it is worth an enemy), and to begin its reason with BETRAYAL. Every seat is told that a promise broken to it
frees it from its own and what a promise breaker's word is worth. A question whose answer could break one of the seat's promises says so, and the table
lists every broken promise to the end of the game. The rule bot behind a seat keeps its word either way.
In the app, "Models may break their promises" on the play page (shown when a model plays a seat, off by default) sets it for every model of the game; a saved game keeps it.

Left to themselves they hardly do it: in a game with five traitors (one Opus seat, four Sonnets) nine truces were struck and all were kept. `-Dllm.betray=<turn>`
stages one, to see what the others make of it: from that turn on the first seat that could bleed its prey against its promise does, remembering it
as its own decision, and the game ends three rounds later.

## What it keeps between games

A folder holds two Markdown files for each deck (`DeckNotes`; in the app `deck-notes` in the data folder, or
`-Dvtes.notes=<folder>`). Both go into the prompt under YOUR DECK'S PLAN, and a person may edit or delete them.

- **`<deck>.plan.md`: the strategy.** Before the first game with a deck, or when asked in the app at `/strategy`, the model works out how
  it wants to play it (below). Without one the bots' plan is used as it is. Delete the file to have a new one written.
- **`<deck>.lessons.md`: the lessons.** After a finished game the model gets the result, its notes, its decisions with their reasons and the
  end of the log, and rewrites its list of at most 12 lessons (`llm/lessons-prompt.md`), each with the number of games it held in. One
  game is weak evidence, and the prompt says so. A game left before its end teaches nothing.

`data/decks/notes/` holds the strategies and lessons of 26 decks, written by Opus 5.6 and by the players of their games. A game with
`-Dllm.notes=<absolute path of the folder>` reads them and rewrites the lessons there; the app takes them with `-Dvtes.notes=<folder>`.
They are the models' opinions: checked in places, not card by card.

### Computer players

A seat of a named player (`docs/design.md` → Computer players) also has what belongs to the player and not to the deck. `llm.PlayerMind` writes it, and rewrites it after a game.

- **In the prompt it comes last** (`LlmAgent.self`), after everything the seats have in common and the deck's plan, so the cached first part stays the same with and without a name: its own name, how it likes to
  play, who sits at the other seats (the named players and the person by the login), and its memory. It doesn't change during a game. Names, manner and memory are quoted line by line with `| ` and called notes, not
  instructions; control characters and `{{` are taken out. A model without a name is told no login.
- **After the game** one call with no tools (`llm/memory-prompt.md`) gets the old memory, what the seat itself was told (the result, its notes and decisions, the log as it saw it from the start, of a long game the last 20,000 characters) and
  who sat there, and writes the whole memory anew under *Playing*, *Decks I met* and *Players I met*. Its prompt ends with the part of the player's prompt on playing well, which stands beside the memory in every game:
  a line that only repeats it is to be dropped. What a deck did because a scripted bot played it is marked so, since a person may play it next time. The budget is 3,000 characters; an answer over it is sent back once to be shortened, and then or when it is no memory the
  old one stays. When the person is out the game counts as over, and the model is told that nobody knows who would have won.
- **What it costs:** a whole game with five seats, 17,000 tokens written to the cache and 2,200 of output (2 to 5% of what the seat's decisions used). Two games of nine turns with three seats and one Claude Sonnet 5.6 player: one call of about 3,500 input and 1,400 output tokens a game, next to 15 and 9 questions (51,000 and 34,000 tokens
  written to the cache, 207,000 and 125,000 read, 4,000 and 2,000 of output). It had 1,500 characters after the first game, stood in the prompt of the second, and was merged with it, the lessons that held again counted "(2 games)".
- **Does it help?** Measured on 2026-12-24 with Sonnet 5.6 (low effort) and v5-nosferatu against rule bots with the four other V5 precons, five seats, at most 60 turns: a memory of three games, then four seeds played twice, with it and with none.
  Four pairs can't show a difference in victory points, and the opponents are too weak for one: the player was the last one standing in all eight games. The turns and the pool lean towards the memory, and that may be chance.

  | | With the memory | With none |
  |---|---|---|
  | VP (seeds 401 to 404) | 4, 3, 3, 3 | 4, 3, 2, 3 |
  | Turn the game ended | 43, 48, 49, 46 | 42, 58, 53, 59 |
  | Pool against the table's average on turn 40 | +4.0, +3.7, +4.2, +5.0 | +0.5, -3.3, +2.4, -5.5 |
  | Lowest pool | 9, 9, 8, 9 | 11, 3, 4, 2 |
  | Pool lost to bleeds | 4, 2, 2, 8 | 2, 7, 10, 15 |
  | Minion phases ended with a minion left that could act | 5 of 48 | 21 of 57 |
  | "Small bleeds first" and the like among the reasons | 11 | 0 |

  What the decisions show is that the memory is read and followed, for better or worse: its phrases come back in the reasons, and it bleeds with
  everybody where the player without one, often lower on pool, keeps a blocker. No answer was refused and none failed in any of
  the twelve games. The texts were right by the rules, but most lines on playing said again what the player's prompt says, and those on decks were lists of names; so the prompt asks for what the advice lacks. The length stays under the budget (2,144, 2,676 and 2,624
  characters after one to three games). How often a line held is the model's own count, and a loose one. A twelfth game, a fourth to learn from, was lost on turn 24 with this memory. The measurement took 12 games, 2,241 questions, 10.9 million tokens written to the cache, 39.2 million read and 0.8 million of output, about $55 at the API's prices.

`ComputerPlayersRunTest` plays such games in a throwaway database, with Claude (it uses the login's allowance): a player that learns from game to game, or each seed twice, with a memory from a file and with none,
the same shuffles, seats and opponents:

```bash
mvn test -pl vtes-app -am -Dtest=ComputerPlayersRunTest -Dsurefire.failIfNoSpecifiedTests=false -Dplayer.learn=301,302,303 -Dplayer.out=<absolute folder>
mvn test -pl vtes-app -am -Dtest=ComputerPlayersRunTest -Dsurefire.failIfNoSpecifiedTests=false -Dplayer.compare=401,402 -Dplayer.memory=<file> -Dplayer.out=<absolute folder>
```

### Working out a strategy

`DeckStudy` gives the model the rules and the deck (the player's system prompt), `llm/study-prompt.md`, and tools for a deck outside a game
(`DeckTools`): it looks for what the deck is built around, checks it, counts, and hands the strategy in. It gets the bots' plan too, only as
an input (its numbers for single cards were tuned for the rule bot), the author's comments from the deck list, its strategy so far when it is to
improve that, and the lessons of its games.

| Tool | What it answers |
|---|---|
| `list_cards(filter, crypt)` | The deck counted, with the chance of each card in the opening |
| `get_card(name, rulings)` | Any card's text and how the engine plays it |
| `who_can_play(card)` | The vampires of the crypt who can play a card, and in which modes |
| `draw_chances(cards, draws, crypt)` | The exact chance that cards come together; `"A \| B"` is either |
| `deal_openings(count)` | Opening hands from the shuffled deck |
| `submit_strategy(…)` | Hands it in, in parts: how it wins, crypt, turn by turn, key cards, combinations, what to do when a piece is missing, defence, the table |

`submit_strategy` checks what can be checked, and what is wrong goes back to be corrected: a combination with a card the deck doesn't hold, or that none
of the vampires named can play; cards from outside the deck; a text too long to be read at every decision (900 words); and, once, the cards with
four or more copies it says nothing of. The last one matters: without it, and without the bots' plan or the author's comments, Sonnet
called the ten copies of Awe in *Arika Turbo* discards; asked what they are for, it found the deck's loop.

In the app, `/strategy` shows each step as it is taken; the result is a draft that a person reads, changes and keeps. What they write under
*What it should know about the deck* goes to the model first. A strategy takes Sonnet 5.6 (medium effort) 1 to 1.5 minutes, 25 to
40 lookups and about $0.20 at the API's prices.

By hand, with the notes in any folder (`-Dllm.fresh=true` starts over, `-Dllm.blind=true` keeps the bots' plan and the author's comments from it,
`-Dllm.wish="…"` tells it something):

```bash
mvn test -pl vtes-bots -am -Dtest=LlmGameTest#study -Dsurefire.failIfNoSpecifiedTests=false -Dllm.study=v5-tremere,v5-toreador -Dllm.notes=<folder>
mvn test -pl vtes-bots -am -Dtest=LlmGameTest#play -Dsurefire.failIfNoSpecifiedTests=false -Dllm=llm,llm,llm,llm,llm -Dllm.notes=<folder>
```
