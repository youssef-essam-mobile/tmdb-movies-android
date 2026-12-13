package com.youssef.movies

import com.youssef.movies.ai.PartialJsonSummary
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The summary has to be readable while the JSON around it is still incomplete, including when an
 * escape is split across two events.
 */
class PartialJsonSummaryTest {

    @Test
    fun `grows as the events arrive`() {
        val partial = PartialJsonSummary()

        partial.append("""{"summary":"Thre""")
        assertEquals("Thre", partial.summary)

        partial.append("""e light films""")
        assertEquals("Three light films", partial.summary)
    }

    @Test
    fun `stops at the closing quote of the summary`() {
        val partial = PartialJsonSummary()

        partial.append("""{"summary":"Three light films","recommendations":[{"title":"Dune"}]}""")

        assertEquals("Three light films", partial.summary)
    }

    @Test
    fun `keeps an escaped quote inside the summary`() {
        val partial = PartialJsonSummary()

        partial.append("""{"summary":"He said \"watch this\"""")
        assertEquals("""He said "watch this"""", partial.summary)
    }

    @Test
    fun `waits for a unicode escape to be complete`() {
        val partial = PartialJsonSummary()

        partial.append("{\"summary\":\"\\u06")
        assertEquals("", partial.summary)

        partial.append("45\"")
        assertEquals("\u0645", partial.summary)
    }

    @Test
    fun `drops a backslash that was cut in half`() {
        val partial = PartialJsonSummary()

        partial.append("{\"summary\":\"a \\")

        assertEquals("a ", partial.summary)
    }

    @Test
    fun `is empty before the key arrives`() {
        val partial = PartialJsonSummary()

        partial.append("""{"summ""")

        assertEquals("", partial.summary)
    }

    @Test
    fun `keeps every byte for the final parse`() {
        val partial = PartialJsonSummary()

        partial.append("""{"summary":"Three""")
        partial.append(""" light films","recommendations":[]}""")

        assertEquals("""{"summary":"Three light films","recommendations":[]}""", partial.rawText)
    }
}
