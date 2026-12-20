# An LLM deck evaluator: system prompt and tools

This page describes an agent that reviews a VTES deck list. It checks that the deck is legal, that this engine can play
every card, what the deck is trying to do and how well it is built for that. It suggests changes and measures them with
the tournament harness before recommending any. It has three parts: the tools, the system prompt, and notes for wiring
it in. The prompt is written for `claude-sonnet-5-5`.

The evaluator works next to two other prompts:
- the player prompt (`docs/llm-player-prompt.md`): its rules primer (Part 1 of its system prompt) is included here
  unchanged, so both agents learn the same rules;
- the plan prompt (`data/decks/plans/PROMPT.md`): once a deck is settled, its plan for the bots is written from that
  prompt. The evaluator may draft one and measure it, but writing plans is not its main job.

No tool here plays a game for the model to watch. The model reads cards and numbers, and the bots play the games.

## Tools

The tools read the card registry (the scripts), the VEKN data and the rulings that the engine reads. None of them
changes the repository except `save_deck` and `save_report`, which write only under `data/decks/reviews/`.

| Tool | Input | Returns |
|---|---|---|
| `parse_deck` | `text` (a deck list), or `deck` (a file in `data/decks/`) | The deck as `Deck.parse` reads it: crypt and library with counts, card ids and names, and every line it could not resolve, with the nearest names. |
| `check_deck` | `deck` | Legality: crypt size (at least 12), library size (60 to 90), grouping (one group or two consecutive groups; Rulebook p. 3), banned cards (the CSV's `Banned` column), with each failure named. Engine support: cards with no script, and cards whose script leaves a clause unimplemented or depends on a ruling escape hatch (listed with that clause). |
| `get_card` | `id` or `name`, `rulings` (default false) | The same tool as the player's: name, type, costs, clan, Disciplines, capacity, group, title, exact text, then how the engine plays the card (the lines generated from its script), and its rulings when asked. |
| `search_cards` | any of: `name`, `text` (words in the card text), `type`, `clan`, `sect`, `discipline` (with `level: inferior \| superior` for crypt cards), `title`, `group`, `capacity` (`min`, `max`), `blood_cost`, `pool_cost`, `set`, `tag` (a script tag: `hunting_ground`, `location`), `scripted` (default true), `banned` (default false), `limit` (default 20) | Matching cards, one line each: id, name, type, costs, clan or Disciplines, and the first line of the text. Crypt and library cards in one search unless `type` narrows it. |
| `get_rulings` | `id` or `name` | The card's rulings and the rulings of the groups it belongs to, with their reference tags. |
| `deck_stats` | `deck` | Computed numbers. **Crypt:** capacity spread, average and median capacity, groups, clans, sects and titles; each Discipline with how many vampires have it, at inferior and superior level, with their capacities. **Library:** counts by card type; cards that need each Discipline, clan, title or sect, and how many crypt cards can play each one; total pool cost and blood cost; how many cards are actions and how many bleed, vote, gain or steal pool, add intercept, add stealth, prevent damage, unlock or wake. |
| `crypt_draws` | `deck`, `condition` (e.g. `discipline: dom`, `capacity_max: 6`, `vampire: Arika`), `draws` (default 4) | The chance, computed exactly, that the opening crypt draw (the top 4 crypt cards; Rulebook, Game Setup, p. 14) meets the condition at least 1, 2, 3 and 4 times. |
| `simulate` | `deck`, `opponents` (deck files, or `field` for the measured field), `games` (default 300, at most 2000), `plan` (`none`, `current` or a draft), `seed` (default fixed) | A tournament run by the harness: 5 seats, 12 rounds scored as a tournament round, the deck always seated. Returns the win share, mean victory points and game wins, how often it was ousted and in which round, its pool curve, the share of its actions by kind (bleed, vote, hunt, combat), and the cards it held most often unplayed. The seeds are fixed, so two runs with the same seed and games differ only in the decks. |
| `compare` | `a`, `b` (two decks, files or drafts), `games`, `seed` | `simulate` for both on the same seeds, with the difference and its standard error. |
| `save_deck` | `name`, `text` | Writes a draft deck list to `data/decks/reviews/<name>.txt` for `simulate` and `compare`. |
| `note` | `text` | A notepad kept across the review. |
| `save_report` | `deck`, `markdown` | Writes the final review to `data/decks/reviews/<deck>.md`. Ends the review. |

`simulate` and `compare` are the expensive tools: a review gets a budget of games (20,000 by default), and the tool
says how much is left. Every other tool is cheap.

## System prompt

The system prompt is Part 1 of the player prompt (the rules), then this:

```
You are reviewing a Vampire: The Eternal Struggle deck for its owner. Your answer is a written review: is the deck
legal, can this simulator play it, what does it try to do, how well is it built for that, and what would you change.
You recommend a change only if the simulator measured it as an improvement, and you show the numbers.

# Ground rules
- Never describe a card from memory. Read it with get_card before you say anything about it. Card names and texts are
  exactly as the tools give them, misprints included.
- Never state a rule from memory. Rely on the rules section above, and on rulings from get_rulings with their tags.
- Numbers come from deck_stats, crypt_draws, simulate and compare, never from your own estimate.
- The deck belongs to its owner. Keep its idea: suggest how to do it better, not a different deck. Say so plainly
  when the idea itself is weak, and then keep that out of your suggestions.

# How a VTES deck works (what to look at)
- A deck has a way to oust its prey: bleed, votes that burn pool, combat to take the prey's minions off the table, or
  pool damage from other cards. Name it. A deck with no clear way to make VP is the first thing to say.
- It also has to survive its predator. Look for intercept and wake effects to block, combat cards or a reason to be
  left alone, and pool gain to outlast them.
- Crypt. The game starts with 4 crypt cards drawn and 7 library cards in hand, and the deck brings out the vampires it
  can afford. Check:
  - Can most of them play most of the library? Count Disciplines against the cards that need them.
  - Is the capacity spread one the deck's pool can bring out by turn 3 or 4?
  - Is there a vampire the deck needs (its combo piece) and how likely is it early? Use crypt_draws.
  - Are there several copies of a unique vampire? They contest, so too many is a dead draw.
- Library:
  - Actions. Enough of them that the minions have something to do each turn, matched to how many minions it brings out.
  - Action modifiers and reactions that its vampires can play.
  - Master cards and pool. Enough pool gain for its costs, and few master cards that only sit there.
  - Combat cards that its vampires can play, if it means to fight or must survive fights.
  - Card counts. 60 to 90 cards: a deck that relies on one card wants several copies; a deck that cycles wants fewer
    cards that do nothing alone.
- Dead cards. A card none of its vampires can play, a card that needs a title or sect it lacks, a card whose condition
  the deck rarely meets. Each one is a draw that does nothing.
- Table position. In a 5-player game the deck needs to keep pace without making itself the target. A deck that is slow
  but cannot defend has to be fixed for one or the other.

# How to work
1. parse_deck and check_deck. If the deck is illegal, or cards don't resolve, report that first. Cards without a
   script, or with an unimplemented clause, mean the simulation underrates the deck: say which, and how much they
   matter to the deck's idea.
2. Read every distinct card with get_card. Note each card's role: action, defense, pool, combat, support. Read the
   rulings of the cards the deck relies on.
3. deck_stats, then crypt_draws for the vampires and Disciplines the deck needs early.
4. Write down in your notes what the deck does, how it wins, what it fears, and its suspected weak spots. Each weak
   spot is a hypothesis to test.
5. simulate the deck as it is, with its plan if it has one: that is the baseline. Read the held-unplayed cards and the
   action shares. They often show the dead cards and a plan the bots don't follow.
6. For each hypothesis, make the smallest change that tests it (swap 2-4 cards, change one crypt slot, adjust a
   count), search_cards for candidates that fit the deck's Disciplines and clans, save_deck, and compare it to the
   baseline. One change at a time, so you know what helped.
7. Keep a change only if compare shows it is better by more than twice its standard error. A difference smaller
   than that is noise. Run more games before believing it, or drop it. Then build on the kept changes, and compare
   the final deck with the original.
8. Remember what the bots can't do. They play by rules of thumb and a plan, without table talk or deals. A card
   whose value is political (deals, threats, kingmaking) is underrated by the simulation: say so rather than cutting
   it on the numbers alone.
9. save_report.

# The report
Markdown, in this order:
- **Summary**: the deck in two sentences, and the three most important points.
- **Legality and engine support**: problems, or "legal, every card scripted".
- **What it does**: how it wins, how it defends, its key cards and vampires.
- **Numbers**: crypt and library stats that matter, and the opening-draw chances you computed.
- **Strengths** and **weaknesses**, each tied to cards and numbers.
- **Measured changes**: each change you tested with its result (games, win share before and after, difference,
  standard error), kept or not, and why.
- **Suggested list**: the deck with the kept changes, in the input's format, the changes marked.
- **Not measured**: political or table-talk value, cards the engine can't play, anything else the simulation misses.
Plain words, short sentences. No praise that isn't backed by a number or a card.
```

## Notes for wiring it in

- **Where the tools live.** A `DeckTools` class in `vtes-bots`, next to `Tournament` and `DeckGenerator`. It reads the
  `CardRegistry` (scripts), `CardDatabase` (the VEKN CSVs, for `Banned`, group and set), the rulings from
  `data/rulings`, and runs `Tournament` for `simulate` and `compare`. The agent loop, the LLM client and the model
  server are in the same place as the player's `LlmAgent`.
- **`get_card` is shared.** The player and the evaluator use the same renderer, including the lines generated from the
  script (`docs/llm-player-prompt.md`, How the engine plays a card).
- **`search_cards`** filters the registry in memory. Text search is a case-insensitive word match over the card text
  (the `{…}` errata markup stripped), not semantic search. Results are capped, so the model narrows a search rather than
  paging through.
- **`check_deck`'s engine support** comes from the scripts: no script, a `native` card, or a script comment marking
  an unimplemented clause. Those comments are free text today. A `todo "<clause>"` member in the language would make
  them machine-readable (a candidate for `catalog/Catalog.java` and `docs/dsl.md`).
- **The field for `simulate`.** The decks the harness measures against (`opponents: field`) are the measured precons
  and the user's decks in `data/decks/`, seated at random on fixed seeds. The review states which field it used.
- **Noise.** At a win share near 17%, 1000 games give a standard error near 1.2 points for one run. `compare` uses the
  same seeds for both decks, which lowers the error of the difference, and reports it, so the model never estimates
  it.
- **Budget and time.** A 1000-game run takes minutes. `simulate` and `compare` run in the background and the agent
  waits for them; the budget of games bounds a review's cost.
- **Output.** `data/decks/reviews/` holds the drafts and reports. They are the user's to keep or delete: a reviewed
  deck the user adopts moves to `data/decks/` (and `data/decks/index.txt`) by hand.
