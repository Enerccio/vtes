# Custom cards (built)

A user designs a card in the web app, writes how it works in the card language, sees it drawn as a real card, and plays it. The engine
needs no new rules for this: it only ever runs compiled scripts (`dsl.md`), and a custom card is one more script. Around that stand
the place where the scripts are kept, a card registry that differs from game to game, limits on what a user's script can cost the server, the
drawing, and the pages.

The frames, icons and fonts come from the person's own card maker, **pyvtesmaker** ("the maker" below; Python, Pillow and Qt). Most of them
belong to Paradox, Monotype, Emigre and Bitstream. **None of them goes into this repository or the WAR**, nor does an image drawn with
them: the app reads them from a folder on the server, like the card images.

## Decisions in short

| Question | Decision |
|---|---|
| What is a card? | Its script. The form writes the script's `traits`; the text and look that the script has no place for are kept beside it |
| Id | `1000000 + n` from a counter of its own, given once, kept over all versions, never used again |
| Versions | A draft that changes, and published versions that never do. Decks hold the id and play the last published version; a saved game carries the scripts it was played with |
| Registry | One per set of custom cards, laid over the official one; a game's holds only the cards of its decks |
| Trust | The language has no reflection and no I/O. Extra checks for custom scripts, and a work limit in the engine that ends the game, not the server |
| Drawing | On the server with Java2D: about 3 ms a card, the same picture everywhere, fonts never sent to a browser |
| Art | Cropped and re-encoded on the server, kept as a file per card version |
| Sharing | As decks: every user may see and use a shared card. A deck with private cards can't be shared |

## Data model

**Built** (`app.cards`; migration V10, each table with its `_SEQ`, entities listed in `META-INF/vtes-persistence.xml`):

**`custom_cards`** (`cards.CustomCard`, an `OwnedEntity` as `StoredDeck`)

| Column | |
|---|---|
| `number` | the card id, unique, from `1000000` up. Not the row id |
| `name`, `crypt` | as in the script; `crypt` never changes after the first published version, since a deck keeps the two sides apart |
| `shared` | every user may see, copy and use it |
| `draft`, `draftLook`, `draftArt` | the script and look being edited (saved as one types), the art file |
| `notes` | the designer's own words |
| `copiedFrom` | the number of the card it was copied from (custom or official), or null |
| `setId`, `position`, `rarity` | the set it is in, its order there and how rare it is; null for none (V13) |
| `unfinished` | what still has to be done before it may be published, in words; null for nothing (V13) |
| `source`, `sourceHash`, `sourceState` | of an imported card: the id it had where it came from, what it was made of there, and its draft as the import left it (V13) |

**`custom_card_versions`** (`cards.CustomCardVersion`): `cardId` (nullable, as V9 made `deck_versions.deckId`, so that the platform's purge
works), `number` from 1, `name`, `script`, `hash` (`Ir.CardProgram.version()`), `look`, `art`, `printed` (what its picture shows of its set, V13), `label`, `creation`. A row never changes but for its label.

**`custom_card_sets`** (`cards.CustomSet`, an `OwnedEntity`; V13): `name`, `abbreviation`, `format` of the printed number, `symbol`, `shared`. "Sets" below.

**`custom_card_numbers`** (`cards.CustomCardNumber`): every `number` ever given, with the card's last `name`, `crypt`, `madeBy` (the user's id) and `seen` (it was published and shared once, so its name is
no secret). The next number is the highest here plus one, taken in the transaction that writes the card. The row stays when the card is purged.

**`CustomCardService`** is the only way to them. The owner gets the card with its draft (`Own`); everyone else gets a `Published`: the last version of a shared card, never the draft, the notes or older
versions. `obstacles` says all that keeps a draft from being published (errors by line, a taken name, a text that doesn't fit); `publish` refuses with the first of it, and gives the last version back when nothing changed. A copy of an
official card is its script with another number and name and without its `ruling` lines (all 4,207 can be published as they are then); a copy of a custom card takes its look and art along.

**The script is the truth.** `traits` has type, clan, disciplines, capacity, group, costs, title, sect, city, path, life, strength, bleed and the text, and
the form edits exactly that block. The script holds the id in its first line; the app writes it, and refuses another one.

**The look** (`cards.Look`) is what only the picture needs, one JSON text: frame, crop (x, y, width, height as fractions of the art), flavour text,
artist, copyright line, border colour, text size (`auto` or a number), text alignment (`auto`, left, centre), name size, and what else is printed (`Look.Print`, below). The defaults give a
card that looks official, so a user who never opens that section loses nothing.

**The id range.** VEKN ids are 1xxxxx for the library and 2xxxxx for the crypt; tests use 999xxx. Custom ids run from 1,000,000 to
8,388,607: `WinningDecks` packs an id and a count into one int (`id << 8`), which is right only below 2^23. The parser accepts any int
there, so the check belongs to the service. An id means something on this server only: an exported card gets a new id where it is imported.

**Names.** A custom card may not have the name of an official card (compared by `CardNames.key`): a deck list would be ambiguous,
and two unique cards of one name contest. The exception is an advanced version of an official vampire, which has to share the name and may
exist once per group. Two custom cards of different users may share a name; a text export then writes `2x Name (custom 1000012)`, always, and
the import reads the number. VDB can't read such lines; the export says so. A user's own published cards all have different names, and a name can't end in what lists write
behind names: `(ADV)`, `(G2)`, `(custom 1000012)`. `CustomNames` checks it.

### Decks and games

- A deck holds its custom cards by number like any others (`Cards`, `id:count`). What a user knows of the cards of a deck is a `Known` (`CustomCards.known`): the registry with those they may play, and for each other
  one the reason, named only as far as they may know: "Blood Tithe is not shared any more, or it was deleted", "The custom card 1000012 is not shared". The deck's page shows such cards in a section of
  their own, and the deck can be looked at, changed and exported, not played.
- A deck plays the **last published version** of its cards. A changed card changes the deck's play without a new deck version, so the
  deck's page says "2 cards changed since this version was saved" (`DeckShelf.republished`: the last published version is younger than the deck's), and `Cards.fingerprint` (what a trial or a conversation was about) adds the hashes of
  the custom cards. Without custom cards the fingerprint has nothing of them, so older trials stay valid.
- A card whose newest published version no longer compiles (the language moved on) makes the deck unplayable, with the reason. The card's page
  shows the errors.
- **Deleting** puts a card in the trash, as decks; decks that hold it can't be played until it comes back. Removing it for good leaves a
  row with number and name (`custom_card_numbers`), so that decks still name it and the id stays taken; its art and pictures are deleted once the purge is committed, whoever purges. The dialog lists the user's decks that hold the card and
  says how many other users' decks do.
- **Unsharing** a card stops other users' decks that hold it. The owner is told how many before it happens (`DeckService.holding`). A user who wants to be
  safe copies the card. Others go on seeing the name they knew: a name it gets while it isn't shared stays the owner's.
- **Sharing a deck** is refused while it has a card of the owner's that isn't shared, and such a card can't be put into a deck that is shared. One that was unshared later stays in it: others see the deck and can't play it.
- **Text**: `2x Blood Tithe (custom 1000012)`, always with the number. The import takes a number only for a card the user may use, and says of a private one its number and that it isn't shared, nothing more.
- A **saved game** has one line per custom card, `card<TAB>id<TAB>hash<TAB>script` (escaped as the plans are), and is replayed and carried on with
  those scripts, whatever happened to the card since. `version` stays the official script set's version. `SavedGames.read` fails on a line it doesn't
  know, which is right: an older app can't replay such a game. Saved games are one folder for all users, so a private card played in a saved
  game can be read there; as games are saved by themselves, a game with one says so when it begins.
