# YT v0.9.4 — Stability update (versionCode 26)

Scope: repair confirmed problems from the independent v0.9.3 audits without changing the app ID, signing identity, database version, local data, or separate Home/Explore routes. No extractor concurrency rewrite or R8 changes in this release.

## Changes
- Library backup v5: bounded valid JSON envelope of v4 chunks, 100,000 records / 96 MiB total; individual chunks remain bounded at 20,000 records / 16 MiB. History/saved/subscription/search rows are chunked at 256; each playlist/group stays intact. Strict UTF-8/depth checks and count validation. Reads legacy v1–v4. Export validates and stages before opening destination; restore still merges in a transaction. Large restore retains typed records in RAM; this is not an unlimited backup or a complete settings/downloads backup. Do not edit/reformat the v5 envelope or expect older app versions to read it.
- Library writer: ordered process-scoped queue does not discard explicit actions at 64 pending requests. Adjacent checkpoints for the same video are coalesced, without crossing an explicit action barrier. No automatic history deletion.
- SAF archives: v2 adds SHA-256 per track, verifies destination before publishing and deleting private staging; legacy v1 remains readable with size checks. Explicit restore verifies v2 content; startup uses metadata/size checks to avoid reading every video; existing private copies are deleted only after content comparison. Independent directory failures and per-item migration errors do not stop other records. Invalid recovered artwork/channel URLs are rejected. Detach a shared record without deleting files if the old folder is inaccessible; preserve usable private copy. Selecting a new folder still requires detaching old shared records and pausing active work. Detached records may return if the same folder is scanned again.
- Downloads: worker contention retries instead of waiting on the serial mutex; separate transfer/foreground retry count and linear backoff. Progress stays in memory between durable status changes; partial files/strong validators still support resumption. Android 13+ notification permission requested from the download action; denial does not block downloads. Wi-Fi preference stays in settings.
- UI: reserve Back-button space in channel Shorts. Preserve known short-form metadata through regular playback, queues and downloads; do not infer Shorts from duration alone.
- Room schema v3 copied from CI artifact 16717180424, Git blob 7cdc88f96876e44737ad76af3e8f196e165efee7 (byte-identical). CI now runs database instrumentation on API 35 emulator and checks tracked schemas. Regression tests include >20k history round trip, truncated backup, legacy read, checksum format and recovered URL validation.

## Acceptance on real Android
1. Install over 0.9.3; verify history, saved items, playlists, groups and downloads survive.
2. Export/import old and large library; test truncated and malformed files, repeated merges and cancellation.
3. Test recovery with a good and a broken archive, revoke SAF grant, detach inaccessible metadata, choose a new folder, regrant original and restore. Never uninstall until existing downloads have been verified in the shared folder.
4. Download several clips on slow Wi-Fi, pause/resume, deny/grant notifications, switch networks, restart process; verify correct status, checksum and offline playback.
5. Open channel Shorts and regular playback of a known Shorts item; verify navigation and metadata.

## Deferred
GitHub signing protection and dependency CVE scan are a separate maintenance task; no secret changes here. Extractor scheduling, feed pagination, history/RAM optimizations and R8 experiments belong to the performance release. Complete device acceptance and security scan are still required; passing CI is not proof of all runtime behavior.
