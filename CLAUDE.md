# VTES Simulator

A deck simulator and play-against-bots engine for **Vampire: The Eternal Struggle** (V5 rules).
Status: the card model (`vtes-cards`) and the card scripting language (`vtes-dsl`, scripts in `vtes-scripts`: every card of the two precons and of
Milestones 2 to 11, the Jyhad and VTES sets but for three cards: the ante cards and Monocle of Clarity, Dark Sovereigns but for Madness of the Bard and Playing for Keeps, Ancient Hearts, Sabbat, Sabbat War with its four precons, Final Nights, Bloodlines, Camarilla Edition but for Monocle of Clarity, Anarchs, Black Hand, Gehenna, Tenth Anniversary, Kindred Most Wanted, Legacies of Blood, Nights of Reckoning with its imbued, Third Edition, Sword of Caine, Lords of the Night, Twilight Rebellion, Keepers of Tradition, Ebony Kingdom, Heirs to the Blood, Danse Macabre, The Unaligned, Anarch Unbound, Anthology, Lost Kindred, Sabbat Preconstructed with its four precons, and Fifth Edition, Fifth Edition: Anarch and New Blood with their precons, Fall of London, New Blood II, Fifth Edition (Companion), Thirtieth Anniversary, New Blood III and Sabbat V5 with their precons, and the promos; the engine runs all of them) are built; the
engine kernel (`vtes-engine`) runs the base turn, actions and blocks with sequencing, reactions and target changes, action,
equipment and master cards from scripts, abilities of cards in play, political actions and referendums, combat with range, strikes, prevention and presses, delayed triggers and lasting effects around a block, wakes and locked reactions, the torpor actions with diablerie and the blood hunt, retainers, temporary control, merged advanced vampires, Sabbat Paths, and ousting with the "being ousted" window (Life Boon), with scenario tests; scripted bots (`vtes-bots`: `RuleBot` by rules of thumb, `SearchBot` by shallow search over sampled copies, a turn ahead or to the end of the current action; `LlmAgent`: a language model through `claude -p`, or in the app through an AI of the platform (a local server), `docs/llm-player-prompt.md`) play full precon games, measured against each other by a tournament harness; the app (`vtes-app`, on llm-vaadin-commons) has a home page with an administration (updating a Docker server, downloading the scripted cards' images), `/replay`, which replays a bot game (or a saved one) step by step on a canvas table with the card images, and `/play`, a game against bots with one seat played by the person at that table (options written on the cards, only mandatory decisions stop the game, games saved to be replayed or carried on; with no person's seat the game is automatic, the bots or Claude playing while you watch), `/tables` (`/tables/new`, `/tables/<uuid>`, `/tables/join/<token>`), one game of several people held on the server, with a link to sit down, clocks and rests that don't tell who holds a card (`docs/shared-table.md`), `/computer-players`, named players for its seats: a bot or a model with a memory of its own that it writes after its games, `/decks`, the users' own decks with versions beside the bundled ones (import, export, sharing, a viewer, an editor with a card search, its numbers, tests against a field of decks played by the bots, the numbers of the saved games it sat in, links that show it without a login at `/linked/<token>`, and suggestions from the decks that won tournaments, an archive an administrator downloads, and an assistant: a model that answers questions about the deck with tools, proposes changes a person applies, and writes full reviews), `/collection`, the cards the user owns, `/cards`, the card designer (the users' own cards: form, script, picture, help, a lookup of any card and a model that drafts or repairs the script, in parts that each user arranges, tested at a test table, watched and played as drafts, then used in decks and games like the others; `/card-sets/<uuid>`: sets of them, with an order, rarities and printed numbers; `/card-import`: cards and sets from a zip, also the files of the user's card maker), `/card-guide`, how cards are written, `/products` ("Draft"; `/products/<uuid>`, `/products/official:<set>`), cubes and boosters for a draft: the users' own (cards, slots, checks, sample boosters from a seed, private or shared, import and export, and *Test it*: bots draft and play them many times over, with a report at `/product-tests/<uuid>`) and those of the official sets, `/tournaments`, rounds and a final for 5 to 20 players by the VEKN's rules, played by bots in the background, one seat perhaps by the person, or with other users, who come by a link (`/tournaments/join/<token>`) and play at tables held for them, `/drafts` (`/drafts/new`, `/drafts/<uuid>`), a draft with computer players and other users, who come by a link (`/drafts/join/<token>`): the packs, saved after every pick, a deck of the cards taken, and a game or a tournament against the others' decks or with the others, and `/strategy`, where a model works out how to play a deck with tools of its own (`DeckStudy`, `DeckTools`) and a person changes and keeps the result. Planned as a Java 25 web app (Vaadin + Spring XML + Hibernate/SQLite,
built on the submodule `llm-vaadin-commons`) with a plain-Java engine, an ANTLR card DSL, and layered bots; see the design notes.
The language is documented in `docs/dsl.md` for developers, and for people who design cards in `manual/`, a Retype site (`docs/dsl.md` → The manual; its `reference` pages are generated, never edited by hand).
The web app's steps and what is left for later: `docs/webapp-roadmap.md`.
A server (Docker, `rebuild.sh`, the update watcher and the home page's *Update*, backups): `docs/deploy.md`. The image is built from a clone, which has no CSVs and no card images: nothing the
build without tests needs may be outside Git, and a new module or folder it needs goes into `Dockerfile` and `.dockerignore`.

Design notes: `docs/design.md` (large: not loaded into context; read the section you need, found with
`grep -n "^## \|^### " docs/design.md`, or by a term: a card name, a primitive, `ENGINE-CONV-NNN`). It holds the
architecture, the engine kernel set by set ("For <set>" and "Found by its rulings" sections: what each kernel piece does and
which ruling it follows), the technology and modules, card scripting, the engine conventions (`### ENGINE-CONV-NNN`), the
bots, timing, combat and the rules cases. Before changing a kernel area, grep it for the area's cards and terms; when adding
to it, append to the matching section.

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
  `scripts/deck_tables.py [--precons] [--seed N]` mixes tables of five without two decks that would contest a star vampire.
  `data/decks/notes/`: the models' strategies (`<deck>.plan.md`) and lessons (`<deck>.lessons.md`) for the decks, `docs/llm-player-prompt.md`.

## Build
Maven reactor at the root (`vtes-parent`): `vtes-cards`, `vtes-dsl`, `vtes-scripts`, `vtes-engine`, `vtes-bots`, `vtes-app`. JDK 25+ (the default `java` here may be older, so set it):
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25+)
mvn install                                   # everything, with tests
mvn test -pl vtes-dsl -am                     # the language (CompilerErrorsTest, CustomChecksTest: what a user's own card may hold, MessagesTest, CardMarkupTest: the marks of a text, ScriptPlaceTest: what an editor is told)
mvn test -pl vtes-scripts -am                 # the card scripts; CardScriptsTest compiles every one, ScriptTraitsTest rewrites the traits of each, ParameterWordsTest holds the words of parameters against them
mvn test -pl vtes-engine -am                  # the kernel: scenarios (BaseRulesTest, CardScenariosTest, AbilitiesTest, PoliticsTest, CombatTest, TriggersTest, WakeTest, TorporTest, RulingsTest, NastyInteractionsTest, ReplacementTest, NewDecksTest, KernelPiecesTest, ArikaTurboTest, DeckRulingsTest, GangrelDecksTest, MagebabesRulingsTest, CaineRulingsTest, ClownCarTest, SnakesRoseTest, RotschreckTest, MalkaviansSaulotTest, MaleficiaTest, BargainsTest, CarnaFakirTest, JyhadCryptTest, JyhadLibraryTest, VtesSetTest, DarkSovereignsTest, AncientHeartsTest, SabbatTest, SabbatWarTest, FinalNightsTest, BloodlinesTest, CamarillaEditionTest, AnarchsTest, BlackHandTest, BlackHandRulingsTest, GehennaTest, GehennaRulingsTest, TenthAnniversaryTest, KindredMostWantedTest, LegaciesOfBloodTest, LegaciesOfBloodRulingsTest, NightsOfReckoningTest, ThirdEditionTest, SwordOfCaineTest, LordsOfTheNightTest, LordsOfTheNightRulingsTest, TwilightRebellionTest, TwilightRebellionRulingsTest, KeepersOfTraditionTest, KeepersOfTraditionRulingsTest, EbonyKingdomTest, EbonyKingdomRulingsTest, HeirsToTheBloodTest, HeirsToTheBloodRulingsTest, DanseMacabreTest, DanseMacabreRulingsTest, TheUnalignedTest, TheUnalignedRulingsTest, AnarchUnboundTest, AnarchUnboundRulingsTest, AnthologyTest, LostKindredTest, LostKindredRulingsTest, SabbatPreconstructedTest, SabbatPreconstructedRulingsTest, FifthEditionTest, FifthEditionRulingsTest, FifthEditionAnarchTest, NewBloodTest, FallOfLondonTest, FallOfLondonRulingsTest, FifthEditionCompanionTest, FifthEditionCompanionRulingsTest, ThirtiethAnniversaryTest, ThirtiethAnniversaryRulingsTest, NewBloodThreeTest, NewBloodThreeRulingsTest, SabbatV5Test, SabbatV5RulingsTest, TitledCardsTest, CardClausesTest, CardConditionsTest, CustomCardsTest, ParameterValuesTest, CatalogPlacesTest: the engine runs what the catalog allows), full games, and RulingCoverageTest (every ruling of every scripted card annotated in rulings-coverage.yaml)
mvn test -pl vtes-bots -am                     # the bots: BotGamesTest plays full precon games (RuleBots, and SearchBot against RuleBot);
                                              # RandomDecksTest: random decks from a set (DeckGenerator, random and coherent),
                                              # a fuzzer (-Dtest=RandomDecksTest#fuzz -Dfuzz.games=300 -Dfuzz.seats=5 -Dfuzz.set=Jyhad, -Dfuzz.lines=40 for longer traces, -Dfuzz.from=N to start at a seed);
                                              # CustomCardGamesTest: custom cards in the bots' games, and scripts written at random (RandomScript;
                                              # more by hand: -Dtest=CustomCardGamesTest#scriptsWrittenAtRandom -Dcustom.scripts=20000);
                                              # CardCheckTest: the test table for custom cards, over every eighth official card (all: -Dcheck.all=true,
                                              # the report: -Dcheck.out=<file>, one card: -Dcheck.card=<id>);
                                              # DeckAnalysisTest: the numbers of a deck and who can play what (more games by hand:
                                              # -Dtest=DeckAnalysisTest#theEngineAgrees -Dfit.games=150);
                                              # DeckTrialTest: a deck against a field, two versions of it on the same games (a measurement
                                              # by hand: -Dtest=DeckTrialTest#measure -Dtrial.games=400);
                                              # DeckAdvisorTest: what is suggested for a deck, by small made-up archives;
                                              # TournamentTest checks the harness (a measurement by hand: -Dtest=TournamentTest#measure
                                              # -Dtournament=rules:rules.hand -Dtournament.games=1000; 5 seats and a time limit of
                                              # 12 rounds scored as a tournament round by default, -Dtournament.rounds=0 untimed);
                                              # event.EventTest, EventGamesTest: tournaments of 5 to 20 players (by hand, how long one takes:
                                              # -Dtest=EventGamesTest#measure -Devent=20 -Devent.bot=RULES|LOOKAHEAD);
                                              # EvaluationFitTest fits the evaluation (-Dfit=N), TuneTest tunes by CMA-ES
                                              # (-Dtest=TuneTest -Dtune=rules|look|turn, -Dtune.players, -Dtune.rounds);
                                              # deck plans (data/decks/plans/<deck>.yaml, DeckPlanTest checks them):
                                              # -Dtournament=rules/plan:rules "-Dtournament.deck=Arika Turbo.txt"
                                              # against rules:rules on the same deck measures a plan
