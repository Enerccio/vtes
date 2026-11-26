# VTES Simulator

A deck simulator and play-against-bots engine for **Vampire: The Eternal Struggle** (V5 rules).
Status: the card model (`vtes-cards`) and the card scripting language (`vtes-dsl`, scripts in `vtes-scripts`: every card of the two precons and of
Milestones 2 and 3; the engine runs all of them) are built; the
engine kernel (`vtes-engine`) runs the base turn, actions and blocks with sequencing, reactions and target changes, action,
equipment and master cards from scripts, abilities of cards in play, political actions and referendums, combat with range, strikes, prevention and presses, delayed triggers and lasting effects around a block, wakes and locked reactions, the torpor actions with diablerie and the blood hunt, and ousting, with scenario tests; scripted bots (`vtes-bots`: `RuleBot` by rules of thumb, `SearchBot` by shallow search over sampled copies) play full precon games; the app (`vtes-app`, on marginalia-platform) has a home page with an administration (downloading the scripted cards' images) and `/play`, which replays a bot game step by step on a canvas table with the card images. Planned as a Java 25 web app (Vaadin + Spring XML + Hibernate/SQLite,
built on `marginalia-platform` from ../marginalia) with a plain-Java engine, an ANTLR card DSL, and layered bots; see the design notes.
The language is documented in `docs/dsl.md`.

Design notes: @docs/design.md

## Source material (in repo root)
- `Vampire The Eternal Struggle Fifth Edition rulebook ENG.pdf` is the authoritative rules source.
  The layout has two columns. Extract the text without `-layout` so the columns read in order:
  `pdftotext "Vampire The Eternal Struggle Fifth Edition rulebook ENG.pdf" <scratch>/rules.txt`
  Key places: Sequencing/impulse (p. 8, also in the glossary), detailed course of an action
  (states A/B/C, p. 26), Politics/Referendum (pp. 27–28), Combat (p. 28+).
- VEKN card CSVs: the **import source** for card scripts, not read by the compiler or the engine. A script holds the
  card's data in `traits` (with its exact text) and its behaviour; `ImportCards` writes new skeletons and refreshes traits,
  and a test reports drift between scripts and CSV. All fields are quoted, and `Card Text` contains embedded newlines, so use a real CSV parser.
  - `vtescrypt.csv`: crypt cards. Columns: Id, Name, Aka, Type, Clan, Path, Adv, Group, Capacity,
    Disciplines, Card Text, Set, Title, Banned, Artist. In Disciplines, lowercase is inferior and UPPERCASE is superior.
  - `vteslib.csv`: library cards. Columns: Id, Name, Aka, Type, Clan, Path, Discipline, Pool Cost,
    Blood Cost, Conviction Cost, Burn Option, Card Text, Flavor Text, Set, Banned, Artist, Capacity.
  - `Card Text` in 205 cards contains `{…}` brace segments (e.g. Major Boon). These appear to mark errata/updated wording
    relative to the printed card. The parser must keep the text and handle the braces as markup, not drop them.
  - `vteslibmeta.csv`: extra play requirements per library card (Id, Name, Requirement).
  - `vtessets.csv`: sets (Id, Abbrev, Release Date, Full Name, Company).
- `data/rulings/`: the official VTES rulings database (github.com/vtes-biased/vtes-rulings, MIT, the
  source KRCG uses). Pinned commit is in `SOURCE_COMMIT`. Refresh with `scripts/fetch_rulings.sh [sha]`.
  - `rulings.yaml`: key `<card_id>|<name>` (VEKN CSV ids) or `G#####|<group>` → list of ruling strings.
    Inline markup: `{id|name}` card references, `[pot]`/`[POT]` disciplines, `[ACTION]` card types,
    and each ruling ends with reference tags like `[LSJ 19980302-2]`. The format spec is in the file header comments.
  - A few ruling entries (4 at commit 85ac7e0) are not strings but maps `{text: <ruling>, overrides: {<card key>: <card-specific
    wording>}}`: a group ruling with per-card wording. The parser must handle both forms.
  - `groups.yaml`: group id → {card key: discipline/qualifier}. Group rulings apply to every member card.
  - `references.yaml`: reference tag → source URL. RBK = rulebook, RTR = rules team, and the other prefixes are Rules Directors.
  - At commit 85ac7e0: 1136 cards and 158 groups with rulings, 2299 rulings, 1557 references, all ids present in the CSVs.
