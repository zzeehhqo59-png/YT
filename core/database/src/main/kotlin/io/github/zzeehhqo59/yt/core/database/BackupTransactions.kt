package io.github.zzeehhqo59.yt.core.database

import androidx.room.withTransaction

internal class BackupTransactions(private val database: YtDatabase) {
    private val dao = database.library()

    suspend fun snapshot(): LibraryBackup = database.withTransaction {
        LibraryBackup(dao.allHistory(), dao.allSaved(), dao.allSubscriptions(), dao.allSearches(), database.playlists().all().map { it.copy(videos = it.orderedVideos) }, database.groups().all().map { it.copy(members = it.members.sortedBy { member -> member.channelId }) })
    }

    /** Newer timestamp wins; equal timestamps preserve the existing local record.
     * A transaction either commits the entire import or rolls back every change.
     */
    suspend fun merge(backup: LibraryBackup) = database.withTransaction {
        val history = dao.allHistory().associateBy { it.video.id }.toMutableMap()
        for (row in backup.history) {
            val old = history[row.video.id]
            if (old == null || row.watchedAt > old.watchedAt) {
                dao.saveHistory(row); history[row.video.id] = row
            }
        }
        val saved = dao.allSaved().associateBy { it.video.id to it.kind }.toMutableMap()
        for (row in backup.saved) {
            val key = row.video.id to row.kind
            val old = saved[key]
            val opposite = when (row.kind) {
                SavedKind.LIKE.name -> SavedKind.DISLIKE.name
                SavedKind.DISLIKE.name -> SavedKind.LIKE.name
                else -> null
            }?.let { row.video.id to it }
            val conflicting = opposite?.let { saved[it] }
            if ((old == null || row.savedAt > old.savedAt) &&
                (conflicting == null || row.savedAt > conflicting.savedAt)) {
                if (opposite != null) {
                    dao.removeSaved(opposite.first, opposite.second)
                    saved.remove(opposite)
                }
                dao.saveVideo(row); saved[key] = row
            }
        }
        val channels = dao.allSubscriptions().associateBy { it.id }.toMutableMap()
        for (row in backup.subscriptions) {
            val old = channels[row.id]
            if (old == null || row.subscribedAt > old.subscribedAt) {
                dao.saveSubscription(row); channels[row.id] = row
            }
        }
        val searches = dao.allSearches().associateBy { it.query }.toMutableMap()
        for (row in backup.searches) {
            val old = searches[row.query]
            if (old == null || row.searchedAt > old.searchedAt) {
                dao.saveSearch(row); searches[row.query] = row
            }
        }
        dao.trimSearches()
        val playlistDao = database.playlists()
        for (bundle in backup.playlists) {
            val row = bundle.playlist
            val old = playlistDao.find(row.id)
            if (old == null || row.updatedAt > old.updatedAt) {
                playlistDao.save(row)
                playlistDao.clearVideos(row.id)
                bundle.orderedVideos.forEach { playlistDao.saveVideo(it) }
            }
        }
        val groupDao = database.groups()
        for (group in backup.groups) {
            val row = group.group
            val old = groupDao.find(row.id)
            if (old == null || row.updatedAt > old.updatedAt) {
                groupDao.save(row)
                groupDao.clearMembers(row.id)
                group.members.filter { it.channelId in channels }.forEach { groupDao.add(it) }
            }
        }
    }
}
