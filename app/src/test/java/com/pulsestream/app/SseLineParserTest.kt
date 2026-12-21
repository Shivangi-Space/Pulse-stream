package com.pulsestream.app

import com.pulsestream.app.data.streaming.SseLineParser
import com.pulsestream.app.data.streaming.SseParsedFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SseLineParserTest {

    @Test
    fun `parses OpenAI delta chunk and DONE sentinel`() {
        val parser = SseLineParser()

        assertNull(parser.onLine(": keepalive"))
        assertNull(parser.onLine("""data: {"choices":[{"delta":{"content":"Hello"}}]}"""))

        val frame1 = parser.onLine("")
        assertTrue(frame1 is SseParsedFrame.DeltaText)
        assertEquals("Hello", (frame1 as SseParsedFrame.DeltaText).text)

        assertNull(parser.onLine("data: [DONE]"))
        val done = parser.onLine("")
        assertEquals(SseParsedFrame.Done, done)
    }

    @Test
    fun `extracts Perplexity citations and finish_reason`() {
        val parser = SseLineParser()
        val json = """
            {"citations":["https://developer.android.com","https://kotlinlang.org"],"choices":[{"delta":{"content":"Fast"},"finish_reason":"stop"}]}
        """.trimIndent()

        parser.onLine("data: $json")
        val frame = parser.onLine("") as SseParsedFrame.DeltaText
        assertEquals("Fast", frame.text)
        assertEquals("stop", frame.finishReason)
        assertEquals(2, frame.citations.size)
    }

    @Test
    fun `ignores malformed json gracefully without crashing`() {
        val parser = SseLineParser()
        parser.onLine("data: {not-valid-json")
        assertNull(parser.onLine(""))

        parser.onLine("""data: {"choices":[{"delta":{"content":"Recovered"}}]}""")
        val frame = parser.onLine("") as SseParsedFrame.DeltaText
        assertEquals("Recovered", frame.text)
    }
}
