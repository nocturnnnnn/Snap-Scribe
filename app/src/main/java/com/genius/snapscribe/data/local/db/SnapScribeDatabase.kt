package com.genius.snapscribe.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SnapEntity::class, SnapFtsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SnapScribeDatabase : RoomDatabase() {
    abstract fun snapDao(): SnapDao

    companion object {
        fun create(context: Context): SnapScribeDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SnapScribeDatabase::class.java,
                "snapscribe.db",
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
