# Playback — v0.3.0-dev

This milestone connects the tested search list to a native watch screen. CI and device verification are still required. NewPipeExtractor remains pinned to v0.27.1; Media3 1.5.1 is deliberately pinned to a known stable release compatible with our toolchain, not advertised as latest.

## Boundaries
- core:model: ephemeral PlaybackPlan/PlaybackOption; stream URLs are not saved in settings, logs or history.
- engine:extractor-api: PlaybackExtractor contract independent from Media3.
- engine:extractor-newpipe: maps HTTPS combined streams or separate progressive video/audio (MP4/M4A preferred, WebM fallback); genuine HLS/DASH manifest URLs as adaptive choices. Unsupported OTF, inline manifests, unsupported formats or unavailable content are not treated as playable.
- engine:playback: one ExoPlayer, source construction and deterministic quality selection (prefer highest <=720p), audio focus, headphone unplug pause, bounded HTTP timeouts.
- feature:watch: lifecycle-aware state, PlayerView controls, quality/speed menus, failure handling. One automatic fresh extraction for HTTP 403/410 per selection; no automatic retry of 429. Manual retry allowed. Diagnostics contain code/operation/trace ID, no URL or query.
- app: shared NewPipe instance and separate non-exported WatchActivity. Stops playback in background; fullscreen immersive mode without forcing rotation; player retained on configuration change.

## Acceptance checklist (device)
1. Search public normal VOD and tap a result; actual picture and audible audio.
2. Pause/resume; seek in a seekable video; test 0.75x / 1.5x.
3. Choose another available resolution and check audio synchronization and approximate position retention.
4. Fullscreen/back and rotation; return to search and ensure its results remain.
5. Switch away from app; verify no unintended background playback.
6. Disconnect and reconnect, use retry; inspect diagnostics if failing.
7. Test a second public video and a clip with adaptive manifest if available. Do not treat one working clip as support for every format.

Unit test covers deterministic quality selection. Live extraction, actual playback/codec support, AV sync, error recovery and device UX are not proven by compile/test. Some public videos may have no compatible streams or require mechanisms outside this milestone. No login, DRM bypass, ads injection, background service, PiP, mini player, captions, offline history or prefetch yet. Signing key and update migration remain pending; this is a debug build.
