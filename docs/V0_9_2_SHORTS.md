# YT v0.9.2 — Shorts performance and user-controlled discovery (versionCode 24)

## Playback and feed
- One player, bounded plan window with 1/2/3 entries, no artificial 1-second delay. Promote a finished or actually running plan; abandon unstarted or stale work. Plan TTL 60s. Prioritize waiting playback ahead of queued discovery requests while keeping NewPipe globally serialized; an already running blocking request cannot be interrupted immediately.
- Preload only initial 512 KiB video + 96 KiB audio ranges for supported HTTPS googlevideo progressive/merged sources. Balanced warms one clip; fast warms up to two; saver warms zero. Single IO lane, 24 MiB temporary LRU, hashed URL cache keys. Playback reads cached bytes with network fallback. Adaptive manifests are not byte-warmed. This does not guarantee a decoded first frame or seamless playback on every source. Existing global prefetch off disables speculative requests.
- Publish first eligible batch immediately; start loading more when five clips remain; stop auto-retry if no new eligible candidates or rate-limited. Retain unconsumed candidates when leaving global Shorts, recheck independent exposure IDs when entering. Max 300 items per feed session, explicit refresh at limit. Channel Shorts remain directly navigable.
- Network quality settings: Wi-Fi/other network separately for normal videos and Shorts. Auto, high, saver, 144p–2160p. Defaults normal Wi-Fi auto/mobile saver; Shorts auto targets 720p Wi-Fi and 480p other. Existing v0.9.1 fixed quality migrates into all four on first read. Manual override is per clip. Adaptive cap updates on network changes (checked periodically); fixed sources use next clip to avoid interruption. Data saver is a preference rather than a byte cap. Wi-Fi and other network preload modes default balanced. Real adaptive selection depends on manifest availability.

## Independent anti-repeat memory
- Separate Room database, primary key video ID and timestamp, query only candidate IDs in bounded chunks; old exposure set and available learned/history Short IDs migrated once. No migration or destructive change to existing library DB. Default enabled/no expiry, exclusion windows 7/30/90/365 days or no expiry. Window filters are reversible (older IDs retained until explicit clear). Disabling stops marking and filtering, separate clear deletes the memory. No recovery for IDs already absent from all sources. Settled openings (including swipes) are recorded independently of history/learning; not proof of complete watch. Explicit channel/direct viewing not blocked.
- Global Shorts filter uses independent IDs regardless of learned state. Do not silently reimport old IDs after explicit clear. The visible history and recommendations remain separately configurable. Reuploaded video IDs may still recur.

## Feed control
- Exploration slider default 35% changes actual relevance/novelty weights, Home candidate quotas and Shorts topic selection. Not a guarantee of exact percentage of novel items. Explore sets 85%, refresh creates a new feed generation, recent influence reset downweights implicit watch/search signals from the prior 14 days while retaining older and explicit likes/subscriptions. New learning after reset remains normal.
- No change to the user library, package identity or signing credentials; no physical-device timing measurements yet.

## Acceptance checklist
1. Upgrade signed v0.9.1; confirm library and downloads remain intact.
2. Compare time to first frame on cold entry and sequential/rapid swipes over Wi-Fi and mobile; measure median and p95, buffering and data use against v0.9.1. No competing audio, no crashes; test stream failures and 429 cooldown.
3. Switch network mid-video; verify fixed next clip and adaptive cap, per-video override, persistent settings.
4. Play Shorts, delete watch history, leave/reenter or restart; old IDs excluded. Test disabled, expiry, clear and learning off; direct channel navigation still works.
5. Verify Home/Shorts refresh and exploration actually change candidates, explicit feedback retained after recent reset.
6. Test memory pressure, screen off, foreground/background and slow network; verify no speculative request when master prefetch off.
