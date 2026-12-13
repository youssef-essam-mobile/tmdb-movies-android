package com.youssef.movies

import com.google.gson.JsonObject
import com.youssef.movies.ai.GeminiStreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The stream is read one line at a time; the lines that carry no text must not disturb it. */
class GeminiStreamParserTest {

    @Test
    fun `reads the text out of a data line`() {
        assertEquals("Three light", GeminiStreamParser.textDelta(sse("Three light").trim()))
    }

    @Test
    fun `reads two parts in one event`() {
        val line = "data: " + geminiResponse(textPart("Hello "), textPart("there")).toString()

        assertEquals("Hello there", GeminiStreamParser.textDelta(line))
    }

    @Test
    fun `skips the done marker and the blank separators`() {
        assertNull(GeminiStreamParser.textDelta("data: [DONE]"))
        assertNull(GeminiStreamParser.textDelta(""))
        assertNull(GeminiStreamParser.textDelta("   "))
    }

    @Test
    fun `skips a line that is not an event`() {
        assertNull(GeminiStreamParser.textDelta("event: ping"))
        assertNull(GeminiStreamParser.textDelta("{\"candidates\":[]}"))
    }

    @Test
    fun `skips a chunk with no candidates`() {
        assertNull(GeminiStreamParser.textDelta("data: {\"usageMetadata\":{\"totalTokenCount\":42}}"))
    }

    @Test
    fun `does not read a thought part as answer text`() {
        val thought = JsonObject().apply {
            addProperty("text", "thinking...")
            addProperty("thought", true)
        }
        val line = "data: " + geminiResponse(thought, textPart("answer")).toString()

        assertEquals("answer", GeminiStreamParser.textDelta(line))
    }
}
