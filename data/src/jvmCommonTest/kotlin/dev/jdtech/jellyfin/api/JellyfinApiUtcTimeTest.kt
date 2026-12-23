package dev.jdtech.jellyfin.api

import java.io.IOException
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JellyfinApiUtcTimeTest {

    @Test
    fun `parseUtcTimeResponseUtcMs parses PascalCase UTC timestamps with sub-ms precision`() {
        val json =
            """
            {
              "RequestReceptionTime": "2026-12-04T18:57:13.1234567Z",
              "ResponseTransmissionTime": "2026-12-04T18:57:13.1249567Z"
            }
            """
                .trimIndent()

        val (t1, t2) = parseUtcTimeResponseUtcMs(json)
        val expectedT1 =
            Instant.parse("2026-12-04T18:57:13.1234567Z").let {
                it.epochSecond * 1000.0 + it.nano / 1_000_000.0
            }
        val expectedT2 =
            Instant.parse("2026-12-04T18:57:13.1249567Z").let {
                it.epochSecond * 1000.0 + it.nano / 1_000_000.0
            }

        assertEquals(expectedT1, t1, 0.0001)
        assertEquals(expectedT2, t2, 0.0001)
        assertEquals(1.5, t2 - t1, 0.0001)
    }

    @Test
    fun `parseUtcTimeResponseUtcMs converts explicit timezone offsets accurately to UTC`() {
        val json =
            """
            {
              "requestReceptionTime": "2026-12-04T20:57:13.500+02:00",
              "responseTransmissionTime": "2026-12-04T20:57:13.502+02:00"
            }
            """
                .trimIndent()

        val (t1, t2) = parseUtcTimeResponseUtcMs(json)
        val expectedT1 = Instant.parse("2026-12-04T18:57:13.500Z").toEpochMilli().toDouble()
        val expectedT2 = Instant.parse("2026-12-04T18:57:13.502Z").toEpochMilli().toDouble()

        assertEquals(expectedT1, t1, 0.0001)
        assertEquals(expectedT2, t2, 0.0001)
    }

    @Test
    fun `parseUtcTimeResponseUtcMs throws IOException when fields are missing`() {
        val json = """{"RequestReceptionTime": "2026-12-04T18:57:13.000Z"}"""

        assertThrows(IOException::class.java) { parseUtcTimeResponseUtcMs(json) }
    }
}
