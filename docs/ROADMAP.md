# YT — Product requirements and roadmap

Status: planning. No Android application, CI build or live extraction has been verified yet.

## Product
- Native Android; familiar earlier YouTube-style UI with modern details.
- Four bottom tabs: Home (หน้าแรก), Shorts, Subscriptions (การติดตาม), You (คุณ). No create button.
- No Google login or app account. Local subscriptions, latest subscribed uploads, watch and search history, resume position, likes, playlists, Watch Later, subscription groups and backup/import/export. Local actions do not sync to YouTube.
- Home discovery, search, channel pages, video details and vertical Shorts.
- Thai and English; light, dark and system themes.
- Playback: available stream qualities (up to 4K where available), speed, fullscreen, mini player, background audio with screen off, picture-in-picture, captions where available, queue and audio-only mode.

## Architecture
Kotlin, Jetpack Compose, custom Material 3, Media3/ExoPlayer, Room, DataStore, MVVM/repository and Gradle Kotlin DSL. Isolate extraction behind an application-owned interface.

NewPipeExtractor: supplied development archive identifies commit `f2db882f8b26a696d0829cf4b3d103c328092dc6`. Verify dependency/build and live compatibility before selecting the integration. Its README requires `desugar_jdk_libs_nio` for Android minSdk below 33. Upstream license is GPL-3.0-or-later; preserve notices and meet applicable corresponding-source obligations before distribution.

Public GitHub repository, standard Ubuntu Actions runner, Gradle cache, push/manual builds, APK artifacts and eventual releases. Never commit signing keys or credentials.

## Milestones
1. Android build foundation and CI; four-tab navigation, theme and localization.
2. Extractor adapter, networking, search, channels, discovery and error states.
3. Media3 playback, stream selection, mini player, media service and PiP.
4. Local subscriptions, history, resume, playlists and backup.
5. Shorts browsing and playback, using verified available sources.
6. Integration and device tests, accessibility, release signing.

## Validation
An APK build does not prove live extraction works. Test actual public streams, adaptive audio/video playback, unavailable content, network errors, lifecycle and local persistence. Anonymous discovery and Shorts sources may differ from official personalized feeds; do not fabricate unavailable data. Respect applicable service terms and rights.

Detailed player options and architecture remain subject to testing. YT is independent and not affiliated with YouTube or Google.
