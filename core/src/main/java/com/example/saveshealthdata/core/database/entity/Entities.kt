package com.example.saveshealthdata.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SourceType { HEVY, IMPORTED }
enum class SyncStatus { SYNCED, PENDING, TEMP_ERROR, SUSPECT_MISSING }
enum class LifecycleState { ACTIVE, ARCHIVED, DELETED }

@Entity(
    tableName = "exercises",
    indices = [
        Index("name"),
        Index(value = ["hevyTemplateId"], unique = true),
    ],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val equipment: String? = null,
    val movementPattern: String? = null,
    val loadMode: String? = null,
    val createdAt: Long,
    val hevyTemplateId: String? = null,
)

@Entity(
    tableName = "source_sessions",
    indices = [
        Index(value = ["hevyUrl"], unique = true),
        Index(value = ["healthConnectId"], unique = true),
        Index(value = ["hevyWorkoutId"], unique = true),
        Index("performedOn"),
    ],
)
data class SourceSessionEntity(
    @PrimaryKey val id: String,
    val title: String?,
    val performedOn: String,
    val startedAtEpochMs: Long?,
    val timeZoneId: String?,
    val sourceType: SourceType,
    val hevyUrl: String?,
    val healthConnectId: String?,
    val syncStatus: SyncStatus,
    val lifecycleState: LifecycleState,
    val contentHash: String?,
    val lastCheckedAt: Long?,
    val lastSuccessfulSyncAt: Long?,
    val hevyWorkoutId: String? = null,
)

@Entity(
    tableName = "exercise_performances",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SourceSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("exerciseId"),
        Index(
            value = ["sourceSessionId", "sourceOrdinal"],
            unique = true,
        ),
    ],
)
data class ExercisePerformanceEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val sourceSessionId: String,
    val sourceOrdinal: Int,
    val originalName: String,
    val setsJson: String,
    val setsSchemaVersion: Int,
)

@Entity(tableName = "exercise_groups")
data class ExerciseGroupEntity(@PrimaryKey val id: String, val name: String)

@Entity(
    tableName = "exercise_group_members", primaryKeys = ["groupId", "exerciseId"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId")],
)
data class ExerciseGroupMemberEntity(val groupId: String, val exerciseId: String)

@Entity(tableName = "import_markers")
data class ImportMarkerEntity(@PrimaryKey val key: String, val completedAt: Long)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val key: String,
    val valueEpochMs: Long,
)
