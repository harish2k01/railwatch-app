package dev.railwatch.shared

import dev.railwatch.shared.data.PlannerCodec
import dev.railwatch.shared.domain.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Synthetic trips only. */
class SnoozeCalendarTest {
    // Booking opens 2026-12-22 at 08:00: reminders at 20:00 the evening before, 07:00, 07:55, and the 07:45 countdown.
    private val trip = Journey(id = "a", from = "AAA", to = "BBB", date = "2027-02-20", departure = "21:00")
    private val today = "2026-12-22"
    private val now = Instant.parse("2026-12-22T06:30:00+05:30")
    private fun at(j: Journey, t: Instant = now) = upcomingReminders(Planner(journeys = listOf(j)), today, t).map { it.at to it.kind }
    private fun ist(t: String) = Instant.parse("2026-12-22T$t:00+05:30")

    @Test fun snoozeHoldsRemindersThenRemindsOnce() {
        assertEquals(listOf(ist("07:00"), ist("07:45"), ist("07:55")), at(trip).map { it.first })
        // 07:00 is held; the snooze ends at 07:30 with one reminder, and the later ones keep their times.
        assertEquals(listOf(ist("07:30") to Reminder.Kind.Booking, ist("07:45") to Reminder.Kind.Countdown, ist("07:55") to Reminder.Kind.Booking), at(snooze(trip, 60, now)))
        assertEquals(1, at(snooze(trip, 1440, now)).size)
    }

    @Test fun resumeAndExpiryBringTheNormalRemindersBack() {
        assertEquals(at(trip), at(snooze(snooze(trip, 60, now), null, now)))
        val later = ist("07:40")
        assertNull(snoozeEnd(snooze(trip, 60, now), later))
        assertEquals(at(trip, later), at(snooze(trip, 60, now), later))
        assertEquals(at(trip), at(trip.copy(snoozedUntil = "not a time")))
    }

    @Test fun bookingATripEndsItsSnooze() = assertNull(snoozeEnd(snooze(trip, 60, now).copy(status = JourneyStatus.Booked), now))

    @Test fun offeredOnlyWhenThereIsSomethingToSnooze() {
        val p = Planner(journeys = listOf(trip))
        assertTrue(canSnooze(p, trip, today, now))
        assertFalse(canSnooze(p, trip.copy(date = "2027-04-20"), today, now))
        assertFalse(canSnooze(p, trip.copy(reminderOverride = ReminderOverride("off")), today, now))
        assertFalse(canSnooze(p, trip.copy(status = JourneyStatus.Booked), today, now))
        assertTrue(canSnooze(p, trip.copy(status = JourneyStatus.CancellationNeeded), today, now))
    }

    @Test fun routineTripsKeepWhatThePersonChose() {
        val rule = Rule(id = "r", name = "Weekly", from = "AAA", to = "BBB", start = "2026-12-01", weekdays = listOf(4), departure = "21:00")
        val p = saveRule(Planner(), rule, today)
        val chosen = p.journeys.first().copy(notes = "window", timeOffKept = true, oneWay = true, reminderOverride = ReminderOverride("off"), bookingType = "tatkal", tatkalClass = "ac",
            trainOriginDate = "2026-12-24", checked = listOf("ID proof"), checkSkipped = listOf("Charger"), checkExtra = listOf("Snacks"), snoozedUntil = "2026-12-22T03:00:00Z")
        val next = extendRoutines(p.copy(journeys = listOf(chosen) + p.journeys.drop(1)), today)
        assertEquals(chosen, next.journeys.first { it.id == chosen.id })
        assertEquals(p.journeys.size, next.journeys.size)
    }

    @Test fun calendarDaysHoldTripsOpeningsAndTimeOff() {
        val p = Planner(journeys = listOf(trip.copy(date = "2027-02-22"), trip.copy(id = "b", date = "2026-12-23", departure = "22:00", status = JourneyStatus.Booked),
            trip.copy(id = "c", date = "2026-12-23", departure = "06:00", status = JourneyStatus.Completed), trip.copy(id = "d", date = "2026-12-23", status = JourneyStatus.Skipped)),
            holidays = listOf(Holiday("h", "Christmas", "2026-12-25", "company")))
        val week = calendarDays(p, "2026-12-20", "2026-12-26")
        assertEquals(7, week.size)
        assertEquals(listOf("c", "b"), week[3].travel.map { it.id })
        assertEquals(listOf("a"), week[4].opens.map { it.id }) // 60 days before 22 February
        assertEquals("Christmas", week[5].off?.name)
        assertTrue(week[0].isEmpty)
    }

    @Test fun weeksStartOnTheChosenDay() {
        assertEquals("2026-12-20", weekStart("2026-12-22", 0))
        assertEquals("2026-12-21", weekStart("2026-12-22", 1))
        assertEquals("2026-12-14", weekStart("2026-12-20", 1))
    }

    @Test fun olderBackupsLoadWithoutASnooze() {
        val text = PlannerCodec.encode(Planner(journeys = listOf(trip)))
        assertFalse("snoozedUntil" in text)
        assertNull(PlannerCodec.decode(text).journeys.single().snoozedUntil)
    }
}