mvn test -pl vtes-app -am -Dtest=AssistantRunTest -Dsurefire.failIfNoSpecifiedTests=false "-Dassistant=What should I cut?" -Dassistant.deck=v5-toreador
                                              # questions to the deck pages' assistant answered by Claude ("review": the full review; see the test)
mvn test -pl vtes-app -am -Dtest=CardWriterRunTest -Dsurefire.failIfNoSpecifiedTests=false "-Dwriter=Dagger||idea: Gain 2 pool" -Dwriter.out=target/writer
                                              # scripts written by Claude from official cards' texts (the card itself hidden) or from an idea (see the test)
mvn test -pl vtes-bots -am -Dtest=LlmGameTest -Dsurefire.failIfNoSpecifiedTests=false -Dllm=llm,rules,rules,rules,rules
                                              # a game with seats played by Claude (claude -p, uses the login's allowance; see the test)
mvn test -pl vtes-dsl -am -Dtest=CompilerErrorsTest -Dsurefire.failIfNoSpecifiedTests=false
mvn test -pl vtes-app -am -Dtest='CustomCardServiceTest,CustomDecksTest,CardPageTest,ScriptHelpTest,ScriptHintsTest,CardWriterTest,ScriptDiffTest,CardPainterTest,ArtReaderTest' -Dsurefire.failIfNoSpecifiedTests=false
                                              # the users' own cards: rights and versions, in decks, games and saves seen by two users,
                                              # the help (every example of help/card-guide.md), drawing without any graphics, uploaded art,
                                              # the card's page: each user's layout, the lookup's rights, the hints while typing
