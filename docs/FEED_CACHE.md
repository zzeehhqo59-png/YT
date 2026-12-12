# Phase 5B.3 — persistent home feed cache

Baseline: owner accepted all 47 checks for signed production 0.5.2, run 48954540405. This candidate is versionName 0.5.3, versionCode 9, unchanged production package and signing workflow. Room remains v2 and backup format remains v2.

- Home only (including all six discovery categories and Thai/English keys). Existing channel and search memory caches unchanged.
- App-private disposable cacheDir/yt-home-v1; OS may evict it. SHA-256 keys isolate topics/languages. First-page metadata only; no stream URLs, video files, user history, tokens, or backup data.
- Max 120 rows, 512 KiB per snapshot, 12 entries (6 MiB committed data), 7-day hard expiry. Temporary atomic-replacement file adds at most 512 KiB during a write. Oldest written snapshots evicted; malformed entries removed. IO failures logged YT-CCH-001/002 and online feed remains usable.
- Cold entry restores saved first page on IO before requesting fresh data. Cached rows are visible while refreshing, retained on failure. Online refresh renews continuation tokens (not persisted). Existing 5-minute, 8-key RAM cache avoids repeated requests; pagination remains online and is not persisted. Stable video IDs let lazy list retain the visible anchor when available, but an authoritative new page can change order/remove rows.
- Settings > Home feed storage clears only home memory and disk snapshots; confirmation first, cancels outstanding work, serializes deletion with writes. Reopening Home reloads. Coil image caches and other features are not cleared.
- Unit tests exercise roundtrip/restart, language keys, TTL, malformed file, row/byte/entry bounds, replacement, isolated deletion. Device acceptance must verify cold-start, airplane mode, online refresh, cache clear, Mini Player, and in-place upgrade.
- v2 schema inspected from real main CI artifact 16607779998 (ZIP CRC valid): identity e6e974777fbe27de4e6a050a90ac0aa5; old SQL/indices unchanged; Room omits false notNull in generated nullable fields. Schema retained in Git for future migrations. No new database migration in this phase.
