# Agent Instructions

## Read first

Before changing code, read `README.md`, `docs/PRODUCT.md`, `docs/ARCHITECTURE.md`, `docs/PRIVACY-AND-SECURITY.md`, `docs/MVP.md`, and every relevant record under `docs/decisions/`.

## Non-negotiable boundaries

- Keep private dialogue, provider credentials, provider responses, and player-private memories entirely client-side.
- Never serialize private content into a Minecraft packet, server config, server save, server log, telemetry event, crash message, or exception text.
- Treat LLM output and every client packet as hostile input.
- Let the LLM select only registered high-level skills with bounded arguments. Never let it issue coordinates, commands, inventory mutations, or world operations.
- Validate skill authorization, NPC identity, distance, ownership, affinity, arguments, cooldowns, inventory, container access, and world permissions on the server.
- Perform all shared-world mutations through deterministic server code on the server thread.
- Keep MCA behind project-owned interfaces. Do not copy MCA source code or assets.
- Preserve a single distributable JAR while isolating client-only classes from dedicated-server class loading.

## Development discipline

- Follow strict RED-GREEN-REFACTOR for behavior changes: add one failing test, run it and confirm the expected failure, implement the minimum behavior, then run the focused and full suites.
- Prefer vertical slices over framework-building and speculative abstraction.
- Do not add dependencies when Java, NeoForge, or an existing dependency provides the required behavior.
- Use stable identifiers and version persisted/networked data from its first release.
- Bound packet sizes, strings, collections, quantities, ranges, timeouts, retries, and provider responses.
- Fail closed: malformed model output becomes `NONE`; invalid packets make no world change.
- Never weaken privacy or server validation to simplify a test.

## Saved data compatibility

Players must never lose data because the mod was updated or downgraded.

- Every persisted format has a `version`. Each released version has a frozen fixture under `src/test/resources/compat/` and a test that loads it. Never edit a fixture; if a change breaks one, write a migration.
- Adding an optional field needs no version bump. NPC profiles, the lorebook library and provider settings carry unknown fields through load and save so an older build doesn't strip them; do the same for any new store.
- Renaming, removing, or changing the meaning of a field needs a version bump, a migration from every older version, and a new fixture.
- A file this build can't read (corrupt, newer version) is never overwritten: server data becomes read-only, client files are set aside as `*.unreadable-<timestamp>`.

## Comments

Write comments for a human maintainer reading the code for the first time.

- Give every non-trivial class a one-line Javadoc saying what it is for. Skip it for self-explanatory records and enums.
- Add inline comments only where the reason is not obvious from the code: magic numbers, fallbacks, ordering requirements, game-engine quirks, deliberate asymmetries.
- Explain *why*, not *what*. Do not narrate the next line.
- Use plain words. Avoid stacked jargon such as "content-safe", "provider-visible", "client-local" in every sentence.
- Do not restate the boundaries in this file inside code comments. They apply everywhere; mention one in a comment only where the code would look wrong or pointless without it.
- Keep comments to one or two lines. If a method needs a paragraph, it probably needs to be split or renamed.
- Update or delete a comment when the code it describes changes.

Good: `// Re-path every 10 ticks (0.5 s); computing a new path every tick is wasteful.`
Bad: `/** Stores an inactive import report. Storing does not make content provider-visible. */`

## Branches, commits and merging

This repository is public. The model training lives in the private `plastic-memories-models` repository.

- `main` is what gets played. Every build installed for play comes from `main`, or from a branch that is merged right after the owner has played it.
- One branch per change, started from `main`, named `<area>/<short-name>`: `skill/`, `npc/`, `voice/`, `model/`, `ui/`, `infra/`, `docs/`. For example `skill/cook-unreachable`, `voice/moonshine-base`, `docs/adr-031`. A branch is a change, never a category: there is no long-lived "voice branch".
- Keep branches short. Stack at most one deep: if a change needs another unmerged change, propose merging that one first instead of building on top of it.
- Push branches to `origin` as you work, so nothing exists only on one computer.
- Merging into `main`, pushing `main`, and creating, moving or deleting tags need the owner's permission, every time. Ask, naming the builds and what they bring.
- Merge without squashing (fast-forward or a merge commit), so build numbers keep rising and every step keeps its own commit. Never rewrite the history of `main`.
- After a merge, delete the branch locally and on `origin`, and remove its worktree.
- Commit as `Lohrel <Lohrel@users.noreply.github.com>` (set in this repository's config). The subject says in plain words what the mod or the NPC now does, with the ADR and step when there is one: `She fetches the item and count asked for (ADR 025, step 2)`.

## Builds and installs

- A build is named `b<N>`, where N is the commit count of HEAD (`-dev` when built with uncommitted changes). Talk about builds by that name and their plain contents, not by commit hashes or branch names.
- Install with `tools/install-test.sh "what it brings"`. It refuses while Minecraft runs and refuses `-dev` builds, backs up the jar it replaces, and logs the install in `~/Projects/plastic-memories/store/builds/INSTALLED.md`.
- Install only into the "PlasticMemories test" instance, unless the owner names another one.
- A build that was installed for play gets an annotated tag `b<N>` once it is on `main` (with permission, like any tag).

## Where things go

- Decisions: `docs/decisions/NNN-short-title.md`. An ADR may be merged while Proposed; its Status line says where it stands.
- Product, architecture and manual test plans: `docs/`.
- Model data, training, benchmarks and research reports (including speech and voice model comparisons) go to `plastic-memories-models`, not here.
- Never commit generated or large files: model checkpoints, voice model files, native libraries, jar backups, benchmark raw data.
- Game logs, chat recordings and private memories in the Minecraft instances are training data. Never delete, rotate, filter, redact or move them.

## Verification before completion

- Run the repository check command.
- Run focused tests for the changed behavior.
- Build the distributable JAR.
- For game-facing changes, launch the appropriate Minecraft environment and exercise the representative behavior.
- Review the diff for secrets, private-content logging, unsafe packet handling, unrestricted world mutation, and accidental MCA coupling.
- Obtain an independent code review before committing any multi-file behavior change.
- Report only verification actually executed.
