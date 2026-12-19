# Rulings to cross-check

Calls made while scripting cards where no ruling in `data/rulings` settles the question and the reading came from the
card text alone (or from a ruling stretched to a neighbouring case). They are not engine conventions (those are the
ENGINE-CONV entries in `design.md`), but each is a place where a judge might rule otherwise. Each line says the card,
what the engine does, and why. When one is checked, write the source next to it, or fix the script and drop the line.

## The approximations pass (2026-12-01)

### Anarchs
- **Merging**: the base card's statics, triggers, abilities and strikes are added to the advanced card's; the base
  card's traits (capacity, Disciplines, sect) are ignored. The incoming card's blood is burned, and excess blood on the
  vampire in play drains at once.
- **Mob Rule**: a vampire above capacity 7 gets 2 votes for each blood; "above 4" is read as 5 or more.
- **Michael Luther**: the vampire's votes go for or against as chosen; abstaining is not offered.
- **Sword of Nuln**: all the normal damage of the round's strike with the sword counts twice at the mend step; an odd
  blood left over is spent on a half-mended point (the vampire is still wounded).
- **Ghouled**: "once each combat" counts any card the ally plays in combat, not only the Potence strike.
- **Gambit Accepted**: the end-of-game point is given only when the game ends with its player the last one left; a game
  stopped by the time limit gives none.
- **Petra Resonance**: a crypt card's cost is its capacity; the steal is at most what the lowest has.
- **Filchware's Pawn Shop**: "1 less pool or blood" comes off the pool cost first, then the blood.
- **Eye of Hazimel**: no effect can move it while its bearer is ready, an equip-from action included.

### Camarilla Edition
- **Bounty**: the Methuselah paid is the controller of the minion opposing the bearer as the combat begins; each time the
  bearer goes to torpor in combat 2 counters are paid (or what is left), and burned in combat it pays all of them.
- **Gengis**: his taker's action is an ability of the Brujah, directed at Gengis's controller.
- **Special Report**: the vampire unlocks and attempts to block, and its intercept is bought 1 pool for +1, once each
  action.
- **The Meddling of Semsith**: the chosen Methuselah's cards are replaced as the minion phase ends; with a card's own
  "do not replace until", the longer delay wins (LSJ 20070320-1, read as such).
- **Gracis Nostinus**: "lock that vampire at the end of the action" once the action is over, whether another blocked or
  not.
- **Helena**: woken only for blocks and Auspex reactions; other reactions stay locked.
- **Weighted Walking Stick**: counters are burned for the damage the strike dealt before prevention, not after a
  reduction.
- **Rachel Brandywine**: the cards discarded that phase (by the discard phase action or the hand rule) may go back.

### Bloodlines
- **Basilisk's Touch [MYT]**: the opponent goes to torpor at the mend step if a hand strike's damage got through that
  round; damage from other strikes that round doesn't count. Reading of "hand strike ... inflicts damage".
- **Fear of the Void Below [DAI]**: the random discard happens at the round's normal strike resolution only, not at an
  additional strikes' resolution.
- **Internal Recursion [tem]**: the chosen range counts as one fixed before combat, so it comes before the "each round"
  setters (Neutral Guard, Storm Sewers) in G00127's order.
- **Brother's Blood**: the other vampire's blood mends the damage at the mend step; the damage still counts as inflicted
  (Disarm, Twisting the Knife and the like still see it).
- **Gift of Bellona [VAL]**: the weapon taken from the ash heap can't be used in the first round of the combat.
- **Putrefaction [THN]**: the 1 damage on striking applies to additional strikes too; choosing not to strike avoids it.
- **Rigor Mortis [THN]**: the maneuver cancelled may come from a card or from an ability alike.
- **Poker**: if Fortitude cards and something else together prevented all the damage, the weapon stays.
- **Toy Chest Test**: "has been contested" counts a contest at any time since the vampire was put into play.

### Final Nights
- **Perfect Clarity**: immune to Dominate and Presence reactions for the action, except reactions that only give
  intercept.
- **King of the Mountain [FOR]**: only a hand strike's damage is reflected.
- **Veil of Silence [qui]**: first strike for hand strikes and melee weapon strikes only.
- **Red Herring**: none of your vampires may take the same action again this turn, not only the one that took it.
- **Reinforcements**: removed from the game whenever its play ends, blocked or cancelled too.
- **Relentless Pursuit [POT]**: the +2 hand size starts only once another round of combat starts.
- **Stutter-Step [CEL]**: can't be used as an additional strike, and no additional strike follows it that round.
- **Mirror Image [CHI]**: usable on any action other than a bleed.
- **Set's Call**: the cost is paid by the acting Methuselah.

### Sabbat War
- **Lobotomy**: "actions requiring Dominate or Presence have no effect on the attached ally" is built as those actions
  not being able to target it. An action that affects it without targeting it (a sweep) still does.
