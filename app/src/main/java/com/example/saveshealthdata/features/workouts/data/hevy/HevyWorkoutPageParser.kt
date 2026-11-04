package com.example.saveshealthdata.features.workouts.data.hevy

import com.example.saveshealthdata.features.workouts.domain.model.HevyWorkoutDetails
import com.example.saveshealthdata.features.workouts.domain.model.HevyWorkoutParseResult
import com.example.saveshealthdata.features.workouts.domain.model.HevyExercise
import com.example.saveshealthdata.features.workouts.domain.model.HevySet
import com.example.saveshealthdata.features.workouts.domain.model.HevySetType
import com.example.saveshealthdata.features.workouts.domain.model.HevyWeight
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDate
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

typealias ParseResult = HevyWorkoutParseResult

class HevyWorkoutPageParser {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    fun parse(inspection: HevyPageInspection): ParseResult? {
        val candidates = buildList {
            inspection.jsonScriptBlocks.forEach { block ->
                val root = runCatching { json.parseToJsonElement(block.rawJson) }.getOrNull() ?: return@forEach
                add(block.location to root)
            }
            inspection.jsonLdBlocks.forEachIndexed { index, raw ->
                runCatching { json.parseToJsonElement(raw) }.getOrNull()?.let { add("json-ld[$index]" to it) }
            }
        }
        // State/hydration containers are considered before JSON-LD.
        val ordered = candidates.sortedBy { (location, _) -> if (location.contains("NEXT", true) || location.contains("state", true)) 0 else if (location.startsWith("json-ld")) 1 else 2 }
        ordered.forEach { (location, root) ->
            findWorkout(root)?.let { data -> convert(data, inspection.finalUrl, if (location.startsWith("json-ld")) "JSON-LD" else "Embedded JSON ($location)")?.let { return it } }
        }
        return parseVisibleHtml(inspection)
    }

    private fun findWorkout(element: JsonElement): JsonObject? {
        if (element is JsonObject) {
            val exercises = element.array("exercises", "workoutExercises", "workout_exercises")
            if (exercises != null && exercises.isNotEmpty()) return element
            element.values.forEach { findWorkout(it)?.let { found -> return found } }
        } else if (element is JsonArray) element.forEach { findWorkout(it)?.let { found -> return found } }
        return null
    }

    private fun convert(data: JsonObject, url: String, strategy: String): ParseResult? {
        val dateRaw = data.string("start_time", "startTime", "date", "datePublished", "created_at", "createdAt", "performed_at", "performedAt")
            ?: data.obj("workout")?.string("start_time", "startTime", "date", "created_at")
        val exercisesJson = data.array("exercises", "workoutExercises", "workout_exercises") ?: return null
        val workoutWeightUnit = data.string("weight_unit", "weightUnit")
        val exercises = exercisesJson.mapIndexedNotNull { exerciseIndex, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val template = obj.obj("exercise_template", "exerciseTemplate", "exercise")
            val title = obj.string("name", "title", "exercise_name", "exerciseName")
                ?: template?.string("name", "title") ?: return@mapIndexedNotNull null
            val sets = obj.array("sets", "setList", "exercise_sets").orEmpty().mapIndexedNotNull { index, set ->
                (set as? JsonObject)?.let { parseSet(it, index + 1, workoutWeightUnit) }
            }
            HevyExercise(exerciseIndex + 1, title, sets, obj.string("exercise_template_id", "exerciseTemplateId") ?: template?.string("id"))
        }
        val workoutDate = dateRaw?.let(::parseDate) ?: return null
        if (workoutDate.localDate == null || exercises.isEmpty() || exercises.size != exercisesJson.size ||
            exercises.any { it.sets.isEmpty() || it.sets.any { set -> set.repetitions == null && set.weight == null && set.durationSeconds == null && set.distanceMeters == null } }) return null
        if (exercisesJson.indices.any { i ->
            val source = exercisesJson[i] as? JsonObject ?: return@any true
            val sourceSets = source.array("sets", "setList", "exercise_sets") ?: return@any true
            sourceSets.size != exercises[i].sets.size
        }) return null
        val missing = buildList {
            if (data.string("name", "title") == null) add("title")
            if (exercises.any { e -> e.sets.any { it.repetitions == null } }) add("some repetitions")
            if (exercises.any { e -> e.sets.any { it.weight == null } }) add("some weights")
        }
        val title = data.string("name", "title", "workout_name", "workoutName")
        return ParseResult(HevyWorkoutDetails(url, title, workoutDate, exercises, data.string("id"), data.string("short_id", "shortId")), strategy, missing, emptyList())
    }

