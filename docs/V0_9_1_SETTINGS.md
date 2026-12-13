# v0.9.1 — expanded settings (versionCode 23)

- Keep the v0.9.0 player and navigation. Settings pages have searchable descriptions; separate app language, content visibility, privacy, learning, playback, quality/data, gestures, captions, downloads, backup, cache, and diagnostics.
- App language is Android's per-app locale on Android 13+, Thai/English/system. Older systems follow the device locale. This is independent of extractor localization and original audio.
- Default playback speed (0.5–2×) is applied when opening a new video; per-video speed remains adjustable. Default resolution persists even without an active item, applies to new playback (actual stream availability and adaptive quality still apply). Resume from saved history can be disabled. Keep-screen-on is configurable. Normal player control auto-hide supports 3/4/5/8/10 seconds or never. Default is 4 seconds (previously 3.5 seconds). Prefetch setting disables new queue/Shorts prefetch requests and cancels existing slot when changed. Existing background, PiP, autoplay, seek interval and captions retained.
- History writes for viewing and search can independently be paused, and existing histories cleared separately. Pause does not delete past checkpoints, prevent imported history, or stop independent learning. Clearing while enabled allows later checkpoints/new searches. Turning off learning is a separate control. Hidden videos and blocked channels can each be restored without resetting learning.
- Download default preselects an available resolution or audio. If only higher video quality is available, the actual option is shown for confirmation; if requested media type is unavailable, no option is selected. Wi-Fi policy applies to new/resumed jobs. Existing jobs and downloaded files remain untouched. Storage display is an approximate sum of recorded bytes. Open download manager from settings.
- Restore playback defaults does not clear history, learning, offline files or playlists. No Room schema change, application ID change, or signing key change.

## Device acceptance (not yet verified)
1. Upgrade from v0.9.0 with saved settings and library; change each preference, restart app, confirm persistence.
2. Select default quality with no active video and verify on next open. Verify speed, resume, screen-awake, control timeout, and prefetch off.
3. Pause watch/search history independently, confirm new writes are absent while existing records remain; learning remains enabled independently. Clear history while paused, check suggestions and subscriptions.
4. Restore hidden videos and blocked channels independently; verify learning is retained.
5. Download quality selection (including unavailable audio), Wi-Fi, manager navigation, persistence after restart; existing files remain playable.
6. Android 13+ switch Thai/English/system; pre-13 fallback; ensure player and UI lifecycle safe.
7. Reset only playback settings and verify no library/data loss. CI is not a substitute for physical-device acceptance.
