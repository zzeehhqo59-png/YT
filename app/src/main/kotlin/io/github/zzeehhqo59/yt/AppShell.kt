package io.github.zzeehhqo59.yt

import androidx.activity.compose.BackHandler
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore
import io.github.zzeehhqo59.yt.engine.recommendation.canBlockChannel
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import io.github.zzeehhqo59.yt.core.settings.ContentPreferences
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticEvent
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylist
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.feature.home.*
import io.github.zzeehhqo59.yt.designsystem.LocalVideoCardActions
import io.github.zzeehhqo59.yt.designsystem.VideoCardAction
import io.github.zzeehhqo59.yt.feature.profile.DiagnosticsScreen
import io.github.zzeehhqo59.yt.feature.profile.ProfileScreen
import io.github.zzeehhqo59.yt.feature.profile.SettingsGroup
import io.github.zzeehhqo59.yt.feature.profile.SettingsSection
import io.github.zzeehhqo59.yt.feature.search.SearchScreen
import io.github.zzeehhqo59.yt.feature.search.SearchViewModel
import io.github.zzeehhqo59.yt.feature.shorts.ShortsScreen
import io.github.zzeehhqo59.yt.feature.shorts.ShortsFeedState
import io.github.zzeehhqo59.yt.feature.shorts.ShortsFeedViewModel
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedScreen
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedViewModel
import io.github.zzeehhqo59.yt.feature.watch.MiniPlayer
import io.github.zzeehhqo59.yt.feature.watch.CommentsSheet
import io.github.zzeehhqo59.yt.feature.watch.CommentsViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.zzeehhqo59.yt.feature.watch.WatchScreen
import io.github.zzeehhqo59.yt.feature.watch.WatchState
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel
import io.github.zzeehhqo59.yt.feature.watch.WatchSettingsDialog
import io.github.zzeehhqo59.yt.feature.watch.VideoDescriptionDialog