    private fun parseSet(obj: JsonObject, order: Int, defaultWeightUnit: String?): HevySet {
        val rawType = obj.string("indicator", "type", "set_type", "setType", "category") ?: obj.int("type")?.toString()
        val normalized = rawType.orEmpty().lowercase().replace('-', '_').replace(' ', '_')
        val kind = when {
            normalized.contains("warm") || normalized == "w" -> HevySetType.Kind.WARM_UP
            normalized.contains("drop") || normalized == "d" -> HevySetType.Kind.DROP_SET
            normalized.contains("fail") || normalized == "f" -> HevySetType.Kind.FAILURE
            normalized.isBlank() || normalized.contains("normal") || normalized.contains("working") || normalized == "n" -> HevySetType.Kind.NORMAL
            else -> HevySetType.Kind.UNKNOWN
        }
        val reps = obj.int("reps", "repetitions", "rep_count", "repCount")
        val weightInKg = obj["weight_kg"] ?: obj["weightKg"]
        val weightElement = weightInKg ?: obj["weight"] ?: obj["weight_value"] ?: obj["weightValue"]
        val weight = when (weightElement) {
            null, JsonNull -> null
            is JsonObject -> {
                val value = weightElement.string("value", "amount", "weight") ?: weightElement.numberString("value", "amount")
                value?.let { HevyWeight(it, weightElement.string("unit", "unit_name", "unitName") ?: obj.string("weight_unit", "weightUnit") ?: defaultWeightUnit) }
            }
            else -> weightElement.primitiveString()?.let { HevyWeight(it, if (weightInKg != null) "kg" else obj.string("weight_unit", "weightUnit", "unit") ?: defaultWeightUnit) }
        }
        val duration = obj.string("duration_seconds", "durationSeconds")?.toLongOrNull()
        val distance = obj.string("distance_meters", "distanceMeters")
        return HevySet(order, HevySetType(kind, rawType), reps, weight, duration, distance)
    }

    private fun parseDate(raw: String): WorkoutDate {
        raw.toLongOrNull()?.let { timestamp ->
            val instant = if (timestamp > 10_000_000_000L) Instant.ofEpochMilli(timestamp) else Instant.ofEpochSecond(timestamp)
            // Epoch timestamps do not encode the source time zone.
            return WorkoutDate(raw, instant, instant.atOffset(ZoneOffset.UTC).toLocalDate(), null)
        }
        val offsetDateTime = runCatching { OffsetDateTime.parse(raw) }.getOrNull()
        val instant = offsetDateTime?.toInstant() ?: runCatching { Instant.parse(raw) }.getOrNull()
        val date = offsetDateTime?.toLocalDate() ?: instant?.atOffset(ZoneOffset.UTC)?.toLocalDate() ?: runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()
        val offset = offsetDateTime?.offset ?: if (raw.endsWith("Z")) ZoneOffset.UTC else null
        return WorkoutDate(raw, instant ?: offsetDateTime?.toInstant(), date, offset)
    }

    private fun parseVisibleHtml(page: HevyPageInspection): ParseResult? {
        val doc = org.jsoup.Jsoup.parse(page.htmlBody)
        val exerciseNodes = doc.select("[data-exercise-name], [data-exercise-title]")
        if (exerciseNodes.isEmpty()) return null
        val exercises = exerciseNodes.mapIndexed { i, node ->
            val title = node.attr("data-exercise-name").ifBlank { node.attr("data-exercise-title") }.ifBlank { node.selectFirst("h2, h3, [class*=name], [class*=title]")?.text().orEmpty() }
            if (title.isBlank()) return null
            val setNodes = node.select("[data-reps], [data-repetitions], [data-set-type]")
            val sets = setNodes.mapIndexed { j, set ->
                val rawType = set.attr("data-set-type").ifBlank { null }
                val type = rawType.orEmpty().lowercase()
                val kind = when {
                    "warm" in type -> HevySetType.Kind.WARM_UP
                    "drop" in type -> HevySetType.Kind.DROP_SET
                    "fail" in type -> HevySetType.Kind.FAILURE
                    rawType.isNullOrBlank() || "normal" in type || "working" in type -> HevySetType.Kind.NORMAL
                    else -> HevySetType.Kind.UNKNOWN
                }
                val reps = set.attr("data-reps").ifBlank { set.attr("data-repetitions") }.toIntOrNull()
                val rawWeight = set.attr("data-weight").ifBlank { set.attr("data-weight-kg") }.ifBlank { null }
                HevySet(j + 1, HevySetType(kind, rawType), reps, rawWeight?.let { HevyWeight(it, set.attr("data-weight-unit").ifBlank { "kg" }) })
            }
            HevyExercise(i + 1, title, sets)
        }
        val rawDate = doc.selectFirst("time[datetime]")?.attr("datetime")
            ?: doc.selectFirst("[data-workout-date]")?.attr("data-workout-date") ?: return null
        val date = parseDate(rawDate)
        if (date.localDate == null || exercises.any { it.sets.isEmpty() || it.sets.any { set -> set.repetitions == null && set.weight == null } }) return null
        return ParseResult(HevyWorkoutDetails(page.finalUrl, doc.title().ifBlank { null }, date, exercises),
            "Semantic HTML", listOf("title").filter { doc.title().isBlank() }, emptyList())
    }

    private fun JsonObject.value(vararg names: String): JsonElement? = names.firstNotNullOfOrNull { name -> entries.firstOrNull { it.key.equals(name, true) }?.value }
    private fun JsonObject.string(vararg names: String): String? = value(*names)?.primitiveString()
    private fun JsonObject.int(vararg names: String): Int? = value(*names)?.let { el -> el.primitiveString()?.toIntOrNull() }
    private fun JsonObject.numberString(vararg names: String): String? = value(*names)?.primitiveString()
    private fun JsonObject.obj(vararg names: String): JsonObject? = value(*names) as? JsonObject
    private fun JsonObject.array(vararg names: String): JsonArray? = value(*names) as? JsonArray
    private fun JsonElement.primitiveString(): String? = (this as? JsonPrimitive)?.let { if (it.isString) it.content else it.content.takeUnless { value -> value == "null" } }
}
