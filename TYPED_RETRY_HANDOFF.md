# AnkiDroid Typed Retry — Maintained Branch Handoff

Updated: 2026-12-02

## Source

- Repository: kd40000-dot/Anki-Android
- Maintained branch: chatgpt/typed-retry-andors-provider
- Rollback branch: checkpoint/typed-retry-before-missing-character-fix-2026-12-02
- Source app package: com.ichi2.anki.retry; built via .github/workflows/build_typed_retry_apk.yml
- Game integration source is separately maintained in kd40000-dot/AndorsTrail-Anki-Combat main. Never use historical game overlay from this repo.

## Current issue and change

A user Android screenshot showed typing an incomplete answer to "List devices currently connected to the ADB server, including device details". Expected command: `adb devices -l`; incomplete matching prefix `adb devices` was marked `ANKI_CORRECT` despite omitted `-l`.

Root cause: card-retry-v2/back.html interpreted presence of `.typeGood` and absence of `.typeBad` as correct, but Anki also uses `.typeMissed` for omitted characters. Native JS API accepted that false positive.

Fix in this change:
- Card back checks `.typeMissed` and returns WRONG for matching prefixes with omissions. Preserve untouched blank-answer exemption on the very first exposure (reps == 0) and previous wrong → retry behavior.
- Add native comparison safety in TypeAnswer.kt using CollectionManager.compareAnswer to independently veto false-positive JS `correct` reports if `typeMissed` or `typeBad` appears (or no matching `typeGood`). This protects **existing imported card templates** that still contain the old script. On native correction, AbstractFlashcardViewer.kt rewrites the displayed marker to ANKI_WRONG and stores wrong for retry logic.
- Add Kotlin comparison tests and an executable no-dependency Node test harness for the actual back.html script. The typed-retry APK workflow runs the Node regression check before the Android build.

## Release state and follow-up

**Source fix commit:** [52cea019](https://github.com/kd40000-dot/Anki-Android/commit/52cea01999526cfc225fcbe9529dcd18b6ea24ed), based on maintained branch HEAD `95d8b652`. A GitHub Actions run did not appear immediately after the source commit; build success is **not yet confirmed**. The user's device is not yet retested. Confirm the latest branch SHA, Actions run and APK artifact, then update this file and the game HANDOFF.md with exact provenance. Existing user decks do not automatically update their stored back templates; the native safeguard should protect the installed deck when the NEW custom AnkiDroid Retry APK is installed. The standalone new back.html is also available for explicitly updating card templates.

User device regression: typed `adb devices` when expected `adb devices -l` must produce ANKI_WRONG; then a true complete answer must produce ANKI_CORRECT. Verify Again/retry persistence after eventually entering the correct answer and the card's actual scheduling interval.

The full AnkiDroid source and the card template remain separately versioned; do not assume changing this repository retroactively edits already-imported cards. Do not promise that merely updating the GitHub HTML will fix a deployed deck.

## Change maintenance

On any subsequent AnkiDroid Retry code/template/build change, update this file and the canonical game's HANDOFF.md with meaningful state, exact commit and build details, outstanding device tests and new bugs. Preserve provider Binder UID allowlist for com.gpl.rpg.AndorsTrail.dev and avoid changes to canonical game source while fixing provider issues.

## 2026-12-02 build trigger status

- Source and regression tests committed as `52cea019`. The configured `build_typed_retry_apk.yml` includes push on `chatgpt/typed-retry-andors-provider`, but the Actions API has **not yet shown a run for this new commit**. Do not return an older October APK as fixed. If CI stays absent, examine GitHub Actions permissions and workflow triggering; no evidence of a compiled replacement exists yet.
