# YT v0.9.6 — Performance and reliability

VersionCode 28; package, release signing identity, database schema and archive format unchanged.

## Changes
- Serialized NewPipe work retains its priority gate. Coroutine cancellation cancels the registered blocking OkHttp call; no unbounded parallel extractor execution. Metadata response limit is 16 MiB of decompressed bytes. A 12-entry 60-second monotonic LRU stores only summaries, not playback URLs or feed pages. Related, search, and playback still request fresh data.
- Offline transfer cancels its active HTTP call on coroutine cancellation. Numeric, local, bounded diagnostic entries record successful resolution, transfer, and archive phase times; bytes for completed phases are total file bytes, not exclusively network bytes if resumed. No URL, video title, identifier or header is collected by these new metrics. Archive deletion cannot recursively remove a directory named like an archive media file.
- Thai title matching supplements existing word boundaries with bounded trigrams. Internal matching tokens never become inferred search terms. Shorts may derive search terms from previously watched titles under existing learning/exploration policy; this sends search text to the same provider, not raw history or video IDs. Relative watch evidence is a duration-bucket heuristic derived from measured, accumulated media time, not a claim of actual satisfaction or a per-visit model. Existing hard same-channel adjacency constraint, exposure controls, learning reset and disabled behavior remain.
- Shorts search cursors rotate away from exhausted/repeated-token sources and publish useful candidates progressively. Existing serialized provider, bounded candidate pools, and retry cooldown remain. No multiple player instances.
- Personalized Home retains independent continuation tokens for each interest-derived source, round-robin pagination, no public discovery fallback. Feed append uses one dedup pass. Fresh feed behavior retained; no old snapshots reintroduced.
- Repeated recommendation visit metadata writes are limited to 15-second intervals except first visit/completion; measured watch time and actual library resume checkpoints are not throttled by this change.
- PiP parameter updates are keyed to relevant state and successful aspect/auto-enter changes. Cancelled prefetch slots can be recreated. No claim of on-device PiP verification.

## Test and acceptance
Existing Android CI (unit tests, lint, tracked Room schema, Android migration and backup instrumentation) plus new regressions for cancellation, bounded metadata, LRU, privacy-safe timing, archive file ownership, Thai matching, duration baseline, and multi-source pagination.
Device acceptance: update over v0.9.5 without uninstall; verify history/library/download recovery, pause/resume/abort downloads, compare actual transfer/archiving times, Shorts feed variety, rapid swipes, Home load more, PiP, screen-off/background playback. Test only authorized downloadable content. CPU, RAM, battery and speed gains require measured device benchmarks.
 
## Deliberately not bundled
Full history database pagination and index migration, R8/resource shrinking, separate signing/supply-chain hardening and credential/branch-policy changes, aggregate download preflight, playback URL single-flight cache, and higher extractor concurrency require independent verification. No destructive migration, auto-expiry, production-key change, or redundant release build.
