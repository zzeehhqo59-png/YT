package io.github.zzeehhqo59.yt

import io.github.zzeehhqo59.yt.core.database.LibraryBackup

private fun emptyBackup() = LibraryBackup(emptyList(), emptyList(), emptyList(), emptyList())

/** Isolate categories and keep transactions bounded; playlist order is preserved across chunks. */
internal fun takeoutBatches(backup: LibraryBackup, size: Int = 500): List<LibraryBackup> {
    require(size > 0)
    val empty = emptyBackup()
    return buildList {
        backup.history.chunked(size).forEach { add(empty.copy(history = it)) }
        backup.saved.chunked(size).forEach { add(empty.copy(saved = it)) }
        backup.subscriptions.chunked(size).forEach { add(empty.copy(subscriptions = it)) }
        backup.searches.chunked(size).forEach { add(empty.copy(searches = it)) }
        backup.playlists.forEach { list ->
            val chunks = list.orderedVideos.chunked(size).ifEmpty { listOf(emptyList()) }
            chunks.forEach { add(empty.copy(playlists = listOf(list.copy(videos = it)))) }
        }
    }
}

/** Return two or more smaller work units only when there is something to isolate. */
internal fun splitTakeoutBatch(backup: LibraryBackup): List<LibraryBackup> {
    val length = maxOf(backup.history.size, backup.saved.size, backup.subscriptions.size,
        backup.searches.size, backup.playlists.maxOfOrNull { it.videos.size } ?: 0)
    if (length <= 1) return emptyList()
    return takeoutBatches(backup, (length + 1) / 2)
}
