package dev.railwatch.shared.data

import kotlin.test.Test
import kotlin.test.assertEquals

class InboxTest {
    @Test fun itemsSurviveStorage() {
        val items = listOf(InboxItem("1", "2026-11-12T14:30:00Z", "Cancel your ticket", "AAA → BBB", "j"), InboxItem("2", "2026-11-12T14:31:00Z", "PNR now CNF", "AAA → BBB", read = true))
        assertEquals(items, InboxCodec.decode(InboxCodec.encode(items)))
        assertEquals(emptyList(), InboxCodec.decode(null))
        assertEquals(emptyList(), InboxCodec.decode("damaged"))
    }
}