mvn test -pl vtes-app -am -Dtest='CustomSetServiceTest,CardImportTest' -Dsurefire.failIfNoSpecifiedTests=false
                                              # the sets of custom cards (order, numbers, what a published card keeps, two users, a set as a file) and the import
                                              # (the maker's files with made-up cards, a second import, bad zips); tools/pack_card_maker.py packs the maker's folder
mvn test -pl vtes-app -am -Dtest='PlayedGamesTest,LinkedDeckServletTest' -Dsurefire.failIfNoSpecifiedTests=false
                                              # the saved games of a deck (which are its own, what no longer replays), and a deck shown by a link (visitor, two users, revoked, expired, purged)
mvn test -pl vtes-app -am -Dtest='ComputerPlayersTest,PlayersAtTheTableTest' -Dsurefire.failIfNoSpecifiedTests=false
                                              # the computer players: rights, memories, learning, at the table (a stubbed model; with Claude by hand:
                                              # ComputerPlayersRunTest -Dplayer.learn=301,302 -Dplayer.out=<folder>, or -Dplayer.compare=401 -Dplayer.memory=<file>: with and without a memory)
mvn test -pl vtes-app -am -Dtest='TournamentsTest,SharedTournamentsTest' -Dsurefire.failIfNoSpecifiedTests=false
                                              # the users' tournaments: bots, a person's games, a stubbed model, stopped, over a restart, two users; and several people in one
