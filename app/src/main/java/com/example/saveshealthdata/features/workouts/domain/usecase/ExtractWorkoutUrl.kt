package com.example.saveshealthdata.features.workouts.domain.usecase

import java.net.URI

class ExtractWorkoutUrl {
    operator fun invoke(notes: String?): String? {
        if (notes.isNullOrBlank()) return null
        for (match in URL_REGEX.findAll(notes)) {
            val trimmed = stripTrailingPunctuation(match.value)
            if (isValidUrl(trimmed)) {
                return trimmed
            }
        }
        return null
    }

    private fun stripTrailingPunctuation(candidate: String): String {
        var end = candidate.length
        while (end > 0 && candidate[end - 1] in TRAILING_PUNCTUATION) {
            end--
        }
        return candidate.substring(0, end)
    }

    private fun isValidUrl(candidate: String): Boolean {
        return try {
            val uri = URI(candidate)
            val host = uri.host ?: return false
            uri.isAbsolute && uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
                (host.equals("hevy.com", ignoreCase = true) || host.endsWith(".hevy.com", ignoreCase = true))
        } catch (_: Exception) {
            false
        }
    }

    private companion object {
        private val URL_REGEX = Regex("""https://[^\s<>"]+""", RegexOption.IGNORE_CASE)
        private val TRAILING_PUNCTUATION = setOf('.', ',', ';', '!', '?', ':', ')', ']', '}', '>', '\'', '"')
    }
}
