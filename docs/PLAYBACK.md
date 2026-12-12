# Playback — v0.3.1-dev

This milestone connects the tested search list to a native watch screen. v0.3.0-dev (8398ac5) passed both CI runs and all 12 owner-reported device checks. v0.3.1-dev adds requested landscape locking; the new behavior still needs CI and device verification. NewPipeExtractor remains pinned to v0.27.1; Media3 1.5.1 is deliberately pinned to a known stable release compatible with our toolchain, not advertised as latest.

## Boundaries
- core:model: ephemeral PlaybackPlan/PlaybackOption; stream URLs are not saved in settings, logs or history.
- engine:extractor-api: PlaybackExtractor contract independent from Media3.
- engine:extractor-newpipe: maps HTTPS combined streams or separate progressive video/audio (MP4/M4A preferred, WebM fallback); genuine HLS/DASH manifest URLs as adaptive choices. Unsupported OTF, inline manifests, unsupported formats or unavailable content are not treated as playable.
- engine:playback: one ExoPlayer, source construction and deterministic quality selection (prefer highest <=720p), audio focus, headphone unplug pause, bounded HTTP timeouts.
- feature:watch: lifecycle-aware state, PlayerView controls, quality/speed menus, failure handling. One automatic fresh extraction for HTTP 403/410 per selection; no automatic retry of 429. Manual retry allowed. Diagnostics contain code/operation/trace ID, no URL or query.
- app: shared NewPipe instance and separate non-exported WatchActivity. Stops playback in background; fullscreen immersive mode requests fixed landscape; non-fullscreen watch requests portrait. Only WatchActivity is affected. Player retained on configuration change; rotation continuity must be retested. Android/OEM windowing policy may override the orientation request on some devices.

## Acceptance checklist (device)
1. Search public normal VOD and tap a result; actual picture and audible audio.
2. Pause/resume; seek in a seekable video; test 0.75x / 1.5x.
3. Choose another available resolution and check audio synchronization and approximate position retention.
4. Tap fullscreen while holding the phone upright with auto-rotate disabled: watch requests landscape immediately. Holding the phone upright must not restore portrait. Exit fullscreen via its button or system Back: watch requests portrait. Check playback position, play/pause state, speed, quality and search results remain; repeat while paused. Test background/resume as before.
5. Switch away from app; verify no unintended background playback.
6. Disconnect and reconnect, use retry; inspect diagnostics if failing.
7. Test a second public video and a clip with adaptive manifest if available. Do not treat one working clip as support for every format.

Unit test covers deterministic quality selection. Live extraction, actual playback/codec support, AV sync, error recovery and device UX are not proven by compile/test. Some public videos may have no compatible streams or require mechanisms outside this milestone. No login, DRM bypass, ads injection, background service, PiP, mini player, captions, offline history or prefetch yet. Signing key and update migration remain pending; this is a debug build.

## Owner acceptance record — v0.3.0-dev

All 12 checks reported passed: open from search, picture/audio, pause/resume, seek, quality switching, AV sync, speed, fullscreen entry/exit, search retained on back, background pauses, network recovery, and multiple videos. Owner requested fullscreen force landscape without physically rotating the device; this is the only functional change in v0.3.1-dev. No claim that the new orientation behavior has been tested yet.
