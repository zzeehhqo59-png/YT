package io.github.zzeehhqo59.yt.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName = "subscription_groups")
data class SubscriptionGroupRow(@PrimaryKey val id: String, val name: String, val createdAt: Long, val updatedAt: Long)

@Entity(tableName = "subscription_group_members", primaryKeys = ["groupId", "channelId"],
    foreignKeys = [
        ForeignKey(entity = SubscriptionGroupRow::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SubscriptionRow::class, parentColumns = ["id"], childColumns = ["channelId"], onDelete = ForeignKey.CASCADE)
    ], indices = [Index("channelId")])
data class SubscriptionGroupMember(val groupId: String, val channelId: String)

data class SubscriptionGroup(
    @Embedded val group: SubscriptionGroupRow,
    @Relation(parentColumn = "id", entityColumn = "groupId") val members: List<SubscriptionGroupMember>
) {
    val channelIds: Set<String> get() = members.map { it.channelId }.toSet()
}

@Dao
internal interface SubscriptionGroupDao {
    @Transaction
    @Query("SELECT * FROM subscription_groups ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<SubscriptionGroup>>
    @Transaction
    @Query("SELECT * FROM subscription_groups ORDER BY id")
    suspend fun all(): List<SubscriptionGroup>
    @Query("SELECT * FROM subscription_groups WHERE id = :id")
    suspend fun find(id: String): SubscriptionGroupRow?
    @Upsert suspend fun save(row: SubscriptionGroupRow)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(row: SubscriptionGroupMember)
    @Query("DELETE FROM subscription_group_members WHERE groupId = :id")
    suspend fun clearMembers(id: String)
    @Query("DELETE FROM subscription_groups WHERE id = :id")
    suspend fun delete(id: String)
    @Query("UPDATE subscription_groups SET updatedAt = MAX(:now, updatedAt + 1) WHERE id IN (SELECT groupId FROM subscription_group_members WHERE channelId = :channelId)")
    suspend fun touchGroupsForChannel(channelId: String, now: Long)
}

internal class SubscriptionGroupStore(private val db: YtDatabase) {
    private val dao = db.groups()
    suspend fun save(id: String?, input: String, channelIds: Set<String>) = db.withTransaction {
        val name = input.trim().take(100)
        require(name.isNotBlank())
        val old = id?.let { dao.find(it) }
        if (id != null && old == null) return@withTransaction
        val now = System.currentTimeMillis()
        val row = SubscriptionGroupRow(old?.id ?: UUID.randomUUID().toString(), name,
            old?.createdAt ?: now, maxOf(now, (old?.updatedAt ?: 0) + 1))
        val subscribed = db.library().allSubscriptions().map { it.id }.toSet()
        dao.save(row)
        dao.clearMembers(row.id)
        channelIds.intersect(subscribed).forEach { dao.add(SubscriptionGroupMember(row.id, it)) }
    }
    suspend fun delete(id: String) { dao.delete(id) }
}
