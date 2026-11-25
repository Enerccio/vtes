# Verification log

A log of which model verified which commits. The rules are in `CLAUDE.md`, the reason is in `docs/design.md` → Who wrote
and who verified the code.

**Verified up to:** nothing yet. Every commit (`git log`) is unverified; the first verification goes over the whole code.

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

## Written by (secondary)

Optional. A commit that has no row here is simply not recorded. Commits written by the verifier (`claude-opus-5-5`) get
no row: who wrote them is the default.

| Commit | Written by |
|--------|------------|