- The **pictures of a saved game** (`CustomCardImages.played`) are of the cards as they were played: the usual address while the script is still the published one, else `card-image/played/<key>.jpg`, drawn from the save's script, with
  the card's art when the user may see it. The key is 24 characters of a hash; only the page of the game gives it, and the last 500 are kept in memory.
- A **game that a card stopped** (`GameStopped`) is saved too. On `/play` it ends with the card and the reason; a replay shows it up to there and says why it goes no further.
- `DeckRules.note`: a deck with custom cards gets the note "Not legal in tournaments: 3 custom cards". It is a note, not a reason to refuse the game.
- **Search**: the card finder of a deck shows the user's own and the shared cards before the official ones, marked "custom", with a switch for official, custom or both. A second small `CardSearch` holds them.
- Custom cards stay out of the collection (an import leaves them out, a deck never lacks one), the set filter, `DeckGenerator` and the winning decks. The analysis, plans, trials, strategies, the assistant and the bots read them like any card. The
  **suggestions** never propose one, and propose to take one out only when nobody in the crypt can play it. The assistant searches the custom cards when it is asked for them (`search_cards` with `custom`).

## The registry

`CardRegistry` is built once in `CardLibrary` and read through `library.registry()` in about forty places. Building it anew takes 11 to 18 ms with 4207 cards
(the names are most of it), `CardSearch` another 25 to 30 ms, and compiling one custom card under 1 ms once warm.

```java
/** This registry with more cards: shares everything of this one, and looks in its own first. */
public CardRegistry with(List<Ir.CardProgram> extra)
```

It keeps the base, a small map of its own, `cards()` as both lists, and a `CardNames` over the base's. `version()` is the base's for no extra
cards, else the base's with a hash over the extra ones. An extra id that the base has is an error. Making one costs microseconds.

`app.cards.CustomCards` (built) hands them out, the last 32 cached by the set of (id, hash):

| Asks | Gets |
|---|---|
| `CustomCards.of(User)` | official + the user's own published ones + the shared ones: the deck pages, import, search |
| `CustomCards.of(User, Collection<Cards>)` | official + the custom cards those decks hold, as far as that user may use them: games, trials, plans, the assistant. The user is given, not read from the session, as these run on worker threads; a deck that names a private card's number doesn't get at the card |
| `CustomCards.of(Map<Integer, String>)` | official + a save's scripts by number, compiled again |
| `CustomCards.why(User, int)` | why the user can't play a card: not published, in the trash, deleted, not shared, an error in it. Someone else's card that was never shared is told by its number only |

`library.registry()` is for what is about official cards only: home page, winning decks, bundled lists, the help. The pages of decks have the first of the three; games (`GameCards`), trials, the assistant and the strategies the second,
so that a game without custom cards has the official registry itself; a replay the third. A plan can name cards of older versions of its deck, so a game with such a plan holds these too, and its save their scripts.

**Built** (`CardRegistry.with`, `CardNames`): `with` for 100 cards takes well under 1 ms. The same cards make the same `version()` in whatever order they are
given; `extra()` lists them; `with` on such a registry adds to its cards. A card's own name is found before an official card's "also known as".

**Static caches keyed by card id** would give a wrong answer as soon as one id has two scripts (two versions, two games). The four there are, `Game.MERGED`,
`Game.PLACEHOLDERS`, `GainWindow.TIMED` and the bots' `CardSense.CALLS`, are a `ProgramCache`: by id and `CardProgram.version()` (a hash of the card's source), the
merged one by both cards'. Official cards stay in it; custom ones are thrown out once there are 1,000, so that editing a card all day doesn't fill the server's memory.
`CardInstance.gives` belongs to a game's own card. The bots' plans, `CardRoles`, `CardRules`, `CryptFit` and `DeckAdvisor` keep nothing between registries.
`CardSets`, `DeckRules.BANNED` and `CardNames.Officials` are static too, but about official cards only.

## Trust

A script comes from a user of the server and runs in the server's process. The language is data: no reflection, no files, no
network. `native "id"` is only stored in the IR (`nativeId`); nothing in the engine runs it. Scripts were tried against the compiler and
the engine to see what gives:

| Script | What it would do | Answer |
|---|---|---|
| 20,000 nested parentheses, a sum of 20,000 terms, 3,000 nested `if`, a chain of 3,500 dots or `else if` | overflow the parser's stack | limits read from the tokens, before parsing; compiled in a thread with a stack of 16 MB, an overflow caught |
| A script of 20,000 characters of garbage | thousands of messages, seconds of parsing | at most 50 messages, cut at 200 characters; parsing stops after 3 s. The worst of 3,000 took 4 ms |
| Many odd scripts, one after another | fill the parser's shared cache | they don't: 120,000 damaged official scripts add under 0.1 MB |
| `gain_pool(you, 99999999999999)` | `NumberFormatException` | a message at that place, for every script |
| `99*99*99*99*99`, the same gain again and again | overflow the pool to a negative one | numbers up to 999; arithmetic within ±1,000,000, amounts, pool, blood and counters up to 10,000 |
| `draw(you, 999*999)` | go on long after the library is empty | it stops there |
| `1 / (you.pool - you.pool)` | `ArithmeticException` | no value: the card isn't offered, or the statement is left out |
| Two triggers that feed each other | 2,000,000 steps, or a log without end | the work and log limits: 20 to 50 ms |
| Nested `for each` over cards; the same in a static, read at every step | the product of the sizes, inside one step | at most 3 nested; the work or the log limit, 0.03 to 0.5 s; in a static the limit of the whole game, after 20 s |
| `for each` with `lasting game` or `on` inside | effects piled up, each read at every step from then on | work grows with the lasting effects: the limit is met in the same or the next questions |
| A card put on itself, or on a card that lies on it | overflow the stack wherever its place is asked | refused by `putOn` |
| An effect that ends up inside itself | `StackOverflowError` | caught by `Game`: the game stops with the card named |
| `choose x: int where x <= 999` | 0 to 30 are offered (`Choices.MAX_INT`) | fine |
| A numbers game or a guess with no number to choose | a question without options | the statement is left out |
| `tags combine_modes` with n modes | the registry makes 2^n modes | at most 4 modes with that tag |
| Hundreds of tags, modes, types, targets, markers | slow every question | limits of their own |
| A text of 100,000 characters | slow the patterns that read card texts | at most 2,000 characters |
| "with 99999999999 life" in the text | `NumberFormatException` where the text is read | no number of 5 digits or more in the text |
| `"corruption@1"` as a kind of counter | forge another Methuselah's counters | `@` and `\|` are refused in quotes |
| `native`, no card in the file, two cards, another card's number | compile without an error | refused |
| An argument that the engine needs and the language lets out, or a value of the wrong kind | `NullPointerException`, `IndexOutOfBoundsException` inside a statement or a condition | left out as below; outside of both the game stops |
| Copies or tokens without end | no primitive makes a card during a game | nothing to do |

**`CustomChecks`** (in `vtes-dsl`, run by `CardScripts.compileCustom` around the ordinary compiler and `ScriptChecks`) holds the limits; they are listed in
`dsl.md` → Limits. All 4,207 official scripts pass them once their `ruling` lines are out, so they leave room for what anyone writes. A `requirement` without a
`requires` is a warning: the card can be saved, and isn't offered in a game.

