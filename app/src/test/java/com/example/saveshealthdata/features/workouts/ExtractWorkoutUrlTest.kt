package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.features.workouts.domain.usecase.ExtractWorkoutUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExtractWorkoutUrlTest {
    private val extract = ExtractWorkoutUrl()

    @Test
    fun `extracts URL when it is sole content of notes`() {
        assertEquals("https://hevy.com/workout/12345", extract("https://hevy.com/workout/12345"))
        assertNull(extract("http://hevy.com/workout/12345"))
    }

    @Test
    fun `extracts URL inside text`() {
        val notes = "View workout: https://hevy.com/workout/12345 logged with Hevy"
        assertEquals("https://hevy.com/workout/12345", extract(notes))
    }

    @Test
    fun `extracts URL with newline after URL`() {
        val notes = "https://hevy.com/workout/12345\nNotes about workout: Bench press felt heavy"
        assertEquals("https://hevy.com/workout/12345", extract(notes))
    }

    @Test
    fun `strips trailing punctuation or brackets`() {
        assertEquals("https://hevy.com/workout/12345", extract("Check this out: https://hevy.com/workout/12345."))
        assertEquals("https://hevy.com/workout/12345", extract("View workout (https://hevy.com/workout/12345)"))
        assertEquals("https://hevy.com/workout/12345", extract("Link: [https://hevy.com/workout/12345], see results."))
        assertEquals("https://hevy.com/workout/12345", extract("(https://hevy.com/workout/12345)."))
        assertEquals("https://hevy.com/workout/12345", extract("https://hevy.com/workout/12345!"))
        assertEquals("https://hevy.com/workout/12345", extract("https://hevy.com/workout/12345?"))
    }

    @Test
    fun `returns null for null empty notes and invalid URLs`() {
        assertNull(extract(null))
        assertNull(extract(""))
        assertNull(extract("   "))
        assertNull(extract("Just plain notes with no link"))
        assertNull(extract("ftp://hevy.com/workout/12345"))
        assertNull(extract("https://hevy.com.example.org/workout/12345"))
        assertNull(extract("https://example.org/?next=https://hevy.com/workout/12345"))
        assertNull(extract("http://"))
        assertNull(extract("https://"))
        assertNull(extract("not a url at all"))
    }
}
