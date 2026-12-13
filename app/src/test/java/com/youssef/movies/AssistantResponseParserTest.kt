package com.youssef.movies

import com.youssef.movies.ai.AssistantResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The model's JSON becomes cards; anything unreadable becomes a message, never a crash. */
class AssistantResponseParserTest {

    @Test
    fun `parses the summary and the recommendations`() {
        val answer = AssistantResponseParser.parse(
            """{"summary":"Two to start with.","recommendations":[
                {"title":"The Conjuring","year":2013,"reason":"Scary but not gory.","tmdb_id":138843}]}""",
        )

        assertEquals("Two to start with.", answer.summary)
        val card = answer.recommendations.single()
        assertEquals("The Conjuring", card.title)
        assertEquals(2013, card.year)
        assertEquals("Scary but not gory.", card.reason)
        assertEquals(138843, card.tmdbId)
    }

    @Test
    fun `reads JSON wrapped in a markdown fence`() {
        val answer = AssistantResponseParser.parse(
            """
            ```json
            {"summary":"Here you go.","recommendations":[{"title":"Dune","year":2021,"reason":"Big screen sci-fi.","tmdb_id":438631}]}
            ```
            """.trimIndent(),
        )

        assertEquals("Dune", answer.recommendations.single().title)
    }

    @Test
    fun `reads a year the model sent as text`() {
        val answer = AssistantResponseParser.parse(
            """{"summary":"s","recommendations":[{"title":"Dune","year":"2021","reason":"r","tmdb_id":"438631"}]}""",
        )

        assertEquals(2021, answer.recommendations.single().year)
        assertEquals(438631, answer.recommendations.single().tmdbId)
    }

    @Test
    fun `drops an entry without a title`() {
        val answer = AssistantResponseParser.parse(
            """{"summary":"s","recommendations":[
                {"title":"","year":2013,"reason":"r","tmdb_id":1},
                {"title":"Dune","year":2021,"reason":"r","tmdb_id":438631}]}""",
        )

        assertEquals(listOf("Dune"), answer.recommendations.map { it.title })
    }

    @Test
    fun `a year of zero is treated as unknown`() {
        val answer = AssistantResponseParser.parse(
            """{"summary":"s","recommendations":[{"title":"Dune","year":0,"reason":"r","tmdb_id":438631}]}""",
        )

        assertNull(answer.recommendations.single().year)
    }

    @Test
    fun `text without JSON raises a format error`() {
        val failure = assertThrows(AssistantResponseParser.FormatException::class.java) {
            AssistantResponseParser.parse("Sorry, I could not find anything for that.")
        }

        assertTrue(failure.message == AssistantResponseParser.UNREADABLE_ANSWER)
    }
}
