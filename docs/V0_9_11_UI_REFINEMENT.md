# YT v0.9.11 / 33 — Native UI refinement

Fresh implementation from approved v0.9.9 main (1433e6fbad8731483632f449fc779785cff19a7b).
PRs #33 and #34 are abandoned; neither branch is merged or cherry-picked.
Code 33 and name 0.9.11 avoid reusing the abandoned candidate version identifiers.

- Watch: compact Like/Dislike pair with selected state, adjacent overflow for download, playlist, watch later, queue and available audio-only toggle; existing listeners and member/library restrictions preserved. Central explicit seek controls use existing seek interval and gestures. Translucent controls and existing timeout retained.
- Initial video/grid/comment loading: bounded placeholders with one localized accessibility label and no animation loop. Refresh, empty, error and pagination states retained. Search field has restrained visual entrance; focus/IME logic unchanged.
- Four navigation tabs keep stable selection and hit targets, with a lightweight moving indicator. Compact actual mini-player with unchanged PlayerView session. Shorts action feedback, contrast and spacing. Medium-weight feed titles.
- Offline screen shows actual percentage only for known totals, with indeterminate state during verification; operations unchanged.
- Local history, liked/watch-later lists and personal playlists: swipe-to-remove with a staged Snackbar Undo; durable write is delayed until Snackbar completes, so Undo preserves original history/order/timestamps. Leaving screen before commit retains data. No swipe deletion on remote playlists or downloaded files.
- Theme selection label crossfades, not the entire screen. No heavy glass, blur additions, particle effects or continuous animation. No added dependencies, permissions, database schema, extractor, playback engine, signing changes.

## Acceptance (not yet measured or tested on physical phone)
Thai/English, light/dark/system, large fonts, 320–480dp, system animation disabled and TalkBack.
Initial/cache refresh/error/empty/pagination; no loading placeholder on error.
Watch like/dislike mutual exclusion, overflow actions, member restrictions, queue, audio mode.
Playback seek interval, double tap, relative scrub, auto-hide, rotation, full screen, PiP, mini expand/close and continuous session.
Shorts vertical swipe, comments, action contrast, page progress; no additional player or extractor requests.
Download actual known/unknown total, pause/retry/finish/archive state. Local swipe Undo, navigation cancellation, successful removal, existing menu and remote playlist behavior.
No performance claim until on-device frame-time and playback tests. CI and signed candidate are separate from owner acceptance.
