package io.github.zzeehhqo59.yt.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.ChannelSummary

/** Metadata only. Never store extracted playback URLs or authentication tokens. */
data class StoredVideo(
    val id: String, val title: String, val channelName: String, val thumbnailUrl: String?,
    val durationSeconds: Long?, val viewCount: Long?, val isShort: Boolean,
    val publishedLabel: String?, val channelUrl: String?, val channelAvatarUrl: String?
) {
    fun summary() = VideoSummary(id, title, channelName, thumbnailUrl, durationSeconds,
        viewCount, isShort, publishedLabel, channelUrl, channelAvatarUrl)
    companion object {
        fun from(video: VideoSummary) = StoredVideo(video.id, video.title, video.channelName,
            video.thumbnailUrl, video.durationSeconds, video.viewCount, video.isShort,
            video.publishedLabel, video.channelUrl, video.channelAvatarUrl)
    }
}

@Entity(tableName = "watch_history", primaryKeys = ["id"], indices = [Index("watchedAt")])
data class HistoryRow(@Embedded val video: StoredVideo, val positionMs: Long,
                      val durationMs: Long, val watchedAt: Long, val completed: Boolean)

@Entity(tableName = "saved_videos", primaryKeys = ["id", "kind"], indices = [Index(value = ["kind", "savedAt"])])
data class SavedRow(@Embedded val video: StoredVideo, val kind: String, val savedAt: Long)

@Entity(tableName = "subscriptions")
data class SubscriptionRow(@PrimaryKey val id: String, val name: String, val url: String,
                           val avatarUrl: String?, val subscribedAt: Long) {
    companion object {
        fun from(channel: ChannelSummary, url: String, time: Long) =
            SubscriptionRow(channel.id, channel.name, url, channel.avatarUrl, time)
    }
}

@Entity(tableName = "search_history")
data class SearchRow(@PrimaryKey val query: String, val searchedAt: Long)
