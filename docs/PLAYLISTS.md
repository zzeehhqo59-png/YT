# Phase 5B.2 — Local custom playlists

Version 0.5.2, versionCode 8. Production ID and signing certificate unchanged.
- Profile > Playlists: create, rename, delete (confirmation), first-video cover, video count.
- Watch > Save to playlists: select multiple lists, create with the current video, toggle membership.
- Reorder with up/down actions. Playback opens one video; continuous playlist queue is deferred.
- Room v2 adds playlists and playlist_videos (composite membership key and cascade deletion). Migration 1→2 adds tables/index only; no destructive migration. Existing four tables remain unchanged.
- Playlist UUID stable; duplicate names allowed, duplicate membership disallowed. All writes use the existing serialized queue and atomic transactions. Renaming, membership and order changes update the playlist timestamp monotonically.
- Backup JSON v2 adds playlists (including ordered videos); v1 imports remain supported. v2 is not readable by v1 readers. Newer whole playlist wins by updatedAt, ties keep local; deleted playlists can return from an old backup (no tombstones). Limits remain 16 MiB and 20,000 total rows including playlist entries. No media/stream URLs.
- Tests: instrumentation CRUD, order, duplicates, cascade, backup v1/v2, conflict, and a migration fixture based on retained v1 schema SQL. CI compiles instrumentation tests; execution and actual signed in-place migration still need confirmation. Retain actual generated v2 Room schema from CI before next migration.
- Accepted baseline: owner confirmed production v0.5.1 device checks; signed APK run 48948126417, commit 0b73c20.
- Future: persistent cache, subscription feed/groups, recommendation, Shorts, queue and playback enhancements.
