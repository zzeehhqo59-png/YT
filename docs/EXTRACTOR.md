# Extractor + Search — vertical slice v0.2.0-dev

## Dependency
Pinned NewPipeExtractor `v0.27.1` via JitPack, documented upstream release: https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.1 . The supplied ZIP is a separate dev snapshot (f2db882f8b26a696d0829cf4b3d103c328092dc6); the release was chosen to avoid floating versions and snapshot expiry. The source API was compared with the release. Actual artifact resolution and compatibility must be verified by CI; no claim of live operation before the smoke test/device test.

- Version catalog: `gradle/libs.versions.toml`. Only NewPipe-related groups use JitPack.
- `engine:extractor-api` contains YT-owned contracts and typed failures; `engine:extractor-newpipe` owns provider initialization, downloader, mapper and page tokens. No provider types in UI.
- App enables NIO desugaring as upstream README requires for minSdk <33.
- Search uses genuine video-only search; thumbnail, uploader, duration, views if available. First-page memory cache 5 minutes, 12 queries max; continuation objects scoped to query with expiry 15 minutes, 40 max. No query/cookies/signed URLs in diagnostic events.
- Channel uploads, related results and summary contracts are implemented in the adapter, not yet connected to UI or live verified. Home/Shorts/Subscriptions are still foundation screens. No playback, database or recommendation yet.
- Rate limits are displayed, not bypassed. No login or persistent cookies.

## Test
CI runs ordinary unit tests + lint + assemble; optional network test is skipped by default. On a machine with JDK17 and Gradle 8.9 run:
```sh
YT_LIVE_SMOKE=1 gradle :engine:extractor-newpipe:test --tests '*LiveSearchTest' --rerun-tasks
```
A passing compile alone does not prove extraction works. On the APK, tap search at the top, submit a real query, check results and load more, try airplane mode, then restore network and retry. No player in this slice.

## Update procedure
Change the pinned version in the version catalog, run compile and unit tests, then live smoke + device tests. Adapt the provider mapper and bridge when API changes; never silently replace the known-good app. Release signing remains pending, and debug APKs are not guaranteed to install over older CI debug APKs.

## Licensing
NewPipeExtractor is GPL-3.0-or-later. Preserve upstream source and notices; YT integration source is intended to be GPL-3.0-or-later-compatible. Before distribution of a stable release, confirm the project license, complete third-party notices, and provide corresponding source for the exact build and dependency versions.
