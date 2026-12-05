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

## Approved normalization configuration — 2026-12-03

The user approved a dedicated global normalization page in the AnkiDroid options menu and independent overrides for each deck. This supersedes the earlier suggestion of relying on shared deck presets for normalization.

- NORM-01: Provide an Answer normalization page in global Settings/Options. Configure the default typed-answer comparison rules in one place.
- NORM-02: Provide an Answer normalization section in each deck's options. Each individual deck can override global values without affecting other decks, including decks sharing a scheduling preset.
- NORM-03: Inherit global settings by default. Approved UX: each rule is a two-state toggle displaying its effective value. Untouched rules inherit the current global value; a user toggle creates an explicit per-deck override. Show a subtle inherited/overridden indicator and a per-rule Reset action that clears the override and immediately restores the current global value. Also provide a page-level Reset all action to clear every override. A subsequent global change affects inherited rules only; toggling an overridden rule back to the current global value does not clear the override (only Reset does). Changing global values affects only inherited settings. A deck uses its own settings, not a parent deck's overrides, unless a different hierarchy is explicitly approved. Use the actual card's deck when reviewing a parent deck; filtered-deck semantics require validation against upstream.
- NORM-04: The native evaluator resolves effective normalization consistently for every accepted answer and the typed input. Preserve the original strings for display; require complete matching and avoid accepting an empty normalized answer as correct.
- NORM-05: Existing collections must retain upstream behavior until custom comparison is explicitly enabled. Proposed master setting with inheritance and a reset-to-upstream option; do not silently change grading on upgrade.

Candidate independently configurable rules from the prior design discussion: Unicode canonical equivalence, Unicode compatibility equivalence, case insensitivity, trim surrounding whitespace, collapse internal whitespace, ignore whitespace, ignore diacritics, ignore punctuation, normalize quotation marks, normalize dash characters, treat hyphens as spaces, and ignore word order. The exact defaults, transformations, conflict resolution/order, and profile UI are still design decisions, not separately approved requirements. Card-template overrides are not part of this approved configuration scope. Storage, sync/backup semantics, migration, and handling of filtered decks must be designed and tested without changing native scheduler behavior.

Acceptance tests: changes to global defaults propagate to inheriting decks; explicitly overridden values remain stable; two decks sharing a preset can use different rules; resetting restores inheritance; mixed-deck review resolves rules for the current card; ordinary cards remain unaffected; persistence/restart and deck deletion/rename are handled correctly; normalization rules do not introduce unintended incomplete-answer matches.

## Approved multiple-answer scope — 2026-12-03

- MULTI-01: Initially support ANY-answer mode only: a typed response is correct if it completely matches at least one explicitly accepted alternative under the effective normalization rules.
- MULTI-02: Keep the design extensible to a future ALL-answers mode, but do not implement, expose or promise ALL mode in this release. Separate expected-answer parsing, normalization, matching policy and reviewer/scheduler integration. Use a simple structured list of alternatives and a comparison result that can identify the matched alternative; avoid hardcoding the any-match assumption in the reviewer or API. Introduce only abstractions justified by current functionality.
- MULTI-03: Proposed acceptance tests: first/middle/last alternative matches, no match, incomplete matches, duplicate alternatives, blank alternatives, normalization-induced duplicates, literal separators, Unicode and ordinary single-answer behavior. Native validation must use the same matcher so it does not veto valid alternatives.
- MULTI-04: Multiple-answer support is explicitly opt-in for individual cards, not global or deck-wide. Existing single-answer cards must not be silently split.
- MULTI-05: Reuse the shared normalization engine and effective global/per-deck normalization settings for every alternative and the input. Do not duplicate normalization controls or create a separate multiple-answer normalization configuration.
- MULTI-06: Prefer a structured editor integrated into AnkiDroid's note/card editor, with an explicit multiple-answer control and individual editable alternative entries that can be added or removed. No delimiter parsing or global/deck-wide multiple-answer toggle. The primary answer remains an ordinary Anki answer where feasible; toggling off must not silently discard alternatives. Storage must correctly distinguish cards/templates/typed fields generated from a shared note and preserve sync, export, backup and unmodified-Anki compatibility where feasible, without changing the native database schema. Investigate storage feasibility before committing to a schema; disclose tradeoffs if full compatibility cannot be achieved.
- MULTI-07: Support CSV import of multiple accepted alternatives from separate columns (e.g. question, answer1, answer2, answer3, ...). Integrate into the native import workflow where feasible; allow mapping a question and primary answer plus any number of additional answer columns. Proposed behavior: ignore empty optional answer cells, retain literal punctuation and quoted CSV content, preserve input order, preview mapped rows, report invalid rows, and treat rows with only one nonempty answer as ordinary single-answer cards. Do not silently reinterpret normal CSV imports; the multi-answer mapping must be explicit. Validate Unicode, CSV quoting/embedded separators/newlines, headers, uneven alternative counts, duplicate handling, import updates, sync and export round trips. Do not introduce a fixed number of alternative answer fields.
- Exact storage format, card/note ownership, CSV mapping UI, duplicate/update policy and reviewer presentation remain to be designed and tested. If the structured editor proves incompatible with collection integrity or sync, report the limitation and propose an alternative before choosing a storage format.

