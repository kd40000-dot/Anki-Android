# AnkiDroid rebuild handoff

## Current checkpoint — 2026-12-03

The rebuild starts from upstream AnkiDroid v2.25.3, commit `d9bf072f814a0c37d30a694192593b31ff2df875`. The integration branch is `rebuild/main`; existing `main`, historical branches and backups are preserved. No legacy implementation has been merged. This is a production-oriented development project, not a learning exercise.

## Engineering policy

- Follow upstream Kotlin architecture, formatting, conventions, Gradle wrapper and license requirements. Do not rewrite established Anki backend, scheduling or sync functionality.
- Keep changes small, reviewable and isolated by feature. Prefer upstream APIs and extension points. Keep external games and companion applications in their own repositories.
- Use tests for behavior, regressions, Unicode and lifecycle edge cases; use upstream lint/static checks and CI. Do not claim a build or test passed without evidence.
- Preserve collection compatibility; validate review transactions, scheduling, undo, backup/restore and sync on disposable test collections before real data. Treat card HTML and JS as untrusted; preserve permission boundaries and avoid unrestricted WebView bridges or provider access.
- Establish a stable app ID and release signing strategy before distributing custom builds; never commit signing keys or credentials. Verify upgrade compatibility and use an isolated test installation/data directory. Do not assume compatibility with an existing installed APK before checking its application ID and certificate.
- Update this handoff with each completed change, commit, test result, limitation and next step. Keep upstream attribution and licensing intact.

## Recovered feature inventory (provisional; verify exact behavior against previous requirements and reference branches before implementation)

1. Native typed-answer handling and retry, multiple accepted answers, answer normalization and missing-character edge cases. Keep comparison and grading separate from scheduling; retain existing behavior for ordinary cards. Verify Vietnamese diacritics and Unicode normalization explicitly.
2. Native undo and explicit reviewer actions exposed through a narrow, authorized JavaScript API where required.
3. CardContentProvider interoperability, including external-client permission and data-boundary tests.
4. Pronunciation/audio behavior where required by typed-answer reviewing; confirm exact scope.

Legacy references include `chatgpt/typed-retry-andors-provider`, `checkpoint/typed-retry-before-missing-character-fix-2026-12-02`, and preserved pre-cleanup backups. `Anki-Card-Retry`, `AndorsTrail-Anki-Combat`, and `KittensGame-WearOS` are separate projects; do not import their applications into this branch.

## Next milestone

Build and test the upstream baseline first using its documented toolchain and CI, inspect actual APK identity and signing constraints, and record results. Then write acceptance criteria for the typed-answer/retry feature and implement it with regression tests. No APK has been produced and no tests have run as of this handoff. The final feature inventory and app identity remain open decisions.
