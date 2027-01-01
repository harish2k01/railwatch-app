package dev.railwatch.shared.domain

import dev.railwatch.shared.parsing.TicketDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Synthetic trips only. */
class SecondTicketTest {
    private fun pdf(id: String) = Attachment(id, "$id.pdf", "application/pdf", 14, "2027-01-01T00:00:00.000Z")
    private val today = "2027-01-01"
    private val waiting = Journey(id = "a", from = "AAA", to = "BBB", date = "2027-01-12", departure = "21:00", status = JourneyStatus.Booked, pnr = "1234567890", travelClass = "SL",
        ticketStatus = "WL", currentStatus = "WL 12", fare = Fare(500.0), attachments = listOf(pdf("one")))
    private val confirmed = TicketDetails(pnr = "1234567891", travelClass = "3A", coach = "B1", seat = "12", ticketStatus = "CNF", fare = Fare(1500.0))

    @Test fun aConfirmedSecondTicketIsShownAndTheFirstIsToCancel() {
        val j = addTicket(waiting, confirmed, pdf("two"), today) { "other" }
        assertEquals(listOf("1234567891", "3A", "B1", "CNF"), listOf(j.pnr, j.travelClass, j.coach, j.ticketStatus))
        assertNull(j.currentStatus)
        val first = j.otherTickets!!.single()
        assertEquals(listOf("1234567890", "SL", "WL 12"), listOf(first.pnr, first.travelClass, first.currentStatus))
        assertEquals(JourneyStatus.CancellationNeeded, first.status); assertEquals(listOf("one"), first.files)
        assertEquals("two", ticketPdf(j)?.id); assertEquals(2000.0, tripSpend(j))
        // Switching back swaps the two.
        val back = travelOnOther(j, "other") { "swap" }
        assertEquals("1234567890", back.pnr); assertEquals("one", ticketPdf(back)?.id); assertEquals("1234567891", back.otherTickets!!.single().pnr)
    }

    @Test fun aWaitlistedSecondTicketStaysBesideAConfirmedOne() {
        val held = waiting.copy(ticketStatus = "CNF", currentStatus = null)
        val j = addTicket(held, confirmed.copy(ticketStatus = "WL"), pdf("two"), today) { "other" }
        assertEquals("1234567890", j.pnr); assertEquals("one", ticketPdf(j)?.id)
        assertEquals("1234567891", j.otherTickets!!.single().pnr); assertEquals(2, j.attachments!!.size)
        // The same ticket again only adds its file.
        assertEquals(listOf("two", "three"), addTicket(j, confirmed, pdf("three"), today) { "x" }.otherTickets!!.single().files)
    }

    @Test fun theSamePnrUpdatesTheTicket() {
        val j = addTicket(waiting, confirmed.copy(pnr = "1234567890"), pdf("two"), today) { "other" }
        assertNull(j.otherTickets); assertEquals("B1", j.coach); assertEquals("two", ticketPdf(j)?.id)
    }

    @Test fun remindsDailyUntilTheOtherIsCancelled() {
        val j = addTicket(waiting, confirmed, pdf("two"), today) { "other" }
        val now = kotlin.time.Instant.parse("2027-01-01T04:00:00Z") // after today's 09:00
        fun kinds(x: Journey) = upcomingReminders(Planner(journeys = listOf(x)), today, now).filter { it.kind == Reminder.Kind.SecondTicket }
        assertEquals("2027-01-02T03:30:00Z", kinds(j).first().at.toString())
        assertIs<DoNext.CancelSecond>(doNext(Planner(journeys = listOf(j)), today, now = now).first())
        assertEquals(0, kinds(markOtherTicket(j, "other", JourneyStatus.Cancelled)).size)
        assertNull(removeOtherTicket(j, "other").otherTickets)
    }
}