The user also explicitly confirmed the NORM-03 rule that toggling an override back to the current global value preserves the override until Reset is pressed.

## Approved retry and rating behavior — 2026-12-03

User approved the proposed retry/rating specification and reviewer/settings design.

- RETRY-01: Keep native four rating buttons and native scheduler. For correct first attempts and blank first exposure (when exemption enabled), record the selected rating normally. For incorrect first attempts (including blank answers on previously reviewed cards), Again starts an immediate retry; Hard/Good/Easy record their selected rating and advance if manual override is permitted. If manual override is disabled, only the retry path is available.
- RETRY-02: Once retry mode starts, the failure rating is locked to Again. Incorrect retry + Again repeats the question; incorrect retry + Hard/Good/Easy ends the review as Again only if leaving without a correct answer is permitted. Correct retry + any rating ends the review as Again. This deliberately differs from the old behavior where an incorrect retry could exit with a higher rating. No duplicate review entries, no modification of FSRS, and no retry-state leakage between cards.
- RETRY-03: Implement dedicated native retry state, not answer-and-undo cycles. Do not write intermediate scheduling or review history entries. Commit exactly one final review through the native scheduler. Actual displayed intervals must come from the scheduler and reflect the effective rating, not misleading illustrative intervals.
- RETRY-04: Dedicated Typed-answer retries settings page globally and independent per-deck overrides with the approved toggle/reset inheritance semantics. Approved mockup defaults: enable retries on, exempt blank first exposure on, allow manual rating of incorrect first attempts on, require a correct answer before leaving retry mode off, clear typed input on retry on, show retry attempt counter off. Existing nonparticipating cards and disabled retry workflows retain ordinary upstream review behavior. Define explicit opt-in/migration behavior before release so upgrading does not silently change existing grading.
- RETRY-05: Preserve retry state across rotation/backgrounding; preserve pending retry when returning to deck list; restore after app restart only if card and collection state remain valid. Card edits invalidate stale evaluation and require reevaluation; deletion/suspension clears pending retry; completed review undo uses native undo. Validate collection identity, current card/version, sync conflicts, eligibility and process death; never commit a stale pending review. Persistence format and recovery mechanics remain technical design tasks.
- RETRY-06: Keep native reviewer layout; provide optional attempt counter, correctness feedback, and clear indication when all completion paths record Again. If requiring a correct retry, disable Hard/Good/Easy while the current retry is incorrect. Test keyboard/gesture/JavaScript ratings through the same rules, first-exposure exemption, retry setting combinations, interruption/recovery, undo, scheduling and revlog integrity.

## Approved audio scope — 2026-12-03

User approved the recommended minimal audio extension, not the broader optional/future feature list.

- AUDIO-01: Retain native AnkiDroid recorded audio, TTS, autoplay, manual replay and audio lifecycle behavior. During retries, follow the ordinary question/answer audio rules on each display. Audio must not affect answer evaluation or scheduling. By default stop prior card audio when advancing; respect native focus, interruption and lifecycle handling.
- AUDIO-02: Allow optional audio/media associations for individual accepted alternatives in the structured answer editor. Retain ordinary embedded Anki audio for existing cards; reuse the native media/playback infrastructure. Preserve sync/export/backup of media references and validate missing media handling and note/card ownership.
- AUDIO-03: Provide configurable playback selection for correct answers (matched alternative, primary, all, or native behavior) and incorrect answers (primary, all, or native behavior) using the existing global/per-deck settings and explicit override/reset inheritance. Proposed defaults: matched on correct and primary on incorrect for participating multi-answer cards; native behavior for ordinary cards and when no relevant association exists. Respect native autoplay settings; avoid playing duplicate media accidentally. Final fallback/ordering semantics require design against the upstream audio system.
- AUDIO-04: No new Google Play Services requirement, no mandatory network-dependent audio features, and no unnecessary dependencies. Preserve existing native TTS capabilities (which may depend on the selected Android TTS engine).
- Deferred, not part of initial scope: speech-to-text, offline ASR models, pronunciation scoring, phonetic/symbolic comparison, additional uninterrupted playback and repeat-count controls. Do not remove any corresponding upstream functionality.
- Test native single-answer behavior, question/answer audio during retries, matched/primary/all selection, absent or invalid media, manual replay, audio focus and rapid card advancement, and media sync/export/import.

## Approved application identity and release policy — 2026-12-03

