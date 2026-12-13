package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.ContentAvailability

internal class VideoMapper(private val service: StreamingService) {
    fun items(items: List<InfoItem>): List<VideoSummary> = items.filterIsInstance<StreamInfoItem>()
        .mapNotNull { item ->
            try {
                VideoSummary(
                    id = service.streamLHFactory.getId(item.url), title = item.name,
                    channelName = item.uploaderName.orEmpty(),
                    thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                    durationSeconds = item.duration.takeIf { it >= 0 },
                    viewCount = item.viewCount.takeIf { it >= 0 },
                    isShort = item.isShortFormContent,
                    publishedLabel = item.textualUploadDate,
                    channelUrl = item.uploaderUrl, channelAvatarUrl = item.uploaderAvatars.lastOrNull()?.url,
                    publishedAtMillis = item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli(),
                    membersOnly = item.contentAvailability == ContentAvailability.MEMBERSHIP
                )
            } catch (_: org.schabi.newpipe.extractor.exceptions.ParsingException) {
                null
            }
        }.distinctBy { it.id }

    fun summary(info: StreamInfo): VideoSummary = VideoSummary(
        id = service.streamLHFactory.getId(info.url), title = info.name,
        channelName = info.uploaderName.orEmpty(), thumbnailUrl = info.thumbnails.lastOrNull()?.url,
        durationSeconds = info.duration.takeIf { it >= 0 }, viewCount = info.viewCount.takeIf { it >= 0 },
        publishedLabel = info.textualUploadDate,
        channelUrl = info.uploaderUrl, channelAvatarUrl = info.uploaderAvatars.lastOrNull()?.url,
        publishedAtMillis = info.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli(),
        membersOnly = info.contentAvailability == ContentAvailability.MEMBERSHIP
    )
}
