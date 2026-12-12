package io.github.zzeehhqo59.yt.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [HistoryRow::class, SavedRow::class, SubscriptionRow::class, SearchRow::class],
    version = 1, exportSchema = true)
internal abstract class YtDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        fun open(context: Context): YtDatabase =
            Room.databaseBuilder(context.applicationContext, YtDatabase::class.java, "yt-library.db")
                // Future versions MUST supply explicit migrations. Never erase a user's library.
                .build()
    }
}
