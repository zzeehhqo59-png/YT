package io.github.zzeehhqo59.yt.core.database

/** Portable user library; intentionally independent of database schema and Room. */
data class LibraryBackup(
    val history: List<HistoryRow>,
    val saved: List<SavedRow>,
    val subscriptions: List<SubscriptionRow>,
    val searches: List<SearchRow>,
    val playlists: List<PlaylistBundle> = emptyList(),
    val groups: List<SubscriptionGroupBundle> = emptyList()
) {
    val count get() = history.size + saved.size + subscriptions.size + searches.size + playlists.size + playlists.sumOf { it.videos.size } + groups.size + groups.sumOf { it.members.size }
}
