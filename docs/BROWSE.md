# Home Feed & Channel — v0.4.0-dev

## Scope
The first home feed is explicitly non-personalized, populated by public video-only search on a fixed set of TH/EN topic queries. This is not the official YouTube home ranking or a trending chart. The pinned extractor's default kiosk is Live; its legacy Trending kiosk has no continuation. Topic search is chosen for a useful paginated initial feed using the already device-tested search pathway. Later recommendation work replaces candidate generation, not the UI.

Home is lazy, memory-cached per topic (8 entries, up to 300 videos per entry, 5-minute freshness checked on selection), refresh retains existing content on failure, pagination deduplicates by video ID and stops repeated tokens. Automatic pagination triggers near the end and retains a manual button; if a page adds no new videos, automatic loading stops until a manual request returns new content. State survives normal navigation and configuration changes, not process death. No persisted viewing history or account. Coil caches artwork using its normal image cache. There is no feed database cache yet.

Channel details and video tab use ChannelInfo and channel upload continuation. IDs are derived using the provider URL handler, not guessed from handles. Missing subscriber counts and missing Videos tabs are displayed honestly. Shared video cards contain clickable channel avatar/name and video thumbnail/title. Watch related items are reused from the same StreamInfo extraction; no additional request. Related click replaces current watch session, preserving only playback speed; channel from Watch closes the old watch activity to avoid stacked decoders. Back returns to the originating list rather than a stack of previous video sessions. No local subscription button until database work.

## Verify on device
- Launch home in Thai/English; check real video cards, channel avatar/title, topic selection, swipe refresh, pagination.
- Open a video from home, check playback, back returns to the prior scroll position.
- Open channel via avatar/name from home and search, inspect name, subscribers if provided and real uploads; load more.
- Open related videos from watch; verify new video plays and old audio stops. Open channel from watch.
- Offline refresh with existing feed should preserve cards, show retry; recover online.
- Regression: search, playback, orientation lock. Verify no fake data and no unintended simultaneous audio.

Unit tests check merge dedup/order and repeated token termination. CI and device results pending. No change to extractor version, Media3 version, signed releases or previously verified fullscreen behavior. Local DB and personalized ranking remain later milestones.
