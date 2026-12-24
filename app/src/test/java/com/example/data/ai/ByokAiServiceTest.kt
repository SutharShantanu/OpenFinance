package com.example.data.ai

import android.app.Application
import com.example.ui.screens.insights.AiChatStore
import com.example.ui.screens.insights.AiChatThread
import com.example.ui.screens.insights.AiChatTurn
import com.example.ui.screens.insights.decodeAiChatStore
import com.example.ui.screens.insights.encodeAiChatStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ByokAiServiceTest {

    @Test
    fun extractGeminiAnswerTextJoinsAllNonThoughtParts() {
        val json = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("thought", true).put("text", "internal reasoning"))
                            .put(JSONObject().put("text", "Your expected recovery of "))
                            .put(JSONObject().put("text", "₹22,360 will reduce your card bill."))
                    )
                )
            )
        )
        assertEquals(
            "Your expected recovery of ₹22,360 will reduce your card bill.",
            extractGeminiAnswerText(json)
        )
    }

    @Test
    fun photoReachesBothProviderFormats() {
        val gemini = geminiBody("gemini-2.5-flash", "sys", "ask", "QUJD")
        val parts = gemini.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("QUJD", parts.getJSONObject(0).getJSONObject("inlineData").getString("data"))
        assertEquals("ask", parts.getJSONObject(1).getString("text"))

        val openAi = openAiBody("m", "sys", "ask", "QUJD")
        val content = openAi.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("data:image/jpeg;base64,QUJD", content.getJSONObject(1).getJSONObject("image_url").getString("url"))

        val plain = openAiBody("m", "sys", "ask", null)
        assertEquals("ask", plain.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test
    fun extractGeminiAnswerTextReturnsNullWhenOnlyThoughts() {
        val json = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("thought", true).put("text", "thinking..."))
                    )
                )
            )
        )
        assertNull(extractGeminiAnswerText(json))
    }

    @Test
    fun chatStoreMigratesLegacyArrayAndRoundTripsMultipleThreads() {
        val legacy = JSONArray()
            .put(
                JSONObject()
                    .put("q", "How fast can I clear my card bill?")
                    .put("a", "About 2 months.")
                    .put("e", false)
                    .put("m", "Gemini")
                    .put("t", 1_700_000_000_000L)
                    .put("f", "")
            )
            .toString()

        val migrated = decodeAiChatStore(legacy)
        assertEquals(1, migrated.threads.size)
        assertEquals("legacy", migrated.activeThreadId)
        assertEquals("How fast can I clear my card bill?", migrated.threads.first().title)
        assertEquals(1, migrated.activeTurns.size)

        val second = AiChatThread(
            id = "t2",
            title = "Compare in-hand vs CTC",
            updatedAtMillis = 1_700_000_100_000L,
            turns = listOf(
                AiChatTurn("Compare in-hand vs CTC", "79% take-home", false, "Gemini", 1_700_000_100_000L)
            )
        )
        val encoded = encodeAiChatStore(AiChatStore(activeThreadId = "t2", threads = migrated.threads + second))
        val decoded = decodeAiChatStore(encoded)
        assertEquals("t2", decoded.activeThreadId)
        assertEquals(2, decoded.threads.size)
        assertEquals("t2", decoded.threads.first().id)
        assertTrue(decoded.threads.any { it.id == "legacy" })
    }
}
