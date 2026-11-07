package com.example.saveshealthdata.features.sync.data

import androidx.room.withTransaction
import com.example.saveshealthdata.core.database.AppDatabase
import com.example.saveshealthdata.core.database.entity.ExerciseEntity
import com.example.saveshealthdata.core.database.entity.ExercisePerformanceEntity
import com.example.saveshealthdata.core.database.entity.LifecycleState
import com.example.saveshealthdata.core.database.entity.SourceSessionEntity
import com.example.saveshealthdata.core.database.entity.SourceType
import com.example.saveshealthdata.core.database.entity.SyncMetadataEntity
import com.example.saveshealthdata.core.database.entity.SyncStatus
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.HevySyncRepository
import com.example.saveshealthdata.features.workouts.domain.model.HevyExercise
import com.example.saveshealthdata.features.workouts.domain.model.HevySet
import com.example.saveshealthdata.features.workouts.domain.model.HevySetType
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutDetailsRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.security.MessageDigest
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomHevySyncRepository(
    private val database: AppDatabase,
    private val details: WorkoutDetailsRepository,
    private val clock: Clock,
) : HevySyncRepository {
    override suspend fun refresh(sourceSessionId: String): HevySaveResult {
        val source = requireNotNull(database.trainingDao().session(sourceSessionId))
        require(source.sourceType == SourceType.HEVY)
        require(source.lifecycleState == LifecycleState.ACTIVE)
        return sync(
            url = requireNotNull(source.hevyUrl),
            refresh = true,
            healthConnectId = source.healthConnectId,
        )
    }

    override suspend fun deleteLocal(sourceSessionId: String) {
        database.trainingDao().deleteLocalSession(sourceSessionId)
    }

    override suspend fun lastHealthConnectSyncAt(): Long? =
        database.trainingDao().syncMetadata(HEALTH_CONNECT_SYNC_KEY)

    override suspend fun markHealthConnectSyncSuccessful(epochMs: Long) {
        database.trainingDao().upsertSyncMetadata(
            SyncMetadataEntity(HEALTH_CONNECT_SYNC_KEY, epochMs),
        )
    }

    override suspend fun sync(
        url: String,
        refresh: Boolean,
        healthConnectId: String?,
    ): HevySaveResult {
        val cleanUrl = canonicalUrl(url)
        val dao = database.trainingDao()
        val known = dao.sessionByUrl(cleanUrl)
            ?: healthConnectId?.let { dao.sessionByHealthConnectId(it) }
        if (known != null && known.lifecycleState != LifecycleState.ACTIVE) {
            return HevySaveResult.SUPPRESSED
        }
        if (known != null && !refresh) {
            healthConnectId?.let {
                dao.linkHealthConnectIdIfMissing(known.id, it)
            }
            return HevySaveResult.ALREADY_KNOWN
        }

        // Network and normalization finish before the Room transaction starts.
        val parsed = details.load(cleanUrl)
        require(parsed.warnings.isEmpty()) { "Incomplete workout response" }
        val workout = parsed.workout
        val canonicalId = UUID.fromString(
            requireNotNull(workout.canonicalId),
        ).toString()
        val remembered = known ?: dao.sessionByHevyId(canonicalId)
        val timeZone = remembered?.timeZoneId
            ?.let(::validZoneId)
            ?: clock.zone
        val localDate = workout.date.zoneOffset?.let { workout.date.localDate }
            ?: workout.date.instant?.atZone(timeZone)?.toLocalDate()
            ?: workout.date.localDate
            ?: throw IllegalArgumentException("Workout date unavailable")
        val normalized = workout.exercises.mapIndexed(::normalizeExercise)
        require(normalized.isNotEmpty())
        val snapshot = NormalizedSnapshot(
            title = workout.title,
            performedOn = localDate.toString(),
            startedAt = workout.date.instant?.toEpochMilli(),
            exercises = normalized,
        )
        val hash = snapshot.hash()
        val now = clock.millis()

        return database.withTransaction {
            val existingByUrl = dao.sessionByUrl(cleanUrl)
            val existingById = dao.sessionByHevyId(canonicalId)
            require(
                existingByUrl == null ||
                    existingById == null ||
                    existingByUrl.id == existingById.id,
            ) { "Conflicting workout identity" }
            val previous = existingById ?: existingByUrl
            require(
                previous?.hevyWorkoutId == null ||
                    previous.hevyWorkoutId == canonicalId,
            ) { "Workout identity changed" }
            if (previous != null && previous.lifecycleState != LifecycleState.ACTIVE) {
                return@withTransaction HevySaveResult.SUPPRESSED
            }
            if (previous != null && !refresh) {
                healthConnectId?.let {
                    dao.linkHealthConnectIdIfMissing(previous.id, it)
                }
                return@withTransaction HevySaveResult.ALREADY_KNOWN
            }

            val id = previous?.id ?: UUID.randomUUID().toString()
            val oldPerformances = previous?.let {
                dao.performancesForSession(id)
            }.orEmpty()
            val additions = mutableListOf<ExerciseEntity>()
            val pending = mutableMapOf<String, ExerciseEntity>()
            val performances = normalized.mapIndexed { ordinal, exercise ->
                val exerciseId = resolveExerciseId(
                    exercise = exercise,
                    ordinal = ordinal,
                    oldPerformances = oldPerformances,
                    pending = pending,
                    additions = additions,
                    now = now,
                )
                ExercisePerformanceEntity(
                    id = UUID.randomUUID().toString(),
                    exerciseId = exerciseId,
                    sourceSessionId = id,
                    sourceOrdinal = ordinal,
                    originalName = exercise.name,
                    setsJson = Json.encodeToString(exercise.sets),
                    setsSchemaVersion = SETS_SCHEMA_VERSION,
                )
            }
            val zoneId = workout.date.zoneOffset?.id
                ?: timeZone.id.takeIf { workout.date.instant != null }
            val session = SourceSessionEntity(
                id = id,
                title = workout.title,
                performedOn = snapshot.performedOn,
                startedAtEpochMs = snapshot.startedAt,
                timeZoneId = zoneId,
                sourceType = SourceType.HEVY,
                hevyUrl = previous?.hevyUrl ?: cleanUrl,
                healthConnectId = previous?.healthConnectId ?: healthConnectId,
                syncStatus = SyncStatus.SYNCED,
                lifecycleState = LifecycleState.ACTIVE,
                contentHash = hash,
                lastCheckedAt = now,
                lastSuccessfulSyncAt = now,
                hevyWorkoutId = canonicalId,
            )
            dao.saveSnapshot(session, additions, performances)
            when {
                previous == null -> HevySaveResult.ADDED
                previous.contentHash == hash -> HevySaveResult.UNCHANGED
                else -> HevySaveResult.UPDATED
            }
        }
    }

    private suspend fun resolveExerciseId(
        exercise: NormalizedExercise,
        ordinal: Int,
        oldPerformances: List<ExercisePerformanceEntity>,
        pending: MutableMap<String, ExerciseEntity>,
        additions: MutableList<ExerciseEntity>,
        now: Long,
    ): String {
        val dao = database.trainingDao()
        val known = exercise.templateId?.let { templateId ->
            pending[templateId] ?: dao.exerciseByHevyTemplateId(templateId)
        }
        val previousId = if (exercise.templateId == null) {
            oldPerformances.getOrNull(ordinal)
                ?.takeIf { it.originalName == exercise.name }
                ?.exerciseId
        } else {
            null
        }
        return known?.id ?: previousId ?: UUID.randomUUID().toString().also { id ->
            val created = ExerciseEntity(
                id = id,
                name = exercise.name,
                createdAt = now,
                hevyTemplateId = exercise.templateId,
            )
            additions += created
            exercise.templateId?.let { pending[it] = created }
        }
    }

    private fun normalizeExercise(
        index: Int,
        exercise: HevyExercise,
    ): NormalizedExercise {
        require(
            exercise.order == index + 1 &&
                exercise.title.isNotBlank() &&
                exercise.sets.isNotEmpty(),
        )
        return NormalizedExercise(
            templateId = exercise.templateId?.takeIf(String::isNotBlank),
            name = exercise.title,
            sets = exercise.sets.mapIndexed(::normalizeSet),
        )
    }

    private fun normalizeSet(index: Int, set: HevySet): StoredSet {
        require(set.order == index + 1)
        val weightGrams = set.weight?.let { weight ->
            val value = BigDecimal(weight.rawValue.replace(',', '.'))
            require(value.signum() >= 0)
            val multiplier = when (weight.rawUnit?.lowercase()) {
                "kg", "kgs" -> BigDecimal("1000")
                "lb", "lbs" -> BigDecimal("453.59237")
                else -> throw IllegalArgumentException("Unknown weight unit")
            }
            value.multiply(multiplier)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }
        require(set.repetitions == null || set.repetitions >= 0)
        require(set.durationSeconds == null || set.durationSeconds >= 0)
        require(
            weightGrams != null ||
                set.repetitions != null ||
                set.durationSeconds != null ||
                set.distanceMeters != null,
        )
        return StoredSet(
            order = index,
            type = set.type.canonical.toStoredType(),
            weightGrams = weightGrams,
            reps = set.repetitions,
            seconds = set.durationSeconds,
            distanceMeters = set.distanceMeters,
        )
    }

    private fun HevySetType.Kind.toStoredType(): String = when (this) {
        HevySetType.Kind.WARM_UP -> "WARMUP"
        HevySetType.Kind.NORMAL -> "WORKING"
        HevySetType.Kind.FAILURE -> "FAILURE"
        else -> "UNKNOWN"
    }

    private fun NormalizedSnapshot.hash(): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(Json.encodeToString(this).toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun canonicalUrl(url: String): String {
        val uri = try {
            URI(url.trim())
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid Hevy URL")
        }
        require(uri.scheme.equals("https", true))
        require(
            uri.host.equals("hevy.com", true) ||
                uri.host.equals("www.hevy.com", true),
        )
        require(uri.userInfo == null && (uri.port == -1 || uri.port == 443))
        require(uri.path.matches(Regex("/workout/[A-Za-z0-9_-]+/?")))
        return "https://hevy.com" + uri.path.trimEnd('/')
    }

    private fun validZoneId(value: String): ZoneId? =
        runCatching { ZoneId.of(value) }.getOrNull()

    private companion object {
        const val HEALTH_CONNECT_SYNC_KEY = "health-connect-last-success"
        const val SETS_SCHEMA_VERSION = 1
    }
}

@Serializable
private data class StoredSet(
    val order: Int,
    val type: String,
    val weightGrams: Long?,
    val reps: Int?,
    val seconds: Long?,
    val distanceMeters: String?,
)

@Serializable
private data class NormalizedExercise(
    val templateId: String?,
    val name: String,
    val sets: List<StoredSet>,
)

@Serializable
private data class NormalizedSnapshot(
    val title: String?,
    val performedOn: String,
    val startedAt: Long?,
    val exercises: List<NormalizedExercise>,
)
