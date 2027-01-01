package dev.railwatch.shared.domain

import dev.railwatch.shared.data.PlannerFiles
import dev.railwatch.shared.data.PlannerStore
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Synthetic trips only. */
class BookingRulesTest {
    private val rules = BookingRules(opensAt = "09:00", tatkalDaysBefore = 2, tatkalAcAt = "10:30", tatkalNonAcAt = "11:30")
    private val trip = Journey(id = "a", from = "AAA", to = "BBB", date = "2027-03-12", departure = "21:00")
    private fun times(p: Planner, j: Journey) = reminderTimes(p, j, "2026-12-01").map { it.toString() }

    @Test fun everyTripFollowsNewTimesAndOnlyUnbookedOnesTheWindow() {
        val p = setBookingRules(Planner(journeys = listOf(trip, trip.copy(id = "b", status = JourneyStatus.Booked))), 90, rules)
        val (planned, booked) = p.journeys
        assertEquals("2026-12-12", bookingDay(planned)); assertEquals("09:00", bookingClock(planned))
        assertEquals(60, booked.windowDays); assertEquals(rules, booked.bookingRules)
        // Reminders left at their usual times move with the opening time.
        assertEquals(listOf("2026-12-11T14:30:00Z", "2026-12-12T02:30:00Z", "2026-12-12T03:25:00Z"), times(p, planned))
        // Back to the usual times leaves nothing behind in the file.
        val back = setBookingRules(p, 60, BookingRules())
        assertNull(back.settings.bookingRules); assertTrue(back.journeys.all { it.bookingRules == null })
    }

    @Test fun tatkalFollowsItsDayAndTimes() {
        val p = setBookingRules(Planner(journeys = listOf(trip.copy(bookingType = "tatkal", tatkalClass = "non_ac"))), 60, rules)
        assertEquals(Instant.parse("2027-03-10T11:30:00+05:30"), bookingInstant(p.journeys[0]))
        assertEquals(listOf("2027-03-09T14:30:00Z", "2027-03-10T05:30:00Z", "2027-03-10T05:55:00Z"), times(p, p.journeys[0]))
        val waitlisted = trip.copy(status = JourneyStatus.Booked, travelClass = "3A", currentStatus = "WL 12", bookingRules = rules)
        assertEquals(Instant.parse("2027-03-10T10:15:00+05:30"), tatkalBackupTime(waitlisted))
    }

    @Test fun newAndRegeneratedTripsGetTheRules() {
        val store = PlannerStore(object : PlannerFiles { var text: String? = null; override fun read() = text; override fun write(text: String) { this.text = text } }) { "2027-01-01" }
        store.update { setBookingRules(it, 60, rules) }
        store.update { it.copy(journeys = it.journeys + trip) }
        store.update { saveRule(it, Rule(id = "r", name = "Weekly", from = "AAA", to = "BBB", start = "2027-01-01", weekdays = listOf(5), departure = "21:00"), "2027-01-01") }
        assertTrue(store.planner.journeys.size > 5 && store.planner.journeys.all { it.bookingRules == rules })
    }

    @Test fun theWayBackStaysAfterTheOutboundDate() {
        val rule = Rule(id = "r", name = "Weekly", from = "AAA", to = "BBB", start = "2027-01-01", weekdays = listOf(5), departure = "21:00", returnAfterDays = 2, returnDeparture = "20:00")
        val p = saveRule(Planner(), rule, "2027-01-01")
        val saturday = extendRoutines(p, "2027-01-02")
        assertTrue(saturday.journeys.any { it.id == "r:2027-01-01:return" && it.date == "2027-01-03" })
        assertEquals(1, saturday.journeys.count { it.id == "r:2027-01-08:return" })
        // Once it has passed it is history like any other trip, and deleting the routine removes it.
        assertTrue(removeRule(saturday, "r", "2027-01-02").journeys.none { it.id == "r:2027-01-01:return" })
    }
}
