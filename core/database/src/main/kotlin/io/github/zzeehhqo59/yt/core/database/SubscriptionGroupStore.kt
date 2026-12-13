package io.github.zzeehhqo59.yt.core.database

import androidx.room.withTransaction
import java.util.UUID

internal class SubscriptionGroupStore(private val db: YtDatabase) {
    private val groups = db.groups()

    suspend fun save(id: String?, input: String, selected: Set<String>) = db.withTransaction {
        val name = input.trim()
        require(name.isNotEmpty() && name.length <= 100)
        val old = id?.let { groups.find(it) }
        if (id != null && old == null) return@withTransaction
        val now = System.currentTimeMillis()
        val row = old?.copy(name = name, updatedAt = maxOf(now, old.updatedAt + 1))
            ?: SubscriptionGroup(UUID.randomUUID().toString(), name, now, now)
        val allowed = db.library().allSubscriptions().map { it.id }.toSet()
        groups.save(row)
        groups.clearMembers(row.id)
        selected.intersect(allowed).sorted().forEach { groups.add(SubscriptionGroupMember(row.id, it)) }
    }

    suspend fun delete(id: String) = db.withTransaction { groups.delete(id) }

    suspend fun unsubscribe(id: String) = db.withTransaction {
        groups.touchForUnsubscribe(id, System.currentTimeMillis())
        db.library().removeSubscription(id)
    }
}
