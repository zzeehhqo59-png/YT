package io.github.zzeehhqo59.yt.core.database

import android.content.Context
import androidx.room.*

@Entity(tableName = "short_exposures", indices = [Index("seenAt")])
internal data class ShortExposure(@PrimaryKey val id: String, val seenAt: Long)

@Dao
internal interface ShortExposureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rows: List<ShortExposure>)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun migrate(rows: List<ShortExposure>)
    @Query("SELECT id FROM short_exposures WHERE id IN (:ids) AND seenAt >= :cutoff")
    suspend fun seen(ids: List<String>, cutoff: Long): List<String>
    @Query("DELETE FROM short_exposures WHERE seenAt < :cutoff")
    suspend fun expire(cutoff: Long)
    @Query("DELETE FROM short_exposures")
    suspend fun clear()
}

@Database(entities = [ShortExposure::class], version = 1, exportSchema = false)
internal abstract class ShortExposureDatabase : RoomDatabase() {
    abstract fun exposure(): ShortExposureDao
}

/** Independent from library export, deletion and recommendation reset. */
class ShortExposureStore(context: Context) {
    private val db = Room.databaseBuilder(context.applicationContext, ShortExposureDatabase::class.java,
        "yt-short-exposure.db").build()
    private val dao = db.exposure()
    suspend fun mark(id: String, time: Long) = dao.put(listOf(ShortExposure(id, time)))
    suspend fun migrate(values: Map<String, Long>) {
        values.entries.chunked(200).forEach { batch -> dao.migrate(batch.map { ShortExposure(it.key, it.value) }) }
    }
    suspend fun seen(ids: Collection<String>, cutoff: Long): Set<String> =
        ids.distinct().chunked(200).flatMap { dao.seen(it, cutoff) }.toSet()
    suspend fun expire(cutoff: Long) = dao.expire(cutoff)
    suspend fun clear() = dao.clear()
}