- `data/krcg/vtes.json`: KRCG card data (static.krcg.org), 4212 cards, the same ids as the CSVs. Adds image
  URLs, per-set prints, translations (`i18n`) and the rulings KRCG attaches to each card.
- `data/images/<card_id>.jpg`: the default card image for every card, from KRCG (about 320 MB). Fetch or resume
  with `scripts/fetch_images.sh [parallelism]`. Per-printing scans are not downloaded; their URLs are in
  `vtes.json` → `prints[].url`. Decision: only the generated default images are used. Per-set scans and
  legacy-frame images aren't needed. The card art is copyrighted: local use only, never commit or redistribute it
  (`data/images/` is in `.gitignore`).
  The default images are **generated renders with current text**, not scans: Black Chantry's renders, with
  fan-generated images (credited by VDB to "Sydnelson") for older cards. Example: Chainsaw was only printed
  in 1994, yet its image uses the modern frame with the current text. smeea's VDB uses the same KRCG URLs and re-fetches them
  with ETags, which implies they are updated after errata. Per-set images (`prints[].url`) are real scans and
  can show pre-errata text (the Final Nights Aabbt Kindred says "are not unique and do not contest", where the current text is
  "Non-unique"). Even so, **images are for display only, and the engine never reads rules from them.** The engine reads only the
  card scripts; the CSVs are their import source (below). To refresh images after errata, re-download them (ETag-based like VDB, or delete and re-run).

- `data/decks/`: deck lists. The precons use `count<TAB>id<TAB>name`, and the user's decks are VDB text exports; the
  engine's `Deck.parse(name, lines, registry)` reads both (VDB names resolved against the card scripts). `scripts/deck_coverage.py [--baseline ...] [deck ...]`
  parses both formats, resolves names against the CSVs (handles "Name, The" articles and the clan:group suffix), and reports new cards vs the baseline, rulings,
  and the design-doc hard cases each deck triggers. Needs PyYAML.

## Build
Maven reactor at the root (`vtes-parent`): `vtes-cards`, `vtes-dsl`, `vtes-scripts`, `vtes-engine`, `vtes-bots`, `vtes-app`. JDK 25+ (the default `java` here may be older, so set it):
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25+)
mvn install                                   # everything, with tests
mvn test -pl vtes-dsl -am                     # the language
mvn test -pl vtes-scripts -am                 # the card scripts; CardScriptsTest compiles every one
mvn test -pl vtes-engine -am                  # the kernel: scenarios (BaseRulesTest, CardScenariosTest, AbilitiesTest, PoliticsTest, CombatTest, TriggersTest, WakeTest, TorporTest, RulingsTest, NastyInteractionsTest, ReplacementTest, NewDecksTest, KernelPiecesTest), full games, and RulingCoverageTest (every Milestone 1 ruling annotated in rulings-coverage.yaml)
mvn test -pl vtes-bots -am                     # the bots: BotGamesTest plays full precon games (RuleBots, and SearchBot against RuleBot)
mvn test -pl vtes-dsl -am -Dtest=CompilerErrorsTest -Dsurefire.failIfNoSpecifiedTests=false
cd vtes-app && mvn jetty:run                  # the app on http://localhost:8080 (after mvn install); data in ~/.vtes,
                                              # -Dmarginalia.data=target/dev-data for a throwaway one; the decks and
                                              # images of data/ (-Ddecks.dir=..., -Dimages.dir=... for others)
