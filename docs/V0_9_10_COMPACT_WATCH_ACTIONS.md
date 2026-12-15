# YT v0.9.10 / 32 — Compact watch actions
## Design review
- Source: WatchActions.kt on 1433e6fbad8731483632f449fc779785cff19a7b. Previous horizontal strip contained up to seven labeled chips.
- Owner direction: download and add to playlist in the three-dot menu; like and dislike immediately beside the menu.
- Implementation: right-aligned icon-only rating pair and vertical overflow. 48dp touch targets; selected rating uses theme primary container and toggle semantics. Menu retains download, add to playlist, watch-later toggle, playback queue and available audio-only toggle. Dynamic labels describe undo/return actions. All callbacks, local.loaded and membersOnly conditions, playlist picker and LibraryStatus retained.
- Scope: no change to watch metadata, playback engine, comments, recommendations, download worker, database or settings. Thai/English strings. Version code 32, same application ID.
## Acceptance
- At 320dp and 480dp in light/dark mode, confirm only three controls in the action strip, no horizontal scroll, visible selected rating and adequate contrast. Test large font and TalkBack names/state.
- Like/dislike toggle and persistence; menu opens/dismisses on outside tap/back; download and playlist picker same as previous; membership download remains disabled; library-dependent items disabled until loaded; watch-later toggles and label updates; queue opens; audio-only option appears only when available and returns to video when active.
- Switch videos while menu is open, rotate, verify no action targets a stale video. CI required, device screenshots/manual testing pending. No new automation.
