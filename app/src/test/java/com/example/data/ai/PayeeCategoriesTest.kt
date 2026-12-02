package com.example.data.ai

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric: org.json is a stub in plain JVM unit tests.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PayeeCategoriesTest {
    @Test
    fun keepsOnlyKnownCategoryIdsFromFencedReply() {
        val reply = "```json\n{\"Sharma Paan Corner\": \"cat_food\", \"DMRC\": \"cat_transport\", \"Ravi\": \"cat_made_up\"}\n```"
        val picks = parsePayeeCategories(reply, setOf("cat_food", "cat_transport"))
        assertEquals(mapOf("Sharma Paan Corner" to "cat_food", "DMRC" to "cat_transport"), picks)
    }

    @Test
    fun garbageReplyGivesNothing() {
        assertEquals(emptyMap<String, String>(), parsePayeeCategories("no idea", setOf("cat_food")))
    }
}
