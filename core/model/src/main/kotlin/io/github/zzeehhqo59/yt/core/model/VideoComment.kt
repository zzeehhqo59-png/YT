package io.github.zzeehhqo59.yt.core.model

/** Read-only provider data. The reply token is opaque and never persisted. */
data class VideoComment(
    val id: String,
    val author: String,
    val avatarUrl: String?,
    val text: String,
    val html: Boolean,
    val posted: String?,
    val likes: Int?,
    val pinned: Boolean,
    val replyCount: Int?,
    val replies: String?
)

data class CommentPage(
    val items: List<VideoComment>,
    val continuation: String?,
    val disabled: Boolean = false
)
