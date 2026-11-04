package com.example.saveshealthdata.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.saveshealthdata.core.database.converter.DatabaseConverters
import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.*

@Database(entities = [ExerciseEntity::class, SourceSessionEntity::class, ExercisePerformanceEntity::class, ExerciseGroupEntity::class, ExerciseGroupMemberEntity::class, ImportMarkerEntity::class], version = 1, exportSchema = true)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trainingDao(): TrainingDao
}
