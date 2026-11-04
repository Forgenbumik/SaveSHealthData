package com.example.saveshealthdata.features.workouts.data.hevy

import com.example.saveshealthdata.core.network.HttpDocument
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class HevyPageInspector {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    fun inspect(document: HttpDocument): HevyPageInspection {
        val isJson = document.contentType?.contains("json", ignoreCase = true) == true
        if (isJson) {
            val keys = runCatching { (json.parseToJsonElement(document.body) as? JsonObject)?.keys?.toList().orEmpty() }.getOrDefault(emptyList())
            return HevyPageInspection(document.finalUrl, document.statusCode, document.contentType, null, emptyList(),
                listOf(EmbeddedJson("response", keys, document.body)), emptyList(), emptyList(), "")
        }
        val doc = Jsoup.parse(document.body, document.finalUrl)
        val ld = doc.select("script[type=application/ld+json]").map { it.data().ifBlank { it.html() } }.filter(String::isNotBlank)
        val blocks = mutableListOf<EmbeddedJson>()
        doc.select("script[type=application/json], script#__NEXT_DATA__").forEachIndexed { i, el ->
            addJson("script[$i]#${el.id().ifBlank { el.attr("type") }}", el.data().ifBlank { el.html() }, blocks)
        }
        val inline = mutableListOf<String>()
        doc.select("script:not([src])").forEachIndexed { i, el ->
            val script = el.data().ifBlank { el.html() }.trim()
            if (script.length > 20 && Regex("(?i)(workout|exercise|\"sets\"|reps|weight_kg)").containsMatchIn(script)) {
                inline += script.take(60_000)
                extractJsonCandidates(script).forEach { addJson("inline[$i]", it, blocks) }
            }
        }
        val scriptAndLinkUrls = doc.select("a[href], script[src], link[href]").mapNotNull { el ->
            val attribute = if (el.hasAttr("href")) "href" else "src"
            el.absUrl(attribute).takeIf(String::isNotBlank)
        }
        val api = (Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).findAll(document.body)
            .map { Parser.unescapeEntities(it.value.trimEnd(')', ',', ';'), false) }
            .filter { it.contains("api", true) || it.endsWith(".json", true) }
            .toList() + scriptAndLinkUrls.filter { it.contains("api", true) || it.endsWith(".json", true) })
            .distinct().take(100)
        return HevyPageInspection(document.finalUrl, document.statusCode, document.contentType, doc.title().ifBlank { null },
            ld, blocks.distinctBy { it.rawJson }, inline, api, doc.body().text().take(100_000), doc.body().html().take(1_000_000))
    }

    private fun addJson(location: String, raw: String, target: MutableList<EmbeddedJson>) {
        val parsed = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return
        val keys = (parsed as? JsonObject)?.keys?.toList().orEmpty()
        target += EmbeddedJson(location, keys, raw)
    }

    private fun extractJsonCandidates(script: String): List<String> = buildList {
        val patterns = listOf(Regex("(?s)JSON\\.parse\\(\\s*(['\"])(.*?)\\1\\s*\\)"), Regex("(?s)(?:__NEXT_DATA__|__INITIAL_STATE__|__APOLLO_STATE__)\\s*=\\s*(\\{.*?})\\s*;"))
        patterns.forEach { regex -> regex.findAll(script).forEach { match ->
            val candidate = if (match.groupValues.size > 2) match.groupValues.last() else match.value.substringAfter('=')
            add(candidate.replace("\\\\\"", "\"").replace("\\\\n", ""))
        } }
    }
}
