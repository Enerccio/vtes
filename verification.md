# Verification log

A log of which model verified which commits. The rules are in `CLAUDE.md`, the reason is in `docs/design.md` → Who wrote
and who verified the code.

**Verified up to:** the commit "Verification fixes: rulings tags and overrides, quoted names, two card scripts" (on top of `2cf2bbb`). Later commits are unverified.

**Verifier (top choice):** `claude-opus-5-5` at `medium` reasoning. Verify with it unless the user picks another.

**Latest commit when the log started:** none (the repository had no commits yet).

## Verifications

A row says a model reviewed the commits, not that they are correct. The notes say how: what was read, whether the
tests were run, what was fixed. **Reasoning** is the reasoning (effort) level the verifying model ran at, as its
environment reports it (`CLAUDE_EFFORT`); a lower level reads less carefully, so a later verification may want to redo
it. The commits the verifying model makes during a verification (fixes, docs, stamps) are part of its row and verified
with it: "Verified up to" moves to the newest of them. Do not rebase or squash verified history: the hashes here would
point at nothing.

| Date | Verified by | Reasoning | Commits | Notes |
|------|-------------|-----------|---------|-------|
| 2026-11-25 | `claude-opus-5-5` | `medium` | `777ddce`, `54dc27a`, `2f72cdb`, `7b89242`, `2cf2bbb`, and the fix commit "Verification fixes: rulings tags and overrides, quoted names, two card scripts" | First verification, the whole code: read every main source of vtes-cards, vtes-dsl (grammar, AST builder, parser, compiler, trait compiler, script checks, catalog, CSV import) and vtes-scripts (sources, importer), and all 67 card scripts against their text and rulings; tests skimmed, not reviewed line by line. Ran `mvn install` before and after the fixes: passes. Fixed: `Rulings` dropped reference tags that are not dated (44 `[RBK section]` tags, so a script could not cite them) and ignored the per-card wording of group rulings (`overrides`); `ImportCards` wrote card names with quotes unescaped (33 cards, e.g. Felix "Fix" Hessian), which broke the skeleton; Wasserschloss Anif lacked its once-per-turn limit (RTR 19960221); Wider View chose only a vampire where the text says a crypt card. Rötschreck comment now names Psyche! (card stays, no lock or torpor). Tests added for each code fix. Not checked: docs/design.md rules claims against the rulebook. |

## Written by (secondary)

Optional. A commit that has no row here is simply not recorded. Commits written by the verifier (`claude-opus-5-5`) get
no row: who wrote them is the default.

| Commit | Written by |
|--------|------------|
| `0573968` | `claude-sonnet-5-5` |