- Name: Noesis; development display name: Noesis Dev.
- Production application ID: `io.github.kd40000_dot.noesis`; development ID: `io.github.kd40000_dot.noesis.dev`. Keep upstream Kotlin namespace `com.ichi2.anki` unless a specific technical requirement warrants a change. Audit manifest authorities, provider contract, deep links, storage directories, permissions and external identifiers for variant isolation. Both variants must be able to coexist with each other and official AnkiDroid without sharing local data inadvertently.
- Repository renamed and verified as `kd40000-dot/Noesis` on 2026-12-03. Repository ID 1397127386 is unchanged; history and rebuild branch remain accessible. Existing rebuild integration branch remains `rebuild/main` for now; transition to stable `main` and development `develop` only with safe preservation of legacy refs and verified repository settings.
- Retain upstream GPL licensing and attribution, clearly identify Noesis as an independent AnkiDroid fork.
- Independent semantic versioning starting at `0.1.0-alpha.1`; progress through alpha, beta, release candidate, first stable `1.0.0`. Use monotonically increasing Android versionCode per application ID. Record upstream version/commit, Noesis version and channel in About/release metadata.
- Permanent, separate production and development signing identities. Store private keys and passwords securely outside source control, with offline backups and appropriately scoped GitHub Actions secrets. Never generate a new key for routine updates. Verify certificate fingerprint, APK package/version, signature, installation isolation and same-ID update compatibility before distributing builds.
- Automated builds/tests via GitHub Actions; distribute signed APKs through GitHub Releases with versioned release notes and checksums; support Obtainium-compatible releases. No additional analytics or Google Play Services requirement.
- A new application ID means a fresh installation, not an in-place upgrade of prior custom APKs. Use supported collection export/import or backup/restore and validate migration with disposable data first.
- Status: identity and strategy approved; package IDs, branding, signing credentials, CI and release distribution not yet configured or validated. Repository rename completed by owner; secret provisioning is still unavailable through the current GitHub controls. Do not claim rename or signed release success without evidence.

## Recovered feature inventory (provisional beyond the approved API requirements; verify exact behavior before implementation)

1. Native typed-answer handling and retry, multiple accepted answers, answer normalization and missing-character edge cases. Keep comparison and grading separate from scheduling; retain existing behavior for ordinary cards. Verify Vietnamese diacritics and Unicode normalization explicitly.
2. Native undo and explicit reviewer actions exposed through a narrow, authorized JavaScript API where required.
3. Additional provider functionality beyond API-03 is not approved; retain upstream capabilities and test permission/data boundaries.
4. Audio scope approved above; speech recognition and pronunciation scoring deferred.

Legacy references include `chatgpt/typed-retry-andors-provider`, `checkpoint/typed-retry-before-missing-character-fix-2026-12-02`, and preserved pre-cleanup backups. `Anki-Card-Retry`, `AndorsTrail-Anki-Combat`, and `KittensGame-WearOS` are separate projects; do not import their applications into this branch.

## Baseline CI checkpoint — 2026-12-03

- Workflow: `.github/workflows/noesis_baseline.yml`, source commit `b4eb3fef7858cfc0e942be7dbde0cf1720c0d90f` on `rebuild/main`. No Android source changes. The workflow builds upstream `:AnkiDroid:assembleFullDebug`, uploads test-only APKs, then runs `:AnkiDroid:testFullDebugUnitTest` and archives reports.
- Toolchain verified from upstream source: Gradle wrapper 9.7.1, JetBrains JDK 21, AGP 9.4.0, Kotlin 2.3.21, compile SDK 36. Baseline uses upstream debug application ID and ephemeral debug signing; not a Noesis release or a permanent signing identity.
- Workflow committed successfully; the initial Actions query returned no push run for that commit. Build/test results are unverified. If no run appears, confirm Actions is enabled and manually dispatch the workflow when available. It currently exists only on the rebuild branch; GitHub manual dispatch may require the workflow to be on the default branch. Do not change legacy main merely to trigger it without preserving history. Handoff-only commits do not trigger this workflow.

## Baseline retrigger — 2026-12-03

- The user enabled GitHub Actions on the fork. Previous workflow and handoff commits had no push or manual-dispatch runs when checked.
- Added a comment-only workflow commit `92d56d1f08a71d56c74d490868bf538fc98b4f6a` to trigger the existing baseline workflow on `rebuild/main`. No Android source or build commands changed. Initial Actions query showed no run yet; compilation, APK and tests remain unverified. Check the push run for that exact SHA before attempting further retriggers. Handoff-only updates are excluded by the workflow filter.

## Baseline SDK setup fix — 2026-12-03

- Run 47101721093 failed before compiling: `sdkmanager: command not found` (exit 127). Checkout and JDK setup succeeded. No APK or tests produced.
- Commit `1e2ecba992e9b3bcb320e61f75daa495186c61a0` adds `android-actions/setup-android@v3` before the SDK installation and explicitly checks that sdkmanager is available. The push triggers a fresh baseline run; no Android application source changed.
- Verify build, APK artifact and tests from the new commit before proceeding to app identity/signing. Other upstream checks on the prior run were cancelled.

## Baseline preinstalled SDK fix — 2026-12-03

- Run 47102802273 failed in android-actions/setup-android@v3, before compilation. Logs confirmed preinstalled command-line tools 20.0 at /usr/local/lib/android/sdk/cmdline-tools/latest; the action downloaded version 16.0 and failed installing obsolete package 'tools'. No APK or tests produced.
- Commit 32c68924bf852c63e780c9697e6596765e91e5e1 removes the setup action, resolves the existing SDK root, validates the executable and invokes sdkmanager by its absolute path only if platform 36 is absent. It exports SDK environment variables and checks android.jar before Gradle. No application source changes.
- Verify the new push run, APK and tests; do not assume success until confirmed.

## Validated upstream baseline — 2026-12-03

