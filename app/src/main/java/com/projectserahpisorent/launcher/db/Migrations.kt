package com.projectserahpisorent.launcher.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Every time you change an @Entity: raise the version in AppDatabase, add a
 * Migration here and list it in ALL. Never drop the earnings tables.
 */
object Migrations {

    private val FROM_1_TO_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `session_logs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`startTime` INTEGER NOT NULL, " +
                        "`endTime` INTEGER NOT NULL, " +
                        "`durationSeconds` INTEGER NOT NULL, " +
                        "`amountPeso` INTEGER NOT NULL)"
            )
        }
    }

    val ALL = arrayOf<Migration>(FROM_1_TO_2)
}
