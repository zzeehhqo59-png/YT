package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import io.github.zzeehhqo59.yt.engine.extractor_api.ShortsProvider
import java.io.IOException
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.ChannelProvider
import org.schabi.newpipe.extractor.channel.ChannelInfo
import io.github.zzeehhqo59.yt.core.model.PlaybackPlan
import io.github.zzeehhqo59.yt.engine.extractor_api.PlaybackExtractor
import io.github.zzeehhqo59.yt.engine.extractor_api.CommentsProvider
import io.github.zzeehhqo59.yt.core.model.CommentPage
import io.github.zzeehhqo59.yt.core.model.VideoComment
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylist
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylistPage

class NewPipeAdapter(override val providerVersion: String) : VideoExtractor, PlaybackExtractor, ChannelProvider, ShortsProvider, CommentsProvider {
    private val pages = PageRegistry()
    private val commentPages = PageRegistry(capacity = 600)
    private val mutex = Mutex()
    private val playbackWaiting = java.util.concurrent.atomic.AtomicInteger(0)
    private val service by lazy {
        NewPipe.init(HttpDownloader(), org.schabi.newpipe.extractor.localization.Localization.DEFAULT,
            org.schabi.newpipe.extractor.localization.ContentCountry("TH"))
        NewPipe.getService("YouTube")
    }
    private val mapper by lazy { VideoMapper(service) }

    override suspend fun suggestions(query: String): List<String> = runProvider {
        service.suggestionExtractor.suggestionList(query.trim()).filter { it.isNotBlank() }.distinct().take(10)
    }

    override suspend fun search(query: String, continuation: String?): VideoPage = runProvider {
        val scope = "search:" + query.trim()
        try {
            localizedListPage(scope, continuation) { service.getSearchExtractor(query.trim(), listOf("videos"), "") }
        } catch (_: SearchExtractor.NothingFoundException) {
            VideoPage(emptyList(), null)
        }
    }

    override suspend fun channel(url: String): ChannelSummary = runProvider {
        val info = ChannelInfo.getInfo(service, url)
        val tabs = info.tabs.flatMap { it.contentFilters }.toSet()
        val handle = sequenceOf(url, info.url).mapNotNull { value ->
            runCatching { java.net.URI(value).path.trimEnd('/').substringAfterLast('/') }
                .getOrNull()?.takeIf { it.startsWith('@') && it.length > 1 }
        }.firstOrNull()
        ChannelSummary(
            id = service.channelLHFactory.getId(info.url), name = info.name,
            avatarUrl = info.avatars.lastOrNull()?.url, bannerUrl = info.banners.lastOrNull()?.url,
            subscriberCount = info.subscriberCount.takeIf { it >= 0 },
            description = info.description,
            hasVideos = "videos" in tabs,
            handle = handle,
            verified = info.isVerified,
            canonicalUrl = info.url,
            availableTabs = tabs
        )
    }

    override suspend fun content(channelId: String, tab: String, continuation: String?): VideoPage = when (tab) {
        "videos" -> channelUploads(channelId, continuation)
        "shorts" -> channelShorts(channelId, continuation)
        "livestreams" -> runProvider {
            localizedListPage("live:" + channelId, continuation) { service.getChannelTabExtractorFromId(channelId, "livestreams") }
        }
        else -> VideoPage(emptyList(), null)
    }

    override suspend fun playlists(channelId: String, continuation: String?): ChannelPlaylistPage = runProvider {
        val scope = "channel-playlists:$channelId"
        val extractor = service.getChannelTabExtractorFromId(channelId, "playlists")
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else extractor.getPage(pages.resolve(scope, continuation))
        val rows = page.items.filterIsInstance<PlaylistInfoItem>().mapNotNull { item ->
            val id = try { service.playlistLHFactory.getId(item.url) }
                catch (_: org.schabi.newpipe.extractor.exceptions.ParsingException) { return@mapNotNull null }
            ChannelPlaylist(id, item.name, item.url, item.thumbnails.lastOrNull()?.url, item.streamCount.takeIf { it >= 0 })
        }.distinctBy { it.id }
        if (rows.isEmpty() && page.errors.isNotEmpty()) throw ExtractionFailure(FailureKind.PROVIDER)
        ChannelPlaylistPage(rows, pages.issue(scope, page.nextPage))
    }

    override suspend fun playlistVideos(playlistUrl: String, continuation: String?): VideoPage = runProvider {
        localizedListPage("playlist:" + service.playlistLHFactory.getId(playlistUrl), continuation) { service.getPlaylistExtractor(playlistUrl) }
    }

    override suspend fun uploads(channelId: String, continuation: String?): VideoPage =
        channelUploads(channelId, continuation)

    override suspend fun channelUploads(channelId: String, continuation: String?): VideoPage = runProvider {
        localizedListPage("channel:" + channelId, continuation) { service.getChannelTabExtractorFromId(channelId, "videos") }
    }

    override suspend fun channelShorts(channelId: String, continuation: String?): VideoPage = runProvider {
        val page = localizedListPage("shorts:" + channelId, continuation) { service.getChannelTabExtractorFromId(channelId, "shorts") }
        VideoPage(page.items.filter { it.isShort }, page.continuation)
    }

    override suspend fun related(videoId: String, continuation: String?): VideoPage = runProvider {
        if (continuation != null) throw ExtractionFailure(FailureKind.EXPIRED_PAGE)
        val info = StreamInfo.getInfo(service, service.streamLHFactory.fromId(videoId).url)
        VideoPage(mapper.items(info.relatedItems.orEmpty()), null)
    }

