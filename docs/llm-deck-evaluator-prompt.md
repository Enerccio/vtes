# An LLM deck evaluator: the full review of a deck

The full review is the longer work of the assistant beside a deck (`/decks/<id>`, *Assistant* → *Review*; `docs/design.md` → The assistant of
the deck pages). A model reads every card of a deck, says what the deck is trying to do and how well it is built for that, has the
bots measure changes before it recommends any, and hands in a written report. This page describes the reviewer: its prompt, its tools and what the
app checks. It runs with `claude-sonnet-5-6` (`ClaudeCli.Config.REVIEW`) or with one of the platform's AIs.

No tool here plays a game for the model to watch. The model reads cards and numbers, and the bots play the games.

## The prompt

`vtes-bots/src/main/resources/llm/review-prompt.md`, behind the rules part of the player's prompt (`player-prompt.md`, `docs/llm-player-prompt.md`), so that every model
here learns the same rules (`Prompts.review()`). The first message holds the deck: its name and description, its cards, whether it is
legal. The other prompts beside it are the assistant's own (`assistant-prompt.md`), the strategy a model plays a deck by (`DeckStudy`) and the bots'
plan of a deck (`data/decks/plans/PROMPT.md`); a review writes neither of the last two.

What the prompt insists on:
- no card and no rule from memory, no number of the model's own;
- "better" and "worse" are the words of a test's result and of nothing else;
- the deck's idea is its owner's;
- each weak point is a guess, tested by the smallest change that shows it, one idea in each test;
- a change that looked good among several tried is tested again with more games;
- what the bots can't do (deals, table talk, combinations) is said, not held against a card.

## The tools

`AssistantTools` in `vtes-app`, over the pieces the page itself uses. None of them changes anything; they reach this deck and the
card data only, with the rights of the user who asked.

| Tool | Returns |
|---|---|
| `read_deck` | The deck as it is now, its legality, how its last versions differ; an older version by its number |
| `read_cards` | Up to 10 cards: exact text, how the engine plays them, and their rulings when asked |
| `search_cards` | Cards that may be in a deck, by any filters together (`SearchTool` over `CardSearch`), one line each; `owned_only` for the cards free in the user's collection |
| `analysis` | The numbers of the deck (`DeckAnalysis`), or of the deck with a change (`in`, `out`) |
| `who_can_play`, `draw_chances` | Who in the crypt can play a card; exact chances to draw cards or vampires (`DeckTools`, `DeckCount`) |
| `suggestions` | What tournament-winning decks with a similar crypt play and this one doesn't (`DeckAdvisor`) |
| `strategy_notes` | The strategy and lessons models kept for the deck (`DeckNotes`), marked as unchecked |
| `test_deck` | Games of the bots with the deck as it is: victory points, how the games end, pool by round, cards drawn and not played (`DeckTrial`) |
| `test_change` | The deck with and without a change at the same tables with the same luck: the difference, its ±, and a result in fixed words |
| `test_result` | Waits on for a test that takes longer than a client waits for one call |
| `submit_report` | Hands the report in and ends the work |

A test's result is one of BETTER, WORSE, NOT SHOWN, NO DIFFERENCE and TOO FEW GAMES (`TrialReport.Verdict`): the model reads what may be said and never judges a ± itself.
A change is given as cards in and out, so there are no draft files.

## What the app checks and adds

- **The report** needs its headings (Summary, Legality, What it does, Numbers, Strengths, Weaknesses, Tested changes, Recommendation, Not measured) and a sensible
  length. A line "+2 Card" or "-2 Card" under *Recommendation* is refused unless a test of a change with that card in that place said BETTER. What is wrong goes back to the model.
- **The list of the tests** stands under the report and is written by the app from the tests' own results, so a wrong number in the model's text can be seen.
- **Budget:** 10,000 games (both sides of a pair counted) and 90 calls of tools; a tool says what is left.
- **The deck reviewed** is the version that was open when it began: the review goes on with those cards while the user edits.
- **Kept** at the deck, with its version, the model and the date (`deck_talks`), for the user who asked: read again on the *Assistant* tab, exported as Markdown, deleted there or
  with the deck. A review that is stopped or breaks off is not kept; its tests stay on the *Test* tab.

## By hand

```bash
mvn test -pl vtes-app -am -Dtest=AssistantRunTest -Dsurefire.failIfNoSpecifiedTests=false -Dassistant=review "-Dassistant.deck=Carna with Guns"
```
prints the steps and the report; `-Dassistant.log=debug` also what each tool returned. It uses the allowance of the login of `claude`.