- Push commit `32c68924bf852c63e780c9697e6596765e91e5e1`, Actions run [47104398609](https://github.com/kd40000-dot/Noesis/actions/runs/47104398609), job 144246214832: completed successfully. Preinstalled Android SDK fix verified.
- `:AnkiDroid:assembleFullDebug` succeeded (6m 15s); `:AnkiDroid:testFullDebugUnitTest` succeeded (16m 10s). APK artifact [15717314400](https://github.com/kd40000-dot/Noesis/actions/runs/47104398609/artifacts/15717314400), unit test reports [15720227534](https://github.com/kd40000-dot/Noesis/actions/runs/47104398609/artifacts/15720227534), both expire 2026-12-17. Conflict scan passed. Independent upstream emulator, unit-test and code-quality workflows were cancelled; emulator/device validation and full quality checks remain outstanding. Exact test counts and APK contents/signature were not independently inspected.
- Baseline is unchanged upstream application code and uses upstream debug identity, not Noesis IDs or permanent signing. Next implementation milestone: Noesis identity/branding, isolate manifests/provider authorities/data directories, configure versioning and signing securely, then build/test both variants.

## Noesis identity implementation checkpoint — 2026-12-03

- Atomic source commit `97d8c0f5b4ffacadaeaf2daa54d7ba44dbe8f7b1` selects production/development via Gradle property `noesisChannel` (production default). Release IDs: `io.github.kd40000_dot.noesis`, `io.github.kd40000_dot.noesis.dev`; local debug builds add `.debug` and use test-only signing. Kotlin namespace retained. Version name 0.1.0-alpha.1; base versionCode 22504001, seeded above upstream 22503300 to preserve existing version-code migration assumptions and upstream bump validation. Independent subsequent version stream; ABI-specific offsets retained pending release validation.
- Added Noesis display names, preliminary N-mark launcher icons with distinct production/development colors and About branding/upstream version. Retained upstream attribution. Full text/links/telemetry branding audit still required before public release; shared standard import/deep-link filters intentionally not removed at this stage.
- Namespaced provider authority/permission constants in the API module and manifest permissions, and namespaced Tasker sync action. Default public storage paths now include context.packageName as a parent, isolating both default and additional profile directories from upstream and each other; app-private paths remain Android package-specific. Updated existing storage test expectation. Custom paths, restored preferences and other hard-coded identifiers still require comprehensive audit/device validation. Never point multiple installed variants at the same live collection or test with the user's real collection.
- Added separate release signing environment inputs (`NOESIS_PROD_*`/`NOESIS_DEV_*`) and removed the upstream public fallback release key. Partial signing input fails; without credentials release output is unsigned and must not be distributed. Signing guide: `docs/noesis-signing.md`. Actual keys and GitHub secrets not created/provisioned; no permanent signed APK or release yet. Do not use upstream publishing workflows for releases.
- Push triggered workflow [47117959405](https://github.com/kd40000-dot/Noesis/actions/runs/47117959405), initially in progress. Existing CI currently builds/tests production debug only; it is not the previously validated unmodified baseline run. Need confirm compilation and unit tests, add release manifest and both-channel artifact/package/permission checks, complete isolation and version/branding audits, and provision signing securely before release distribution.

## First Noesis identity CI result — 2026-12-04

- Run [47117959405](https://github.com/kd40000-dot/Noesis/actions/runs/47117959405), source commit 97d8c0f5b4ffacadaeaf2daa54d7ba44dbe8f7b1: SDK setup and production debug APK compilation succeeded (7m 36s); unit tests failed (2722 total, 1 failed, 83 skipped, 2638 passed). Conflict scan passed; independent emulator, unit and code-quality workflows cancelled.
- Failure: IntentHandlerTest.syncIntentReturnsSync expected SYNC but got DEFAULT_START_APP_IF_NEW. The old test uses the upstream com.ichi2.anki.DO_SYNC action, which the identity commit intentionally replaced with the package-specific action. Update the test for the new contract and verify obsolete/other-variant actions do not initiate sync; do not restore the shared action merely to pass the test.
- APK artifact 15727840980 and test report artifact 15731243320 exist until 2026-12-17. Debug-only, not a validated release. No application fix made during this check.

## Sync intent regression tests — 2026-12-04

- User confirmed the first branded debug APK installs and runs. This is a user-reported smoke test, not yet comprehensive coexistence or collection validation.
- Test-only commit `b90b3b49692107b83ea186b4bc53c4016f0c5ca8` updates IntentHandlerTest.syncIntentReturnsSync to use BuildConfig.APPLICATION_ID, adds rejection tests for official/legacy AnkiDroid sync actions and all other Noesis production/development/debug IDs. Negative assertions expect the existing default launch behavior rather than SYNC. No production code change; no test removed or skipped.
- Push triggers CI; check test result for this exact commit before declaring the regression resolved. Both-channel CI and permanent signing remain outstanding.

## Two-channel CI and signing candidate pipeline — 2026-12-04

- User opted to skip reinstalling the test-only update; existing installation/launch smoke test is sufficient for now. Carry the updated sync regression tests into the next CI build.
- Commit `c0cba5f34a2215508a9760ec187a1259354a1dee` replaces the single-channel baseline workflow with a Noesis CI matrix for production and development. Each job builds debug APKs, checks application ID, version, debuggable flag, provider authorities, database permission and sync action via tools/verify_noesis_apk.py, runs the application unit tests, then builds and checks an unsigned ARM64 release APK. Only debug artifacts and test reports are uploaded from push CI. New run [47300817598](https://github.com/kd40000-dot/Noesis/actions/runs/47300817598) is in progress; previous sync test-only run 47300235275 was also in progress when checked. No new application runtime behavior changed.
- Added manual signed-candidate workflow `.github/workflows/noesis_signed_candidate.yml` for `rebuild/main` only. Separate protected GitHub environments noesis-development/noesis-production supply keystore and passwords; public fingerprint variable pins expected certificate. Temporary key cleaned up, no Gradle configuration cache, signed universal APK verified and checksummed before artifact upload. No automatic release publishing, no secrets in ordinary push CI. Universal APKs chosen for eventual distribution to avoid ABI-dependent versionCode downgrade issues.
- Owner must generate and back up separate permanent keys locally, configure environments/secrets and public fingerprints, and make the validated integration branch the default (or establish an equivalent trusted dispatch entry point) for manual workflow dispatch. Current connector cannot provision secrets or change default branch. Instructions in docs/noesis-signing.md. Never share keys in chat or commit them. No keys generated or provisioned, signed workflow not run, no release published. Cross-release versionCode monotonicity checks and guarded GitHub Releases/Obtainium publishing remain pending. Device coexistence and upgrade validation remain pending.
- Both-channel CI checks and signed workflow are newly authored and unverified. Next check CI, resolve failures, provision development signing, and validate the first signed development APK before feature implementation.

## Development signing certificate — 2026-12-04

- Owner supplied the public SHA-256 certificate fingerprint for the locally generated Noesis Dev signing key (alias noesis-dev, planned PKCS12 keystore noesis-dev.p12): `85:E9:A6:D2:DF:9A:F9:30:E9:5F:32:E9:91:2A:B3:59:ED:64:8F:2F:1C:2E:5A:D4:70:E3:E6:9C:45:A9:BF:EE`.
- Public fingerprint recorded for future verification. Private key and passwords remain with owner; no credentials received or provisioned. Owner still needs encrypted backup, environment secrets and CERT_SHA256 variable, and manual workflow availability. No signed APK has yet been verified against this fingerprint.

## Development key provisioned; CI follow-up — 2026-12-04

- Owner reports backup to Ventoy exFAT flash drive (PKCS12 itself password-protected, drive not encrypted), and all four noesis-development environment secrets plus CERT_SHA256 configured. Credentials were not read or independently verified; no signing attempt yet.
- Test-only run [47300235275](https://github.com/kd40000-dot/Noesis/actions/runs/47300235275) succeeded, including application unit tests after sync intent regression changes (Gradle test task BUILD SUCCESSFUL, 13m 16s).
- Both debug channels compiled in run [47300817598](https://github.com/kd40000-dot/Noesis/actions/runs/47300817598), but manifest verifier falsely rejected the observed exact debug-only LeakCanary authority com.squareup.leakcanary.fileprovider.<applicationId>. The provider is package-specific. Unit tests and unsigned release compilation were skipped in that matrix.
- Fix commit `722c076ef8911b1ecc46ce52b6ae13b4e673ec00` allows only that exact authority in debug builds; all other authority checks unchanged. Fresh matrix [47309086451](https://github.com/kd40000-dot/Noesis/actions/runs/47309086451) in progress.
- Repository default remains legacy main. Connector exposes no workflow_dispatch or default-branch update operation. Owner must switch default to rebuild/main (preserve legacy main), or establish trusted dispatch on default branch, then manually run Noesis signed candidate for development on rebuild/main after CI passes. Do not use any key for unvalidated code. No signed APK produced yet.

## Default branch switched; debug permission isolation fix — 2026-12-04

- Owner switched default branch to rebuild/main; GitHub repository metadata independently confirms it. Signed candidate workflow 440751314 is active. Legacy main is not deleted. Connector has no manual dispatch operation.
- CI run 47309086451 compiled both debug channels but failed the next manifest check: both requested the old com.ichi2.anki.debug.permission.READ_WRITE_DATABASE alongside the intended package-specific permission. The old request came from api/src/debug/AndroidManifest.xml. Commit 9495bbb519955382b2d9a9c01b0d0dfcbf45107d removes the redundant upstream permission; main API manifest already requests the correct variant permission. Existing strict manifest checks unchanged. Both channels must pass CI before signing; no signed APK produced.
- Once CI is green, owner can manually dispatch Noesis signed candidate from Actions, branch rebuild/main, channel development. Development credentials are owner-confirmed configured but not verified by signing yet.

## JetBrains JDK API rate limiting — 2026-12-04

- Run 47315746095 production job failed during setup-java@v4 with GitHub API rate limit exceeded for the runner IP. Development was compiling when checked. Not a signing failure or application compilation failure.
- Known upstream issue actions/setup-java#1221 documents JetBrains discovery ignoring the token input unless GITHUB_TOKEN is explicitly exported. Commit `0444d7dcba6cb27027936e55c708228ebcdae4a1` upgrades setup-java to v5 and explicitly supplies the automatically issued read-only GitHub token as a step-local environment variable in both Noesis CI and signed-candidate workflows. No personal token or new signing secret required. New CI run must verify the fix; signing remains gated on green CI.
- Existing upstream workflow definitions remain unchanged. No application source changes.

## Two-channel debug validation passed; release lint blocker — 2026-12-04

- CI run [47316348631](https://github.com/kd40000-dot/Noesis/actions/runs/47316348631), commit 0444d7dcba6cb27027936e55c708228ebcdae4a1: both jobs completed JDK and SDK setup, built debug APKs, passed the strict APK manifest verifier for all four ABI outputs per channel, uploaded debug APKs, passed application unit tests and uploaded reports. Conflict scan passed. Independent upstream lint/unit/emulator workflows cancelled.
- Both unsigned release builds failed at :AnkiDroid:lintVitalFullRelease with one UnusedResources error for R.mipmap.ic_launcher_round (reported at mipmap-hdpi/ic_launcher_round.png). Our rebranding redirected the manifest away from the original round icon. Remove obsolete round-icon resource variants after checking references; retain strict lint and current Noesis branding. Release manifest verification skipped. No signed APK yet.
- Production unit test task succeeded in 15m 55s; development in 17m 31s. JDK rate-limit mitigation and debug manifest permission fix verified by this run. No runtime fix committed during status check.

## Release round-icon resource cleanup — 2026-12-04

- Commit `0a9d1bc7189a786285b24aa86a4e7dcca89bb43f` deletes six unused upstream ic_launcher_round resources (five density PNGs and adaptive XML). All repository Android manifests checked: the only roundIcon attribute points to @drawable/noesis_launcher. GitHub code search returned no ic_launcher_round references, although search indexing cannot establish exhaustiveness; release lint independently identified this resource as unused.
- Existing Noesis icons and strict lint configuration unchanged. No signing material changed; no new install required. Push triggers both-channel CI; verify release lint, APK assembly and release manifest checks before manually dispatching signed development candidate.

## Release compilation passed; CI efficiency and verifier regression tests — 2026-12-04

- Run [47322058645](https://github.com/kd40000-dot/Noesis/actions/runs/47322058645) passed both debug builds, debug manifest verification, application unit tests and unsigned release compilation (including strict lint). Both failed only the last release verifier step because the same package-scoped LeakCanary authority exists in release; upstream AnkiDroid/build.gradle declares implementation libs.leakcanary.android, not debugImplementation. No release APK artifact was retained by that run. User expressed frustration with repeated 30+ minute validation loops.
- Commit d86b6698bb999c3551174647ad6e12dde7a33174 permits the exact LeakCanary authority for both build types while retaining the other identity checks. Extracts pure manifest verification and adds seven SDK-independent regression tests covering four identities and foreign library authority, database permission, sync action, incorrect package/debuggable and ABI version code.
- CI now runs the lightweight verifier tests before Android jobs; separates debug/test and release jobs for parallel execution, adds Gradle cache setup, uploads unsigned release APKs before verification and runs release verification in independent jobs. Pushes changing only the verifier, its tests, CI workflow or HANDOFF skip redundant debug build/unit tests (manual dispatch or any other changed file triggers full checks; unavailable diff falls back to full). Repository is public so unauthenticated shallow fetch of previous commit is possible. Release verification still requires fresh actual APKs; no source app changes in this commit. First run [47327891887](https://github.com/kd40000-dot/Noesis/actions/runs/47327891887) started, results pending. Cache benefit and faster scope not yet measured. Once actual release manifests pass, owner can dispatch signed candidate for development; previous full application tests already passed on unchanged app source. No signed APK produced yet.

## Both-channel release validation passed — 2026-12-04

- Optimized CI run [47327891887](https://github.com/kd40000-dot/Noesis/actions/runs/47327891887), commit d86b6698bb999c3551174647ad6e12dde7a33174: preflight passed, redundant application debug/test matrix correctly skipped, both unsigned release compilations and separate actual APK manifest verification jobs passed. Development artifact 15839456015 and production artifact 15838366755, unsigned only, expire December 18. Prior full application tests passed on unchanged application source in run 47322058645.
- Development signing is now cleared for owner manual dispatch: Actions > Noesis signed candidate > Run workflow > rebuild/main > development. Environment configured per owner, default branch confirmed. No new application changes required before dispatch; do not install unsigned artifacts. Connector does not provide manual workflow dispatch. First permanent signature and installation/upgrade verification still pending.

## Development key cryptographically verified; signer-report parser fix — 2026-12-04

- Manual signed run [47330547415](https://github.com/kd40000-dot/Noesis/actions/runs/47330547415) successfully built universal release in 8m04s. Actual APK manifest passed for io.github.kd40000_dot.noesis.dev, version 0.1.0-alpha.1, versionCode 22504001. apksigner verified APK Signature Scheme v2, one signer, CN=Noesis Development, RSA 3072, certificate SHA-256 85e9a6d2df9af930e95f32e9912ab359ed648f2f1c2e5ad470e3e69c45a9bfee, exactly matching owner's pinned fingerprint. Secrets are validated by successful signing.
- Job failed only because shell parser expected "Signer #1 certificate SHA-256 digest:" while current build tools emit "V2 Signer: certificate SHA-256 digest:". No artifact uploaded, runner output unavailable for installation.
- Commits 3e07c4a16ba3a267cd8ce6f7572c839631249418 and f0bfe808951a55aebb84cfcb6df1dff1159cbc75 replace fragile shell matching with Python parser supporting both formats, exactly one signer and all observed certificate digests matching pinned identity. Eight equivalent parser cases run locally and passed; repository self-tests run before Gradle in signed workflow. Cryptographic apksigner exit and manifest checks retained. No application changes. Signing-only commits deliberately use [skip ci] to avoid another unrelated application matrix, manual dispatch unaffected.
- Owner must manually dispatch a NEW Noesis signed candidate run on rebuild/main, development (not rerun old commit). APK download and device installation/upgrade testing still pending; production signing not configured.

## First permanently signed development candidate delivered — 2026-12-04

- Manual workflow [47359361530](https://github.com/kd40000-dot/Noesis/actions/runs/47359361530), source 0b5acd58989955cb21ceb91e2d11c2f85692e2c1, completed successfully: certificate parser self-tests, universal release assembly, APK manifest identity and pinned certificate verification, artifact upload all passed.
- Download [artifact 15854033751](https://github.com/kd40000-dot/Noesis/actions/runs/47359361530/artifacts/15854033751), noesis-development-signed-candidate, 49,535,680 bytes ZIP, expires 2026-12-18 15:06 UTC. Contains noesis-development.apk and SHA256SUMS.txt. ZIP artifact digest sha256:0a476ff3428a5983ebbaf85468216c554ec87ef03a110e1566bae6c5d2730b8d (not APK digest).
- Development application ID io.github.kd40000_dot.noesis.dev, version 0.1.0-alpha.1, base code 22504001. Permanent development certificate verified by CI. Device installation, actual data persistence and upgrade testing still pending; production signing not configured. Do not remove prior app or debug package to install this distinct application ID. No public GitHub Release yet.
- Next: owner installs signed candidate and smoke-tests with disposable collection, then validate next signed higher-versionCode update with retained collection before relying on permanent upgrade path. No new application changes made during build check.

## On-device signed development candidate validation — 2026-12-04

- Owner reports the app upgraded on device and functions correctly after installing the signed development candidate from run 47359361530. Device smoke test therefore owner-confirmed successful.
- Exact preceding installed package/version, retained collection contents and whether this was a versionCode-increasing update were not separately documented. Do not equate this report with a controlled same-package, same-certificate, increasing-versionCode collection-preservation test. Verify that explicitly with the next signed development feature build rather than spending another build solely on version increment.
- Permanent development signing and signed APK delivery are validated. Production key generation/provisioning and release distribution remain pending; feature implementation can proceed on development channel without production credentials.

## Stage 1: collection and per-deck settings foundation — 2026-12-04

- Commit be473f9dffa5895d2b50c14290c1d410249a9143 introduces InheritedBooleanSettings and AnswerNormalizationRule under AnkiDroid/src/main/java/com/ichi2/anki/noesis. Uses native Collection.config JSON for global defaults and namespaced per-deck legacy JSON metadata (noesis.answerNormalization.v1) via decks.updateDict; no schema changes or shared preset mutation. Call on collection-owning thread via withCol. Explicit true/false overrides persist even if equal to current global; individual reset removes a key, group reset removes only that group's metadata. Missing/deleted decks read global defaults, writes reject missing/filtered decks. Card resolution uses upstream Card.currentDeckId() (original deck for filtered cards). Child decks inherit global, not parent.
- Catalogue includes master enable and the 12 candidate normalization rules, all default false for conservative explicit opt-in; actual transformation ordering and rules not yet implemented. No reviewer behavior changes, no settings screen yet. Audio choice settings will need non-boolean typed support when implemented; no speculative infrastructure added.
- Nine Robolectric regression tests cover global inheritance, shared presets, sticky explicit overrides, resets, parent independence, native metadata round trip/rename, deletion, card original-deck selection, opt-in. Actual backend preservation of custom deck JSON is a hypothesis pending CI; verify sync, full export/import, backup/restore, persistence after reopen and actual filtered deck lifecycle separately. Do not promise sync compatibility yet. If backend drops unknown metadata, revise storage before UI/reviewer integration.
- Push triggers full application CI because source code changed. No version bump or signed build yet because this is internal foundation only; next user-installable feature milestone should bump version and explicitly test collection preservation. Next implement native global and individual-deck settings UI once storage passes, then normalization evaluator. Production signing deferred.

## Stage 1: native normalization settings UI — 2026-12-04

- Previous run [47362514933](https://github.com/kd40000-dot/Noesis/actions/runs/47362514933) passed all seven jobs, including debug/unit-test matrices and unsigned release manifests for both channels. The first collection/deck storage implementation and its nine regression tests passed CI.
- Commit 61705626874b2d9c1fff5b7b0515491958395722 adds a native AnswerNormalizationSettingsFragment using existing AndroidX SettingsFragment/PreferenceScreen, resource-backed switch labels/keys and global Settings header, search indexing and tablet header mapping. Normal deck's existing Deck options toolbar overflow exposes Answer normalization, opens the same native fragment with the selected deck ID. Filtered deck options are not modified; cards resolve their home-deck defaults.
- Nonpersistent switches read/write collection settings only on withCol; values rendered after commit, edits serialized by disabling controls while loading/saving. Deck switches show inherited/overridden summary; separate Reset rows appear only when overridden, Reset all clears this deck's normalization group only. Global switch edits do not clear explicit overrides. Error leaves stale controls disabled. Page explicitly says normalization evaluation is not implemented yet; no grading/scheduling changes. Standalone host already applies insets. Initial English resources fall back for other locales.
- Commit 27adbaa0f6bcb5024405a5c5843011573950b502 adds three Robolectric UI tests for global switch persistence, sticky override and reset, reset all, and stable reset row keys. Full CI on this commit pending. The previous UI-only run may be superseded by this run due to cancellation policy.
- Next: verify UI compilation/regression tests, then implement deterministic normalization engine with tests (Unicode, whitespace, complete comparisons, empty normalized inputs), wire native typed-answer comparison only under opt-in, then bump version and deliver signed candidate to test UI, grading and controlled upgrade. Do not promise sync/backup/export compatibility yet. Actual UI/device navigation and localization pending; per-deck section lives in toolbar overflow rather than upstream web editor itself. No new signed candidate or version bump in this stage.

## Native normalization UI validation and resource conventions — 2026-12-04

- Run [47401261608](https://github.com/kd40000-dot/Noesis/actions/runs/47401261608) compiled both debug variants. Each unit suite ran 2,736 tests: 2,652 passed, 83 skipped and one failed (PreferencesAnalyticsTest, missing explicit classification for the 14 new preference keys). Both release builds failed strict lint with 14 PreferencesTitleMaxLengthAttr errors; no Kotlin compile errors reported.
- Fix: add maxLength="41" to all 14 normalization title strings and explicitly classify the 14 new keys in PreferencesAnalyticsTest.excludedPrefs. No new keys added to runtime analytics allowlist; the existing upstream screen/tap analytics behavior is not changed by this patch. No normalization logic or scheduler changes.
- Re-run CI to verify lint, all application tests and release manifests. Do not sign a new candidate until normalization functionality and the corrected UI are validated.

## Native normalization settings CI validated — 2026-12-04

- Run [47412499919](https://github.com/kd40000-dot/Noesis/actions/runs/47412499919) on commit e174a8e1a81b2ca6a1b4abaeffdb6820755f6554 completed all seven jobs successfully: preflight, both debug/unit test matrices, both release compilation/lint and both release manifest verification jobs. The title maxLength and analytics classification fixes are validated. Native settings storage and UI automated validation complete.
- Next: implement deterministic answer normalization engine and regression tests, then integrate opt-in native typed-answer comparison. No signed release or device UI test yet. Retain upstream comparison behavior when disabled. Sync/export/backup compatibility still pending. No application changes made during this status check.

## Signed distribution and version-code migration — 2026-12-04

- User reported INSTALL_PARSE_FAILED_NO_CERTIFICATES when attempting update; screenshot showed alpha.1 with versionCode 322504001, consistent with unsigned ARM64 CI output. Latest CI contained no signed candidate. Exact attempted APK not inspected; do not uninstall or change key.
- Move to 0.1.0-alpha.2, base 22504002, uniform release code 422504002 (fixed +400000000 for every release output, above highest legacy split 422504001). Debug stays base with separate package ID. Manifest verifier now requires exact code, tests reject older codes and old split offset. No scheduler or grading changes.
- Internal CI unsigned artifacts now have .apk.unsigned suffix and INTERNAL-DO-NOT-INSTALL name, restored to .apk in verification job; debug artifacts explicitly test-only. Historical artifacts unchanged.
- Manual signed candidate workflow retains existing signing and cert verification, adds release metadata, tests and optional publish (default true), separate least-privilege publishing job without signing secrets. Publish verified universal APK and checksums to channel-specific GitHub Release, development prerelease, duplicate tags and non-increasing version codes rejected against all channel releases. No release published yet. Public repository; publishing makes APK public. Production key still unconfigured.
- Next: CI verify new version and workflow, then manually dispatch development signed candidate with publish enabled. Validate update in place with existing collection; no uninstall. Normalization engine remains next feature stage.

## Version-code migration CI passed — 2026-12-04

- Run [47439333636](https://github.com/kd40000-dot/Noesis/actions/runs/47439333636), source bab45bec65cea2f01b61530dd20b7b6bbca05569, passed all seven jobs, including both release manifest verifications under the uniform 422504002 release version code (alpha.2), both debug/unit test matrices and preflight. Internal unsigned artifact separation verified by successful release verification jobs.
- Follow-up 3957b22e6abbf4db8b1ea705363f623f3326b8cc rejects pre-existing Git tags even when no corresponding release exists; publishing path itself remains untested. No application changes in follow-up.
- Owner can now dispatch a new Noesis signed candidate workflow on rebuild/main, development, publish enabled. Connector has no workflow dispatch operation. Verify release upload and update on device with retained collection before declaring distribution milestone complete. No production key yet; no new signed release generated during this status check.

## Alpha.2 on-device installation confirmed — 2026-12-05

- Owner reports the new app installed and runs. Asked what differs from base AnkiDroid. Provided device validation checklist for global Settings > Answer normalization, normal deck Deck options toolbar overflow > Answer normalization, inheritance, sticky overrides, individual/group reset, persistence and existing collection retention. Normalization engine still not implemented; reviewing should retain upstream behavior.
- Installation/launch confirmed by owner; specific settings UI and retained collection data not yet confirmed.

## Next milestone

Validate both-channel Noesis CI, including updated sync intent tests and release manifest checks. Provision separate permanent signing identities securely, enable manual signed-candidate dispatch, verify development APK install/upgrade and collection isolation. Complete guarded publishing and versionCode checks before public release; then implement approved functional features. No custom answer/API features have been implemented yet.