    override suspend fun videoSummary(videoId: String): VideoSummary = runProvider {
        mapper.summary(StreamInfo.getInfo(service, service.streamLHFactory.fromId(videoId).url))
    }

    override suspend fun playback(videoId: String): PlaybackPlan = runProvider(priority = true) {
        val info = StreamInfo.getInfo(service, service.streamLHFactory.fromId(videoId).url)
        val plan = StreamMapper.plan(info, mapper.summary(info))
        PlaybackPlan(plan.video, plan.options, mapper.items(info.relatedItems.orEmpty()).filterNot { it.id == videoId },
            plan.audioTracks, plan.captions, plan.description)
    }

    override suspend fun comments(videoId: String, continuation: String?, parentId: String?): CommentPage = runProvider {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}")))
        val root = "comments:$videoId"
        val scope = if (parentId == null) root else "$root:replies:$parentId"
        val extractor = service.getCommentsExtractor(service.streamLHFactory.fromId(videoId).url)
            ?: return@runProvider CommentPage(emptyList(), null, disabled = true)
        val page = if (continuation == null) {
            require(parentId == null)
            extractor.fetchPage()
            if (extractor.isCommentsDisabled || extractor.isLiveChat) return@runProvider CommentPage(emptyList(), null, disabled = true)
            extractor.initialPage
        } else extractor.getPage(commentPages.resolve(scope, continuation))
        if (page.items.isEmpty() && page.errors.isNotEmpty()) {
            val error = page.errors.first()
            if (error is Exception) throw error
            throw ExtractionFailure(FailureKind.PROVIDER)
        }
        val mapped = page.items.mapNotNull { item ->
            val id = item.commentId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val description = item.commentText
            VideoComment(id, item.uploaderName.orEmpty(), item.uploaderAvatars.lastOrNull()?.url,
                description.content().take(32768), description.type() == Description.Type.HTML,
                item.textualUploadDate?.takeIf { it.isNotBlank() }, item.likeCount.takeIf { it >= 0 },
                item.isPinned, item.replyCount.takeIf { it >= 0 },
                if (parentId == null) commentPages.issue("$root:replies:$id", item.replies) else null)
        }.distinctBy { it.id }
        CommentPage(mapped, commentPages.issue(scope, page.nextPage))
    }

    // NewPipe 0.27.1 advertises only en-GB for YouTube. For metadata lists, explicitly
    // try Thai if the bundled date parser supports it; retain the working English path.
    // A continuation carries the locale of the request that created it.
    private fun localizedListPage(scope: String, continuation: String?,
                                  create: () -> ListExtractor<out InfoItem>): VideoPage {
        val thai = org.schabi.newpipe.extractor.localization.Localization("th", "TH")
        fun fetch(useThai: Boolean, token: String?): VideoPage {
            val prefix = if (useThai) "th:" else "en:"
            val extractor = create()
            if (useThai) {
                extractor.forceLocalization(thai)
                extractor.timeAgoParser // fail before network if parser is unavailable
            }
            val page = listPage(prefix + scope, extractor, token)
            return VideoPage(page.items, page.continuation?.let { prefix + it })
        }
        if (continuation != null) {
            if (continuation.startsWith("th:")) return fetch(true, continuation.removePrefix("th:"))
            if (continuation.startsWith("en:")) return fetch(false, continuation.removePrefix("en:"))
            throw ExtractionFailure(FailureKind.EXPIRED_PAGE)
        }
        try { return fetch(true, null) }
        catch (error: Exception) {
            if (error is ReCaptchaException || error is IOException || error is kotlinx.coroutines.CancellationException ||
                generateSequence<Throwable>(error) { it.cause }.take(10).any { it is IOException || it is ReCaptchaException } ||
                (error is ExtractionFailure && error.kind in setOf(FailureKind.NETWORK, FailureKind.RATE_LIMITED))) throw error
            return fetch(false, null)
        }
    }

    private fun listPage(scope: String, extractor: ListExtractor<out InfoItem>, continuation: String?): VideoPage {
        val result = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(pages.resolve(scope, continuation))
        }
        val videos = mapper.items(result.items)
        if (videos.isEmpty() && result.errors.isNotEmpty()) {
            val cause = result.errors.first()
            if (cause is Exception) throw cause
            throw ExtractionFailure(FailureKind.PROVIDER)
        }
        return VideoPage(videos, pages.issue(scope, result.nextPage))
    }

    private suspend fun <T> runProvider(priority: Boolean = false, block: () -> T): T {
        if (priority) playbackWaiting.incrementAndGet()
        try {
            // Keep NewPipe globally serialized, but let queued playback jump discovery requests.
            while (true) {
                if ((priority || playbackWaiting.get() == 0) && mutex.tryLock()) break
                kotlinx.coroutines.delay(25)
            }
        } finally { if (priority) playbackWaiting.decrementAndGet() }
        try {
            return
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (error: ExtractionFailure) {
                throw error
            } catch (error: ReCaptchaException) {
                throw ExtractionFailure(FailureKind.RATE_LIMITED, error)
            } catch (error: ExtractionException) {
                val kind = if (generateSequence<Throwable>(error) { it.cause }.take(10).any { it is RateLimitedException }) {
                    FailureKind.RATE_LIMITED
                } else if (generateSequence<Throwable>(error) { it.cause }.take(10).any { it is IOException }) {
                    FailureKind.NETWORK
                } else FailureKind.PROVIDER
                throw ExtractionFailure(kind, error)
            } catch (error: RateLimitedException) {
                throw ExtractionFailure(FailureKind.RATE_LIMITED, error)
            } catch (error: IOException) {
                throw ExtractionFailure(FailureKind.NETWORK, error)
            }
        }
        } finally { mutex.unlock() }
    }
}
