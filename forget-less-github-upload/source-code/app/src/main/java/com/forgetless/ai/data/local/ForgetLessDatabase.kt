package com.forgetless.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.forgetless.ai.data.local.dao.FocusSessionDao
import com.forgetless.ai.data.local.dao.ForgettingLogDao
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.dao.SavedDestinationDao
import com.forgetless.ai.data.local.dao.SavedRouteDao
import com.forgetless.ai.data.local.dao.SubtaskDao
import com.forgetless.ai.data.local.dao.TimetableDao
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.ForgettingLogEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.data.local.entity.SubtaskEntity
import com.forgetless.ai.data.local.entity.TimetableDayOverrideEntity
import com.forgetless.ai.data.local.entity.TimetableSlotEntity

@Database(
    entities = [
        HabitEntity::class,
        HabitEventEntity::class,
        SavedDestinationEntity::class,
        SubtaskEntity::class,
        FocusSessionEntity::class,
        SavedRouteEntity::class,
        TimetableSlotEntity::class,
        TimetableDayOverrideEntity::class,
        ForgettingLogEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ForgetLessDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao
    abstract fun habitEventDao(): HabitEventDao
    abstract fun savedDestinationDao(): SavedDestinationDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun timetableDao(): TimetableDao
    abstract fun forgettingLogDao(): ForgettingLogDao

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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS focus_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        habitId INTEGER,
                        taskTitle TEXT NOT NULL,
                        focusMinutes INTEGER NOT NULL,
                        breakMinutes INTEGER NOT NULL,
                        startedAtEpochMillis INTEGER NOT NULL,
                        completedAtEpochMillis INTEGER NOT NULL,
                        wasCompleted INTEGER NOT NULL DEFAULT 1,
                        xpEarned INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(habitId) REFERENCES habits(id) ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_focus_sessions_habitId ON focus_sessions(habitId)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN externalEventId TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_routes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        destinationName TEXT NOT NULL,
                        routeLabel TEXT NOT NULL,
                        encodedPolyline TEXT NOT NULL DEFAULT '',
                        waypointLat REAL,
                        waypointLng REAL,
                        destLat REAL NOT NULL DEFAULT 0.0,
                        destLng REAL NOT NULL DEFAULT 0.0,
                        usageCount INTEGER NOT NULL DEFAULT 1,
                        avgDurationMins INTEGER NOT NULL DEFAULT 20,
                        rankOrder INTEGER NOT NULL DEFAULT 1,
                        lastUsedEpochMillis INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS timetable_slots (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dayOfWeek INTEGER NOT NULL,
                        subjectName TEXT NOT NULL,
                        type TEXT NOT NULL,
                        startTime TEXT NOT NULL,
                        requiredItems TEXT NOT NULL,
                        isOverriddenCancelled INTEGER NOT NULL DEFAULT 0,
                        customOverrideItems TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS timetable_day_overrides (
                        dateIso TEXT PRIMARY KEY NOT NULL,
                        isHoliday INTEGER NOT NULL DEFAULT 0,
                        extraItemsCsv TEXT NOT NULL DEFAULT '',
                        note TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS forgetting_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        itemName TEXT NOT NULL,
                        category TEXT NOT NULL,
                        dayOfWeek INTEGER NOT NULL,
                        weatherCondition TEXT NOT NULL,
                        wasSnoozedCount INTEGER NOT NULL DEFAULT 0,
                        wasMissed INTEGER NOT NULL DEFAULT 0,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ForgetLessDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgetLessDatabase::class.java,
                    "forgetless.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build().also { INSTANCE = it }
            }
        }
    }
}
