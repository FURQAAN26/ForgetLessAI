package com.forgetless.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.dao.SavedDestinationDao
import com.forgetless.ai.data.local.dao.SubtaskDao
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SubtaskEntity

@Database(
    entities = [HabitEntity::class, HabitEventEntity::class, SavedDestinationEntity::class, SubtaskEntity::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ForgetLessDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao
    abstract fun habitEventDao(): HabitEventDao
    abstract fun savedDestinationDao(): SavedDestinationDao
    abstract fun subtaskDao(): SubtaskDao

    companion object {
        @Volatile private var INSTANCE: ForgetLessDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN reminderTime2Minutes INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN scheduledDaysMask INTEGER NOT NULL DEFAULT 127")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN isOneOff INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN dueAtEpochMillis INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN recurrenceType TEXT NOT NULL DEFAULT 'WEEKDAYS'")
                db.execSQL("ALTER TABLE habits ADD COLUMN customSoundUri TEXT")
                db.execSQL("ALTER TABLE habits ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE habits ADD COLUMN updatedAtEpochMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS subtasks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        habitId INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        isDone INTEGER NOT NULL DEFAULT 0,
                        sortOrder INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(habitId) REFERENCES habits(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_subtasks_habitId ON subtasks(habitId)")
            }
        }

        fun getInstance(context: Context): ForgetLessDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgetLessDatabase::class.java,
                    "forgetless.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build().also { INSTANCE = it }
            }
        }
    }
}
