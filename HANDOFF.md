# AnkiDroid rebuild handoff

## Current checkpoint — 2026-12-03

The rebuild starts from upstream AnkiDroid v2.25.3, commit `d9bf072f814a0c37d30a694192593b31ff2df875`. The integration branch is `rebuild/main`; existing `main`, historical branches and backups are preserved. No legacy implementation has been merged. This is a production-oriented development project, not a learning exercise.

## Engineering policy

- Follow upstream Kotlin architecture, formatting, conventions, Gradle wrapper and license requirements. Do not rewrite established Anki backend, scheduling or sync functionality.
- Keep changes small, reviewable and isolated by feature. Prefer upstream APIs and extension points. This project is exclusively AnkiDroid: no work on games, companion apps or other applications, and no application-specific integrations.
- Use tests for behavior, regressions, Unicode and lifecycle edge cases; use upstream lint/static checks and CI. Do not claim a build or test passed without evidence.
- Preserve collection compatibility; validate review transactions, scheduling, undo, backup/restore and sync on disposable test collections before real data. Treat card HTML and JS as untrusted; preserve permission boundaries and avoid unrestricted WebView bridges or provider access.
- Establish a stable app ID and release signing strategy before distributing custom builds; never commit signing keys or credentials. Verify upgrade compatibility and use an isolated test installation/data directory. Do not assume compatibility with an existing installed APK before checking its application ID and certificate.
- Update this handoff with each completed change, commit, test result, limitation and next step. Keep upstream attribution and licensing intact.

## Approved scope — 2026-12-03

The user approved the engineering policy and the following API requirements. Implement on the clean upstream baseline, not by merging legacy patches.

| ID | Approved requirement | Acceptance criteria (proposed engineering details) |
| --- | --- | --- |
| API-01 | JavaScript undo (`ankiUndo`) | Invoke the native undo path; respect API authorization, reviewer state and lifecycle; report success/failure; test collection and scheduling restoration, including no available undo. |
| API-02 | JavaScript typed-answer reporting (`ankiSetTypeAnswerResult`) | Accept explicit `correct`/`wrong` reports; validate arguments and current card/attempt context, reject stale or unauthorized calls; keep grading distinct from scheduling. |
| API-03 | Read-only collection media API | Provide permission-controlled access to named collection media files, with appropriate MIME types; reject write modes, invalid filenames, traversal, missing files and unauthorized callers. Use the existing provider authority and permission contract. |
| API-04 | Native answer validation | Prevent false positives for incomplete or incorrect answers, including `adb devices` vs `adb devices -l`; preserve legitimate accepted alternatives and Unicode behavior; use native comparison results with tests and clearly documented semantics. |

**Explicit exclusion:** application-specific permission exceptions, hard-coded caller allowlists, and debug permission bypasses. Standard Android/AnkiDroid permission and JavaScript authorization boundaries must apply to all callers. No companion app compatibility is an independent requirement. Document API contracts, versioning, errors and regression tests. Method signatures and detailed semantics remain to be designed against the upstream implementation.

## Recovered feature inventory (provisional beyond the approved API requirements; verify exact behavior before implementation)

1. Native typed-answer handling and retry, multiple accepted answers, answer normalization and missing-character edge cases. Keep comparison and grading separate from scheduling; retain existing behavior for ordinary cards. Verify Vietnamese diacritics and Unicode normalization explicitly.
2. Native undo and explicit reviewer actions exposed through a narrow, authorized JavaScript API where required.
3. Additional provider functionality beyond API-03 is not approved; retain upstream capabilities and test permission/data boundaries.
4. Pronunciation/audio behavior where required by typed-answer reviewing; confirm exact scope.

Legacy references include `chatgpt/typed-retry-andors-provider`, `checkpoint/typed-retry-before-missing-character-fix-2026-12-02`, and preserved pre-cleanup backups. `Anki-Card-Retry`, `AndorsTrail-Anki-Combat`, and `KittensGame-WearOS` are separate projects; do not import their applications into this branch.

## Next milestone

Build and test the upstream baseline first using its documented toolchain and CI, inspect actual APK identity and signing constraints, and record results. Then write acceptance criteria for the typed-answer/retry feature and implement it with regression tests. No APK has been produced and no tests have run as of this handoff. The approved API scope is recorded above; other functional requirements, app identity and signing remain open decisions. No API implementation or build validation has occurred in this scope-definition step.
