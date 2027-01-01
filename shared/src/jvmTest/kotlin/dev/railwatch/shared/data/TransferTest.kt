package dev.railwatch.shared.data

import dev.railwatch.shared.domain.JourneyStatus
import dev.railwatch.shared.domain.bookingClock
import dev.railwatch.shared.domain.bookingDay
import dev.railwatch.shared.domain.ticketPdf
import dev.railwatch.shared.domain.tripChecklist
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** One sample file, the same as the web's src/lib/fixtures/transfer.json: reading and writing it must lose nothing. */
class TransferTest {
    private val text = javaClass.getResource("/transfer.json")!!.readText()

    /** Every value in [want] is in [got]; the app may add fields it fills with defaults. */
    private fun same(path: String, want: JsonElement, got: JsonElement?) {
        assertNotNull(got, "$path was lost")
        when (want) {
            is JsonObject -> want.forEach { (k, v) -> same("$path.$k", v, (got as JsonObject)[k]) }
            is JsonArray -> { assertEquals(want.size, (got as JsonArray).size, path); want.forEachIndexed { i, v -> same("$path[$i]", v, got[i]) } }
            is JsonPrimitive -> if (!want.isString && want.doubleOrNull != null) assertEquals(want.doubleOrNull, (got as JsonPrimitive).doubleOrNull, path) else assertEquals(want, got, path)
        }
    }

    @Test fun nothingIsLost() {
        val root = Json.parseToJsonElement(text) as JsonObject
        same("file", JsonObject(root - "attachmentFiles"), Json.parseToJsonElement(PlannerCodec.encode(PlannerCodec.decode(text))))
    }

    @Test fun theFileMeansTheSameHere() {
        val p = PlannerCodec.decode(text); val (two, snoozed) = p.journeys
        assertEquals("pdf-2", ticketPdf(two)?.id)
        assertEquals(JourneyStatus.CancellationNeeded, two.otherTickets!!.single().status)
        // Always, this regular trip, this route, and one added by hand; Overnight is left out.
        assertEquals(listOf("Every Trip", "Friday Bag", "Home Keys", "Trek", "This Trip"), tripChecklist(p, two).map { it.name })
        assertEquals(emptyList(), tripChecklist(p, snoozed))
        assertEquals("09:00", bookingClock(snoozed)); assertEquals("2098-12-14", bookingDay(snoozed))
    }
}