- **Blood Siege**: the archbishop takes the city of the prince it ousts, read before the prince's title is lost; an
  archbishop then contests any title to that city.
- **High Museum**: its 4 pool moves however its control changes, not only by the steal it names.
- **Greta Kircher**: her bleed reduction works whether she is locked or not.
- **Looked-at cards** (Courier, Patterns in the Chaos, hands looked at): the viewer keeps knowing the card while it stays
  where it was seen. A design choice, not a ruling.

### Sabbat
- **Twisting the Knife**: kept reading the damage before prevention. The rulebook (p. 31) separates what a strike
  inflicts from what is "successfully inflicted" after prevention, and the card says "inflicts".
- **Shadow Court Satyr**: the card on him can't be cancelled as it is played: it is used "as if played from your hand",
  and only cards played from hand in the normal way can be cancelled (RTR 20001020, stretched to this case).
- **Kraken's Kiss [VIC]**: the second strike (steal) is offered in the later rounds only once the card is in the ash
  heap.
- **Inner Essence**: reduces one combat card's blood cost, once each combat.
- **Rave**: moves to each of your ready vampires in turn.
- **Sascha Vykos**: the +2 hand size is once each turn.
- **The Crimson Sentinel**: its soul counters are lost once the card is on a different minion from the one they were
  gained on.
- **Orgy of Blood**: played as the opposing ally would be burned, by the opposing combatant's Methuselah.
- **Superior Mettle [FOR]**: prevents against the round's initial strike only.

### Ancient Hearts
- **Blood Agony [qui]**: "the next strike" is only the round's initial strike, not additional strikes that round.
- **Erosion**: "cannot use melee weapons" means their strikes are not offered (the weapons stay on).
- **Seeds of Corruption**, **Tainted Vitae**: the extra blood is burned as the action is announced, blocked or not; for
  an action card, once it is not cancelled as played; a vampire without the blood can't announce the action.
- **The Portrait**: the bleed is the basic bleed of the prey at +1 stealth and +1 bleed, and there is none if the
  vampire has already bled this turn.

### Lost Kindred
- **Unleash the Hounds [VIS]**: "+1 bleed for each ready vampire of the clan that enslaves it": the clan is read from the
  slave's sect, Tremere for a Camarilla slave and Tremere antitribu for a Sabbat one (as every slave Gargoyle's text says).
- **Blessings of the Loa**: "for each vampire they have in torpor" reads "they" as the prey being bled.
- **Marie-Pierre**: "a combat involving another Samedi you control" is the action's combat, the Samedi acting or
  blocking; her new combat is with the other side's minion.
- **Hecate**: the burned card is the top card of the library of the Methuselah she bled.
- **Achilles' Heel**: put on another Methuselah's vampire; its burn action is directed at its controller.

### Fifth Edition, Fifth Edition: Anarch and New Blood
- **Hellene Panhard**, **Father Anthony**: "stun" read as ENGINE-CONV-036 (lock, and no unlock in the next unlock phase).
- **Amici Noctis**: its blood and pool as the card's effect says, with no ruling on a Methuselah with no Lasombra.
- **Faruq Abd al-Qadir**: "cannot strike: combat ends" keeps the opposing minion from choosing any combat-ends strike.
- **Evan Klein**: tails makes the action fail as it is announced; it reached resolution, so it can't be taken again.
- **Elen Kamjian**: "a locked minion" counts minions in torpor too.
- **Vial of Zapathasura's Vitae**: burned however it leaves play, its last bearer goes to torpor if still a vampire in play.
- **Consign to Oblivion [OBL]**: only reaction cards of other Methuselahs are held back, not the acting Methuselah's.

### Fall of London, New Blood II, Fifth Edition (Companion), Thirtieth Anniversary, New Blood III, Sabbat V5
- **Ashur-uballit**: "+1 life for zombies that enter play" while he is ready applies to every zombie at the table, not
  only his controller's.
- **Dead Pool**: "after a vampire in combat with a Lasombra you control leaves the ready region" is read as that combat
  ends, with the opposing vampire no longer ready.
- **Angel's Gift**: the maneuver of its second use is not limited to getting to close range.
- **Osvaldo**: "+1 bleed against a Methuselah who controls a Toreador or Ventrue" counts their ready vampires only, not
  those in torpor.
- **Hunting the Quarry [cel]**, **Psyche!**: once either is used as the combat would end, no effect that starts a new
  round can follow (ANK 20191219 names Telepathic Tracking only).
- **Cold War**: the chosen Methuselah and location are marked on the card as the terms are chosen.
- **Contraband**: its blood payment as the card's effect says, with no ruling on who pays it.
- **Diana Iadanza**: "a referendum she calls" is the polling of her own political action.
- **Phaibun**: the random discard is part of using the dodge, not a cost that could be paid without it.

