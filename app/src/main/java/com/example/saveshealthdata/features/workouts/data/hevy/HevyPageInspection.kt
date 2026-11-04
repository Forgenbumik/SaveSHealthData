package com.example.saveshealthdata.features.workouts.data.hevy

data class EmbeddedJson(val location: String, val rootKeys: List<String>, val rawJson: String)
data class HevyPageInspection(
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String?,
    val pageTitle: String?,
    val jsonLdBlocks: List<String>,
    val jsonScriptBlocks: List<EmbeddedJson>,
    val inlineScriptCandidates: List<String>,
    val discoveredApiUrls: List<String>,
    val visibleText: String,
    val htmlBody: String = "",
)
