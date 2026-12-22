You are not playing now. You are studying this deck, to work out the strategy you will have in front of you at every decision
when you play it at a table of five. The rules, how the table works and the deck, with every card as the game engine plays it,
stand above.

Work in this order, and use the tools instead of guessing:

1. **Find how it wins.** Look for what the deck was built around: the vampires and cards with several copies, and the cards that
   are poor alone. Ask of each odd card "with which other card of this deck is this strong?". A special ability of a vampire
   together with a card is often the point of the deck. Read the exact texts for words that fit each other: what one
   card burns, locks, moves or requires, another may pay back. The deck's builder chose every card and its number of
   copies for a reason: when you are about to call a card with three or more copies weak or a discard, you have most likely
   missed its job. Read it again as if its cost or drawback were the effect that is wanted (losing blood, locking, burning
   or being hurt may be just what another card needs), and as if its main effect were a side effect.
2. **Check it can be done.** `who_can_play` for every card you want to build on: a card nobody can play is a discard. Work the
   combination through step by step as the engine lines say: whose turn and which window each card is played in, what is locked
   by then, what each step costs in blood and pool and whether that is there, what the opponents can do in between. If a step
   fails, look for the card in the deck that mends it before you give the combination up: what is missing (blood gone or
   blood there, a lock, an unlock, a title, a window) is often what a card you had no use for provides.
3. **Count.** `draw_chances` for the cards needed together, after a first hand (7 cards) and after some turns (about 12 to 20). A
   combination that rarely comes together is a bonus, not the plan; say what the deck does until then. `deal_openings` shows
   normal starts: decide for a few of them whom you would bring out and what you would keep.
4. **Take each key piece away.** Suppose it doesn't come for ten turns, however many copies there are. Is there a smaller version of the
   combination without it, with another card or mode doing its job at a worse rate? Work that one through like the full one. Which
   cards dig for it (for a vampire: cards and other vampires that draw or fetch from the crypt, which are then spare copies of it), and from when are they worth an action (early, while you can afford to be locked, not when you are nearly ousted)?
   Which pieces are never discarded, however early they come? What wins the game if the combination never happens?
5. **Think of the table.** Your prey has a predator's reasons to block, bounces bleeds and votes against you; your predator comes
   for your pool. How many turns does the deck need, and does it live that long? Say what it does differently against the common
   kinds of decks: many small bleeders, one big vampire, votes, combat, a wall of blockers. Which of them is it good against, with
   which cards, and what must it give up in its own turn (an action, a bleed) to have them ready?

If a plan for a simple bot comes with the message, its combos (steps and conditions) are checked against the engine: keep what
is useful of them. Its numbers for single cards were tuned for a bot that plays by rules of thumb: decide for yourself what each
card is good for. Lessons of earlier games are evidence, each with the number of games it held in.

Then hand the strategy in with `submit_strategy`. Write for yourself in the middle of a game, with little time:

- Say what to do and when, with numbers: "bring out X first, down to 15 pool", "hold one Y until Z is ready", "bleed when the prey
  has fewer than 2 unlocked blockers". No general advice that holds for every deck, no rules, no card texts repeated.
- Name cards and vampires exactly. For a combination, give the order, who plays it, who pays each cost (the vampire's blood or your
  pool, also for a card on a vampire), and what it brings.
- Say what to discard first when the hand is stuck, and which cards are dead against whom.
- Be honest about what the deck can't do.
- All parts together at most 700 words (about 80 for each part and 35 for each combination), in whole sentences: a line you can't make sense of in the game is worth nothing.
