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
| `get_plan` | none | The deck's plan as written: the model's own study of the deck, else the bots' plan (`data/decks/plans/<deck>.yaml`), and the lessons of earlier games. |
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
  the prey has no unlocked minion (there are no blocks to sell), a wake during an action it may not block, and what it
  declined: after `pass_action`, or once it declined something in an action that is neither its own nor at it, it is
  asked again in that action only when a new option is offered.
- **When the model fails** (no valid answer in three tries, no answer in time, more than 60 questions in a turn), the rule bot
  answers that question. When asking again can't help (no login, the allowance is used up), the rule bot plays on for the rest
  of the game, and `gone()` says why.
- **Replays:** answers are recorded by option id, so a game with a model's seat replays without the model.

`LlmClient` carries the messages. `ClaudeCli` is the one there is: it runs `claude -p` with a stream of messages, on the login
Claude Code has on this machine, `claude-sonnet-5-6` at low effort by default. The process gets the seat's tools and nothing else: no
built-in tools, no settings, memory or other MCP servers, and an empty folder. The tools reach it over MCP: `McpToolServer`
serves each seat's at an unguessable path on the loopback address. With a conversation a question,
the process ends with its answer and the next one is started ahead of time. With a conversation a turn, the reply to `answer` is
held back up to 45 seconds until the next question comes, and is that question.

## Playing

- **In the app:** in `/play`, choose *Claude Sonnet* for a seat. With no seat yours the game is automatic: it plays itself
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

## What it keeps between games

A folder holds two Markdown files for each deck (`DeckNotes`; in the app `deck-notes` in the data folder, or
`-Dvtes.notes=<folder>`). Both go into the prompt under YOUR DECK'S PLAN, and a person may edit or delete them.

- **`<deck>.plan.md`: the study.** Before the first game with a deck, the model reads every card and the bots' plan and writes the
  plan it wants to play by (`llm/study-prompt.md`). The bots' plan is only an input: its numbers for single cards were tuned for
  the rule bot. Without a study the bots' plan is used as it is. Delete the file to have a new one written.
- **`<deck>.lessons.md`: the lessons.** After a finished game the model gets the result, its notes, its decisions with their reasons and the
  end of the log, and rewrites its list of at most 12 lessons (`llm/lessons-prompt.md`), each with the number of games it held in. One
  game is weak evidence, and the prompt says so. A game left before its end teaches nothing.

By hand, with the notes in any folder:

```bash
mvn test -pl vtes-bots -am -Dtest=LlmGameTest#study -Dsurefire.failIfNoSpecifiedTests=false -Dllm.study=v5-tremere,v5-toreador -Dllm.notes=<folder>
mvn test -pl vtes-bots -am -Dtest=LlmGameTest#play -Dsurefire.failIfNoSpecifiedTests=false -Dllm=llm,llm,llm,llm,llm -Dllm.notes=<folder>
```