mvn test -pl vtes-app -am -Dtest=ProductTestsTest -Dsurefire.failIfNoSpecifiedTests=false
                                              # tests of products in the background: stopped, carried on, over a restart, a game played again, two users
mvn test -pl vtes-bots -am -Dtest=DraftBotsTest#measure -Dsurefire.failIfNoSpecifiedTests=false -Ddraft.measure=Jyhad,Third -Ddraft.runs=200
                                              # the bots' picks against picks at random in drafts of these sets; #fit -Ddraft.fit=<file.csv>: the decks from which
                                              # the weights of CardWorth come (about 15 minutes)
mvn test -pl vtes-app -am -Dtest=ManualTest -Dsurefire.failIfNoSpecifiedTests=false -Dmanual.write=true
                                              # writes manual/reference from the catalog and the scripts (after a change of either; without the switch: is it
                                              # current, do the manual's examples work)
tools/retype_build.sh                         # the manual's site, into site/ (needs Retype: npm install --global retypeapp@4.6.0)
mvn package -Pproduction -DskipTests          # the WAR to deploy, vtes-app/target/vtes-app-<version>.war, with the optimized frontend bundle (npm
                                              # and Vite run: network the first time). Without -Pproduction the WAR has no bundle and is for development
docker compose up -d --build                  # the app in Docker, as on a server (docs/deploy.md); ./rebuild.sh updates it from Git
cd vtes-app && mvn jetty:run                  # the app on http://localhost:8080 (after mvn install); data in ~/.vtes,
                                              # -Dvtes.data=target/dev-data for a throwaway one; the decks and
                                              # images of data/ (-Ddecks.dir=..., -Dimages.dir=... for others)
