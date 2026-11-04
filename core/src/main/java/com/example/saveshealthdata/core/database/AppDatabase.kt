package com.example.saveshealthdata.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.saveshealthdata.core.database.converter.DatabaseConverters
import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.*

@Database(entities = [ExerciseEntity::class, SourceSessionEntity::class, ExercisePerformanceEntity::class, ExerciseGroupEntity::class, ExerciseGroupMemberEntity::class, ImportMarkerEntity::class], version = 2, exportSchema = true)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trainingDao(): TrainingDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN hevyTemplateId TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_exercises_hevyTemplateId ON exercises (hevyTemplateId)")
                db.execSQL("ALTER TABLE source_sessions ADD COLUMN hevyWorkoutId TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_source_sessions_hevyWorkoutId ON source_sessions (hevyWorkoutId)")
            }
        }
    }
}
