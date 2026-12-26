# Verification log

A log of which model verified which commits. The rules are in `CLAUDE.md`, the reason is in `docs/design.md` → Who wrote
and who verified the code.

**Unverified:** none. Every commit up to `11bee96` and the one after it is verified: written by the verifier, or reviewed in a row of Verifications. Any later commit with no row under Written by is unverified.

**Verifier (top choice):** `claude-opus-5-5` or any newer Opus, at `medium` reasoning or higher (the user's decision, 2026-12-22: a newer version counts). Verify with it unless the user picks another. A
commit it writes is verified as it is written (auto-verified).

**Latest commit when the log started:** none (the repository had no commits yet).

## Verifications

A row says a model reviewed the commits, not that they are correct. The notes say how: what was read, whether the
tests were run, what was fixed. **Reasoning** is the reasoning (effort) level the verifying model ran at, as its
environment reports it (`CLAUDE_EFFORT`); a lower level reads less carefully, so a later verification may want to redo
it. The commits the verifying model makes during a verification (fixes, docs, stamps) are part of its row and verified
with it, and the commits it checked come off the Unverified list. Do not rebase or squash verified history: the hashes here would
point at nothing.

| Date | Verified by | Reasoning | Commits | Notes |
|------|-------------|-----------|---------|-------|
| 2026-11-25 | `claude-opus-5-5` | `medium` | `777ddce`, `54dc27a`, `2f72cdb`, `7b89242`, `2cf2bbb`, and the fix commit "Verification fixes: rulings tags and overrides, quoted names, two card scripts" | First verification, the whole code: read every main source of vtes-cards, vtes-dsl (grammar, AST builder, parser, compiler, trait compiler, script checks, catalog, CSV import) and vtes-scripts (sources, importer), and all 67 card scripts against their text and rulings; tests skimmed, not reviewed line by line. Ran `mvn install` before and after the fixes: passes. Fixed: `Rulings` dropped reference tags that are not dated (44 `[RBK section]` tags, so a script could not cite them) and ignored the per-card wording of group rulings (`overrides`); `ImportCards` wrote card names with quotes unescaped (33 cards, e.g. Felix "Fix" Hessian), which broke the skeleton; Wasserschloss Anif lacked its once-per-turn limit (RTR 19960221); Wider View chose only a vampire where the text says a crypt card. Rötschreck comment now names Psyche! (card stays, no lock or torpor). Tests added for each code fix. Not checked: docs/design.md rules claims against the rulebook. |
| 2026-11-26 | `claude-opus-5-5` | `medium` | `0573968`, `440d1a9`, and the fix commit "Verify the IntelliJ plugin and the table view; verifier-written commits count as verified" | The two commits written by `claude-sonnet-5-5`. Read all of `vtes-intellij` (lexer against the grammar's tokens and keywords, the flat parser, completion, annotator, documentation, parameter hints, folding, the build) and `CatalogExport` with its staleness test; and the diff of `ReplayView`, `TableCanvas` and `vtes-table.js` with the code around it. Ran: `CatalogExportTest` (passes), `vtes-app` compiled, the plugin compiled against the local IDE (`./gradlew compileJava`). Not run: the plugin's own tests (the IntelliJ test framework isn't in the offline Gradle cache) and the canvas in a browser (checked by reading). Fixed: completion took the wrong block header when members weren't separated by a brace (a `mode` block after a `tags` line was offered statements, not members; test added); names bound by timings (`turn_player`, `played`...) weren't highlighted, completed or documented; the build's default IDE path was a macOS one only (now the Toolbox install elsewhere); "Flip cards" did nothing with two seats; the canvas left a window `mouseup` listener behind when detached; the design notes still said two seats only. Noted, not fixed: the commit message of `440d1a9` says "seats stacked in rows", but it lays the seats out as a polygon. |
| 2026-11-27 | `claude-opus-5-5` | `medium` | `7d27fc3`, `c2b7921`, `0409b29`, and the fix commit "Verify the Clown Car commits: a Carnival test that tests something, ENGINE-CONV-029" | The three Clown Car commits written by `claude-sonnet-5-5` in one session. Read the whole diff from `9360a52` with the code around it: `MasterPhase` (the trifle bonus decided after the play, read from `lastAsPlayed`, which the trifle's own as-played window sets last), `ReplaceTask` (optional insteads), the paying minion in `CostWindow`/`Eval`/`Game.reductionFor`, `announcedReduction` and the announce-time `CostWindow` in `ActionTask`; every new and changed scenario of `ClownCarTest`, the 19 annotations in `rulings-coverage.yaml` against the ruling texts, the deck plan and the docs. Ran `mvn install` (passes) and the deck plan's 1000-game measurement again after the fixes (37.4% against 26.9%). Fixed: `ravnosCarnivalIsAnnouncedWithTheAction` passed with or without the engine change (the Carnival was offered at payment too); it now checks that the counter is used before blocks are attempted, and fails without the change. Counters announced for an action that is then blocked are burned, a choice no ruling covers: recorded as ENGINE-CONV-029. `ReplaceTask` treated another Methuselah's `may` as the drawer's choice; only a `may` with no `by` is optional now. Not checked: the older unverified commits (children of `92a2baf`, `79d52cf`, `bda5fe5`, `cf17e6e`), left on the list. |
| 2026-11-27 | `claude-opus-5-5` | `medium` | `30edaa7`, `d3ef6e0`, `92a2baf`, `b183df1`, and the fix commit "Verify the play view commits: replacements owed while a card is played, a safer back-out, hidden arrow targets" | The four older commits written by `claude-sonnet-5-5` (table layout, the live play view and saved games, play fixes, the action on the table). Read their diffs with the code around them: `LiveGame` whole, `PlayView`, `Prompt`, `SavedGames`, `ReplayService.replay`, `TableSnapshot` (per-viewer hiding, the stack and aims), `ActionState` stack and aims (immutable, so copies are safe), `CombatState` accessors, the engine changes of `92a2baf` (labels, the ally clan requirement, empty unlock triggers, Ashur Tablets' library cards, the hand rule) and `vtes-table.js`'s layout, prompt and arrow code. Checked the log for hidden-information leaks (transfers aren't logged, draws and stored cards aren't named). Ran `mvn install` before and after the fixes: passes. The double replacement draw fix was right but narrow (one check in `drain` for a recruit); fixed: `Game.owed` now counts the replacement owed by an action card set aside in its as-played window and by a card being played, so the hand rule never draws up ahead of it (`NewDecksTest.recruitingDrawsOneReplacement` fails without it; a regression scenario in `ClownCarTest`). Backing out of an accepted `may` was offered after its body had already done something (a statement run, a choice made, a lasting effect); now only before, and the batches it opened are closed. Arrows to a hidden card now hide it in the library, crypt, stored and contested zones too, not only the hand and uncontrolled region; the canvas falls back to the seat's name line when a region isn't drawn, and the prompt timer can't run on for an old prompt. Not checked: the canvas in a browser (by reading only). |

## Written by

A row for every commit a model writes, **written in that commit by its author**. A commit cannot contain its own hash,
so the row names its **parent** (`git rev-parse HEAD` before committing): "the commit whose parent is `<Parent commit>` was
written by `<model>`". Everything in the row is known to the author as they commit; nothing is filled in later from memory or
guesswork. **Commit** is the commit's own hash, for people, added later by anyone when it is handy (`git log --format='%h %p'`
or `git blame` on the row give it); a blank one changes nothing. **Verified** says whether it was auto-verified: written
by the verifier at its reasoning level. One that wasn't goes on the Unverified list above (as "child of `<parent>`") until
a verification reviews it. **A commit with no row** (written by a person, a row forgotten) is unverified, whatever
wrote it. The rows before `4608828` were converted from the old one-commit-behind table, whose hash was the commit's own.

| Parent commit | Commit | Written by | Verified |
|---------------|--------|------------|----------|
| (none: the first commit) | `777ddce` | `claude-opus-5-5` | yes (auto) |
| `777ddce` | `54dc27a` | `claude-opus-5-5` | yes (auto) |
| `54dc27a` | `2f72cdb` | `claude-opus-5-5` | yes (auto) |
| `2f72cdb` | `7b89242` | `claude-opus-5-5` | yes (auto) |
| `7b89242` | `2cf2bbb` | `claude-opus-5-5` | yes (auto) |
| `2cf2bbb` | `923c562` | `claude-opus-5-5` | yes (auto) |
| `923c562` | `974f2f5` | `claude-opus-5-5` | yes (auto) |
| `974f2f5` | `0573968` | `claude-sonnet-5-5` | no; reviewed 2026-11-26 |
| `0573968` | `b33e112` | `claude-opus-5-5` | yes (auto) |
| `b33e112` | `3b84bd9` | `claude-opus-5-5` | yes (auto) |
| `bbfefb8` | `ab1ef46` | `claude-opus-5-5` | yes (auto) |
| `ab1ef46` | `db4e243` | `claude-opus-5-5` | yes (auto) |
| `db4e243` | `8d4b877` | `claude-opus-5-5` | yes (auto) |
| `8d4b877` | `7b8283e` | `claude-opus-5-5` | yes (auto) |
| `7b8283e` | `9fdd1b0` | `claude-opus-5-5` | yes (auto) |
| `9fdd1b0` | `33b94de` | `claude-opus-5-5` | yes (auto) |
| `33b94de` | `700b585` | `claude-opus-5-5` | yes (auto) |
| `700b585` | `b4dce4f` | `claude-opus-5-5` | yes (auto) |
| `b4dce4f` | `49f9a11` | `claude-opus-5-5` | yes (auto) |
| `49f9a11` | `8dcd8b4` | `claude-opus-5-5` | yes (auto) |
| `8dcd8b4` | `e496fac` | `claude-opus-5-5` | yes (auto) |
| `e496fac` | `96e28df` | `claude-opus-5-5` | yes (auto) |
| `96e28df` | `b86687d` | `claude-opus-5-5` | yes (auto) |
| `b86687d` | `c0f219f` | `claude-opus-5-5` | yes (auto) |
| `c0f219f` | `094cf51` | `claude-opus-5-5` | yes (auto) |
| `094cf51` | `ad9ce1f` | `claude-opus-5-5` | yes (auto) |
| `ad9ce1f` | `440d1a9` | `claude-sonnet-5-5` | no; reviewed 2026-11-26 |
| `440d1a9` | `47223a6` | `claude-opus-5-5` | yes (auto) |
| `47223a6` | `4608828` | `claude-opus-5-5` | yes (auto) |
| `4608828` | | `claude-opus-5-5` | yes (auto) |
| `bda5fe5` | | `claude-sonnet-5-5` | no |
| `30edaa7` |  | `claude-opus-5-5` | yes (auto) |
| `1f8f63b` |  | `claude-opus-5-5` | yes (auto) |
| `e1dfba3` |  | `claude-opus-5-5` | yes (auto) |
| `507a96e` |  | `claude-opus-5-5` | yes (auto) |
| `af258c5` |  | `claude-opus-5-5` | yes (auto) |
| `9f64a48` |  | `claude-opus-5-5` | yes (auto) |
| `2075c4e` |  | `claude-opus-5-5` | yes (auto) |
| `c3745d1` |  | `claude-opus-5-5` | yes (auto) |
| `ec15fab` |  | `claude-opus-5-5` | yes (auto) |
| `40ebbda` |  | `claude-opus-5-5` | yes (auto) |
| `380a4eb` |  | `claude-opus-5-5` | yes (auto) |
| `c45c449` |  | `claude-opus-5-5` | yes (auto) |
| `db13fce` |  | `claude-opus-5-5` | yes (auto) |
| `cf17e6e` |  | `claude-sonnet-5-5` | no |
| `d3ef6e0` |  | `claude-opus-5-5` | yes (auto) |
| `79d52cf` |  | `claude-sonnet-5-5` | no |
| `92a2baf` |  | `claude-sonnet-5-5` | no |
| `b183df1` |  | `claude-opus-5-5` | yes (auto) |
| `270ccf7` |  | `claude-opus-5-5` | yes (auto) |
| `9360a52` |  | `claude-sonnet-5-5` | no |
| `7d27fc3` |  | `claude-sonnet-5-5` | no |
| `c2b7921` |  | `claude-sonnet-5-5` | no |
| `0409b29` |  | `claude-opus-5-5` | yes (auto) |
| `0cc8adc` |  | `claude-opus-5-5` | yes (auto) |
| `11bee96` |  | `claude-opus-5-5` | yes (auto) |
| `110d8a7` |  | `claude-opus-5-5` | yes (auto) |
| `df039f3` |  | `claude-opus-5-5` | yes (auto) |
| `2af9748` |  | `claude-opus-5-5` | yes (auto) |
| `9509a7e` |  | `claude-opus-5-5` | yes (auto) |
| `16fc6db` |  | `claude-opus-5-5` | yes (auto) |
| `ec45b56` |  | `claude-opus-5-5` | yes (auto) |
| `2339966` |  | `claude-opus-5-5` | yes (auto) |
| `796ccfd` |  | `claude-opus-5-5` | yes (auto) |
| `4af7f6b` |  | `claude-opus-5-5` | yes (auto) |
| `b73fcd5` |  | `claude-opus-5-5` | yes (auto) |
| `074a432` |  | `claude-opus-5-5` | yes (auto) |
| `ca16488` |  | `claude-opus-5-5` | yes (auto) |
| `108915e` |  | `claude-opus-5-5` | yes (auto) |
| `9f9f994` |  | `claude-opus-5-5` | yes (auto) |
| `730359f` |  | `claude-opus-5-5` | yes (auto) |
| `9ba73a4` |  | `claude-opus-5-5` | yes (auto) |
| `c852f1b` |  | `claude-opus-5-5` | yes (auto) |
| `c5c94af` |  | `claude-opus-5-5` | yes (auto) |
| `eeb23b9` |  | `claude-opus-5-5` | yes (auto) |
| `69e6958` |  | `claude-opus-5-5` | yes (auto) |
| `4824887` |  | `claude-opus-5-5` | yes (auto) |
| `933c46d` |  | `claude-opus-5-5` | yes (auto) |
| `a2152dc` |  | `claude-opus-5-5` | yes (auto) |
| `e214dd1` |  | `claude-opus-5-5` | yes (auto) |
| `253743c` |  | `claude-opus-5-5` | yes (auto) |
| `28053c6` |  | `claude-opus-5-5` | yes (auto) |
| `e47bb69` |  | `claude-opus-5-5` | yes (auto) |
| `3b2fbd2` |  | `claude-opus-5-5` | yes (auto) |
| `12ba54c` |  | `claude-opus-5-5` | yes (auto) |
| `a2272c5` |  | `claude-opus-5-5` | yes (auto) |
| `4d6c8f3` |  | `claude-opus-5-5` | yes (auto) |
| `062a6fb` |  | `claude-opus-5-5` | yes (auto) |
| `393bf4f` |  | `claude-opus-5-5` | yes (auto) |
| `2603e51` |  | `claude-opus-5-5` | yes (auto) |
| `6b3ddcf` |  | `claude-opus-5-5` | yes (auto) |
| `9a5f2d0` |  | `claude-opus-5-5` | yes (auto) |
| `02b8743` |  | `claude-opus-5-5` | yes (auto) |
| `f86164c` |  | `claude-opus-5-5` | yes (auto) |
| `5cc68c0` |  | `claude-opus-5-5` | yes (auto) |
| `ba2d04b` |  | `claude-opus-5-5` | yes (auto) |
| `37975cd` |  | `claude-opus-5-5` | yes (auto) |
| `dda3c1e` |  | `claude-opus-5-5` | yes (auto) |
| `c0c37b9` |  | `claude-opus-5-5` | yes (auto) |
| `1d96141` |  | `claude-opus-5-5` | yes (auto) |
| `296f78a` |  | `claude-opus-5-5` | yes (auto) |
| `6d9ff51` |  | `claude-opus-5-5` | yes (auto) |
| `b1ae041` |  | `claude-opus-5-5` | yes (auto) |
| `46899e0` |  | `claude-opus-5-5` | yes (auto) |
| `c08b055` |  | `claude-opus-5-5` | yes (auto) |
| `b96bbe0` |  | `claude-opus-5-5` | yes (auto) |
| `e976e5d` |  | `claude-opus-5-5` | yes (auto) |
| `291ee8a` |  | `claude-opus-5-5` | yes (auto) |
| `cee921e` |  | `claude-opus-5-5` | yes (auto) |
| `48ea20b` |  | `claude-opus-5-5` | yes (auto) |
| `9b2c45d` |  | `claude-opus-5-5` | yes (auto) |
| `592e5d8` |  | `claude-opus-5-5` | yes (auto) |
| `a4c4a32` |  | `claude-opus-5-5` | yes (auto) |
| `9908974` |  | `claude-opus-5-5` | yes (auto) |
| `f899ea7` |  | `claude-opus-5-5` | yes (auto) |
| `1528b7a` |  | `claude-opus-5-5` | yes (auto) |
| `03a1c65` |  | `claude-opus-5-5` | yes (auto) |
| `813b68c` |  | `claude-opus-5-5` | yes (auto) |
| `f8d5163` |  | `claude-opus-5-5` | yes (auto) |
| `7e36653` |  | `claude-opus-5-5` | yes (auto) |
| `b1ac089` |  | `claude-opus-5-5` | yes (auto) |
| `859e7e7` |  | `claude-opus-5-5` | yes (auto) |
| `b646b8c` |  | `claude-opus-5-5` | yes (auto) |
| `0f92096` |  | `claude-opus-5-5` | yes (auto) |
| `07d9e65` |  | `claude-opus-5-5` | yes (auto) |
| `24f96d5` |  | `claude-opus-5-5` | yes (auto) |
| `b98e87e` |  | `claude-opus-5-5` | yes (auto) |
| `086b2eb` |  | `claude-opus-5-5` | yes (auto) |
| `cae9a24` |  | `claude-opus-5-5` | yes (auto) |
| `4cec1d4` |  | `claude-opus-5-5` | yes (auto) |
| `ed8cca4` |  | `claude-opus-5-5` | yes (auto) |
| `18fbf93` |  | `claude-opus-5-5` | yes (auto) |
| `5e9df8d` |  | `claude-opus-5-5` | yes (auto) |
| `e0f2c79` |  | `claude-opus-5-5` | yes (auto) |
| `287b22b` |  | `claude-opus-5-5` | yes (auto) |
| `d6643fd` |  | `claude-opus-5-5` | yes (auto) |
| `8307a12` |  | `claude-opus-5-5` | yes (auto) |
| `92e5f88` |  | `claude-opus-5-5` | yes (auto) |
| `bf7baf7` |  | `claude-opus-5-5` | yes (auto) |
| `1546ab6` |  | `claude-opus-5-5` | yes (auto) |
| `6654ee5` |  | `claude-opus-5-5` | yes (auto) |
| `6113506` |  | `claude-opus-5-5` | yes (auto) |
| `7b5caaa` |  | `claude-opus-5-5` | yes (auto) |
| `4037571` |  | `claude-opus-5-5` | yes (auto) |
| `927eb4c` |  | `claude-opus-5-5` | yes (auto) |
| `b5b1a7c` |  | `claude-opus-5-5` | yes (auto) |
| `21abb13` |  | `claude-opus-5-5` | yes (auto) |
| `e309246` |  | `claude-opus-5-5` | yes (auto) |
| `2794f7e` |  | `claude-opus-5-5` | yes (auto) |
| `3bdd80d` |  | `claude-opus-5-5` | yes (auto) |
| `10b46aa` |  | `claude-opus-5-5` | yes (auto) |
| `88039ba` |  | `claude-opus-5-5` | yes (auto) |
| `16c3615` |  | `claude-opus-5-5` | yes (auto) |
| `3369cd0` |  | `claude-opus-5-5` | yes (auto) |
| `d53e9f5` |  | `claude-opus-5-5` | yes (auto) |
| `6015009` |  | `claude-opus-5-5` | yes (auto) |
| `b4ee405` |  | `claude-opus-5-5` | yes (auto) |
| `b0e8cc8` |  | `claude-opus-5-5` | yes (auto) |
| `43b5bc1` |  | `claude-opus-5-5` | yes (auto) |
| `b5558e5` |  | `claude-opus-5-5` | yes (auto) |
| `ea21923` |  | `claude-opus-5-5` | yes (auto) |
| `c671f4d` |  | `claude-opus-5-5` | yes (auto) |
| `56810c7` |  | `claude-opus-5-5` | yes (auto) |
| `02bd7ed` |  | `claude-opus-5-5` | yes (auto) |
| `d24360a` |  | `claude-opus-5-5` | yes (auto) |
| `8c2ee2c` |  | `claude-opus-5-5` | yes (auto) |
| `3521989` |  | `claude-opus-5-5` | yes (auto) |
| `232081f` |  | `claude-opus-5-5` | yes (auto) |
| `3fdbd93` |  | `claude-opus-5-5` | yes (auto) |
| `bed3bd6` |  | `claude-opus-5-5` | yes (auto) |
| `842ccda` |  | `claude-opus-5-5` | yes (auto) |
| `4c25a44` |  | `claude-opus-5-5` | yes (auto) |
| `33a109c` |  | `claude-opus-5-5` | yes (auto) |
| `97e0b34` |  | `claude-opus-5-5` | yes (auto) |
| `566f398` |  | `claude-opus-5-5` | yes (auto) |
| `f1ff394` |  | `claude-opus-5-5` | yes (auto) |
| `e42d3d7` |  | `claude-opus-5-5` | yes (auto) |
| `24696da` |  | `claude-opus-5-5` | yes (auto) |
| `2766769` |  | `claude-opus-5-5` | yes (auto) |
| `b69d808` |  | `claude-opus-5-5` | yes (auto) |
| `be98f19` |  | `claude-opus-5-5` | yes (auto) |
| `55fe18b` |  | `claude-opus-5-5` | yes (auto) |
| `994236e` |  | `claude-opus-5-5` | yes (auto) |
| `75f6ba4` |  | `claude-opus-5-5` | yes (auto) |
| `581a068` |  | `claude-opus-5-5` | yes (auto) |
| `3e7e99d` |  | `claude-opus-5-5` | yes (auto) |
| `7a21536` |  | `claude-opus-5-5` | yes (auto) |
| `b9b9fe2` |  | `claude-opus-5-5` | yes (auto) |
| `3db5930` |  | `claude-opus-5-5` | yes (auto) |
| `2190f7a` |  | `claude-opus-5-5` | yes (auto) |
| `6373356` |  | `claude-opus-5-5` | yes (auto) |
| `09cc01d` |  | `claude-opus-5-5` | yes (auto) |
| `a6aa779` |  | `claude-opus-5-5` | yes (auto) |
| `71d8785` |  | `claude-opus-5-5` | yes (auto) |
| `6eb346e` |  | `claude-opus-5-5` | yes (auto) |
| `753f5e9` |  | `claude-opus-5-5` | yes (auto) |
| `cd0d5ea` |  | `claude-opus-5-5` | yes (auto) |
| `1d6a390` |  | `claude-opus-5-5` | yes (auto) |
| `98109e4` |  | `claude-opus-5-5` | yes (auto) |
| `0992286` |  | `claude-opus-5-5` | yes (auto) |
| `5e2a42a` |  | `claude-opus-5-5` | yes (auto) |
| `781866e` |  | `claude-opus-5-5` | yes (auto) |
| `9691e23` |  | `claude-opus-5-5` | yes (auto) |
| `23ae4ae` |  | `claude-opus-5-5` | yes (auto) |
| `7ba869b` |  | `claude-opus-5-5` | yes (auto) |
| `c8da4c8` |  | `claude-opus-5-5` | yes (auto) |
| `b41d1d9` |  | `claude-opus-5-5` | yes (auto) |
| `e6d6007` |  | `claude-opus-5-5` | yes (auto) |
| `53c0c64` |  | `claude-opus-5-5` | yes (auto) |
| `826ae2f` |  | `claude-opus-5-5` | yes (auto) |
| `1f446d5` |  | `claude-opus-5-5` | yes (auto) |
| `5b6e5fc` |  | `claude-opus-5-5` | yes (auto) |
| `8682bc5` |  | `claude-opus-5-5` | yes (auto) |
| `3dc5481` |  | `claude-opus-5-5` | yes (auto) |
| `3d44d0d` |  | `claude-opus-5-5` | yes (auto) |
| `0e2f032` |  | `claude-opus-5-5` | yes (auto) |
| `dd22048` |  | `claude-opus-5-5` | yes (auto) |
| `be5b49a` |  | `claude-opus-5-5` | yes (auto) |
| `55343fe` |  | `claude-opus-5-5` | yes (auto) |
| `c1d4157` |  | `claude-opus-5-5` | yes (auto) |
| `0b954e8` |  | `claude-opus-5-5` | yes (auto) |
| `a66b76c` |  | `claude-opus-5-5` | yes (auto) |
| `6e36c8b` |  | `claude-opus-5-5` | yes (auto) |
| `b5feda1` |  | `claude-opus-5-5` | yes (auto) |
| `6b40144` |  | `claude-opus-5-5` | yes (auto) |
| `d1d1a6e` |  | `claude-opus-5-5` | yes (auto) |
| `c16d381` |  | `claude-opus-5-5` | yes (auto) |
| `4a823f5` |  | `claude-opus-5-5` | yes (auto) |
| `3e55de7` |  | `claude-opus-5-5` | yes (auto) |
| `0e7c71f` |  | `claude-opus-5-5` | yes (auto) |
| `0740ab9` |  | `claude-opus-5-5` | yes (auto) |
| `5c8a1c2` |  | `claude-opus-5-5` | yes (auto) |
| `ed72b5f` |  | `claude-opus-5-5` | yes (auto) |
| `cf33724` |  | `claude-opus-5-5` | yes (auto) |
| `801caa2` |  | `claude-opus-5-5` | yes (auto) |
| `18c83c6` |  | `claude-opus-5-5` | yes (auto) |
| `e698fa2` |  | `claude-opus-5-5` | yes (auto) |
| `0484bf5` |  | `claude-opus-5-5` | yes (auto) |
| `bf0421a` |  | `claude-opus-5-5` | yes (auto) |
| `abfcce9` |  | `claude-opus-5-5` | yes (auto) |
| `3f7359f` |  | `claude-opus-5-5` | yes (auto) |
| `aa0a17b` |  | `claude-opus-5-5` | yes (auto) |
| `f0562a7` |  | `claude-opus-5-5` | yes (auto) |
| `863a0b3` |  | `claude-opus-5-5` | yes (auto) |
| `c8f8936` |  | `claude-opus-5-5` | yes (auto) |
| `2739f8c` |  | `claude-opus-5-5` | yes (auto) |
| `4483537` |  | `claude-opus-5-5` | yes (auto) |
| `eb86b56` |  | `claude-opus-5-5` | yes (auto) |
| `e4bcd29` |  | `claude-opus-5-5` | yes (auto) |
| `1edc8f4` |  | `claude-opus-5-5` | yes (auto) |
| `5f0e523` |  | `claude-opus-5-5` | yes (auto) |
| `0a63124` |  | `claude-opus-5-5` | yes (auto) |
| `3633c36` |  | `claude-opus-5-5` | yes (auto) |
| `062223d` |  | `claude-opus-5-5` | yes (auto) |
| `d77f9a1` |  | `claude-opus-5-5` | yes (auto) |
| `4f094c9` |  | `claude-opus-5-5` | yes (auto) |
| `3509e99` |  | `claude-opus-5-5` | yes (auto) |
| `7154455` |  | `claude-opus-5-5` | yes (auto) |
| `95fde1c` |  | `claude-opus-5-5` | yes (auto) |
| `75786bb` |  | `claude-opus-5-5` | yes (auto) |
| `4969fe7` |  | `claude-opus-5-5` | yes (auto) |
| `bb35fff` |  | `claude-opus-5-5` | yes (auto) |
| `6516f34` |  | `claude-opus-5-5` | yes (auto) |
| `fb71c90` |  | `claude-opus-5-5` | yes (auto) |
| `658cc42` |  | `claude-opus-5-5` | yes (auto) |
| `deec96d` |  | `claude-opus-5-5` | yes (auto) |
| `68a3625` |  | `claude-opus-5-5` | yes (auto) |
| `a046c23` |  | `claude-opus-5-5` | yes (auto) |
| `3dd3833` |  | `claude-opus-5-5` | yes (auto) |
| `1d93111` |  | `claude-opus-5-5` | yes (auto) |
| `8cb1f20` |  | `claude-opus-5-5` | yes (auto) |
| `b7680b6` |  | `claude-opus-5-5` | yes (auto) |
| `5ebe6ac` |  | `claude-opus-5-5` | yes (auto) |
| `3032fcf` |  | `claude-opus-5-5` | yes (auto) |
| `27b837a` |  | `claude-opus-5-5` | yes (auto) |
| `9a14da1` |  | `claude-opus-5-5` | yes (auto) |
| `5b0ca2c` |  | `claude-opus-5-5` | yes (auto) |
| `beaab4b` |  | `claude-opus-5-5` | yes (auto) |
| `b0bf76c` |  | `claude-opus-5-5` | yes (auto) |
| `31b2994` |  | `claude-opus-5-5` | yes (auto) |
| `45cf47e` |  | `claude-opus-5-5` | yes (auto) |
| `acd3396` |  | `claude-opus-5-5` | yes (auto) |
| `e061441` |  | `claude-opus-5-5` | yes (auto) |
| `35ec418` |  | `claude-opus-5-5` | yes (auto) |
| `9c2af20` |  | `claude-opus-5-5` | yes (auto) |
| `a42efef` |  | `claude-opus-5-5` | yes (auto) |
| `3519748` |  | `claude-opus-5-5` | yes (auto) |
| `4b403a1` |  | `claude-opus-5-5` | yes (auto) |
| `d60940f` |  | `claude-opus-5-5` | yes (auto) |
| `2b173a9` |  | `claude-opus-5-5` | yes (auto) |
| `6a591dd` |  | `claude-opus-5-5` | yes (auto) |
| `83eb910` |  | `claude-opus-5-5` | yes (auto) |
| `ca38e75` |  | `claude-opus-5-5` | yes (auto) |
| `752d514` |  | `claude-opus-5-5` | yes (auto) |
| `87544ac` |  | `claude-opus-5-5` | yes (auto) |
| `84efab1` |  | `claude-opus-5-5` | yes (auto) |
| `aa2ffc4` |  | `claude-opus-5-5` | yes (auto) |
| `4bf244f` |  | `claude-opus-5-5` | yes (auto) |
| `5740518` |  | `claude-opus-5-5` | yes (auto) |
| `3a0b17a` |  | `claude-opus-5-5` | yes (auto) |
| `6de7750` |  | `claude-opus-5-5` | yes (auto) |
| `1ee6350` |  | `claude-opus-5-5` | yes (auto) |
| `11a9b46` |  | `claude-opus-5-5` | yes (auto) |
| `f345935` |  | `claude-opus-5-5` | yes (auto) |
| `d10a7a6` |  | `claude-opus-5-5` | yes (auto) |
| `adf6194` |  | `claude-opus-5-5` | yes (auto) |
| `9d6ac42` |  | `claude-opus-5-5` | yes (auto) |
| `2e98a7f` |  | `claude-opus-5-5` | yes (auto) |
| `96eabe7` |  | `claude-opus-5-5` | yes (auto) |
| `d7158fb` |  | `claude-opus-5-5` | yes (auto) |
| `6adeca6` |  | `claude-opus-5-5` | yes (auto) |
| `aaf04a6` |  | `claude-opus-5-5` | yes (auto) |
| `7144f1a` |  | `claude-opus-5-5` | yes (auto) |
| `c20fc91` |  | `claude-opus-5-5` | yes (auto) |
| `74305f1` |  | `claude-opus-5-5` | yes (auto) |
| `22e5f02` |  | `claude-opus-5-5` | yes (auto) |
| `c960dad` |  | `claude-opus-5-5` | yes (auto) |
| `fd1b673` |  | `claude-opus-5-5` | yes (auto) |
| `8069373` |  | `claude-opus-5-5` | yes (auto) |
| `87797cb` |  | `claude-opus-5-5` | yes (auto) |
| `f3f97c9` |  | `claude-opus-5-5` | yes (auto) |
| `a841ba9` |  | `claude-opus-5-5` | yes (auto) |
| `4632ad9` |  | `claude-opus-5-5` | yes (auto) |
| `f09ade8` |  | `claude-opus-5-5` | yes (auto) |
| `7a5c8d2` |  | `claude-opus-5-5` | yes (auto) |
| `2f131fb` |  | `claude-opus-5-5` | yes (auto) |
| `32a8522` |  | `claude-opus-5-5` | yes (auto) |
| `67bcd23` |  | `claude-opus-5-5` | yes (auto) |
| `7944453` |  | `claude-opus-5-5` | yes (auto) |
| `52b14ae` |  | `claude-opus-5-5` | yes (auto) |
| `be699ad` |  | `claude-opus-5-5` | yes (auto) |
| `c9293d7` |  | `claude-opus-5-5` | yes (auto) |
| `6cf7291` |  | `claude-opus-5-5` | yes (auto) |
| `07eb037` |  | `claude-opus-5-5` | yes (auto) |
| `9b83063` |  | `claude-opus-5-5` | yes (auto) |
| `b362858` |  | `claude-opus-5-5` | yes (auto) |
| `b934d27` |  | `claude-opus-5-5` | yes (auto) |
| `898107a` |  | `claude-opus-5-5` | yes (auto) |
| `0c851fa` |  | `claude-opus-5-5` | yes (auto) |
| `ce7d76e` |  | `claude-opus-5-5` | yes (auto) |
| `c5996bb` |  | `claude-opus-5-5` | yes (auto) |
| `f55ee5e` |  | `claude-opus-5-5` | yes (auto) |
| `351e998e` |  | `claude-opus-5-5` | yes (auto) |
| `ced8f6b6` |  | `claude-opus-5-5` | yes (auto) |
| `6be1fbce` |  | `claude-opus-5-5` | yes (auto) |
| `770d13a9` |  | `claude-opus-5-5` | yes (auto) |
| `5cf506b5` |  | `claude-opus-5-5` | yes (auto) |
| `b347aaf2` |  | `claude-opus-5-5` | yes (auto) |
| `dd6cb89e` |  | `claude-opus-5-5` | yes (auto) |
| `c63f9ea8` |  | `claude-opus-5-5` | yes (auto) |
| `ca91d850` |  | `claude-opus-5-5` | yes (auto) |
| `bec0dd71` |  | `claude-opus-5-5` | yes (auto) |
| `4c1b4078` |  | `claude-opus-5-5` | yes (auto) |
| `7714ee21` |  | `claude-opus-5-5` | yes (auto) |
| `ff6c4206` |  | `claude-opus-5-5` | yes (auto) |
| `d95e71b9` |  | `claude-opus-5-5` | yes (auto) |
| `568502c9` |  | `claude-opus-5-5` | yes (auto) |
| `a74c3eaf` |  | `claude-opus-5-5` | yes (auto) |
| `0ce825f0` |  | `claude-opus-5-5` | yes (auto) |
| `24e7cf80` |  | `claude-opus-5-5` | yes (auto) |
| `e53fac72` |  | `claude-opus-5-5` | yes (auto) |
| `3cb8dea5` |  | `claude-opus-5-5` | yes (auto) |
| `cb31db65` |  | `claude-opus-5-5` | yes (auto) |
| `9c578dba` |  | `claude-opus-5-5` | yes (auto) |
| `a880642e` |  | `claude-opus-5-5` | yes (auto) |
| `2fa96b04` |  | `claude-opus-5-5` | yes (auto) |
| `20248403` |  | `claude-opus-5-5` | yes (auto) |
| `f8e5ff00` |  | `claude-opus-5-5` | yes (auto) |
| `1257c50e` |  | `claude-opus-5-5` | yes (auto) |
| `364592de` |  | `claude-opus-5-5` | yes (auto) |
| `f2328448` |  | `claude-opus-5-5` | yes (auto) |
| `96b8ec08` |  | `claude-opus-5-5` | yes (auto) |
| `da1d3dd5` |  | `claude-opus-5-5` | yes (auto) |
| `a36a293a` |  | `claude-opus-5-5` | yes (auto) |
| `67ab0aab` |  | `claude-opus-5-5` | yes (auto) |
| `43693b04` |  | `claude-opus-5-6` | yes (auto) |
| `fb59ec34` |  | `claude-opus-5-6` | yes (auto) |
| `bdbaad60` |  | `claude-opus-5-6` | yes (auto) |
| `3a934a79` |  | `claude-opus-5-6` | yes (auto) |
| `7371420a` |  | `claude-opus-5-6` | yes (auto) |
| `704fddc9` |  | `claude-opus-5-6` | yes (auto) |
| `7f2718a8` |  | `claude-opus-5-6` | yes (auto) |
| `ae08c942` |  | `claude-opus-5-6` | yes (auto) |
| `1be71673` |  | `claude-opus-5-6` | yes (auto) |
| `3dfdfbe0` |  | `claude-opus-5-6` | yes (auto) |
| `1f062ab8` |  | `claude-opus-5-6` | yes (auto) |
| `a849c877` |  | `claude-opus-5-6` | yes (auto) |
| `c56cc785` |  | `claude-opus-5-6` | yes (auto) |
| `046d83d8` |  | `claude-opus-5-6` | yes (auto) |
| `b147267c` |  | `claude-opus-5-6` | yes (auto) |
| `75d28a84` |  | `claude-opus-5-6` | yes (auto) |
| `c8f3cd2a` |  | `claude-opus-5-6` | yes (auto) |
| `e991b8b5` |  | `claude-opus-5-6` | yes (auto) |
| `dd912b7c` |  | `claude-opus-5-6` | yes (auto) |
| `c34bdec1` |  | `claude-opus-5-6` | yes (auto) |
| `55b60d8d` |  | `claude-opus-5-6` | yes (auto) |
| `92b852e7` |  | `claude-opus-5-6` | yes (auto) |
| `2b41fa73` |  | `claude-opus-5-6` | yes (auto) |
| `a77fac7a` |  | `claude-opus-5-6` | yes (auto) |
| `ca0dfbab` |  | `claude-opus-5-6` | yes (auto) |
| `6a4a55b2` |  | `claude-opus-5-6` | yes (auto) |
| `ce74d4a2` |  | `claude-opus-5-6` | yes (auto) |
| `20798cb8` |  | `claude-opus-5-6` | yes (auto) |
| `206125a6` |  | `claude-opus-5-6` | yes (auto) |
| `d32cc9c7` |  | `claude-opus-5-6` | yes (auto) |
| `080970ca` |  | `claude-opus-5-6` | yes (auto) |
| `ae3cdf29` |  | `claude-opus-5-6` | yes (auto) |
| `657b9d36` |  | `claude-opus-5-6` | yes (auto) |
| `cced262c` |  | `claude-opus-5-6` | yes (auto) |
| `e1cd2ef4` |  | `claude-opus-5-6` | yes (auto) |
| `5a2a3006` |  | `claude-opus-5-6` | yes (auto) |
| `8b054905` |  | `claude-opus-5-6` | yes (auto) |
| `fe8cb792` |  | `claude-opus-5-6` | yes (auto) |
| `aad5c4be` |  | `claude-opus-5-6` | yes (auto) |
| `6b24c588` |  | `claude-opus-5-6` | yes (auto) |
| `9decf7b5` |  | `claude-opus-5-6` | yes (auto) |
| `10a9a4ea` |  | `claude-opus-5-6` | yes (auto) |
| `c5331059` |  | `claude-opus-5-6` | yes (auto) |
| `ec3c1a4e` |  | `claude-opus-5-6` | yes (auto) |
| `1acf88fe` |  | `claude-opus-5-6` | yes (auto) |
| `043f6b06` |  | `claude-opus-5-6` | yes (auto) |
| `1e96aa3e` |  | `claude-opus-5-6` | yes (auto) |
| `2572c207` |  | `claude-opus-5-6` | yes (auto) |
| `357e4338` |  | `claude-opus-5-6` | yes (auto) |
| `e0afe929` |  | `claude-opus-5-6` | yes (auto) |
| `673d8ad9` |  | `claude-opus-5-6` | yes (auto) |
| `41c92d98` |  | `claude-opus-5-6` | yes (auto) |
| `a849af38` |  | `claude-opus-5-6` | yes (auto) |
| `aad38c44` |  | `claude-opus-5-6` | yes (auto) |
| `8492d7fd` |  | `claude-opus-5-6` | yes (auto) |
| `0a78a84d` |  | `claude-opus-5-6` | yes (auto) |
| `e3af1d8e` |  | `claude-opus-5-6` | yes (auto) |
| `26633b4d` |  | `claude-opus-5-6` | yes (auto) |
| `18f5f636` |  | `claude-opus-5-6` | yes (auto) |