```
The app needs `marginalia-platform` (1.9.1) in the local Maven repository (`mvn install` in `../marginalia`). The WAR runs in
any servlet container (Tomcat too): the deck lists of `data/decks` are bundled in it, named in `decks/index.txt`, and
`-Dvtes.decks=<folder>` reads a folder instead (`jetty:run` sets it to `data/decks`). Resources are read by index files
the build writes (`cards/index.txt` in vtes-scripts, `decks/index.txt`), never by scanning the classpath. Vaadin's
generated frontend files in `vtes-app/` are not committed (`.gitignore`).
Import cards (from the repository root): `mvn -q -pl vtes-scripts exec:java -Dexec.args="<ids or precon deck files>"`
(add `--update` to refresh the traits of existing scripts after a CSV refresh).
Tests read the CSVs and `data/rulings` from the repository root (system property `vtes.root`, set by the parent POM) from
`maven.multiModuleProjectDirectory`). The empty `.mvn/maven.config` marks the root for that, so a module built on its own
(`-f vtes-cards/pom.xml`, the IDE) still finds the data; don't delete it.
Card scripts are one file per card in `vtes-scripts/src/main/resources/cards/`: `library/<id>-<slug>.vtes` or `crypt/<id>-<slug>.vtes`; deck
membership lives only in `data/decks/`. A card script that is misplaced, does not compile, disagrees with its own `text` (modes, keyword tags, delayed
replacement, no rules for a card with rules), cites a ruling that is not the card's, or drifts from the CSV fails the build.

## Working rules
- Ground every rules claim in the rulebook text and cite the page. Don't answer rules questions from memory.
- When the rules leave something undefined and the engine has to pick, record it as a named
  **engine convention** (`ENGINE-CONV-NNN`) in `docs/design.md`. Never mix a convention into the
  official rules silently.
- Cards are added during development. The kernel has to tolerate unimplemented cards and
  unresolved interactions through the ruling escape hatch (see design notes), not by guessing.
- When a card needs something the language lacks, add a primitive, property or timing to `catalog/Catalog.java` (with
  its doc) rather than a `native` card, and describe it in `docs/dsl.md`.

## Other
- When creating new files, add them to git (`git add`), except generated or downloaded assets. Commit or push only when
  the user asks.
- **Who verified (and who wrote):** `verification.md` is mainly a log of verifications (see `docs/design.md` → Who wrote
  and who verified the code). A commit that is not in it is simply unverified. Verify only when the user asks: review every
  commit after the "Verified up to" line (the whole code while it says "nothing yet"), reading the code around each diff,
  not only the diff; fix what you find, add a row to Verifications (date, `<your model id>` as the environment reports it,
  e.g. `claude-sonnet-5-5`, your reasoning level as the environment reports it (`CLAUDE_EFFORT`, e.g. `medium`; say so if it is
  not reported), the commits checked, notes: what you read, whether you ran the tests, what you fixed) and
  move "Verified up to" to the newest of them. The commits you make during the verification (fixes, docs, stamps, and work
  the user asks for meanwhile that you reviewed) are verified with it: list them in its row and move "Verified up to" to the
  newest of them yourself, without being asked. Never mark a commit as verified without really reviewing it. Never rebase or
  squash verified history. The verifier of choice is `claude-opus-5-5` at `medium` reasoning (named in `verification.md`).
  "Written by" is secondary, and only for commits written by another model (the verifier's own commits get no row); for
  those, follow it every time: **always write one commit behind.** A commit
  cannot contain its own hash, so the row of a commit you made goes into your **next commit**, together with that commit's
  own change, never into a commit made only to hold the row (that one would need a row of its own, for ever). So before each
  commit, add rows (hash, your model id) to "Written by" in `verification.md` for every commit of yours since the last row
  (`git log` shows them), and commit that file with the rest. The row of the commit you are making now waits for the next
  one. Only commits you made yourself; skip a commit that only touched `verification.md`. Do not put the model id into
  commit messages.
