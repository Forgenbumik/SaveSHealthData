package com.example.saveshealthdata.features.sync.data

import androidx.room.withTransaction
import com.example.saveshealthdata.core.database.AppDatabase
import com.example.saveshealthdata.core.database.entity.*
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.HevySyncRepository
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
    override suspend fun sync(url: String, refresh: Boolean): HevySaveResult {
        val cleanUrl = canonicalUrl(url)
        val dao = database.trainingDao()
        val known = dao.sessionByUrl(cleanUrl)
        if (known != null && known.lifecycleState != LifecycleState.ACTIVE) return HevySaveResult.SUPPRESSED
        if (known != null && !refresh) return HevySaveResult.ALREADY_KNOWN

        // Network and normalization happen before acquiring the database transaction.
        val parsed = details.load(cleanUrl)
        require(parsed.warnings.isEmpty()) { "Incomplete workout response" }
        val workout = parsed.workout
        val canonicalId = UUID.fromString(requireNotNull(workout.canonicalId)).toString()
        val remembered = known ?: dao.sessionByHevyId(canonicalId)
        val timeZone = remembered?.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: clock.zone
        val localDate = workout.date.zoneOffset?.let { workout.date.localDate }
            ?: workout.date.instant?.atZone(timeZone)?.toLocalDate()
            ?: workout.date.localDate
            ?: throw IllegalArgumentException("Workout date unavailable")
        val normalized = workout.exercises.mapIndexed { index, exercise ->
            require(exercise.order == index + 1 && exercise.title.isNotBlank() && exercise.sets.isNotEmpty())
            NormalizedExercise(exercise.templateId?.takeIf(String::isNotBlank), exercise.title, exercise.sets.mapIndexed { setIndex, set ->
                require(set.order == setIndex + 1)
                val weightGrams = set.weight?.let { weight ->
                    val value = BigDecimal(weight.rawValue.replace(',', '.'))
                    require(value.signum() >= 0)
                    val multiplier = when (weight.rawUnit?.lowercase()) {
                        "kg", "kgs" -> BigDecimal("1000")
                        "lb", "lbs" -> BigDecimal("453.59237")
                        else -> throw IllegalArgumentException("Unknown weight unit")
                    }
                    value.multiply(multiplier).setScale(0, RoundingMode.HALF_UP).longValueExact()
                }
                require(set.repetitions == null || set.repetitions >= 0)
                require(set.durationSeconds == null || set.durationSeconds >= 0)
                require(weightGrams != null || set.repetitions != null || set.durationSeconds != null || set.distanceMeters != null)
                StoredSet(setIndex, when (set.type.canonical) {
                    HevySetType.Kind.WARM_UP -> "WARMUP"
                    HevySetType.Kind.NORMAL -> "WORKING"
                    HevySetType.Kind.FAILURE -> "FAILURE"
                    else -> "UNKNOWN"
                }, weightGrams, set.repetitions, set.durationSeconds, set.distanceMeters)
            })
        }
        require(normalized.isNotEmpty())
        val snapshot = NormalizedSnapshot(workout.title, localDate.toString(), workout.date.instant?.toEpochMilli(), normalized)
        val hash = MessageDigest.getInstance("SHA-256").digest(Json.encodeToString(snapshot).toByteArray()).joinToString("") { "%02x".format(it) }
        val now = clock.millis()

        return database.withTransaction {
            val existingByUrl = dao.sessionByUrl(cleanUrl)
            val existingById = dao.sessionByHevyId(canonicalId)
            require(existingByUrl == null || existingById == null || existingByUrl.id == existingById.id) { "Conflicting workout identity" }
            val previous = existingById ?: existingByUrl
            require(previous?.hevyWorkoutId == null || previous.hevyWorkoutId == canonicalId) { "Workout identity changed" }
            if (previous != null && previous.lifecycleState != LifecycleState.ACTIVE) return@withTransaction HevySaveResult.SUPPRESSED
            if (previous != null && !refresh) return@withTransaction HevySaveResult.ALREADY_KNOWN
            val id = previous?.id ?: UUID.randomUUID().toString()
            val oldPerformances = if (previous == null) emptyList() else dao.performancesForSession(id)
            val additions = mutableListOf<ExerciseEntity>()
            val pending = mutableMapOf<String, ExerciseEntity>()
            val performances = normalized.mapIndexed { ordinal, exercise ->
                val existingExercise = exercise.templateId?.let { pending[it] ?: dao.exerciseByHevyTemplateId(it) }
                val previousExerciseId = if (exercise.templateId == null) oldPerformances.getOrNull(ordinal)?.takeIf { it.originalName == exercise.name }?.exerciseId else null
                val exerciseId = existingExercise?.id ?: previousExerciseId ?: UUID.randomUUID().toString().also { newId ->
                    val created = ExerciseEntity(newId, exercise.name, createdAt = now, hevyTemplateId = exercise.templateId)
                    additions += created
                    exercise.templateId?.let { pending[it] = created }
                }
                ExercisePerformanceEntity(UUID.randomUUID().toString(), exerciseId, id, ordinal, exercise.name, Json.encodeToString(exercise.sets), 1)
            }
            val zoneId = workout.date.zoneOffset?.id ?: if (workout.date.instant != null) timeZone.id else null
            val session = SourceSessionEntity(id, workout.title, snapshot.performedOn, snapshot.startedAt, zoneId,
                SourceType.HEVY, previous?.hevyUrl ?: cleanUrl, previous?.healthConnectId, SyncStatus.SYNCED, LifecycleState.ACTIVE,
                hash, now, now, canonicalId)
            dao.saveSnapshot(session, additions, performances)
            when {
                previous == null -> HevySaveResult.ADDED
                previous.contentHash == hash -> HevySaveResult.UNCHANGED
                else -> HevySaveResult.UPDATED
            }
        }
    }

    private fun canonicalUrl(url: String): String {
        val uri = try { URI(url.trim()) } catch (_: Exception) { throw IllegalArgumentException("Invalid Hevy URL") }
        require(uri.scheme.equals("https", true) && (uri.host.equals("hevy.com", true) || uri.host.equals("www.hevy.com", true)) &&
            uri.userInfo == null && (uri.port == -1 || uri.port == 443) && uri.path.matches(Regex("/workout/[A-Za-z0-9_-]+/?")))
        return "https://hevy.com" + uri.path.trimEnd('/')
    }
}

@Serializable private data class StoredSet(val order: Int, val type: String, val weightGrams: Long?, val reps: Int?, val seconds: Long?, val distanceMeters: String?)
@Serializable private data class NormalizedExercise(val templateId: String?, val name: String, val sets: List<StoredSet>)
@Serializable private data class NormalizedSnapshot(val title: String?, val performedOn: String, val startedAt: Long?, val exercises: List<NormalizedExercise>)
