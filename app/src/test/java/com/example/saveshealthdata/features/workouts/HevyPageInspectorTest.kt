package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.core.network.HttpDocument
import com.example.saveshealthdata.features.workouts.data.hevy.HevyPageInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyPageInspectorTest {
    private val inspector = HevyPageInspector()

    @Test fun `collects JSON LD hydration keys and API links`() {
        val html = """<!doctype html><html><head><title>Workout</title>
            <script type="application/ld+json">{"@type":"ExerciseAction","name":"Session"}</script>
            <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"workout":{"exercises":[]}}}}</script>
            <a href="/api/workout/123.json">data</a></head><body><main>Session text</main></body></html>"""
        val inspection = inspector.inspect(HttpDocument("https://hevy.com/workout/123", "https://hevy.com/workout/123",
            200, "text/html", emptyMap(), html))

        assertEquals("Workout", inspection.pageTitle)
        assertEquals(1, inspection.jsonLdBlocks.size)
        assertTrue(inspection.jsonScriptBlocks.any { "props" in it.rootKeys })
        assertTrue(inspection.discoveredApiUrls.any { it == "https://hevy.com/api/workout/123.json" })
        assertTrue(inspection.visibleText.contains("Session text"))
    }
}