@Composable
internal fun AppShell(state: SettingsUiState, events: List<DiagnosticEvent>,
                      onThemeChange: (ThemePreference) -> Unit, onClearDiagnostics: () -> Unit,
                      search: SearchViewModel, home: HomeViewModel, channel: ChannelViewModel,
                      subscriptions: SubscriptionFeedViewModel,
                      library: LocalLibrary, watch: WatchViewModel, playback: WatchState,
                      onWindowMode: (PlaybackPresentation) -> Unit, recommendations: RecommendationStore,
                      shorts: ShortsFeedViewModel, inPip: Boolean = false,
                      pipSupported: Boolean = false, onPip: () -> Unit = {},
                      diagnosticStorage: io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStorage = io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStorage.MEMORY_ONLY) {
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var commentsVideo by rememberSaveable { mutableStateOf<String?>(null) }
    val commentsVm: CommentsViewModel = viewModel(factory = remember { CommentsViewModel.factory(AppGraph.extractor, AppGraph.diagnostics) })
    LaunchedEffect(playback.activeId) { if (commentsVideo != playback.activeId) commentsVideo = null }
    var selected by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var homeScrollRequest by rememberSaveable { mutableIntStateOf(0) }
    var subScrollRequest by rememberSaveable { mutableIntStateOf(0) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var libraryOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistsOpen by rememberSaveable { mutableStateOf(false) }
    var playlistTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var channelStack by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var channelShortId by rememberSaveable { mutableStateOf<String?>(null) }
    var channelShortReturnTab by rememberSaveable { mutableStateOf("shorts") }
    var channelShortSeed by remember { mutableStateOf<VideoSummary?>(null) }
    var channelShortOrder by remember { mutableStateOf(emptyList<VideoSummary>()) }
    var presentation by rememberSaveable { mutableStateOf(PlaybackPresentation.MINI.name) }
    val mode = PlaybackPresentation.valueOf(presentation).effective(playback.activeId)
    val local by library.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val offline = remember(context.applicationContext) { OfflineStore.get(context.applicationContext) }
    var downloadsOpen by rememberSaveable { mutableStateOf(false) }
    var downloadTargets by remember { mutableStateOf<List<VideoSummary>?>(null) }
    var offlineMessage by remember { mutableStateOf<String?>(null) }
    var playlistBusy by remember { mutableStateOf(false) }
    LaunchedEffect(offline) { try { offline.reconcile() } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { /* manual retry remains available */ } }
    val contentPrefs = remember(context.applicationContext) { ContentPreferences(context.applicationContext) }
    val showMembers by contentPrefs.showMembers.collectAsStateWithLifecycle(initialValue = false)
    val contentScope = rememberCoroutineScope()
    var contentSaving by remember { mutableStateOf(false) }
    var contentSaveFailed by remember { mutableStateOf(false) }
    fun visible(items: List<VideoSummary>) = if (showMembers) items else items.filterNot { it.membersOnly }
    val advanced by watch.advanced.collectAsStateWithLifecycle()
    val seekSeconds by watch.seekSeconds.collectAsStateWithLifecycle()
    val captionDefaults by watch.captionDefaults.collectAsStateWithLifecycle()
    val seekFailed by watch.seekSaveFailed.collectAsStateWithLifecycle()
    val searchState by search.state.collectAsStateWithLifecycle()
    val homeState by home.state.collectAsStateWithLifecycle()
    val personalized by home.personalized.collectAsStateWithLifecycle()
    val recSettings by recommendations.state.collectAsStateWithLifecycle()
    val header by channel.header.collectAsStateWithLifecycle()
    val feed by channel.feed.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    val destination = Destination.valueOf(selected)
    val channelUrl = channelStack.lastOrNull()
    val settingsVisible = destination == Destination.PROFILE && settingsOpen && !downloadsOpen && channelUrl == null && !searchOpen && !diagnosticsOpen && libraryOpen == null && !playlistsOpen
    val globalShortsVisible = mode == PlaybackPresentation.MINI && destination == Destination.SHORTS && channelUrl == null && !searchOpen
    val channelShortsVisible = mode == PlaybackPresentation.MINI && channelUrl != null && channelShortId != null && !searchOpen
    val shortsVisible = globalShortsVisible || channelShortsVisible
    val shortsFeed by shorts.state.collectAsStateWithLifecycle()
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    LaunchedEffect(shortsVisible, thai) {
        if (shortsVisible) {
            // Entering Shorts hands the existing player to the vertical feed.
            if (!watch.isShortSession && watch.state.value.activeId != null) watch.close()
        } else {
            watch.leaveShorts()
        }
    }
    LifecycleStartEffect(globalShortsVisible, thai) {
        if (globalShortsVisible) shorts.activate(thai) else shorts.deactivate()
        onStopOrDispose {
            shorts.deactivate()
            watch.clearPrefetch()
        }
    }

    fun endSearch() {
        searchOpen = false
        search.resetSession()
        holder.removeState("search")
    }
    fun startSearch() {
        search.resetSession()
        holder.removeState("search")
        searchOpen = true
    }
    LaunchedEffect(channelUrl) { if (channelUrl != null) channel.open(channelUrl) }
    LaunchedEffect(channelShortsVisible, header.channel?.id) {
        if (channelShortsVisible && header.url == channelUrl && header.tab != "shorts") channel.selectTab("shorts")
    }
    fun closeChannelShorts() {
        channelShortId?.let { holder.removeState("channel-short:" + it) }
        channelShortId = null
        channelShortSeed = null
        channelShortOrder = emptyList()
        commentsVideo = null
        watch.leaveShorts()
        channel.selectTab(channelShortReturnTab)
    }
    fun openChannelShort(video: VideoSummary) {
        channelShortReturnTab = header.tab
        channelShortSeed = video.copy(isShort = true)
        channelShortOrder = visible((if (header.tab == "shorts") feed.items else header.shelves["shorts"].orEmpty()).filter { it.isShort })
        if (channelShortOrder.none { it.id == video.id }) channelShortOrder = listOf(video.copy(isShort = true)) + channelShortOrder
        channelShortId = video.id
        channel.selectTab("shorts")
    }
    fun clearChannels() {
        channelShortId?.let { holder.removeState("channel-short:" + it) }
        channelShortId = null
        channelShortSeed = null
        channelShortOrder = emptyList()
        channelStack.forEach { holder.removeState("channel:" + it) }
        channelStack = arrayListOf()
    }
    fun openHashtag(tag: String) {
        presentation = PlaybackPresentation.MINI.name
        clearChannels()
        startSearch()
        search.editQuery(tag)
        search.submit()
    }
    fun backChannel() {
        channelStack.lastOrNull()?.let { holder.removeState("channel:" + it) }
        channelStack = ArrayList(channelStack.dropLast(1))
    }
    fun openChannel(url: String) {
        if (!validChannel(url)) return
        if (channelShortId != null) closeChannelShorts()
        presentation = PlaybackPresentation.MINI.name
        if (channelStack.lastOrNull() == url) return
        val existing = channelStack.indexOf(url)
        if (existing >= 0) {
            channelStack.drop(existing + 1).forEach { holder.removeState("channel:" + it) }
            channelStack = ArrayList(channelStack.take(existing + 1))
        } else {
            val next = channelStack + url
            next.dropLast(8).forEach { holder.removeState("channel:" + it) }
            channelStack = ArrayList(next.takeLast(8))
        }
    }
    fun openVideo(video: VideoSummary) {
        queueOpen = false
        watch.open(video.id, video.isShort)
        if (mode != PlaybackPresentation.FULLSCREEN) presentation = PlaybackPresentation.WATCH.name
    }
    fun playAll(videos: List<VideoSummary>) {
        val items = visible(videos)
        if (items.isEmpty()) return
        if (items.distinctBy { it.id }.size > 500) {
            offlineMessage = if (thai) "คิวรองรับสูงสุด 500 คลิป" else "Queue supports up to 500 videos"
            return
        }
        watch.playAll(items)
        presentation = PlaybackPresentation.WATCH.name
    }
    fun downloadAll(videos: List<VideoSummary>) {
        downloadTargets = visible(videos)
    }
    fun openOffline(row: OfflineEntry) {
        val option = offline.option(row)
        if (option == null) { offlineMessage = if (thai) "ไม่พบไฟล์ดาวน์โหลด" else "Offline files not found"; return }
        watch.openOffline(row.video, option)
        presentation = PlaybackPresentation.WATCH.name
    }
    fun openOfflineList(rows: List<OfflineEntry>) {
        val items = rows.mapNotNull { row -> offline.option(row)?.let { row.video to it } }
        if (items.isEmpty()) return
        queueOpen = false
        watch.playAllOffline(items)
        presentation = PlaybackPresentation.WATCH.name
    }
    fun remotePlaylist(playlist: ChannelPlaylist, download: Boolean) {
        if (playlistBusy) return
        playlistBusy = true
        contentScope.launch {
            try {
                val all = linkedMapOf<String, VideoSummary>()
                var next: String? = null
                val used = hashSetOf<String>()
                do {
                    val page = AppGraph.extractor.playlistVideos(playlist.url, next)
                    page.items.forEach { all[it.id] = it }
                    next = page.continuation
                    if (next != null && !used.add(next)) throw IllegalStateException("Repeated continuation")
                    if (all.size > 500 || (all.size >= 500 && next != null)) {
                        offlineMessage = if (thai) "เพลย์ลิสต์เกินขีดจำกัด 500 คลิป" else "Playlist exceeds 500-video limit"
                        return@launch
                    }
                } while (next != null)
                if (all.isEmpty()) offlineMessage = if (thai) "ไม่พบวิดีโอ" else "No videos found"
                else if (download) downloadAll(all.values.toList()) else playAll(all.values.toList())
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { offlineMessage = if (thai) "โหลดเพลย์ลิสต์ไม่ครบ ลองอีกครั้ง" else "Could not load the entire playlist. Retry." }
            finally { playlistBusy = false }
        }
    }
    fun closePlaylists() {
        holder.removeState("playlists:" + (playlistTarget ?: "all"))
        playlistsOpen = false
        playlistTarget = null
    }
    fun openPlaylists(id: String?) {
        playlistTarget = id
        playlistsOpen = true
    }
    fun backSettings() {
        if (settingsPage == "caption_style") settingsPage = "captions"
        else if (settingsPage != null) settingsPage = null
        else settingsOpen = false
    }
    fun back() {
        when {
            mode != PlaybackPresentation.MINI -> presentation = mode.back().name
            downloadsOpen -> downloadsOpen = false
            channelShortId != null -> closeChannelShorts()
            channelUrl != null -> backChannel()
            searchOpen -> endSearch()
            playlistsOpen -> closePlaylists()
            libraryOpen != null -> libraryOpen = null
            diagnosticsOpen -> diagnosticsOpen = false
            settingsOpen -> backSettings()
        }
    }

    LaunchedEffect(mode) { onWindowMode(mode) }
    BackHandler(mode != PlaybackPresentation.MINI || channelUrl != null || searchOpen ||
        playlistsOpen || libraryOpen != null || diagnosticsOpen || settingsOpen || downloadsOpen) { back() }

    if (inPip) {
        PipPlayer(watch.player)
        return
    }

    if (mode != PlaybackPresentation.MINI) {
        holder.SaveableStateProvider("watch") {
        WatchScreen(playback.copy(related = visible(playback.related)), watch.player, mode == PlaybackPresentation.FULLSCREEN,
            onClose = { presentation = mode.back().name },
            onFullscreen = { presentation = if (mode == PlaybackPresentation.FULLSCREEN)
                PlaybackPresentation.WATCH.name else PlaybackPresentation.FULLSCREEN.name },
            onQuality = watch::selectQuality, onSpeed = watch::selectSpeed, onRetry = watch::retry,
            onVideoOpen = ::openVideo, onChannelOpen = ::openChannel, seekSeconds = seekSeconds,
            onAudio = watch::selectAudio, onCaption = watch::selectCaption, onHashtag = ::openHashtag, onComments = { commentsVideo = playback.activeId },
            controlsTimeoutSeconds = advanced.controlsTimeoutSeconds,
            onPip = if (pipSupported) onPip else null, onQueueAdd = watch::addToQueue) { video ->
            WatchActions(video, local, library, download = { downloadAll(listOf(video)) },
                queue = { queueOpen = true }, audioOnly = playback.audioOnly,
                audioAvailable = playback.audioOnlyAvailable && playback.phase == io.github.zzeehhqo59.yt.feature.watch.WatchPhase.READY,
                toggleAudio = { watch.selectAudioOnly(!playback.audioOnly) })
        }
        }
        if (queueOpen) PlaybackQueueSheet(watch) { queueOpen = false }
        commentsVideo?.takeIf { it == playback.activeId && mode == PlaybackPresentation.WATCH }?.let { id ->
            CommentsSheet(id, commentsVm) { commentsVideo = null }
        }
        downloadTargets?.let { items -> OfflineChoiceDialog(items, offline, { downloadTargets = null }) { count ->
            offlineMessage = if (thai) "เพิ่มเข้าคิวดาวน์โหลด $count รายการ" else "Queued $count downloads"
        } }
        offlineMessage?.let { message -> AlertDialog(onDismissRequest = { offlineMessage = null },
            title = { Text(if (thai) "ดาวน์โหลด / เพลย์ลิสต์" else "Downloads / playlist") }, text = { Text(message) },
            confirmButton = { TextButton(onClick = { offlineMessage = null }) { Text(if (thai) "ตกลง" else "OK") } }) }
        if (playlistBusy) AlertDialog(onDismissRequest = {}, title = { Text(if (thai) "กำลังโหลดเพลย์ลิสต์" else "Loading playlist") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
        return
    }

    var pickerVideo by remember { mutableStateOf<VideoSummary?>(null) }
    val saveLabel = stringResource(R.string.playlist_add)
    val laterLabel = stringResource(R.string.local_later)
    val removeLabel = stringResource(R.string.local_remove)
    val hideLabel = stringResource(R.string.rec_hide)
    val blockLabel = stringResource(R.string.rec_block)
    var blockTarget by remember { mutableStateOf<VideoSummary?>(null) }
    CompositionLocalProvider(LocalVideoCardActions provides { video ->
        val saved = local.contains(video.id, SavedKind.WATCH_LATER)
        val basic = listOf(VideoCardAction(if (thai) "เล่นถัดไป" else "Play next", !video.membersOnly && !watch.isShortSession) { watch.addToQueue(video, true) },
            VideoCardAction(if (thai) "เพิ่มเข้าคิว" else "Add to queue", !video.membersOnly && !watch.isShortSession) { watch.addToQueue(video) },
            VideoCardAction(if (thai) "ดาวน์โหลด" else "Download", !video.membersOnly) { downloadAll(listOf(video)) },
            VideoCardAction(saveLabel, local.loaded) { pickerVideo = video },
            VideoCardAction(if (saved) "$removeLabel · $laterLabel" else laterLabel, local.loaded) {
                library.setSaved(video, SavedKind.WATCH_LATER, !saved)
            })
        if (destination == Destination.HOME && !searchOpen && channelUrl == null && recSettings != null)
            basic + listOf(VideoCardAction(hideLabel) { recommendations.hide(video) },
                VideoCardAction(blockLabel, canBlockChannel(video)) { blockTarget = video })
        else basic
    }) {
    Scaffold(
        topBar = {
            if (settingsVisible) Unit else if (!shortsVisible && channelUrl == null) Surface {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_yt), contentDescription = null, tint = androidx.compose.ui.graphics.Color.Unspecified)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    if (destination != Destination.PROFILE || channelUrl != null || searchOpen) IconButton(onClick = {
                        if (channelUrl != null) { clearChannels(); startSearch() }
                        else if (searchOpen) endSearch() else startSearch()
                    }) {
                        val showBack = searchOpen && channelUrl == null
                        Icon(painterResource(if (showBack) R.drawable.nav_back else R.drawable.nav_search),
                            contentDescription = stringResource(if (showBack) R.string.close_search else R.string.open_search))
                    }
                }
            } else Spacer(Modifier.fillMaxWidth().statusBarsPadding())
        },
        bottomBar = {
            if (!settingsVisible && !channelShortsVisible) Column {
                if (playback.activeId != null && !shortsVisible && !watch.isShortSession) MiniPlayer(playback, watch.player,
                    expand = { presentation = PlaybackPresentation.WATCH.name },
                    toggle = watch::togglePlayback,
                    close = { watch.close(); presentation = PlaybackPresentation.MINI.name })
                YtBottomBar(destination) {
                    if (it == destination && !searchOpen && channelUrl == null) {
                        if (it == Destination.HOME) homeScrollRequest++
                        if (it == Destination.SUBSCRIPTIONS) subScrollRequest++
                    }
                    commentsVideo = null
                    selected = it.name
                    diagnosticsOpen = false
                    settingsOpen = false
                    settingsPage = null
                    libraryOpen = null
                    downloadsOpen = false
                    closePlaylists()
                    clearChannels()
                    endSearch()
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (channelShortsVisible) {
                val seed = channelShortSeed
                val candidates = if (header.url == channelUrl) visible((header.shelves["shorts"].orEmpty() +
                    (if (header.tab == "shorts") feed.items.filter { it.isShort } else emptyList())).distinctBy { it.id }) else emptyList()
                val available = (channelShortOrder + listOfNotNull(seed) + candidates).distinctBy { it.id }
                val clips = visible(available)
                LaunchedEffect(channelShortId, available.map { it.id }) {
                    channelShortOrder = available.take(300)
                }
                holder.SaveableStateProvider("channel-short:" + channelShortId) {
                    var shortSettings by remember(playback.activeId) { mutableStateOf(false) }
                    var shortDescription by remember(playback.activeId) { mutableStateOf(false) }
                    ShortsScreen(ShortsFeedState(clips, feed.loading || feed.loadingMore, feed.error?.code,
                        limited = feed.error?.kind == io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind.RATE_LIMITED,
                        exhausted = feed.loaded && feed.next == null), playback, watch.player, watch::openShort,
                        watch::prefetchShort, watch::togglePlayback, channel::more, channel::refresh,
                        onNoClip = watch::leaveShorts, onChannel = ::openChannel,
                        onSettings = { shortSettings = true }, onDescription = { shortDescription = true },
                        onComments = { commentsVideo = playback.activeId }, initialVideoId = channelShortId) { video ->
                        ShortActions(video, local, library, save = { pickerVideo = video }, download = { downloadAll(listOf(video)) })
                    }
                    IconButton(onClick = ::closeChannelShorts, modifier = Modifier.align(Alignment.TopStart).padding(4.dp)) {
                        Icon(painterResource(R.drawable.nav_back), contentDescription = if (thai) "ย้อนกลับ" else "Back",
                            tint = androidx.compose.ui.graphics.Color.White)
                    }
                    commentsVideo?.takeIf { it == playback.activeId }?.let { id ->
                        CommentsSheet(id, commentsVm) { commentsVideo = null }
                    }
                    if (shortSettings) WatchSettingsDialog(playback, watch.player, { shortSettings = false },
                        watch::selectQuality, watch::selectSpeed, watch::selectAudio, watch::selectCaption)
                    if (shortDescription) playback.description?.let { description ->
                        VideoDescriptionDialog(description, watch.player, { shortDescription = false }, ::openHashtag)
                    }
                }
            } else if (channelUrl != null) {
                holder.SaveableStateProvider("channel:" + channelUrl) {
                    val currentHeader = if (header.url == channelUrl) header.copy(shelves = header.shelves.mapValues { (_, items) -> visible(items) }) else ChannelHeaderState(loading = true)
                    ChannelScreen(currentHeader, feed.copy(items = visible(feed.items)), ::backChannel, channel::reload, channel::refresh,
                        channel::more, channel::retry, ::openVideo, ::openChannel,
                        onSearch = { clearChannels(); startSearch() }, selectTab = channel::selectTab,
                        onShortOpen = ::openChannelShort, onPlaylist = channel::openPlaylist, closePlaylist = channel::closePlaylist,
                        playPlaylist = { remotePlaylist(it, false) }, downloadPlaylist = { remotePlaylist(it, true) },
                        playlistProgress = { id -> local.history.firstOrNull { it.video.id == id && it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs } }) { info ->
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            LibraryStatus(local, library)
                            val subscribed = local.subscribed(info.id)
                            Button(enabled = local.loaded, onClick = { library.setSubscription(info, channelUrl, !subscribed) },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (subscribed) R.string.local_subscribed else R.string.local_subscribe))
                            }
                        }
                    }
                }
            } else if (searchOpen) holder.SaveableStateProvider("search") {
                SearchScreen(searchState.copy(items = visible(searchState.items)), search::editQuery, search::submit, search::loadMore, search::retry,
                    ::openVideo, ::openChannel, local.searches.map { it.query }, library::removeSearch, library::clearSearches)
            } else when (destination) {
                Destination.HOME -> holder.SaveableStateProvider("home") {
                    HomeScreen(homeState.copy(items = visible(homeState.items)), home::select, home::refresh, home::more, home::retry, ::openVideo, ::openChannel, personalized, scrollRequest = homeScrollRequest, hiddenTopics = recSettings?.hiddenFeedTopics.orEmpty(), onLeave = home::deactivate)
                }
                Destination.SHORTS -> holder.SaveableStateProvider("shorts") {
                    var shortSettings by remember(playback.activeId) { mutableStateOf(false) }
                    var shortDescription by remember(playback.activeId) { mutableStateOf(false) }
                    ShortsScreen(shortsFeed.copy(items = visible(shortsFeed.items)), playback, watch.player, watch::openShort,
                        watch::prefetchShort, watch::togglePlayback, shorts::more, shorts::refresh,
                        onNoClip = watch::leaveShorts, onChannel = ::openChannel,
                        onSettings = { shortSettings = true }, onDescription = { shortDescription = true },
                        onComments = { commentsVideo = playback.activeId }) { video ->
                        ShortActions(video, local, library,
                            save = { pickerVideo = video }, download = { downloadAll(listOf(video)) })
                    }
                    commentsVideo?.takeIf { it == playback.activeId }?.let { id ->
                        CommentsSheet(id, commentsVm) { commentsVideo = null }
                    }
                    if (shortSettings) WatchSettingsDialog(playback, watch.player, { shortSettings = false },
                        watch::selectQuality, watch::selectSpeed, watch::selectAudio, watch::selectCaption)
                    if (shortDescription) playback.description?.let { description ->
                        VideoDescriptionDialog(description, watch.player, { shortDescription = false }, ::openHashtag)
                    }
                }
                Destination.SUBSCRIPTIONS -> holder.SaveableStateProvider("subscriptions") {
                    SubscriptionFeedScreen(local, library, subscriptions, ::openVideo, ::openChannel, showMembers = showMembers, scrollRequest = subScrollRequest, recommendations = recSettings)
                }
                Destination.PROFILE -> when {
                    downloadsOpen -> OfflineScreen(offline, { downloadsOpen = false }, ::openOffline, playback.activeId, ::openOfflineList)
                    playlistsOpen -> holder.SaveableStateProvider("playlists:" + (playlistTarget ?: "all")) {
                        PlaylistScreen(local, library, ::closePlaylists, ::openVideo, ::openChannel, playlistTarget, ::playAll, ::downloadAll)
                    }
                    libraryOpen != null -> holder.SaveableStateProvider("library:" + libraryOpen) {
                        LibraryScreen(LibrarySection.valueOf(requireNotNull(libraryOpen)), local, library,
                            { libraryOpen = null }, ::openVideo, ::openChannel, ::playAll, ::downloadAll)
                    }
                    diagnosticsOpen -> DiagnosticsScreen(events, "YT ${BuildConfig.VERSION_NAME} · NewPipe ${BuildConfig.EXTRACTOR_VERSION}",
                        { diagnosticsOpen = false }, onClearDiagnostics, diagnosticStorage)
                    settingsOpen -> holder.SaveableStateProvider("settings") {
                        val pageTitle = when (settingsPage) {
                            "general" -> stringResource(io.github.zzeehhqo59.yt.feature.profile.R.string.profile_general)
                            "language" -> if (thai) "ภาษาแอป" else "App language"
                            "content" -> if (thai) "เนื้อหาและการแสดงผล" else "Content preferences"
                            "playback" -> if (thai) "การเล่นวิดีโอและเสียง" else "Playback and audio"
                            "quality" -> if (thai) "คุณภาพวิดีโอและข้อมูล" else "Quality and data"
                            "shorts_settings" -> if (thai) "Shorts" else "Shorts"
                            "gestures" -> if (thai) "ท่าทางและการควบคุม" else "Gestures and controls"
                            "privacy" -> if (thai) "ประวัติและความเป็นส่วนตัว" else "History and privacy"
                            "downloads" -> if (thai) "ดาวน์โหลด" else "Downloads"
                            "captions" -> stringResource(R.string.caption_style_title)
                            "caption_style" -> stringResource(R.string.caption_style_detail)
                            "recommendations" -> stringResource(R.string.rec_title)
                            "data" -> stringResource(R.string.backup_title)
                            "storage" -> stringResource(R.string.cache_title)
                            "diagnostics" -> stringResource(io.github.zzeehhqo59.yt.feature.profile.R.string.profile_diag)
                            else -> null
                        }
                        ProfileScreen(state.theme, state.saving, state.saveFailed, onThemeChange,
                            { diagnosticsOpen = true }, ::backSettings,
                            page = settingsPage, pageTitle = pageTitle, onPageChange = { settingsPage = it }) {
                            SettingsGroup("language", if (thai) "ภาษาแอป" else "App language",
                                keywords = "language thai english ภาษา ไทย อังกฤษ",
                                summary = if (thai) "ไทย อังกฤษ หรือตามระบบ" else "Thai, English, or system") { AppLanguageControls() }
                            SettingsGroup("content", if (thai) "เนื้อหาและการแสดงผล" else "Content preferences",
                                keywords = "members membership สมาชิก เนื้อหา",
                                summary = if (thai) "แสดงหรือซ่อนเนื้อหาสำหรับสมาชิก" else "Members-only content visibility") {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.content_members_title))
                                        Text(stringResource(R.string.content_members_description), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(checked = showMembers, enabled = !contentSaving, onCheckedChange = { value ->
                                        contentSaving = true
                                        contentSaveFailed = false
                                        contentScope.launch {
                                            try { contentPrefs.setShowMembers(value) }
                                            catch (cancel: CancellationException) { throw cancel }
                                            catch (_: Exception) { contentSaveFailed = true }
                                            finally { contentSaving = false }
                                        }
                                    })
                                }
                                if (contentSaveFailed) Text(stringResource(R.string.content_members_failed), color = MaterialTheme.colorScheme.error)
                            }
                            SettingsSection(if (thai) "ความเป็นส่วนตัวและการเรียนรู้" else "Privacy and learning")
                            SettingsGroup("privacy", if (thai) "ประวัติและความเป็นส่วนตัว" else "History and privacy",
                                keywords = "history privacy pause delete watch search resume ประวัติ ค้นหา รับชม หยุดบันทึก ล้าง",
                                summary = if (thai) "การบันทึกและล้างประวัติ" else "Save or clear watch and search history") { HistoryPrivacyControls(library) }
                            SettingsGroup("recommendations", stringResource(R.string.rec_title), keywords = "learning recommendations hidden blocked reset explore diversity refresh เรียนรู้ แนะนำ ซ่อน บล็อก รีเซ็ต สำรวจ ความหลากหลาย เปลี่ยนฟีด",
                                summary = if (thai) "การเรียนรู้ คลิปที่ซ่อน และช่องที่บล็อก" else "Learning, hidden videos, blocked channels") { RecommendationControls(recommendations); DiscoverySettings(recommendations); FeedCategorySettings(recommendations) }
                            SettingsSection(if (thai) "วิดีโอและเสียง" else "Video and audio")
                            SettingsGroup("playback", if (thai) "การเล่นวิดีโอและเสียง" else "Playback and audio",
                                keywords = "background pip autoplay speed resume screen audio เล่นเบื้องหลัง ปิดหน้าจอ หน้าต่างลอย ความเร็ว เล่นต่อ เสียง คืนค่า",
                                summary = if (thai) "เบื้องหลัง หน้าต่างลอย ความเร็ว เล่นต่อ" else "Background, PiP, speed, resume") {
                                AdvancedPlaybackControls(watch, pipSupported)
                                PlaybackDefaultsControls(watch)
                                PlaybackResetControls(watch)
                            }
                            SettingsGroup("quality", if (thai) "คุณภาพวิดีโอและข้อมูล" else "Quality and data",
                                keywords = "quality resolution data prefetch shorts 4k 1080p ความละเอียด คุณภาพ เน็ต เตรียมคลิป ประหยัดข้อมูล",
                                summary = if (thai) "ความละเอียดเริ่มต้นและเตรียมคลิปล่วงหน้า" else "Default resolution and prefetch") { QualityAndDataControls(watch) }
                            SettingsGroup("shorts_settings", "Shorts", keywords = "shorts preload repeat speed ช็อต คลิปสั้น เร็ว โหลดล่วงหน้า คลิปซ้ำ",
                                summary = if (thai) "ประสิทธิภาพ การโหลดล่วงหน้า ป้องกันคลิปซ้ำ" else "Performance, preload, repeat prevention") {
                                ShortsPerformanceControls(watch)
                                ShortsRepeatSettings(recommendations)
                            }
                            SettingsGroup("gestures", if (thai) "ท่าทางและการควบคุม" else "Gestures and controls",
                                keywords = "seek double tap timeout แตะสองครั้ง ข้ามเวลา ซ่อนปุ่ม",
                                summary = if (thai) "แตะสองครั้ง ระยะเวลาซ่อนปุ่ม" else "Double tap, controls timeout") {
                                PlaybackGestureSettings(seekSeconds, seekFailed, watch::selectSeekSeconds)
                                PlayerControlSettings(watch)
                            }
                            SettingsGroup("captions", stringResource(R.string.caption_style_title), keywords = "CC subtitles captions font color background คำบรรยาย ซับ ตัวอักษร สี พื้นหลัง",
                                summary = if (thai) "ภาษา ขนาด สี พื้นหลัง" else "Language, size, color, background") {
                                CaptionPreferenceControls(playback.captionAppearance, captionDefaults, watch::selectCaptionDefaults,
                                    { settingsPage = "caption_style" }, playback.languageSaveFailed)
                            }
                            SettingsGroup("caption_style", stringResource(R.string.caption_style_detail), rootVisible = false) {
                                CaptionStyleControls(playback.captionAppearance, watch::selectCaptionAppearance)
                            }
                            SettingsSection(if (thai) "ข้อมูลและพื้นที่จัดเก็บ" else "Data and storage")
                            SettingsGroup("downloads", if (thai) "ดาวน์โหลด" else "Downloads",
                                keywords = "offline download wifi audio quality storage ออฟไลน์ ดาวน์โหลด ไวไฟ เสียง พื้นที่",
                                summary = if (thai) "คุณภาพ Wi-Fi และจัดการไฟล์" else "Quality, Wi-Fi, manage files") {
                                DownloadSettingsControls(offline)
                            }
                            SettingsGroup("data", stringResource(R.string.backup_title), keywords = "Google Takeout import export backup ZIP นำเข้า ส่งออก สำรองข้อมูล ประวัติ",
                                summary = if (thai) "นำเข้า ส่งออก สำรองข้อมูลในเครื่อง" else "Import, export, local backup") {
                                BackupControls(local.loaded)
                            }
                            SettingsGroup("storage", stringResource(R.string.cache_title), keywords = "cache storage clear แคช พื้นที่ ล้างข้อมูล",
                                summary = if (thai) "ล้างแคชโดยไม่ลบข้อมูลส่วนตัว" else "Clear cache without deleting personal data") { FeedCacheControls(home, subscriptions) }
                        }
                    }
                    else -> holder.SaveableStateProvider("you") {
                        YouScreen(local, library, { settingsPage = null; settingsOpen = true }, { libraryOpen = it.name }, ::openPlaylists, ::openVideo, offline = offline, downloads = { downloadsOpen = true })
                    }
                }
            }
        }
    }
    downloadTargets?.let { items -> OfflineChoiceDialog(items, offline, { downloadTargets = null }) { count ->
        offlineMessage = if (thai) "เพิ่มเข้าคิวดาวน์โหลด $count รายการ" else "Queued $count downloads"
    } }
    offlineMessage?.let { message -> AlertDialog(onDismissRequest = { offlineMessage = null },
        title = { Text(if (thai) "ดาวน์โหลด / เพลย์ลิสต์" else "Downloads / playlist") }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { offlineMessage = null }) { Text(if (thai) "ตกลง" else "OK") } }) }
    if (playlistBusy) AlertDialog(onDismissRequest = {}, title = { Text(if (thai) "กำลังโหลดเพลย์ลิสต์" else "Loading playlist") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
    pickerVideo?.let { video -> PlaylistPicker(video, local, library) { pickerVideo = null } }
    blockTarget?.let { video -> AlertDialog(onDismissRequest = { blockTarget = null },
        title = { Text(blockLabel) }, text = { Text(stringResource(R.string.rec_block_confirm, video.channelName)) },
        confirmButton = { TextButton(onClick = { recommendations.block(video); blockTarget = null }) { Text(blockLabel) } },
        dismissButton = { TextButton(onClick = { blockTarget = null }) { Text(stringResource(R.string.local_cancel)) } }) }
    }
}

private fun validChannel(url: String): Boolean = runCatching {
    val uri = java.net.URI(url)
    uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) &&
        uri.host in setOf("www.youtube.com", "youtube.com", "m.youtube.com")
}.getOrDefault(false)
