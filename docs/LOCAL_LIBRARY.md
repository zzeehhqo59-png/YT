# Local Library — v0.5.0-dev (phase 5A)

Room 2.7.2 + Kotlin KAPT, schema version 1, database yt-library.db. Four tables: watch_history, saved_videos (LIKE / WATCH_LATER independently), subscriptions, search_history. All data is local, not synchronized with YouTube. No credentials, signed stream URLs, or video files in the DB. Artwork URLs are metadata, not offline video.

One process-scoped LocalLibrary, asynchronous Room queries, observable state, FIFO bounded write channel, DB errors reported without query strings or URLs. Writes are best-effort across process termination (the queue is not a disk journal). Watch history only for actual playing sessions, checkpoints every five seconds plus pause/stop/transition. Resume requires known seekable duration, >=5 seconds and <95% completion; reads are time bounded, playback works without history. Deleting history also deletes resume position; no effect on likes, watch later or subscriptions. Search retains up to 100 distinct exact submitted queries, with remove/clear actions. The Subscriptions tab is currently a saved channel directory, not aggregated uploads. Like is local only.

Schema export enabled and uploaded separately by CI. Before changing schema, commit the generated v1 JSON and supply/test explicit migrations. No destructive fallback configured. No migration from older versions is required because no prior DB existed. JVM unit tests cover resume policy. Android instrumented DAO tests cover independent saves, upserts and deletion; CI compiles their APK but does not execute it without a device/emulator. Device verification required.

## Device checks
- Play a seekable public video past 10 seconds, leave watch, open history and resume near the saved position.
- Watch almost to completion, reopen and confirm starts from beginning.
- Like and Watch later independently, confirm lists and remove independently.
- Subscribe from channel, open from Subscriptions, unsubscribe.
- Submit searches, open blank search, reuse/remove/clear recent entries.
- Kill process/relaunch after allowing writes; verify records and settings retained. Do not uninstall. Clear watch history; other lists remain.
- Repeat fullscreen and related video regression; no concurrent playback, no previous video progress assigned to the new one.

## Next increment (5B)
Custom playlists, persistent home feed cache, validated portable backup/restore, subscription upload feed/groups, migration/device tests and signing continuity. Existing CI debug signing is not guaranteed to remain the same across runners. Do not uninstall an install with valuable data to get a new test build. Resolve signing continuity and backup before keeping important data. APK version code increases but signature continuity is independent.