```
The app is built on `llm-vaadin-commons` 1.1.0 and its `llm-vaadin-commons-protocol`, the submodule `llm-vaadin-commons` (`git submodule update --init`), pinned to a commit of its `master`. The builds
above take it from the local Maven repository, with or without the submodule checked out; only the profile `platform` builds it from the submodule. Into `~/.m2` once, and again when the pin moves:
`mvn install -Pplatform -DskipTests -pl llm-vaadin-commons/protocol,llm-vaadin-commons`. **This replaces 1.1.0 there for the other applications too** (nomd's install does the same
with its own pin); so does any `mvn install -Pplatform`, while `mvn package -Pplatform -DskipTests` builds the app on the pinned commit and leaves `~/.m2` alone. Without `-DskipTests` the profile runs the platform's own tests as well. The WAR of `-Pproduction` runs in
any servlet container (Tomcat too): the deck lists of `data/decks` are bundled in it, named in `data/decks/index.txt` (add a line there for a new deck), and
`-Dvtes.decks=<folder>` reads a folder instead (`jetty:run` sets it to `data/decks`). Resources are read by index files
(`cards/index.txt`, written by the vtes-scripts build; `data/decks/index.txt`, committed), never by scanning a folder or the classpath. Vaadin's
generated frontend files in `vtes-app/` are not committed (`.gitignore`).
Custom cards are drawn with frames, icons and fonts of the user's card maker, which an administrator imports on the home page into `card-assets` in the data folder (or
`-Dvtes.card-assets=<folder>`). They are copyrighted: never commit them, bundle them or use them in a test, nor pictures drawn with them. On headless Linux Java needs fontconfig and freetype for drawing.
Import cards (from the repository root): `mvn -q -pl vtes-scripts exec:java -Dexec.args="<ids or precon deck files>"`
(add `--update` to refresh the traits of existing scripts after a CSV refresh; also run `scripts/sets.py` then, for the sets, the precons and the names of cards without a script).
Tests read the CSVs and `data/rulings` from the repository root (system property `vtes.root`, set by the parent POM) from
`maven.multiModuleProjectDirectory`). The empty `.mvn/maven.config` marks the root for that, so a module built on its own
(`-f vtes-cards/pom.xml`, the IDE) still finds the data; don't delete it.
Draft effects (`docs/draft.md`): the texts for limited play are in `data/draft/draft-effects.tsv`, a card's `draft` block in its script; they count only in a game with the switch on (`CardRegistry.withDraft`).
Their tests: `DraftBlockTest` (dsl), `DraftEffectsTest` (scripts, against the list), `DraftEffectsGameTest` and `DraftOwnEffectsTest` (engine), `DraftCheckTest` (bots: every draft mode at the test table, one card: `-Dcheck.card=<id>`), `DraftGamesTest`
(more games by hand: `-Dtest=DraftGamesTest#onTheBotsPlayThem -Ddraft.games=120`).
Products (`docs/draft.md`, "Cubes and boosters of one's own"): `engine.draft` opens them, `boosters.txt` there has the official compositions with their sources. Tests: `ProductTest` (engine), `ProductCheckTest` (bots), `ProductServiceTest` and `ProductViewTest` (app).
Tests of products (`docs/draft.md`, "Testing a product"): the draft is `engine.draft.Draft`, limited play `LimitedRules` and `Game.recursions` (`DraftTest`, `RecursionTest`); picks, decks, runs and the report are in `bots.draft`
(`DraftBotsTest`, `ProductReportTest`: the numbers worked out by hand), the background and the pages in `app.producttests` and `ui.decks.ProductTestView` (`ProductTestsTest`).
Drafts with a person (`docs/draft.md`, "The draft"): the computer players' side is `bots.draft.DraftBots`, the rest `app.drafts` and `ui.decks.Draft*`; their games are tournaments whose sheet names the draft (`DraftsTest`).
Several people at one table (`docs/shared-table.md`): `play.SharedGame` (rests and clocks: `SharedGameTest`, what a seat is sent: `SeveralPeopleTest`), `app.tables` (`TablesTest`), the pages `TableViewsTest`; more games by hand: `-Dtable.games=100`, `-Dpeople.games=300`. What the engine shows of hidden cards: `LooksTest`; the search's samples: `SearchSamplesTest` (`-Dsamples.games=600`).
Several people in one draft (`docs/draft.md`, there): `SharedDraftsTest`. A page that follows what other users change does it through `ui.PageTask`: a task of `ui.access` can run on another user's request, and the platform's `VaadinSessionScope` keeps the page's own user there.
Several people in one tournament (`docs/draft.md`, Tournaments, there): `Signups` until it begins, then `Tournaments.advance`, whose tables `app.tables` holds (`docs/shared-table.md`, For another use of the table): `SharedTournamentsTest`.
Several people in one game (`docs/design.md`, there): `play.LiveGame` with a frame for each seat; a person is sent nothing else of the game. `SeveralPeopleTest` plays whole games and looks through all that is sent
for hidden cards (more by hand: `-Dtest='SeveralPeopleTest#nobodyIsSentWhatIsHiddenFromThem' -Dpeople.games=300`). A new line of the engine's log that names a card some can't see goes through `Game.log(seats, line, instead)`.
Card scripts are one file per card in `vtes-scripts/src/main/resources/cards/`: `library/<id>-<slug>.vtes` or `crypt/<id>-<slug>.vtes`; deck
membership lives only in `data/decks/`. A card script that is misplaced, does not compile, disagrees with its own `text` (modes, keyword tags, delayed
replacement, no rules for a card with rules, an action card that does nothing), cites a ruling that is not the card's, or drifts from the CSV fails the build.

