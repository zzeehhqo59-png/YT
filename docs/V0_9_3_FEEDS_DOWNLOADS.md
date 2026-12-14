# YT v0.9.3 — Fresh feeds and recoverable downloads / versionCode 25

Owner-approved development scope (2026-12-14): supersedes retained-feed behavior from v0.9.2 and PR #25. Development candidate; do not confuse CI with device acceptance.

## Feeds
- Preserve the existing rectangular rounded horizontal FilterChips and four bottom destinations. Home is the first fixed chip, Explore second, existing categories follow.
- Home obtains interest-derived related, subscribed and topic results only; separate public Explore route and pagination. No public fallback on Home (including cold start, disabled learning or failed load). Home discovery slider no longer blends sources; existing exploration weight applies to Shorts. Explicit hide/block rules still apply.
- New feed generation on route switch, lifecycle re-entry and refresh. No persisted/reused Home or subscription feed snapshots; old legacy snapshots are cleared, in-session pagination retained. Global Shorts discard candidates/cursors on leave and retain independent exposure memory. Keep PR #25's new-candidate budget fix, not retained-feed restoration. Fresh generation means new provider requests, not a promise that upstream never returns the same IDs.
- Settings allow hiding individual Explore/Music/Technology/Food/Travel/Gaming tabs (persisted). Home always visible. Hiding a tab is not a content block; no automatic fetching for hidden tabs.
- Channel-specific navigation, learning, subscriptions, watch history, library database and media/thumbnail caches are distinct from automatic feed snapshots.

## Downloads
- System playlist in You > Playlists, same visual family, cover/count/list/sort; Play all and Shuffle enqueue actual local playback options without online autoplay. Download network/default quality preferences remain under main Settings > Downloads.
- SAF local storage only (Android ExternalStorageProvider, local storage/SD). User chooses a dedicated YT folder, preferably in Documents. No broad storage permission, no cloud. Android requires a new folder grant after reinstall: choose the same folder again.
- Completed media is written as local documents in YT-named directories, with separate video/audio tracks when merged. Metadata record is published only after track count/length verification; recover records from selected folder and validate completeness. Shared files are read via content URI, app-private staging for new downloads is removed only after record and private index commit. Existing downloads are migrated after choosing/scanning folder; existing private media may remain until next verified process startup so playback is not interrupted. Copy failures keep private media and mark it app-only, not recoverable. Existing downloads from <=0.9.2 must be migrated before uninstall. No recovery when the actual shared files were deleted, storage failed or permissions cannot be granted. No full per-file checksum or offline thumbnail image guarantee; metadata thumbnail URL is retained.
- Source: https://developer.android.com/training/data-storage/shared/documents-files ; https://developer.android.com/reference/androidx/media3/datasource/DefaultDataSource
- Delete removes the corresponding YT archive and private staging; re-scan on startup/enter downloads to detect missing records. Permission failure is not successful deletion. Folder changes while active downloads or shared items exist are restricted. Max library 500 entries, 4 GiB per media track.
- Recovery folder and metadata contain the user's downloaded media/titles; never commit personal records to the public repository.

## Verification / acceptance
1. Upgrade signed v0.9.2 in place; verify existing library, settings and downloads untouched. Fresh Home/Explore/Shorts/subscription route transitions, foreground/background, rapid switching, failed network without old-feed fallback, pagination tied to correct source, hidden categories across restart.
2. Cold-start Home without learned signals: honest empty state, Explore functional; use history/search/subscription signals to generate only Home candidates; switching Explore does not change stored settings.
3. Keep existing independent Shorts repeat DB and validate budget with old >18 and zero new primary candidates.
4. Select local folder; migrate existing progressive, merged, audio; test insufficient space, permission denial, pause/cancel, external delete, interruption between record and private index commit, duplicate prevention. Confirm local play, seek, next and shuffle offline with no online extraction.
5. **Before uninstall**, confirm shared archive files physically present and playable, all completed rows show recoverable, and test with disposable fixture data rather than the owner's only copy. Uninstall/reinstall, reselect same folder, restore list and play offline. Reinstall is not yet tested on a physical device.
6. CI push+PR exact head, signing provenance, device acceptance remain separate gates. No automatic release approval in this development change.