**The work limit** covers what no check foresees (ENGINE-CONV-043). `Game` counts values read, cards looked at, statements, failures and log lines, and throws `GameStopped`
with the card named. A count, not a time, so a replay stops at the same place. Measured with the rule bots on the official cards, 3,780 games of 3 to 5 seats and 60 turns (random and coherent decks of
38 sets, and tables of the precons and tournament decks):

| | Most in an official game | Limit |
|---|---|---|
| Work between two questions | 1,142,000 (half of the games stay under 116,000) | 10,000,000 |
| Work in a game | 41,985,000 | 400,000,000 |
| Lines of the log | 1,866 | 20,000 |

The limits are about nine and ten times the most. A unit takes 10 to 200 ns on the development machine, so the largest question takes up to 2 s with all
processors busy, mostly under half a second, and a game that reaches its limit 5 to 20 s in all. Of 32,000 scripts written at random
from the whole vocabulary (`RandomScript`), 30,333 compiled and were played; 45 stopped their game; the longest single question took 1.9 s, and the answers of every game that ended or stopped led to the same place again.
Counting costs the engine about 1% of its speed. 3,900 games (38 sets, precons, search bots) have the same log and the same answers with the limits and without. Every official script, compiled as a custom card and put into a game, runs: none stops it, and none has a part left out.

Bots search copies of the game: a sample that stops is a line worth nothing to `SearchBot`, and after 12 of them it plays by its rules for the rest of the game.
`DeckTrial` and `Tournament` count a stopped game among their errors.

**Failing in a game** (ENGINE-CONV-044). A custom card's statement that fails is left out, with "Blood Tithe: this part could not be run (division by zero)" in the log, and its effect goes on; where moves are listed and
triggers and statics are read, the part does nothing. `Game.skipped()` has the parts and the reasons, for the card's page. What fails anywhere else, or takes too much work, stops the game with
`GameStopped`, a `RuntimeException`, which `GameRunner` shows as "The game failed". The game up to there is saved; a replay of it meets the same exception at its last answer and ends there.

**Text.** Name, text and flavour are shown through `Span`, `Div` and the canvas, never as HTML; `vtes-table.js` and the trial's SVG put no names into
markup. `SafeMarkdown` shows model answers without raw HTML. Control characters and bidirectional marks are refused in names and texts. Images are given by number, never by a name
or path from a user.

**Models.** A shared card's text becomes part of what a model at the table or the deck assistant reads, so it can try to give orders. These models have the
game's and the deck's tools only, and the assistant only proposes; so does the model that writes scripts, which reads nothing but the card at hand and official ones. No tool may be added there that acts without the user.

**Uploads.** JPEG and PNG, up to 10 MB; the size is read from the header before decoding, up to 24 megapixels; the picture is decoded
and written anew as JPEG, at most 2000 pixels on the longer side, which drops metadata and whatever else the file held; the original isn't kept, the crop stays movable.
**Built** (`draw.ArtReader`): pictures above 12 megapixels are read at half their size, one picture at a time; transparency becomes white; grey, 16 bits, palettes, CMYK and YCCK come out right; a JPEG is turned as its EXIF
says; metadata isn't read, so a compressed text in a PNG isn't unpacked; a JPEG of more than 60 passes is refused. 600 damaged files gave a picture or a refusal.

## Drawing

**On the server, with Java2D.** Compared with drawing in the browser:

- The picture is needed as a file anyway: the table's canvas, `CardPanel`, saved games and an export all read `card-image/<id>.jpg`.
- The fonts would have to be sent to every browser. Their licences allow a server's own use at most; Quorum Black BT is even marked against embedding.
- One implementation gives one picture; text on a canvas breaks its lines differently in each browser.
- It is fast enough to draw while typing (below). The browser keeps only the crop rectangle.

The prototype draws an action card and a vampire with the maker's numbers, against the maker's own output of the same cards. Art, frame and
icons agree to within 2 of 255 on average; the text sits on the same lines with the same breaks and differs in antialiasing only.

| | Pillow (the maker) | Java2D |
|---|---|---|
| Loading | 1.0 s, 104 MB of templates on disk, all of them opened | on demand: 0.1 to 0.6 s for the first card, 17 MB of memory for the 22 images it uses |
| One card, warm | 34 to 51 ms | 3 ms |
| Scaled to 358×500 (own Lanczos code) | | 20 ms |
| JPEG, quality 0.9, 752×1050 | | 14 to 17 ms, 160 to 215 KB |

**Built** (`app.cards.draw`): a card takes 3.5 ms once warm (the first after a start 0.4 s), its JPEG 14 to 15 ms, and cutting art of 2000 pixels to its window 25 to 28 ms, which is done once
for each art and crop: 45 ms from a change to the JPEG at most, 19 while one types. All 4,207 official texts fit; the smallest size is 20 px.

| Class | Does |
|---|---|
| `CardAssets` | the folder, its import, the scaled pictures and fonts in memory |
| `Frames` | which file is whose: clans, types, disciplines, paths, fonts |
| `CardText` | the text as words, icons, bold and italic |
| `TextLayout` | lines and the largest size that fits |
| `CardPainter` | one card; each file that is missing has a plain stand-in |
| `ArtReader`, `Pictures` | reading what users send; scaling, JPEG |
| `cards.CustomCardImages` | art and finished pictures on disk, the address of a picture |

Measured on the development Mac; headless Linux needs fontconfig and freetype installed for Java2D, which the server's install notes must say.
Draw text as glyph outlines (`GlyphVector.getOutline`, filled with antialiasing), not with `drawString`: it needs no hinting and is the same on both systems.

### The assets folder

