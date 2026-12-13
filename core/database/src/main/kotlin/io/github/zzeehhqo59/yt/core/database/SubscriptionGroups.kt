package io.github.zzeehhqo59.yt.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "subscription_groups")
data class SubscriptionGroup(@PrimaryKey val id: String, val name: String, val createdAt: Long, val updatedAt: Long)

@Entity(tableName = "subscription_group_members", primaryKeys = ["groupId", "channelId"],
    foreignKeys = [
        ForeignKey(entity = SubscriptionGroup::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SubscriptionRow::class, parentColumns = ["id"], childColumns = ["channelId"], onDelete = ForeignKey.CASCADE)
    ], indices = [Index("channelId")])
data class SubscriptionGroupMember(val groupId: String, val channelId: String)

data class SubscriptionGroupBundle(
    @Embedded val group: SubscriptionGroup,
    @Relation(parentColumn = "id", entityColumn = "groupId") val members: List<SubscriptionGroupMember>
) {
    val channelIds get() = members.map { it.channelId }.sorted()
}

@Dao
internal interface SubscriptionGroupDao {
    @Transaction @Query("SELECT * FROM subscription_groups ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<SubscriptionGroupBundle>>
    @Transaction @Query("SELECT * FROM subscription_groups ORDER BY name COLLATE NOCASE, id")
    suspend fun all(): List<SubscriptionGroupBundle>
    @Query("SELECT * FROM subscription_groups WHERE id = :id")
    suspend fun find(id: String): SubscriptionGroup?
    @Upsert suspend fun save(group: SubscriptionGroup)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(member: SubscriptionGroupMember)
    @Query("DELETE FROM subscription_group_members WHERE groupId = :id") suspend fun clearMembers(id: String)
    @Query("DELETE FROM subscription_groups WHERE id = :id") suspend fun delete(id: String)
    @Query("UPDATE subscription_groups SET updatedAt = MAX(updatedAt + 1, :now) WHERE id IN (SELECT groupId FROM subscription_group_members WHERE channelId = :channelId)")
    suspend fun touchForUnsubscribe(channelId: String, now: Long)
}
