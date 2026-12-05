# Noesis alternative-answer storage v1

## Decision and scope

Store a versioned payload in an ordinary, explicitly provisioned Anki note field named `Noesis Accepted Answers`, with a managed-field description. Keep the primary typed answer and all existing templates unchanged. The field is appended, never the first/sort field by default; it is not sticky. This uses the existing native note/notetype data model, without a new SQLite table, a local-only sidecar, repurposed scheduling metadata, or user-entered delimiters.

The initial owner is **note + typed field**, so reverse cards targeting different fields are independent; templates targeting the same field share its alternatives. This is not arbitrary per-card override storage. Standard non-cloze note types only initially. Cloze and image-occlusion-specific behavior require separate design.

The metadata contains version 1 and entries with exact field name, optional backend field ID, enabled flag and ordered literal alternatives. UTF-8 JSON is stored in a URL-safe Base64 envelope prefixed `noesis-answers-v1:` to avoid HTML interpretation, media references and delimiters in ordinary note fields. Base64 is not encryption. A standard Anki editor can expose the opaque field; standard Anki review uses the primary answer only. Exported notes are expected to carry this ordinary field, but actual package/sync/restore round-trip validation is required before claiming portability.

No arbitrary alternative count limit; ordinary note/backend size limits still apply. Blank values rejected by storage; CSV mapping will omit blank optional cells. Empty enabled set rejected. Disabled entries keep data. Explicit deletion removes only the chosen entry; an empty payload is stored as a blank field.

## Safety and integration

Preparing a note type returns a detached copy; it does not persist schema changes. The future UI must explain the effect, use native note-type schema confirmation (may require full sync), save only after explicit user consent, then reload affected notes. Never auto-migrate existing collections. A reserved-name collision fails rather than overwriting a user's field. Missing managed marker is not a provisioned field. Unknown payload versions or malformed data must not be overwritten. Future editor needs a recovery/error UI rather than treating corrupt data as no alternatives. Field renames/identity changes require explicit recovery/rebinding; no automatic mapping. Where no stable backend field ID exists, exact field name is the only identity guard and deletion/recreation with the same name cannot be distinguished. Revalidate this before allowing production editing.

Write stages only the native Note field; caller saves through normal add/updateNote in the same edit operation. This supports native undo, note deletion and expected sync/export semantics. Alternatives are plain text; audio metadata and rich content are deferred. Evaluation, editor, import and export mapping are not wired at this stage. No scheduling mutation. No user-installable version bump until a usable vertical slice.

## Verification

Native backend tests exercise explicit provisioning, literal Unicode/punctuation/newline round trip, note/field isolation, disable/delete, malformed-data protection, collision and native undo/redo. Pending: package export/import, full collection backup/restore, sync, field identity behavior across notetype edits and package merges, editor save and duplicate/pin behavior.

Added executable native disk-collection portability tests for modern/legacy APKG without scheduling, close/reopen, native collection backup restore and field rename. Results pending CI. This is not a live AnkiWeb synchronization test; merge behavior and recovery for orphaned typed fields remain separate work.

## Editor draft and dialog foundation

The detached editor draft takes the current UI payload, copies the native Note field list, validates the requested changes, and returns a replacement payload without altering the source Note. The native Material dialog edits one typed field, retains rows when disabled, validates blanks and returns a FragmentResult on Apply; Cancel does not emit a result. Its rows and switch survive recreation. Next wire the result to the original native field editor using an explicit session identity (including unsaved note identity), guard schema changes and sticky/type remapping, hide the managed field only when structured recovery/editing is available, and save through the normal native note operation. The dialog is not yet launched from the editor.

## Native note editor integration

The note editor overflow menu exposes Accepted answers on standard text note types. First use requires explicit note-type provisioning consent (possible full sync), with no pending ordinary edits; the managed field is appended through the native undoable operation. The user selects the typed field, edits independent alternatives, and applies to the hidden ordinary field draft; the native Save action persists it. The editor session UUID, original payload, note/notetype IDs and field signature guard dialog results across rotation and stale edits. Managed data is never pinned; note-type switching and copy operations with nonempty managed data are temporarily blocked rather than risk positional remapping. This guard only covers the main note editor, not every external note-type edit or bulk operation. Image occlusion and cloze are excluded. Existing APKG, backup, reload, storage and draft tests passed both CI channels in run 47497805364. Live sync and native editor integration still need validation; reviewer evaluation remains unchanged.