## Working rules
- Migrations are frozen up to V20 (`vtes-app/src/main/resources/vtes-migration`, on master, which the server builds): never edit one that was pushed, a change of the schema is a new file, V21 or later.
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
- **Who wrote and who verified:** `verification.md` logs who wrote each commit and who verified it (see `docs/design.md`
  → Who wrote and who verified the code). The verifier is `claude-opus-5-5` or any newer Opus, at `medium` reasoning or higher (named in
  `verification.md`): **a commit it writes is verified as it is written** (auto-verified), its "Written by" row records
  that. A commit written by any other model (or by the verifier at a lower reasoning level) is unverified until a
  verification reviews it, and goes on the "Unverified" list in `verification.md` with its row; a commit with no row is unverified too.
  - **Written by, in the commit itself, keyed by its parent.** A commit cannot contain its own hash, so before each
    commit add one row to "Written by": **Parent commit** = the current `HEAD` (`git rev-parse --short HEAD`, the new commit's
    parent), **Written by** = your model id as the environment reports it, **Verified** = `yes (auto)` only if you are
    the verifier at its reasoning level, else `no` and put "child of `<parent>`" on the Unverified list. Commit that file
    with the rest. Leave **Commit** blank (anyone may fill in hashes later; it changes nothing). Write a row only for the
    commit you are making, never for another commit: you can't know who wrote it. A commit with no row is unverified.
    Skip the row for a commit that only touches `verification.md`. Do not put the model id or `Co-Authored-By` into
    commit messages.
  - **Verify only when the user asks:** review every commit on the Unverified list, reading the code around each diff,
    not only the diff; fix what you find, add a row to Verifications (date, your model id, your reasoning level as the
    environment reports it (`CLAUDE_EFFORT`, e.g. `medium`; say so if it is not reported), the commits checked, notes:
    what you read, whether you ran the tests, what you fixed) and take them off the list. The commits you make during the
    verification (fixes, docs) are verified with it. A verification also covers every commit with no row (`git log`
    against the Parent commit column). Never mark a commit as verified without really reviewing it or having written it as the
    verifier. Never rebase or squash verified history.
