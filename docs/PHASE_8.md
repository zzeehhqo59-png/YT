# Phase 8 — Advanced Playback (v0.9.0, versionCode 22)

## Implementation
- The existing WatchViewModel and ExoPlayer are owned by one private in-process MediaSessionService, not by Activity. The Activity binds to this service. Media3 supplies foreground playback notification and lock-screen transport controls. Remote controllers cannot replace media URLs or change the application queue/repeat mode. Explicit task removal or closing the player ends the session; no automatic playback restoration after process death.
- Background playback is enabled by default for normal video, with a persistent setting. Shorts still pause outside the foreground. The video track is disabled when neither the Activity nor PiP needs it. Wake mode is network-aware and audio focus/noisy-output handling remain enabled.
- Native Android PiP: explicit button in the expanded player, optional automatic entry (off by default), platform feature check, video-only rendering of the same player. No PiP for Shorts or audio-only playback.
- Audio-only mode selects a separate audio source, preferring explicitly original audio unless manually selected. No video stream in explicit audio-only mode. Unsupported items pause on audio-only queue transition; playback of video requires deliberate play. No promise of network savings for muxed streams during ordinary background playback. Downloaded audio/merged files remain supported.
- Editable bounded queue (500 upcoming entries), play next, append, remove, reorder, play now and clear. Explicit queue wins over related autoplay (off by default); related candidates exclude recently played IDs, members-only, Shorts and recommendation-blocked items. Queue controls are in-app; the platform session exposes current-item transport controls. Queue is session-local, not a new persistent playlist.
- Reuse existing single-slot stream-plan prefetch within the last 30 seconds of foreground normal playback, with bounded TTL/cooldown and invalidation when queue changes or Activity leaves. No media-byte preload or additional decoder.
- Existing Room schema, production application ID and signing unchanged. No UI redesign, no change to learning/download storage.

## Acceptance checklist (physical Android device required)
1. Upgrade from v0.8.6 in place, preserve library/downloads/preferences, migration already applied.
2. Play normal video, home button, lock screen, notification pause/resume and seek; verify playback position and one audio output.
3. Background disabled: leaving or locking pauses; returning does not unexpectedly resume. Shorts never play in background. Bluetooth disconnect and audio focus interruption pause correctly.
4. Explicit PiP and auto-PiP (off/on), return from PiP, rotate/fullscreen, dismiss, deny permission, disabled/unsupported devices, normal screen and mini-player transitions.
5. Audio-only: direct audio and original/manual track selection, switch back at same position, audio-only unavailable and offline audio/merged file behavior, next queue item lacking separate audio.
6. Queue: playlist play-all, add/next/reorder/remove/clear/play-now, no duplicate IDs, end-of-item next, autoplay off/on, no members-only/hidden/short suggestions.
7. Background queue advancement, expired URL refresh, failures and retry; never start a second player. Task swipe-away and explicit player close stop playback.
8. Measure startup time, seek/transition latency, memory and battery on device; no unmeasured performance claims.

Build and unit test results are separate from real-device acceptance.
