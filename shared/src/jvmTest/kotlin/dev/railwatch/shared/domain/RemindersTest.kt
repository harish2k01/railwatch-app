package dev.railwatch.shared.domain

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class RemindersTest {
    private val j = Journey(id = "j", from = "CNB", to = "NDLS", date = "2027-01-12", departure = "23:10") // booking opens 13 Nov 2026

    @Test fun defaultBookingRemindersAreEveningMorningAndOpening() {
        assertEquals(listOf("2026-11-12T14:30:00Z", "2026-11-13T01:30:00Z", "2026-11-13T02:25:00Z"),
            reminderTimes(Planner(), j, "2026-11-11").map { it.toString() })
    }

    @Test fun tatkalUsesItsOwnScheduleAndNonAcShiftsAnHour() {
        val t = j.copy(bookingType = "tatkal", tatkalClass = "non_ac", trainOriginDate = "2027-01-12")
        assertEquals(listOf("2027-01-10T14:30:00Z", "2027-01-11T05:00:00Z", "2027-01-11T05:25:00Z") /* 20:00 the day before, 10:30 and 10:55 IST */, reminderTimes(Planner(), t, "2026-11-11").map { it.toString() })
    }

    @Test fun aJourneyCanTurnRemindersOffOrUseItsOwn() {
        assertEquals(emptyList(), reminderTimes(Planner(), j.copy(reminderOverride = ReminderOverride("off")), "2026-11-11"))
        val own = ReminderOverride("custom", schedule = listOf(ScheduleRow(2, "18:00")))
        assertEquals(listOf("2026-11-11T12:30:00Z"), reminderTimes(Planner(), j.copy(reminderOverride = own), "2026-11-11").map { it.toString() })
        // A routine's choice applies to its trips unless the trip has its own.
        val p = Planner(rules = listOf(Rule(id = "r", name = "R", from = "A", to = "B", start = "2026-11-01", weekdays = listOf(2), departure = "22:00", reminderOverride = ReminderOverride("off"))))
        assertEquals(emptyList(), reminderTimes(p, j.copy(ruleId = "r"), "2026-11-11"))
        assertEquals(3, reminderTimes(p, j.copy(ruleId = "r", reminderOverride = ReminderOverride("custom", times = listOf("previous_evening", "morning", "opening"))), "2026-11-11").size)
    }

    @Test fun bookedTripsGetNoBookingReminders() { assertEquals(emptyList(), reminderTimes(Planner(), j.copy(status = JourneyStatus.Booked), "2026-11-11")) }

    @Test fun cancellationFollowUpRunsDailyUntilTravel() {
        val c = j.copy(status = JourneyStatus.CancellationNeeded)
        // A week ahead at a time; each one that fires schedules the next.
        assertEquals((11..17).map { Instant.parse("2026-11-${it}T03:30:00Z") }, reminderTimes(Planner(), c, "2026-11-11"))
        assertEquals(listOf("2027-01-11T03:30:00Z", "2027-01-12T03:30:00Z"), reminderTimes(Planner(), c, "2027-01-11").map { it.toString() })
        // After today's has fired, tomorrow's is next.
        val next = upcomingReminders(Planner(journeys = listOf(c)), "2026-11-11", Instant.parse("2026-11-11T03:31:00Z")).first()
        assertEquals(Instant.parse("2026-11-12T03:30:00Z"), next.at)
        assertEquals(emptyList(), reminderTimes(Planner(), c.copy(cancellationReminder = CancellationReminder(enabled = false)), "2026-11-11"))
        assertEquals("2026-11-11T12:30:00Z", reminderTimes(Planner(), c.copy(cancellationReminder = CancellationReminder(time = "18:00")), "2026-11-11").first().toString())
    }

    @Test fun aReminderShownEarlyIsNotSetAgain() {
        val p = Planner(journeys = listOf(j)); val early = Instant.parse("2026-11-12T14:26:00Z") // four minutes before 20:00 IST
        val first = upcomingReminders(p, "2026-11-12", early).first()
        assertEquals(Instant.parse("2026-11-12T14:30:00Z"), first.at)
        val delivered = setOf(first.key)
        assertEquals(Instant.parse("2026-11-13T01:30:00Z"), upcomingReminders(p, "2026-11-12", early, delivered).first().at)
        assertEquals(delivered, stillAhead(delivered, early))
        assertEquals(emptySet(), stillAhead(delivered + "damaged", Instant.parse("2026-11-12T14:46:00Z")))
    }

    @Test fun remindersDueTogetherDontCancelEachOther() {
        val cancel = Journey(id = "a", date = "2026-12-20", from = "AAA", to = "BBB", departure = "21:00", status = JourneyStatus.CancellationNeeded)
        val p = Planner(journeys = listOf(cancel, cancel.copy(id = "b"))); val day = "2026-11-12"
        val at = upcomingReminders(p, day, Instant.parse("2026-11-12T00:00:00Z")).first().at
        val due = upcomingReminders(p, day, at - 1.minutes).filter { it.at == at }.map { it.key }.toSet()
        assertEquals(2, due.size)
        val (first, second) = due.toList()
        fun left(now: Instant, shown: Set<String>) = remindersToSchedule(p, day, now, due, shown).filter { it.at == at }.map { it.key }
        assertEquals(listOf(second), left(at + 1.minutes, setOf(first)))
        assertEquals(emptyList(), left(at + 1.minutes, due))
        assertEquals(emptyList(), left(at + 20.minutes, setOf(first))) // too late to be of use
        // A trip added after its reminder time isn't reminded at once.
        assertEquals(emptyList(), remindersToSchedule(p, day, at + 1.minutes, emptySet(), emptySet()).filter { it.at == at })
    }

    @Test fun quietHoursMoveToTheirEnd() {
        val q = QuietHours(enabled = true, start = "22:00", end = "07:00")
        assertEquals(Instant.parse("2026-11-13T01:30:00Z"), outsideQuietHours(Instant.parse("2026-11-12T17:00:00Z"), q)) // 22:30 IST → 07:00 next day
        assertEquals(Instant.parse("2026-11-13T01:30:00Z"), outsideQuietHours(Instant.parse("2026-11-12T20:00:00Z"), q)) // 01:30 IST → 07:00 same day
        assertEquals(Instant.parse("2026-11-12T14:30:00Z"), outsideQuietHours(Instant.parse("2026-11-12T14:30:00Z"), q)) // 20:00 IST stays
    }
}
