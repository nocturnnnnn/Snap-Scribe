package com.genius.snapscribe.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SnapEntity::class, SnapFtsEntity::class],
    version = 2,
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
                .addMigrations(object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE snaps ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE snaps ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE snaps ADD COLUMN digest TEXT")
                        db.execSQL("CREATE INDEX index_snaps_amountRupiah ON snaps(amountRupiah)")
                        db.execSQL("CREATE UNIQUE INDEX index_snaps_digest ON snaps(digest)")
                        // v1 set this flag on every OCR result without user review.
                        db.execSQL("UPDATE snaps SET verified = 0")
                    }
                })
                .build()
    }
}
