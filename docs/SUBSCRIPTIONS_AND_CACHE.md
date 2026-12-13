# v0.6.0 — Phase 5B.4

Owner confirmed testing v0.5.4; signed run 49007150359. This candidate keeps the production ID and signing identity, increments versionCode to 11. Existing data must be kept; Room 2 -> 3 adds only subscription_groups and subscription_group_members. Backup v3 includes groups and membership; v1/v2 import remains supported. Unsubscribe cascades membership only. Deleting a group does not unsubscribe. Newer group timestamp wins, equal local retained; deleted groups may reappear on old backup import, as with playlists. No destructive migration.

## Subscriptions
- Local channels, user groups (multi-membership), editable names, member selection, delete confirmation, channel directory and filter chips.
- Chronological sort from NewPipe DateWrapper timestamp, not localized text; approximate provider dates remain approximate, unknown dates last. Deduplicate video IDs. Only fetched channel uploads included; no server-account sync.
- Eight first-page channels per load; next four channel continuations per later request, up to 50 rows per channel and 300 newest rows in memory. Coverage counter indicates partial feed. Retry failures individually/batched; stop a batch on network/rate-limit errors. Tokens are RAM only. Cache per channel; no duplicate cache per group.
- Recent cached data may be displayed offline; opening playback requires a network.

## Cache
- core:cache shared policy and metadata disk store. Budget = min(64 MiB, usable bytes / 1000, Android cache quota when available). Allocate up to 1 MiB each home/subscriptions and up to 48 MiB images, with headroom; owned caches only, not total application data or OS caches.
- Home 6 snapshot keys, subscriptions 64 keys; up to 50 items per key and 192 KiB per file. Expire by saved timestamp after 24h; touch file modification time for LRU independently of TTL. If over byte budget evict oldest access until <=80% budget. Atomic replace; delete old v1 home format at startup. Maintenance on app start, writes, and memory pressure; no continuous service. Fresh home snapshots avoid redundant first-page requests for 5 min; refresh to renew continuation. All metadata is disposable.
- Single Coil 2.7 image loader: disk LRU cap computed at initialization, 15% bitmap memory cache, clear bitmap memory on trim. Coil 2 disk maximum is fixed for the loader's lifetime; recompute on next process, metadata budget recalculated during maintenance. Coil controls its own eviction, not metadata 80% hysteresis. Search and channel memory caches use shared freshness rule and trim inactive entries. No playback cache or prefetch engine in this phase. Manual clear covers home/subscription metadata and image caches, not library, preferences or current media.
- JVM policy and sorting tests; instrumentation group CRUD, backup and chained migrations. CI builds instrumented tests but does not run them. Signed in-place device test required. Do not claim device acceptance before owner reports.
