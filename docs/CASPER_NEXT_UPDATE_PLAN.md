# CASPER Next Update — Attachments, Local Reading, Safe Installation

## Non-negotiable release gates
- Keep applicationId `com.casper.app`; never ship a parallel package as a substitute for an in-place update.
- Preserve Room database and app-private files. Use forward Room migrations only; no destructive fallback.
- Do not publish an APK as an update until its signing certificate SHA-256 matches the installed app's certificate.
- Do not ask the user to uninstall or clear app data.
- Do not put API keys, keystores, or passwords in source control or build logs.

## Workstream A — signing and update safety
1. Identify the signing certificate used by the user's installed APK.
2. Locate the original private signing key or establish a user-controlled secure recovery path.
3. Configure CI to use a stable encrypted keystore secret; fail the release job if the release key is missing.
4. Verify package ID, versionCode monotonicity, certificate fingerprint, and install-over-existing behavior before sharing an APK.
5. Add an export/restore path for conversations, memories, settings, and owned local model files as a fallback, without replacing the signing-key requirement.

## Workstream B — chat attachments
- Add an attachment picker for images, video, and documents using Android's system document/photo pickers.
- Copy selected content into app-private storage with safe filenames, MIME validation, size checks, and cleanup on deletion.
- Persist attachment metadata in Room and link each attachment to its conversation/message.
- Render image previews, video thumbnails/playback, and document cards in the chat.
- Preserve access after app restart; never depend on temporary picker URIs alone.
- Handle permission denial, unavailable providers, duplicate names, low storage, and interrupted copies.

## Workstream C — document reading
- PDF: extract text page-by-page; add OCR fallback for scanned pages.
- DOCX: parse OOXML text, tables, and headings.
- XLSX: parse sheets, rows, cells, and formulas/values with bounded memory.
- PPTX: extract slide text and speaker notes where available.
- TXT, Markdown, CSV, RTF: decode robustly and preserve useful structure.
- ODT, ODS, ODP: parse OpenDocument XML packages.
- Legacy DOC/XLS/PPT: detect explicitly; add a compatible reader only after device-memory and licensing review. Never silently claim support if a format cannot be parsed.
- Keep parsing local by default; ask before sending document contents to any remote model.

## Workstream D — assistant experience
- Let the user ask questions about an attached file, request summaries, locate terms, extract tables, and compare documents.
- Chunk long documents and retain page/sheet/slide references so answers can cite where they came from.
- Keep attachment context scoped to the active conversation and provide a clear remove action.
- Use local inference when capable; clearly explain when a task requires a connected model.

## Workstream E — quality and performance
- Add tests for Room migration 3→4, file-type detection, MIME mismatch, malformed documents, large files, Arabic/French/English text, and cleanup.
- Stream file reads and cap memory use for the target 4 GB RAM device.
- Run unit tests and assembleDebug on every update-branch push.
- Manually verify install-over-existing and data retention on the user's device before release.

## Current implementation checkpoint
- Room schema version 4 adds a dedicated `chat_attachments` table and DAO operations.
- Migration 3→4 is additive and preserves existing messages, memories, and mini-app records.
- UI, file persistence, parsers, and CI signing are still pending; this checkpoint is not a user-installable release.
