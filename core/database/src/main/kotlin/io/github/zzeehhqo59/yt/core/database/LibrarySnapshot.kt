package io.github.zzeehhqo59.yt.core.database

enum class SavedKind { LIKE, WATCH_LATER, DISLIKE }
enum class LibrarySection { HISTORY, LIKES, LATER }

data class LibrarySnapshot(
    val loaded: Boolean = false,
    val history: List<HistoryRow> = emptyList(),
    val saved: List<SavedRow> = emptyList(),
    val subscriptions: List<SubscriptionRow> = emptyList(),
    val searches: List<SearchRow> = emptyList(),
    val error: String? = null,
    val playlists: List<PlaylistBundle> = emptyList(),
    val groups: List<SubscriptionGroup> = emptyList()
) {
    fun contains(id: String, kind: SavedKind): Boolean = saved.any { it.video.id == id && it.kind == kind.name }
    fun subscribed(id: String): Boolean = subscriptions.any { it.id == id }
}
