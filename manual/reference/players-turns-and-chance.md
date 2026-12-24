---
label: Players, turns and chance
order: 73
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Players, turns and chance

Phases, seats, choosing and allocating among players, auctions, coins and dice.

Used most: [move_to_ready](#move_to_ready), [spend_master_phase_action](#spend_master_phase_action), [anyone](#anyone), [whose_turn](#whose_turn), [in_phase](#in_phase), [gain_master_phase_action](#gain_master_phase_action), [allocate](#allocate), [pick_methuselahs](#pick_methuselahs), [gain_discard_phase_action](#gain_discard_phase_action), [spend_discard_phase_action](#spend_discard_phase_action).

## Effects

Something happens, once.

### auction

An auction for control of the card (Malkavian Time Auction, Hostile Takeover, Temptation of Greater Power; ENGINE-CONV-003): open ascending bids in seating order from first, clockwise, the high bidder skipped, closed when all the others have passed in a row; a bid must be payable (LSJ 19990825). The winner takes control. seller: does not bid (LSJ 20030604); `pays_to`: collects the bids (else the blood bank); `top_two_pay`: the second highest bidder pays their bid too; credit: up to that much owed, 1 pool paid back each discard phase; `half_to_bank`: the Methuselah collecting, if they win, burns half the bid rounded up and may bid up to twice their pool; extremis: the bids keep `pays_to` in the game (the lowest bid must, ANK 20190827), the winner gets no control: the card goes into play under `pays_to`'s control, marking the winner (Extremis Boon).

```kotlin
auction(card: card, first: methuselah, seller: methuselah?, pays_to: methuselah?, top_two_pay: bool?, credit: int?, half_to_bank: bool?, extremis: bool?)
```

- `card`: a card
- `first`: a player
- `seller`: a player, can be left out
- `pays_to`: a player, can be left out
- `top_two_pay`: true or false, can be left out
- `credit`: a number, can be left out
- `half_to_bank`: true or false, can be left out
- `extremis`: true or false, can be left out

As in [Temptation of Greater Power](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101955-temptation-of-greater-power.vtes) and [Malkavian Time Auction](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101158-malkavian-time-auction.vtes):

```kotlin
limit 1 per game per name
requires you.ready_vampires(title: justicar) >= 1
target v: vampire
effect { auction(v, you, credit: 5) }
```

### crypt_showdown

Each Methuselah reveals the top card of their crypt: a tie for the highest or the lowest cost and every Methuselah burns 1 pool, else the highest steals that much pool from the lowest; every crypt is shuffled afterward (Petra Resonance).

```kotlin
crypt_showdown(amount: int)
```

- `amount`: a number

As in [Petra Resonance](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101396-petra-resonance.vtes):

```kotlin
tags directed_all
requires this.clan == Malkavian and empty_crypts() == 0
act other undirected { stealth(+1) }
effect { crypt_showdown(3) }
```

### gain_discard_phase_action

The Methuselah gets more discard phase actions this discard phase (Powerbase: Los Angeles).

```kotlin
gain_discard_phase_action(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Cicatriz](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200275-cicatriz.vtes) and [Ulugh Beg, The Watcher](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201404-ulugh-beg-the-watcher.vtes):

```kotlin
on discard_phase(you) if self.ready { gain_discard_phase_action(you, 1) }
```

### gain_master_phase_action

The Methuselah gets more master phase actions this master phase.

```kotlin
gain_master_phase_action(player: methuselah, amount: int)
```

- `player`: a player
- `amount`: a number

As in [Nana Buruku](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201035-nana-buruku.vtes) and [The Parthenon](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101355-parthenon-the.vtes):

```kotlin
on master_phase(you) if self.ready { gain_master_phase_action(you, 1) }
static if self.ready { hand_size(you, +1) }
```

### guess_numbers

Each other Methuselah holds 1 to max counters in secret; you guess each number. Right: you take that much pool from them; wrong: they gain that much from the blood bank (Malkavian Prank).

```kotlin
guess_numbers(max: int)
```

- `max`: a number

As in [Malkavian Prank](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101155-malkavian-prank.vtes):

```kotlin
effect { guess_numbers(4) }
```

### move_to_ready

Move a minion to its controller's ready region: from torpor, or from an ash heap (Emerald Legionnaire), through the entering-play pipeline when it was not in play. `no_contest`: it contests no minion or title in play and is a vampire of its own, whatever its name (Illusions of the Kindred).

```kotlin
move_to_ready(minion: minion, no_contest: bool?)
```

- `minion`: a minion
- `no_contest`: true or false, can be left out

As in [Recure of the Homeland](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101571-recure-of-the-homeland.vtes) and [Venere Carboni](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201435-venere-carboni.vtes):

```kotlin
requires this.in_torpor
tags usable_locked
act other undirected { stealth(+1); torpor_block() }
effect { move_to_ready(this) }
```

### numbers_game

Each other Methuselah chooses a number from 1 to `others_max` in secret, you one from 1 to `you_max`; revealed at once, each gains that much pool, unless another chose exactly 1 less, and then burns that much instead (Game of Malkav).

```kotlin
numbers_game(you_max: int, others_max: int)
```

- `you_max`: a number
- `others_max`: a number

As in [Game of Malkav](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100800-game-of-malkav.vtes):

```kotlin
effect { numbers_game(6, 5) }
```

### reverse_turn_order

The direction of play is reversed: the next turn is the predator's; prey and predator, and "clockwise", stay (Reversal of Fortunes, ENGINE-CONV-006).

```kotlin
reverse_turn_order()
```

As in [Reversal of Fortunes](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101629-reversal-of-fortunes.vtes):

```kotlin
passes { reverse_turn_order() }
```

### rock_paper_scissors

You and the Methuselah play Rock-Paper-Scissors, each choosing in secret; the winner steals stakes pool from the loser, and each tie plays again for 1 more (Malkavian Game). discards: a tie makes each discard 1 card at random, otherwise the loser discards their hand (Cracking the Wall).

```kotlin
rock_paper_scissors(player: methuselah, stakes: int, discards: bool?)
```

- `player`: a player
- `stakes`: a number
- `discards`: true or false, can be left out

As in [Malkavian Game](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101153-malkavian-game.vtes) and [Cracking the Wall](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100438-cracking-the-wall.vtes):

```kotlin
target m: methuselah where m != you
effect { rock_paper_scissors(m, 2) }
```

### set_oust_reward

The next predator to oust their prey earns this much pool instead of 6, every one of simultaneous ousts (Political Flux, LSJ 20100116).

```kotlin
set_oust_reward(amount: int)
```

- `amount`: a number

As in [Political Flux](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101414-political-flux.vtes):

```kotlin
terms { choose n: int where n >= 1 and n <= 12 }
passes { set_oust_reward(n) }
```

### set_seating

Each Methuselah takes the seat the order gives (Kindred Restructure; the order from `pick_seating`).

```kotlin
set_seating(order: allocation)
```

- `order`: points given to players

As in [Kindred Restructure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101052-kindred-restructure.vtes):

```kotlin
requires this.title in {prince, justicar}
terms { let order = pick_seating() }
passes { set_seating(order) }
```

### skip_turn

The turn player skips their entire turn (First Tradition: The Masquerade): decided as the turn begins, before the unlock phase (ANK 20210110); the turn ends at once.

```kotlin
skip_turn()
```

As in [First Tradition: The Masquerade](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100737-first-tradition-the-masquerade.vtes):

```kotlin
requires this.title in {prince, justicar}
passes { put_in_play(self) }
on turn_begins(any: true) {
  either by turn_player { burn_pool(turn_player, 0) } or {
    skip_turn()
    if turn_player == you { add_counters(self, 1, kind: "skipped") }
  }
  if self.counters_of("skipped") >= 3 { burn(self) }
}
on unlock_phase(any: true) {
  burn_pool(turn_player, 2)
  if turn_player == you { add_counters(self, 2, kind: "paid") }
  if self.counters_of("paid") >= 6 { burn(self) }
}
```

### spend_discard_phase_action

Use the discard phase action of this discard phase (The Uncoiling: "other Methuselahs can use a discard phase action ... to burn this card"). It can be a cost.

```kotlin
spend_discard_phase_action(player: methuselah)
```

- `player`: a player

As in [Ayse Dhanial](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201637-ayse-dhanial.vtes) and [Josef von Bauren](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200720-josef-von-bauren.vtes):

```kotlin
ability "blood" {
  when discard_phase(you) if self.ready
  cost { spend_discard_phase_action(you) }
  effect { gain_blood(self, 1) }
}
```

### spend_master_phase_action

Use a master phase action (Tension in the Ranks: "use a master phase action ... to burn this card"). It can be a cost.

```kotlin
spend_master_phase_action(player: methuselah)
```

- `player`: a player

As in [Failsafe](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100691-failsafe.vtes) and [Khalid](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200776-khalid.vtes):

```kotlin
tags unique, trifle
effect { put_in_play(self) }
ability {
  when master_phase(you) if you.pool < 3
  cost { spend_master_phase_action(you) }
  effect {
    burn(self)
    gain_pool(you, 4)
  }
}
```

### swap_seats

The two Methuselahs switch places in the seating order (Dramatic Upheaval): prey, predator, turn order and "clockwise" follow the new order.

```kotlin
swap_seats(a: methuselah, b: methuselah)
```

- `a`: a player
- `b`: a player

As in [Dramatic Upheaval](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100583-dramatic-upheaval.vtes):

```kotlin
terms { choose m: methuselah where m != you }
passes { swap_seats(you, m) }
```

### trade

You may trade with a Methuselah who agrees: pool, cards from hand (one for one, so no hand ends below its size) and cards you control, the offer built item by item and accepted or declined whole (Succubus Club).

```kotlin
trade()
```

As in [Succubus Club](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101893-succubus-club.vtes):

```kotlin
tags unique, location
effect { put_in_play(self) }
ability "trade" {
  when unlock_phase(you)
  cost { lock(self) }
  effect { trade() }
}
```

## Modifiers

Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.

### counts_as

The card counts as a card of that name too, wherever it is, for cards that look for the name (`goes_by`, `count_named_on`, `count_name`, `lock_named_on`). In play only in the mode the static stands in; an effect of another card that puts it in play from elsewhere puts it there in that mode (419 Operation's draft effect: "counts as an Aye or an Orun, even when not in play"). Only in `static`.

```kotlin
counts_as(name: string)
```

- `name`: the name of a card, exactly as it is printed

No official card uses it.

### last_stand

When any Methuselah other than the player is ousted, the current turn ends once the current action is over, with no discard phase, the card is burned, and the ousted Methuselah's predator takes the next turn (if several were ousted, the first clockwise from the turn player's left) (Last Stand, LSJ 20090731).

```kotlin
last_stand(player: methuselah)
```

- `player`: a player

As in [Last Stand](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101074-last-stand.vtes):

```kotlin
tags unique
effect { put_in_play(self) }
static { last_stand(you) }
```

## Values

For conditions and numbers: they change nothing.

### allocate

The player allocates points among Methuselahs (exclude: not to that one); vampires: among ready vampires instead (points.of_card); minions: among ready minions (Will-o'-the-Wisp).

```kotlin
allocate(points: int, min_recipients: int?, exclude: methuselah?, locations_equipment: bool?, vampires: bool?, minions: bool?) -> points given to players
```

- `points`: a number
- `min_recipients`: a number, can be left out
- `exclude`: a player, can be left out
- `locations_equipment`: true or false, can be left out
- `vampires`: true or false, can be left out
- `minions`: true or false, can be left out

As in [Conservative Agitation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100414-conservative-agitation.vtes) and [Dmitra Ilyanova](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200349-dmitra-ilyanova.vtes):

```kotlin
terms { let points = allocate(methuselah_count(), min_recipients: 2) }
passes {
  for each m: methuselah { burn_pool(m, points.of(m)) }
}
```

### anyone

For an ability's by: any Methuselah may use it, bound as user (Carver's Meat Packing and Storage, Mustafa, The Heir).

```kotlin
anyone() -> a player
```

As in [Jennie "Cassie247" Orne](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200689-jennie-cassie247-orne.vtes) and [Johan Wrede](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200711-johan-wrede.vtes):

```kotlin
ability "recover" {
  when unlock_phase(any: true)
  by anyone()
  limit 1 per turn per minion
  target i: minion where i.incapacitated and i.controller == user
  cost { burn_conviction(i, 2) }
  effect { recover(i) }
}
```

### coin_flip

A coin flipped with the game's seeded random: true for heads (Malkavian Derangement: Alternate Personality).

```kotlin
coin_flip() -> true or false
```

As in [Evan Klein](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201627-evan-klein.vtes) and [Walk through Arcadia](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102140-walk-through-arcadia.vtes):

```kotlin
on action_taken if action.directed and action.targets_minion(self) {
  if not coin_flip() { end_action(fails: true) }
}
```

### die_roll

A die with that many sides rolled with the game's seeded random, logged: 1 to sides (J. Oswald "Ozzy" Hyde-White: "roll a 6-sided die").

```kotlin
die_roll(sides: int) -> a number
```

- `sides`: a number

As in [J. Oswald "Ozzy" Hyde-White](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200651-j-oswald-ozzy-hyde-white.vtes):

```kotlin
on unlock_phase(you) {
  let r = die_roll(6)
  if r <= 2 { lasting next_unlock { stealth(self, +1) } }
  if r >= 5 { lasting next_unlock { bleed(self, -1); strength(self, +1) } }
}
```

### in_phase

It is that phase (unlock, master, minion, influence, discard) of the Methuselah's turn.

```kotlin
in_phase(phase: string, player: methuselah) -> true or false
```

- `phase`: a phase of the turn, one of `"unlock"`, `"master"`, `"minion"`, `"influence"`, `"discard"`
- `player`: a player

As in [Tiberius, The Scandalmonger](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201371-tiberius-the-scandalmonger.vtes) and [New Blood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201052-new-blood.vtes):

```kotlin
static if self.ready and in_phase("unlock", you) { sees_top(you, you.prey, "library") }
```

### limit_allocation

The allocation, if it totals at most max points; otherwise the player keeps max of its points, choosing them one at a time, each Methuselah getting no more than allocated ("within the bounds of the terms": Parity Shift against a target with less pool, LSJ 20010606). A max of 0 or less keeps none.

```kotlin
limit_allocation(allocation: allocation, max: int) -> points given to players
```

- `allocation`: points given to players
- `max`: a number

As in [Parity Shift](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101353-parity-shift.vtes):

```kotlin
requires this.title in {prince, justicar}
terms {
  choose m: methuselah where m.pool > you.pool
  let shift = allocate(3, min_recipients: 1, exclude: m)
}
passes {
  let paid = limit_allocation(shift, m.pool)
  for each r: methuselah where r != m { move_pool(m, r, paid.of(r)) }
}
```

### methuselah_count

How many Methuselahs are left in the game.

```kotlin
methuselah_count() -> a number
```

As in [Conservative Agitation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100414-conservative-agitation.vtes) and [Finding the Path](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100732-finding-the-path.vtes):

```kotlin
terms { let points = allocate(methuselah_count(), min_recipients: 2) }
passes {
  for each m: methuselah { burn_pool(m, points.of(m)) }
}
```

### pick_methuselahs

The player chooses one or more Methuselahs (at least min); of(m) is 1 for a chosen one, else 0 (Neonate Breach). `not_marked_by`: not a Methuselah chosen for another copy of that card in play (Year of Fortune).

```kotlin
pick_methuselahs(min: int, not_marked_by: card?) -> points given to players
```

- `min`: a number
- `not_marked_by`: a card, can be left out

As in [Finding the Path](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100732-finding-the-path.vtes) and [Neonate Breach](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101271-neonate-breach.vtes):

```kotlin
terms { let chosen = pick_methuselahs((methuselah_count() + 1) / 2) }
passes {
  for each m: methuselah {
    if chosen.of(m) >= 1 { burn_pool(m, 1) } else { gain_pool(m, 1) }
  }
}
```

### pick_seating

The player chooses a new seating order, one seat at a time to the left of the last; of(m) is m's place, 0 for the player (Kindred Restructure).

```kotlin
pick_seating() -> points given to players
```

As in [Kindred Restructure](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101052-kindred-restructure.vtes):

```kotlin
requires this.title in {prince, justicar}
terms { let order = pick_seating() }
passes { set_seating(order) }
```

### whose_turn

The Methuselah whose turn it is (Insurance Scam: "during your turn").

```kotlin
whose_turn() -> a player
```

As in [Tori Longwood](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201383-tori-longwood.vtes) and [Sennadurek](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201263-sennadurek.vtes):

```kotlin
on minion_phase_ends if whose_turn() == you and self.actions_this_turn == 0 { lock(self) }
```