`card-assets` in the app's data folder, or the setting `vtes.card-assets`, with an **import** in the administration (administrators only): it names the
maker's folder on the server, copies the files of the list below by name (190, 37 MB), and says what is missing and what it did not take, and why. It
never follows a link out of the folder and never writes there. Pictures drawn before an import are drawn again when they are next asked for. `.gitignore` names the folder. Without assets the app draws a plain card (a rectangle, the
JDK's own font, disciplines as `[dom]`), so everything else works on any server and tests need no graphics.

| Needed for the modern frame (the maker's "Classic" variant) | Size |
|---|---|
| `Classic Vampire/Alt*Frame.png`: 14 clans and `AltClanFrame` for any other | 10.2 MB |
| `Custom/Classic Vampire/*.png`: 22 older clans, the clan's icon drawn into the frame | 13.0 MB |
| `Classic Minion/Alt*Frame.png`: 21 (19 used; `ActionAlly` and `ActionRetainer` are not) | 13.5 MB |
| `Discipline Icons` (68), `Vampire/*Icon.png` (35), `Advanced`, `Capacity`, `Text Box Icons` | 2.0 MB |
| `Minion/`: type icons, type words, `Blood`, `Pool` (without its frames) | 0.1 MB |
| `Border/`: background, edge (its foreground is black, and would hide a coloured border) | 0.1 MB |
| `Fonts/Latin`: the 7 below | 0.7 MB |

The maker's `Old`, `FullBleed` and `Alternate` variants need the frames in `Old Vampire`, `Vampire` and `Minion` too (about 14 MB).

| Font | Used for | Says about itself |
|---|---|---|
| Matrix-Bold.ttf | name | "Copr. 1990 Emigre Graphics", no licence text. **No Czech, Polish letters: ě ů č ď ň ř ť ž ł** |
| quorum_black_bt.ttf | capacity, costs | Bitstream 1990–1999, no licence text, `fsType` 6 (embedding restricted) |
| Gill Sans Medium, Bold, Italic, Bold Italic .otf | text, group (Bold), flavour (Italic) | Adobe and Monotype, "monotypeimaging.com … license.h", all Latin letters |
| GillSans Condensed.otf | artist, copyright | as above |

All commercial, none may be passed on. The Chinese (43 MB, Microsoft and ZhongYi) and Cyrillic fonts (two under the SIL OFL, Manrope and Piazzolla; the others of
unclear origin) are not needed. A letter that the name's font lacks is drawn from Gill Sans Bold, the whole name then, not the one letter.
A free set that could be shipped would be a choice of its own (open decisions).

**What has no picture:** the disciplines Maleficia, Striga and the imbued's seven virtues; the creeds; Osebo, Akunanse and Abomination frames (Abomination has an icon);
Osebo, Akunanse, Ishtarri, Gargoyle and True Brujah icons (the last three have a frame that shows it); the card types Power and Conviction. They are drawn as a small box with the abbreviation, a clan as its name, on `AltClanFrame` or the event's frame. `AltClanFrame` has the Caitiff's icon in it: for any other clan that
place is covered with the empty column of another frame.
Names differ between the maker and the app and need a table: Assamite and Banu Haqim → `BanuHaquim`, Follower of Set and Ministry → `Ministry`, Thaumaturgy →
`BloodSorcery` (both exist, the app uses the current one), Daimoinon → `Daimonion`, Melpominee → `Melopomine`; `Cathari` and the other paths → `ACathari` and so on; "antitribu" → `<clan>Anti` frames, `A<clan>Icon`.

### Layout of the modern frame

All in pixels of the full picture, 752×1050, black background with the border image over everything; frame images at (30, 30), 692×990. A text's y is
the top of its font's ascender, so the baseline is y + ascent. Sizes are pixels per em. Resizing is Lanczos with premultiplied alpha.

Order: background, art, frame, clan icon or type icons, name, costs, capacity, disciplines, flavour, text, artist and copyright, edge, edge highlights.

| Element | Minion card (every library card) | Vampire |
|---|---|---|
| Art | (150, 100), 572×495 | (155, 110), 542×710, seen through the frame's oval |
| Text box in the frame | about (163, 655) to (695, 980) | about (155, 830) to (703, 980) |
| Name | (50, 58), Matrix Bold 52, smaller until it is at most 646 wide, then y + (52 − size)/2; white, 1 px black outline | the same |
| Clan | icon at (table below), y 366 | y 144 |
| Capacity | an imbued or an ally that has one: icon 64×64 at (645, 932), number as right | Quorum 44, white, centred on x 677, y 936 (the frame has the drop) |
| Group | | (152, 800), Gill Sans Bold 36, white, 1 px outline |
| Blood cost | drop 51×96 at (52, 858), Quorum 44, white, centred on x 78, y 896 | |
| Pool cost | gem 84×162 at (36, 818), Quorum 36, black with a 2 px white outline, centred on x 78, y 906 | |
| Advanced | | icon 30×50 at (67, 255) |
| Artist | (137, 998), Gill Sans Condensed 23, white, 1 px outline, "Illus: " before the name | the same |
| Copyright | (434, 998), the same font | the same |

What is printed beside that is switched on by itself in the look, and only then (`Look.Print`; what the set gives comes from the version, `Printed`):

| Switch | Library card | Vampire |
|---|---|---|
| Number in the set | before the artist, on the same line | the same |
| The set's symbol | in 75×75 at (630, 35); the name has 572 px beside it | in 75×75 at (620, 100) |
| Artist without "Illus:" | | |
| "NOT FOR LEGAL PLAY" | over the text box on the right, Gill Sans Bold 20 | the same |
| No group | | the group is left out |
| A clan symbol of one's own | in the place of the first clan's, or alone where one would stand | in the place of the clan's, in a frame that has no other clan's symbol |

The line that says that a card is custom, and by whom, always stands at the bottom right. A copyright line of the designer's stands above it, both smaller then.

Clan icon: x and size (on a vampire; a library card has the same but Lasombra x 39 and Tzimisce x 38):

| Clan | x | size | Clan | x | size |
|---|---|---|---|---|---|
| Banu Haqim, Brujah, Ravnos, Toreador, Tremere, Ventrue | 38 | 90×90 | Ministry | 30 | 110×56 |
| Gangrel | 35 | 95×84 | Nosferatu | 50 | 67×100 |
| Hecata | 35 | 99×88 | Salubri | 38 | 85×70 |
| Lasombra | 44 | 77×66 | Tzimisce | 43 | 77×77 |
| Malkavian | 54 | 56×110 | Daughters of Cacophony (library) | 38 | 85×47 |
| the older clans and antitribu (library) | 38 | 80×80 | Nagaraja (library) | 38 | 80×60 |

**Card types** (left column): icon 64×64 at (51, 138), its word image under it, words 70×20 at x 48 (`Modifier`, `Reaction` and `Political` are 80×20 at x 43).

| Types | Icons and words |
|---|---|
| action, combat | icon (51, 138), word y 205 |
| action modifier, reaction | the same, word at x 43 |
| two types (action/combat, action/reaction, modifier/combat, modifier/reaction, combat/reaction) | first as above; second icon (51, 228), word y 295 |
| ally, retainer, equipment | action icon (51, 138), the type's icon (51, 212), "recruit", "employ" or "equip" y 279, "action" y 299 |
| political action | action icon (51, 138), political icon (51, 212), "political" (43, 279), "action" (48, 299), "1 vote" (48, 319) |
| event | icon 64×96 at (48, 138), word y 237 |
| master | the word at (48, 205) only |

**Disciplines.** On a library card: 64×64 at x 50, the first at y 471, each next 74 lower, sorted: path, disciplines by name, Flight, burn option. When clans, path and disciplines
don't fit above the costs, all of them are made smaller. A library
card shows its requirement as the basic (square) icon. A path stands above them: Caine 60×82
at (51, 372), Cathari 80×67 (41, 384), Death and the Soul 73×81 (46, 381), Power and the Inner Voice 72×82 (46, 381); on a card with a clan too, path and disciplines move 74 down.
On a vampire they stand in a column from the bottom up at x 47: basic ones above superior ones, each group by name, the last at y 858. A superior
icon is 70×70 and takes 74 (Presence is 72×72 in the maker, a slip); a basic one is 56×56 at x 53 and takes 67; the first basic one above a superior one is 10 lower, and the lowest icon is 6 lower when it is basic. A path is at the top: Caine
78×107 at (44, 269), Cathari 90×75 (36, 281), Death and the Soul 80×88 (43, 278), Power and the Inner Voice 78×89 (43, 278). More than 9 disciplines
run into the clan icon in the maker; here the column gets smaller.

**The text.** The card text of `traits` is turned into runs: `[dom]`, `[DOM]` and `(D)` become icons, `[MERGED]` the merged icon, `[ACTION MODIFIER]` and the like the
type icon; `{…}` loses its braces. Bold: a line that begins with a superior discipline, the first line of several when it is short and has no icon in front ("+1 stealth action."), and on a crypt card what the vampire is, up to the first colon, and
the words at the end ("+1 bleed. Infernal."). Italic: a reminder of three words or more in brackets, and a card's name between slashes. A line of the text is a paragraph. A line of a library card that has only keywords ("Unique.", "Master: unique location. Hunting ground.") is bold
wherever it stands, also alone.

The writer's own marks (`CardMarkup` in `vtes-dsl`) go before that: `[B]…[b]` bold, `[I]…[i]` italic, `[N]…[n]` normal, in which nothing is bold or italic by itself. In a line of a library card with something marked bold, only that is
bold. A mark has one letter and every icon has more (but `[D]`, the same as `(D)`), so they can't be taken for each other. A mark that isn't closed holds to the end of its line; crossed marks each say what they say; both give a warning, and so
does a marker that is no icon, with the ones it may have meant. **The marks are only drawn.** `Ir.Traits.text()` is the text without them and with `(D)` for `[D]`: that is what the checks, the games, the search, the deck pages and the models
read. `Ir.Traits.written()` is the text as it stands in the script, for the picture, the form and `ScriptTraits`.

| | The maker | Built ("fitted") |
|---|---|---|
| Area, library | x 168 to 688, y 664, 350 high | the same with 9 px inside each edge |
| Area, vampire | x 157 to 696, wrapped at 544 px, y 835, 158 high | the same; the last lines keep clear of the capacity drop (x from 650, y from 915) |
| Size | starts at 44, one down until it fits; no lower limit | the largest that fits from 38 (vampires 37) down to 14, in halves; then an error "the text is too long" |
| Line step | size + ceil(size × 2/19) | the size (vampires 1.05 of it) |
| Height test | ceil(size × (lines + breaks × 4/19)) + lines | lines × step, plus 6/19 of the size between paragraphs |
| Across | left; centred only for lines marked `[C]` | library centred, its lines about equally long; crypt left, as on official cards |
| Down | from the top | centred in the area |
| Icon | superior 35/32 of the size, basic 1 × the size, up by 6/32 and 5/32 of it, 4 px left, taking the width of 3 or 4 spaces | the same sizes; it takes its own width and 0.12 em |
| Justification, hyphens | none | none |

The fitted numbers were measured on the official cards' renders (`data/images`, 358×500, scale 2.1), whose line steps were compared with those of the same cards drawn here, by length of the text: library cards agree to 0.3 px in every
class (at most 37.8), vampires to about 0.5. The maker's 44 px
start gives short texts that are far too large for a real card; both looks were compared side by side in the prototype.
Flavour text goes below the card text, Gill Sans Italic 20, step 22, centred, wrapped at 458 px; the text's area gets shorter by it. On vampires official cards of today have none.

### What is wrong in the maker

To know when porting, since the numbers above come from there:

- **Flavour text** measures `textbbox(...)[0]`, the left edge, not the width: it is never wrapped, shrunk or centred. Longer lines run out of the box.
- A blank line should open a block (`Newblock`, more space), but a list of 4 values is compared with one of 5: it never happens.
- The list of icon codes has `"THA"  "VIC"` with a comma missing, so both take four spaces, and `[D]` takes four instead of two through a chain of `if` that ends in `else`. `[THA]` has two branches; the second is dead.
- `card.variant in "Classic" in card.variant and …` works by luck. In `computeRubberband`, `variant == "Classic" or "Old" in …` is always true for minions of other variants.
- `drawMinion` draws the frame, icons and words twice (visible on the see-through parts), the choice of the font for one locale stays for the next, and Chinese is overwritten by the `else` of the Russian test.
- `border_type` is read, `border_sharp` written, so a sharp border is lost on loading; `status()` fails on the border.
- An advanced vampire is compared with `True`, but the default is the text `"False"`; a JSON file may hold either.
- The basic discipline icons are scaled down to 56×56 at the start and up again to 64×64 for a library card, which blurs them.
- Slow: all four variants' templates (over 200 images) are loaded and resized at the start; the icons in the text are opened from disk and resized again for each use, and the fonts for each size tried; `drawDisciplines` is
  2,300 lines of one branch per discipline that a table of names replaces, with sorting inside the loop; the art is resized from the original at every key pressed.

## The pages

**`/cards`** (menu: *Card designer*; `CardsView`; the cards one owns are *Collection*, `/collection`): own cards and shared ones as pictures with name and state ("Not published yet", "Version 2, changed since", "shared"), and a search
over names and designers. *New card* asks for a name and a **skeleton** (`Skeleton`): a small card of a type which works already, an action with +1 bleed, a strike, a reaction with intercept, a master that gives pool, a vampire with an ability, or an
empty one. A test compiles each and has the check pass it. *Copy an official card* copies script, traits and text under "A copy of …"; not the art. *Trash* has deleted sets too, and restores a card if its name is still free, or deletes it for good; both that and *Delete* say how many decks hold the card.

**`/cards/<uuid>`** (`CardEditView`) for its designer, seven parts: *Card* (the form), *Look and art*, *Script*, *Preview* (the picture and the tests), *Help*, *Find a card* and *Assistant*. Somebody else's shared card is shown with its script, to be copied.

**The user arranges the parts** (the platform's `TabDock`): a tab dragged onto another place moves its part, the lines between the parts resize them, the arrow on a tab minimizes its part to the edge, a double click lets it fill the page. The script and
the preview can't be minimized, and no part can be closed. The layout is the user's own, for all their cards on every computer (`CardPageLayout`, the extended attribute `cardPageLayout` of `VtesUserSetting`, so it needs no column); *Reset layout* forgets it.
It names the parts by ids that never change: a part it doesn't name shows up by itself, and a layout that can't be read or has another `VERSION` counts as none. At first there are three columns from 1280 px, two from 901 px. Up to 900 px the parts are plain
tabs, which change nothing of the kept layout.

A part that is moved or minimized is taken off the page and put back, so what the browser knows is kept there by keys: `vtes-script.js` keeps the editor's state (undo, caret, what isn't sent yet, scroll position) by the card, `<vtes-part>` (`Part`,
`vtes-part.js`) the scroll position of each part. The assistant's answer goes on running and is shown when its part is back.

What follows describes the parts.

1. **Card** (`TraitForm`). Only the fields the type has. **Look and art** (`LookPanel`): the card's set and rarity (`PlacePanel`), art with its crop, flavour, artist, sizes, alignment, frame, copyright line, border, and what else is printed. The art is dragged and zoomed under a window of the card's shape
   (`vtes-crop.js`; wheel, pinch, arrow keys). One user can store `vtes.card-art-mb` megabytes of art (200).
2. **Script** (`ScriptField`): the editor below. Under it the compiler's messages; a click goes to the place.
3. **Preview**: the picture, drawn after each change and shown about 90 ms after the last key on the owner's Mac; what doesn't fit on it is said under it. When the script can't be read the last picture stays. Below: *Test it*, *Watch a game*, *Play a game*, and notes.
4. **Find a card** (`LookupPanel`, `CardLookup`): any card one may see, by name, words of its text, type, Discipline and clan: one's own first (as they are now, also those with errors), then what others share (as published), then the official ones. A card
   opens with its picture and its whole script, coloured and only to read: *Copy* takes what is selected or all of it, *Insert its rules* puts what it does without its traits into one's own script. The rights are asked again when a card is opened. The cards
   named in the help open here too.
5. **Help** and **Assistant**, below.

**Form and script are one text.** `ScriptTraits.read` (in `vtes-dsl`) gives the name and the traits of a script, or why they can't be read and in which line: then the form is locked with that reason. `ScriptTraits.write` changes only the values that
changed, in their place: comments, order and everything outside stay. A test writes the traits of every official script back.

**Everything is saved as one types**, whatever state it is in. Each save names the draft it began from (`Own.state()`); when another window has changed the card since, nothing is overwritten (`Stale`): the page says so and asks which of the two stays.

**Publish** says what is in the way (errors, a name that is taken), or runs the check, shows what it found and asks for a label. A card the check finds fault with can be published all the same ("Publish anyway"): the test table can't bring about every situation.
*Versions* shows the scripts and labels, and brings a version back as the draft.

**Export and import** (`CardFile`): *Export* gives the designer a zip of the card as it is now, `card.vtes`, `look.json`, `art.jpg` and `clan.png`. *Import* (below) makes a new card of it, not published yet, with a number of this server; its set is not in the file. The file is
an upload like any other: its size and that of each entry are bounded, the art goes through `ArtReader`, the script loses its `ruling` and `native` lines and is compiled as everything a user writes.

**The editor component** (`ScriptField`, `vtes-script.js`) is CodeMirror 6 (MIT; its packages are declared with `@NpmPackage` and bundled by Vaadin, nothing is loaded from elsewhere): colours, line numbers, marks and messages at the errors, brackets, undo, and hints.
The server sends the vocabulary once; the compiler's messages come from the server as before.

**Hints** come from `ScriptHelp.at`: what fits at the caret (the values a parameter takes, after `==` those of the property, moments after `when` and `on`, properties after a dot, tags, parameters without a value by their names) and, over the line, the word whose
brackets one is in with its parameters, the present one marked, those that can be left out with a question mark. In the card's text `[` offers the markers of the icons. Escape closes them. They go over a plain servlet, `POST /script-hint?at=<offset>` with the
script as the body (`ScriptHintServlet`, `ScriptHints`; only with a login, up to 60,000 characters), so that they never wait for the page's other requests. One request runs at a time, 40 ms after the last key at the earliest, and an answer for a text or a place
that has changed since is thrown away. In a script of 20,000 characters `ScriptHelp.at` takes about 0.3 ms, the whole way on one machine 4 ms (median).

**Help** (`ScriptHelp`, `HelpPanel`) knows the parts and statements of the language and what `Catalog` has: primitives, properties, timings, tags and named values, each with its sentence.

- What is **asked in plain words** ("burn pool") finds words by their names, then by their sentences; what looks like a **card's text** ("bleed with +1 bleed") finds first the official cards that say so, those with the same words in a row before
  the others, the shortest texts first.
- The **word at the caret** is explained, with the official cards that use it, the simplest first.
- A word is **inserted** at the caret as it is called; an official card opens in *Find a card*, from where its rules can be inserted without its traits. While the caret was never placed, both go before the card's last brace.
- The lists say how many there are and leave nothing out: twenty at first, more as one scrolls (`LongList`, `<vtes-more>`), or with *Show more* from the keyboard.

`/card-guide` (`CardGuideView`, the text in `help/card-guide.md`) is **"How cards are written"**: the language for designers, from the action with +1 bleed over modes, reactions, combat, masters, permanents and votes to vampires, each with a whole card
that *Make a card of it* turns into one's own. `ScriptHelpTest` compiles every example and has the test table use it.

The guide is one page and is read by the model that writes scripts too, so it stays short. The **manual** goes on from there (`manual/`, on the web; `dsl.md` → The manual): the guide's end and the *Help* part
link to it, at the address `vtes.manual` (`cards.Manual`; empty: no links).

Not built: empty modes written from `[dom]` lines.

**Pictures.** Built: `CardImageServlet` gives `card-image/<id>.jpg` for ids from 1,000,000 from `CustomCardImages`: the last published version, for the owner or when shared, else 404 (the table then draws the card's name, as for any missing image).
Official images are cached for a day. A custom one has a key, a hash of its script, look, art, the assets and the way of drawing: `CustomCardImages.url` gives the address with it (`?v=<key>`), which a browser keeps; under the plain address it is sent with
that `ETag` and `no-cache`. A draft's picture is at `card-image/draft/<uuid>.jpg` and its whole art at `card-image/art/<uuid>.jpg`, for its owner only; the drafts drawn last are kept in memory. Files in the data folder: `custom-cards/<number>/card-<key>.jpg`, drawn at 752×1050 when first asked for (the table scales), and `art-<hash>.jpg`; what
no draft and no version needs is deleted. A clan symbol of the designer's is `clan-<hash>.png` beside them; the symbols of the sets are `custom-cards/symbols/<hash>.png`, kept as long as a set or a published version has them, and are served at
`card-image/symbol/<set>.png` to those who may see the set.

The buttons over the script and over the form's card text (`TextTools`: bold, italic, neither, *Icons*) and Ctrl or Cmd with B and I put the marks and the icons into the card's text, and only there (`vtes-marks.js`, the same rules for both).

**What an editor can ask** (`ScriptHelp`, on `com.github.enerccio.vtes.dsl.assist`): `signature(word)` gives a word's parameters with the type in plain words, whether they are optional, what is written about them, and the words they take
(`Signature`); `at(script, offset)` gives what is at a place of a script (`ScriptPlace`): the call and the parameter the caret is in, what fits there, which parameters have no value yet, and which part of the text a proposal takes the place
of. It reads words and brackets only and never compiles, so a script half written will do; a place takes well under a millisecond.

## Sets

A designer puts cards into sets of their own (`CustomSet`, `CustomSetService`). A card is in one set at most, with a rarity (common, uncommon, rare, vampire, or none).

- **The order is the user's, the numbers are counted.** A card's number is its place among the set's cards that are not in the trash, the total is how many they are; neither can be typed as a value. `Place` has both. The number is printed as the set's format
  says, with `{position}` and `{total}` (`{position}/{total}` when it has none).
- **A published version keeps what it was published with** (`Printed`: the number as it was printed, and the symbol), as far as its look shows it. When the set is changed or put in another order, published pictures stay; the card then says "printed differently in its
  set now" (`Own.renumbered`), and publishing it again makes a new version with the new number. Decks don't call that a changed card: `CustomCards.since` compares the scripts.
- **Sharing**: a shared set is seen by every user, with those of its cards that they may see. That it has others is not said; a set with none for the viewer is not listed.
- **Deleting** a set leaves its cards, in no set. From the trash it comes back with them; deleted for good it is gone, the cards stay (`CleanupReference` WEAK).

**`/cards`** lists one's sets and those of others above the cards, filters one's cards by set, and puts many cards into a set at once. **`/card-sets/<uuid>`** (`CardSetView`) is a set: its name, abbreviation, format and symbol (an upload as the art, through
`ArtReader.symbol`, which keeps the transparency and at most 270 px), and its cards in a table. A card is moved by dragging its row, by typing its number, with the arrows of the row, or with Alt and the arrow keys. The keys C, U, R, V and N give the row the
keyboard is in its rarity, so a set is gone through with those and the arrow down; with several rows selected all of that is for them. *Print number and symbol on all cards* switches both on in every look.

***Publish all*** (`SetPublisher`) looks at every card first and says how many are ready, how many only have an old number or symbol on their picture, and what is in the way of each of the others; the user then chooses. The cards are not tried at the test table for that. Such
work goes on in the background (`CardWorks`; it shows in the corner of every page and can be stopped), one at a time for a page, and what came of it is there when the user returns to the page.

*Export* of a set (`SetFile`) is a zip with `set.json` (name, abbreviation, format, the cards in their order with rarity), `symbol.png` and a folder for each card with what the file of a single card has.

## Import

**`/card-import`** (`CardImportView`, `CardImport`) takes a zip with a card, a set, or the files of the card maker; `ImportFile` finds out which. It shows what is in it before anything is made, each card with a tick: whether its script has errors, what still has to be
done, a name that another card has, a missing picture, whether it was imported before. Then the cards are made in the background, one after another; one that fails doesn't stop the others. **Nothing is published.** Each file of the maker's becomes a set named after the file.

**A second import finds the cards again** by the id they had (`custom_cards.source`: the maker's `uuid`, or the card's uuid where it was exported). A card that is as the file has it is left alone; one that is another in the file now is updated; one whose draft was
changed in the app since is only overwritten when the user ticks it. An update never changes the order of the set, the rarity or the published versions, and leaves a card in the set the user has put it into. A card in the trash is left out.

**The maker's zip** has its JSON files (each a dictionary of cards), beside each the folder `<name> Arts`, and optionally `scripts/<uuid>.vtes`, `scripts-partial/<uuid>.vtes` (scripts that don't do everything yet) and `unfinished/<uuid>.txt` (what is
still to be done). `tools/pack_card_maker.py <the maker's folder> <zip> --scripts <folder>` makes it on the designer's computer; it converts pictures the app can't read (WebP) or that are too large. A card without a script gets one with its `traits` alone,
and, as one with a partial script, a note that it is not finished (`unfinished`): it can't be published until the user says on its page that it is.

| Of the maker's card (`MakerCard`) | Becomes |
|---|---|
| Name, type, costs, capacity, group, advanced, Disciplines | the traits, unless there is a script, which then counts; where both differ the preview says so. Only the group is taken from the maker when the script has `ANY`. A group like `4,6` becomes `ANY` |
| Clan | the name the language knows: Banu Haquim is Banu Haqim, Follower of Set is Ministry |
| Text | its lines and marks. `[B]`, `[I]` stay and are closed at the end of the line; `[C]` is left out, as a library card's text is in the middle anyway (a vampire's gets that alignment); `[aCt]`, `[mOd]` and the like are the markers of the types, clan icons the clan's name |
| Text beside a script | when both say the same, the maker's with its marks; else the script's, with the marks carried over to the words both have |
| Several Disciplines | any of them. The maker doesn't say whether all are needed |
| Picture, its part, flavour, artist, copyright, border colour, clan symbol | the look; a black border is none |
| `set_info`, `set_info_format`, `set_image`, `legalmark`, `illust_prefix_ignore` | the switches of the look; the format and the first card's symbol are the set's |
| `set_number` | the order |

A card that is in two files goes with the larger file. What the user uploads is trusted as little as any script: the end of the zip is read before its list of files (6,000 at most, 1,500 cards), each entry has a limit (a script 200 KB, a JSON file 10 MB, a picture 10 MB, all texts
together 60 MB) however large it says to be, pictures are read one at a time, and nothing is unpacked to the disk, so a name in the zip can't lead out of it. The file itself may have `vtes.card-import-mb` MB (300) and is deleted once it is open. A proxy before the app
has to let requests of that size through (`deploy.md`).

## Trying a card

Four steps, each quicker than the next one:

1. **It compiles** (at once): the compiler, `ScriptChecks`, `CustomChecks`. `ScriptChecks` compares the script with the text (modes and markers, tags for keywords, "Do not replace until", a limit for "During"), which is as useful for a new card as for an official one.
2. **It does something** (a second or two, 20 at most): *Test it*, `CardCheck` in `vtes-bots`. `TableSetup` in the engine lays a table by hand (`Scenario`, the engine's test class, uses it too): four players, a minion of the user's that fits the card's disciplines, clan and
   title, and something of most things to aim at. The card is looked for in every situation the check knows: the phases, one's own action and somebody else's, a combat, a referendum. A card with an ability that is used as a cost is paid is tried with cards of each kind that cost pool and blood in the hand
   (stand-ins that do next to nothing), and a card in play whose abilities were not all seen is tried once more in the prey's control, for what the others may do with it (stealing).
   A minion that bore the card by an action is unlocked again, so that it can act, block and fight with it; and while a minion of the user's is the card itself (an ally) and not everything of it was seen, another minion acts, blocks and fights beside it. Each use offered is carried out in a copy of the game, and compared with a copy in
   which it was not used (`TableFacts`: pool, blood, places, stealth, bleed …): "Prey: pool 20 → 18". What is paid for it, printed or in the text, is no effect. What a card does as long as it is in play is found by comparing the table with and without it. The result says what was not seen, and why the card was not offered:
   "nobody at the test table can play it: it needs a prince".
3. **A game** (`CardTries`): four seats, one with the bundled precon that fits the card best, 6 of its library cards (4 of its crypt) replaced by this one, and a deal with the card in the opening hand or the uncontrolled region, found by trying seeds. *Watch a game* opens
   `/replay?card=<uuid>` at the step where the card is used first, in the first of 8 bot games in which it is; when it never is, the page says so. *Play a game* opens `/play?card=<uuid>` with such a deal. That game is not saved. Both use the draft, with its picture on the table.
4. **What it is worth** (minutes): the deck tests take a deck that holds the card, against the version without it. Nothing new.

A game that a custom card stops (`GameStopped`) ends there, with the card and the reason as its result, watched or played; parts of a card that were left out (`Game.skipped()`, ENGINE-CONV-044) are named under the result.

**The check over all official cards** (`CardCheckTest`; every eighth by default, all with `-Dcheck.all=true`, the report with `-Dcheck.out=<file>`) is its own test. Of the 2385
library cards 2166 (91 %) are offered and carried out, and of 1682 (71 %) every part is seen at work; of the 1802 vampires 1588 (88 %) do something and of 1484 (82 %) everything is seen; 10 of the 20 imbued do something. No game stops. It takes three to five minutes.

| Type | Cards | Offered | Every part seen |
|---|---|---|---|
| Action | 469 | 428 | 316 |
| Action modifier | 270 | 225 | 186 |
| Ally | 125 | 124 | 91 |
| Combat | 379 | 329 | 281 |
| Equipment | 165 | 165 | 127 |
| Event | 40 | 39 | 31 |
| Master | 534 | 488 | 343 |
| Political action | 176 | 170 | 159 |
| Reaction | 156 | 130 | 96 |
| Retainer | 54 | 54 | 51 |
| Conviction, Power | 17 | 14 | 1 |

What is not offered waits for something rare (a vampire who would burn, a second copy, a werewolf to aim at) or for a requirement the table does not fulfil, and the check says which. So a fault it finds is a hint and no verdict, and does not forbid publishing.

A user can write **examples** later: a few lines in the scenario language kept with the card and run at publishing. Not in the first version.

## A model that writes the script

The *Assistant* tab of a card's page (`WriterPanel`, package `assistant`): the designer writes in game words what the card should do, or presses *Write it from the text* or *Repair it*. The model's steps are shown as they are made. Then comes
what it wrote: a few sentences, what is **not** done as asked, the compiler's warnings, what the test table saw, and the difference to the script as it is now (`ScriptDiff`). *Use it* puts it into the editor, where it is saved like
anything typed; *Put the old one back* undoes that. Nothing is changed without that click, and nothing is published by a model.

`CardWriter` holds the work under way, `CardWriterTools` what the model can do. It has five tools, and none that writes:

| Tool | Gives |
|---|---|
| `find_cards(text, word, type)` | Official cards whose texts are like this text (the rarer the shared words, the nearer: `ScriptHelp.like`), or that use a word of the language, the nearest three with their rules |
| `read_cards(names)` | The scripts of official cards |
| `find_words(queries)` | Primitives, properties, timings and tags with their sentences, by name or in plain words (`ScriptHelp.near`) |
| `try_script(script)` | The compiler's messages, and when it compiles what the test table made of it (step 2 of *Trying a card*) |
| `hand_over(script, summary, missing)` | Ends the work. A script that doesn't compile is refused; one that the test table finds fault with is given back once, with what it found, if the model has not seen that yet |

- **`missing`** is what the language can't express or the model left out, in words for the designer. The prompt asks for it rather than for an invented word; an invented word doesn't compile. It is only as good as the model's own reading (below).
- **The prompt** has a fixed part, the same bytes at each request so that it can be cached, of about 23 KB (6,500 tokens): `help/card-writer-prompt.md`, the card guide without what is said of the pages, the parts and statements of the language and its most used words. The
  card, the script, the compiler's messages, the last four requests and the new one are the message. A local model needs a context of about 32,000 tokens for it and the results of its tools.
- **What was written is data.** Every line of the card and of its script has "| " before it. A script gets the card's own number and name, and loses `ruling` and `native` lines, whatever the model writes.
- **Limits** for a request: 4,000 characters, 24 calls, 10 minutes, a script of 20,000 characters, 60 seconds at the test table (20 for one test). One request at a time for a user. It goes on when the page is left (`Runs`), with Stop on every page.
- **Kept in memory only:** the last four requests of a card with their results; a restart forgets them.
- **Who writes:** as for the deck assistant, an AI of the platform, or Claude for administrators (`ClaudeAccess`); the choice is the same component (`AnswererPicker`).

**Measured** (`CardWriterRunTest`, by hand) with Sonnet 5.6 at medium effort: 17 official cards of the different types, picked at random, each with its text only; the card itself was left out of the searches and had another name. A request took 8 to 40 seconds. All 17 scripts compile, which `hand_over` sees to.
Whether they do what the text says was judged by reading them beside the official scripts, by running the engine's tests with them in place of the official ones, and by a few scenarios of their own.

| Result | Cards |
|---|---|
| Does what the text says (13) | Celestial Harmony, Stygian Shroud, Voice of Madness, Aura Reading, War of Ages, Renegade Garou, Abombwe, Mitru, FBI Special Affairs Division, Reckless Agitation, Spectral Servitor, Mina Grotius; Dagger but for what becomes of it after a blocked equip action |
| In part, and it said so (2) | Blood Trade (boons are burned as they come into play instead of being forbidden), Rant! (each anarch is asked once as it is played, not during the referendum) |
| Wrong, and it did not say so (2) | Melange (its +1 bleed can never be used), Inside Dirt (the Edge was not burned: the script was right by the language's description, and the engine did not pay such a cost of an action card; it does) |

Read these numbers as the best case. The language was made for these very cards, so there is a word for nearly everything they do, and the catalog's sentences name some of them; a card with a new idea has neither. The prompt and the tools were changed after the first ten cards, from what was seen there; the test table's
message about abilities never offered and the prompt's line about cards on somebody else's minion came after all of them, so no number shows what they are worth. No local model was measured.

Two tries on the page with Claude: an idea ("a vampire in torpor comes back with as much blood as another one burns, up to 3") gave a card that does it, with what it had read into the request; a script with two typing errors and an ability that could never be used was repaired in all three, and it named the ability as not seen at work.

Not built: a conversation (each request stands alone, with the last ones as its memory); examples in the scenario language written by the model; requests kept over a restart.

## Steps

Each is one session, ends with a green build and is useful alone. Tests are against the real behaviour, as `DeckServiceTest` does it.

| # | Step | Done when |
|---|---|---|
| 1 (built) | **Registry over the registry.** `CardRegistry.with`, `CardNames` over a base, the four static caches by id and version | An engine test plays two games at the same time with two scripts of one custom id (a vampire that merges, a placeholder, a gain window), each by its own script; the engine and bots suites pass; `with` for 100 cards takes under 1 ms |
| 2 (built) | **Limits.** `CustomChecks`; a diagnostic for too large numbers; `Eval` arithmetic, division by zero, `draw`; the work limit, measured by the fuzzer; a custom card's failing statement | Every script of the table under Trust gives a diagnostic or ends its game within 2 s with the card named; the official scripts compile and every engine test passes unchanged; the fuzzer's numbers are in this document |
| 3 (built) | **Cards in the database.** V10, entities, `CustomCardService` (create, draft, publish, share, trash, remove, copy), ids, names, `CustomCards` with its three registries | Service tests with two users: rights, versions, a number never given twice, the trash and a real purge, refused names |
| 4 (built) | **Drawing.** The assets folder and its import, the name tables, `CardPainter` with the plain fallback, `CustomCardImages`, the servlet | Tests of line breaking and fitting with a font of the JDK, no graphics needed; the plain card in a test; by hand: one card of each type and clan beside its official image; under 50 ms from change to JPEG |
| 5 (built) | **The pages.** `/cards`, the card's page with form, script in a text area, errors, art and crop, live picture, publishing | A library card and a vampire are made from nothing in the running app, and a card copied from an official one; form and script stay in step (tests of the traits block's rewriting on all official scripts: written back unchanged, they compile to the same program) |
| 6 (built) | **Trying.** `TableSetup`, the check, *Try in a game* | The check run over all official cards as a test of itself: the share offered and carried out is written down and explained; a card that does nothing is told so |
| 7 (built) | **In decks and games.** Every caller of `library.registry()`, search, import and export, saved games with scripts, deck and trial fingerprints, notes in the deck's page, sharing rules | A deck with a custom vampire and a custom action is built, analysed, tested, played by a person and by bots, saved, the card changed, and the save replays as it was; the same deck seen by a second user |
| 8 (built) | **Help and editor.** Vocabulary and examples, the designers' page of the language, CodeMirror | Someone who knows the game and not the language makes a "+1 bleed action" from the help alone |
| 9 (built) | **A model's draft.** `CardWriter` with its tools, the *Assistant* tab | Official cards taken out of the examples are written from their texts, and what came of each is written down, failures too; an idea and a broken script are tried on the page |
| 10 (built) | **Sets and the import.** V13, `CustomSet`, what else is printed, `/card-sets`, `/card-import`, the packing script | Order, numbers and versions, two users, a set exported and imported, the maker's files with doubles, updates and bad zips (`CustomSetServiceTest`, `CardImportTest`); 245 cards of the maker imported in the running app |

The proof of step 7 is `CustomDecksTest`.

## Open decisions

| Question | Suggested |
|---|---|
| May every user write cards that run on the server, or only those an administrator allows? | Every user, once step 2 is done: users are people the administrator has let in. A permission of the platform can be added if a server is ever open to strangers |
| Does a deck follow a card's new version by itself? | Yes: cards are changed because one plays them. The deck says what changed. The other way (each deck names a version) makes every correction a round of edits |
| Which frames? | The modern one. Full-art, `Alternate` and the old vampire frame later as choices of the look: other numbers, no other code |
| The maker's text size or the fitted one? | Fitted, with a size and alignment one can set by hand. The maker's look remains reachable by that |
| What stands on the copyright line? | "Custom card, not official" with the designer's name, always. A line of one's own can stand above it; the maker's cards bring theirs along ("© Paradox Interactive"), which is questionable for a home-made card. Its Dark Pack mark can be offered as a switch, after its terms are read |
| Ship free fonts so that cards look good without the import? | Later. Fonts under the OFL near to these exist; the choice is a matter of taste and the licences go into the WAR with them |
| Print sheets (3×3 with bleed), as the maker makes them? | Later: the pictures are 752×1050, which is a card at 300 dpi with its black border; a bleed has to be added |
| Custom cards in the shared game folder | Accept: one line when the game begins. Saves of one user only is a question for the games, not for the cards |
