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

class NewPipeAdapter(override val providerVersion: String) : VideoExtractor, PlaybackExtractor, ChannelProvider, ShortsProvider {
    private val pages = PageRegistry()
    private val mutex = Mutex()
    private val service by lazy {
        NewPipe.init(HttpDownloader())
        NewPipe.getService("YouTube")
    }
    private val mapper by lazy { VideoMapper(service) }

    override suspend fun suggestions(query: String): List<String> = runProvider {
        service.suggestionExtractor.suggestionList(query.trim()).filter { it.isNotBlank() }.distinct().take(10)
    }

    override suspend fun search(query: String, continuation: String?): VideoPage = runProvider {
        val scope = "search:" + query.trim()
        val extractor = service.getSearchExtractor(query.trim(), listOf("videos"), "")
        try {
            listPage(scope, extractor, continuation)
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
            val extractor = service.getChannelTabExtractorFromId(channelId, "livestreams")
            listPage("live:" + channelId, extractor, continuation)
        }
        else -> VideoPage(emptyList(), null)
    }

    override suspend fun uploads(channelId: String, continuation: String?): VideoPage =
        channelUploads(channelId, continuation)

    override suspend fun channelUploads(channelId: String, continuation: String?): VideoPage = runProvider {
        val extractor = service.getChannelTabExtractorFromId(channelId, "videos")
        listPage("channel:" + channelId, extractor, continuation)
    }

    override suspend fun channelShorts(channelId: String, continuation: String?): VideoPage = runProvider {
        val extractor = service.getChannelTabExtractorFromId(channelId, "shorts")
        val page = listPage("shorts:" + channelId, extractor, continuation)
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

    override suspend fun playback(videoId: String): PlaybackPlan = runProvider {
        val info = StreamInfo.getInfo(service, service.streamLHFactory.fromId(videoId).url)
        val plan = StreamMapper.plan(info, mapper.summary(info))
        PlaybackPlan(plan.video, plan.options, mapper.items(info.relatedItems.orEmpty()).filterNot { it.id == videoId },
            plan.audioTracks, plan.captions, plan.description)
    }

    private fun listPage(scope: String, extractor: ListExtractor<InfoItem>, continuation: String?): VideoPage {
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

    private suspend fun <T> runProvider(block: () -> T): T = mutex.withLock {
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
    }
}
