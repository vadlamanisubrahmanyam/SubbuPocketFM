package com.subbu.pocketwave.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        StationEntity::class, PresetEntity::class, RecentEntity::class,
        RecordingEntity::class, ScheduleEntity::class, SongEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stations(): StationDao
    abstract fun presets(): PresetDao
    abstract fun history(): HistoryDao
    abstract fun recordings(): RecordingDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "pocketwave.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
