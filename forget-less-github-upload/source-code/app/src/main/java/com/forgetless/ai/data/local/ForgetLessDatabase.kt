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
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.SavedDestinationEntity

@Database(
    entities = [HabitEntity::class, HabitEventEntity::class, SavedDestinationEntity::class],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ForgetLessDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao
    abstract fun habitEventDao(): HabitEventDao
    abstract fun savedDestinationDao(): SavedDestinationDao

    companion object {
        @Volatile private var INSTANCE: ForgetLessDatabase? = null

        // EXAMPLE for when you change the schema later (e.g. add a column):
        // val MIGRATION_1_2 = object : Migration(1, 2) {
        //     override fun migrate(db: SupportSQLiteDatabase) {
        //         db.execSQL("ALTER TABLE habits ADD COLUMN colorTag TEXT")
        //     }
        // }
        // Then add .addMigrations(MIGRATION_1_2) below instead of fallbackToDestructiveMigration().

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN reminderTime2Minutes INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN scheduledDaysMask INTEGER NOT NULL DEFAULT 127")
            }
        }

        fun getInstance(context: Context): ForgetLessDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgetLessDatabase::class.java,
                    "forgetless.db"
                )
                    // Only used until the first real migration is written above.
                    // Once this ships to real users, replace with real Migration objects
                    // so their data isn't wiped on an update.
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build().also { INSTANCE = it }
            }
        }
    }
}
