package com.example.saveshealthdata.features.workouts.data

import com.example.saveshealthdata.core.network.DocumentLoadException
import com.example.saveshealthdata.features.workouts.data.api.HevyWorkoutPageApi
import com.example.saveshealthdata.features.workouts.data.hevy.HevyPageInspector
import com.example.saveshealthdata.features.workouts.data.hevy.HevyWorkoutPageParser
import com.example.saveshealthdata.features.workouts.data.hevy.ParseResult
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutDetailsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class HevyWorkoutDetailsRepository(
    private val api: HevyWorkoutPageApi,
    private val inspector: HevyPageInspector,
    private val parser: HevyWorkoutPageParser,
) : WorkoutDetailsRepository {
    override suspend fun load(url: String): ParseResult {
        var structuredFailure: Exception? = null
        repeat(3) { attempt ->
            try {
                val document = api.loadStructured(url)
                parser.parse(inspector.inspect(document))?.let { result ->
                    return result.withSourceUrl(url)
                }
                structuredFailure = IllegalStateException("Hevy returned JSON in an unsupported format")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: DocumentLoadException.Http) {
                when (error.status) {
                    404 -> throw IllegalStateException("Workout was deleted or is no longer publicly available")
                    401, 403 -> throw IllegalStateException("Workout is private or Hevy denied public access")
                    else -> structuredFailure = error
                }
            } catch (error: Exception) {
                structuredFailure = error
            }
            if (attempt < 2) {
                delay(300L * (attempt + 1))
            }
        }

        if (structuredFailure is DocumentLoadException.Network) {
            val networkFailure = structuredFailure
            val cause = networkFailure.cause
            val detail = cause?.message?.takeIf(String::isNotBlank) ?: cause?.javaClass?.simpleName ?: "network error"
            throw IllegalStateException("Could not connect to Hevy after 3 attempts: $detail", networkFailure)
        }

        val document = api.loadPage(url)
        val inspection = inspector.inspect(document)
        if (inspection.finalUrl.contains("login", true) || inspection.pageTitle?.contains("login", true) == true) {
            throw IllegalStateException("Hevy returned a login page; this workout is not publicly accessible")
        }
        if (inspection.visibleText.contains("workout not found", true) || inspection.visibleText.contains("might not exist anymore", true)) {
            throw IllegalStateException("Hevy says this workout was not found or is no longer shared")
        }
        parser.parse(inspection)?.let { return it.withSourceUrl(url) }
        structuredFailure?.let { throw it }
        throw IllegalStateException("Hevy page loaded, but no workout data was found")
    }

    private fun ParseResult.withSourceUrl(url: String) = copy(workout = workout.copy(sourceUrl = url))
}
