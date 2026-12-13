package io.github.zzeehhqo59.yt.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface LibraryDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    suspend fun allHistory(): List<HistoryRow>
    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    suspend fun allSaved(): List<SavedRow>
    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    suspend fun allSubscriptions(): List<SubscriptionRow>
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 100")
    suspend fun allSearches(): List<SearchRow>
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    fun history(): Flow<List<HistoryRow>>
    @Query("SELECT * FROM watch_history WHERE id = :id LIMIT 1")
    suspend fun historyFor(id: String): HistoryRow?
    @Upsert suspend fun saveHistory(row: HistoryRow)
    @Query("DELETE FROM watch_history WHERE id = :id") suspend fun removeHistory(id: String)
    @Query("DELETE FROM watch_history") suspend fun clearHistory()

    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    fun saved(): Flow<List<SavedRow>>
    @Upsert suspend fun saveVideo(row: SavedRow)
    @Query("DELETE FROM saved_videos WHERE id = :id AND kind = :kind")
    suspend fun removeSaved(id: String, kind: String)

    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    fun subscriptions(): Flow<List<SubscriptionRow>>
    @Upsert suspend fun saveSubscription(row: SubscriptionRow)
    @Query("UPDATE subscriptions SET avatarUrl = :avatar WHERE id = :id AND (avatarUrl IS NULL OR avatarUrl = '')")
    suspend fun fillSubscriptionAvatar(id: String, avatar: String)
    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun removeSubscription(id: String)

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 100")
    fun searches(): Flow<List<SearchRow>>
    @Upsert suspend fun saveSearch(row: SearchRow)
    @Query("DELETE FROM search_history WHERE query NOT IN (SELECT query FROM search_history ORDER BY searchedAt DESC LIMIT 100)")
    suspend fun trimSearches()
    @Query("DELETE FROM search_history WHERE query = :query") suspend fun removeSearch(query: String)
    @Query("DELETE FROM search_history") suspend fun clearSearches()
}
