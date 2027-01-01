package dev.railwatch.shared.domain

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

/** One reminder to deliver on the phone. */
data class Reminder(val key: String, val journeyId: String, val at: Instant, val kind: Kind) {
    enum class Kind { Booking, Cancellation, Pnr, Countdown, TatkalBackup, Checklist, SecondTicket }
}

/** A clock time some minutes earlier, no earlier than midnight. */
fun minutesBefore(time: String, minutes: Int): String {
    val total = maxOf(0, time.substring(0, 2).toInt() * 60 + time.substring(3, 5).toInt() - minutes)
    return "${(total / 60).toString().padStart(2, '0')}:${(total % 60).toString().padStart(2, '0')}"
}

/** Reminder times left as they came follow the opening time when it moves. */
fun clockFor(clock: ReminderClock, opensAt: String): ReminderClock {
    val usual = ReminderClock()
    return if (opensAt == BookingRules().opensAt) clock else clock.copy(
        morning = if (clock.morning == usual.morning) minutesBefore(opensAt, 60) else clock.morning,
        opening = if (clock.opening == usual.opening) minutesBefore(opensAt, 5) else clock.opening)
}

private fun instant(day: String, time: String) = Instant.parse("${day}T$time:00+05:30")
private fun schedule(day: String, rows: List<ScheduleRow>) = rows.map { instant(addDays(day, -it.daysBefore), it.time) }.distinct().sorted()

/** When to remind about a journey (ported from the web's scheduledReminders): booking, or cancellation follow-up. */
fun reminderTimes(p: Planner, j: Journey, today: String): List<Instant> {
    val s = p.settings
    if (j.status == JourneyStatus.CancellationNeeded) return cancellationTimes(s, j, today)
    if (j.status != JourneyStatus.NeedsBooking) return emptyList()
    // The journey's own choice wins, then its routine's, then the settings (web effectiveReminders).
    val routine = p.rules.firstOrNull { it.id == j.ruleId }?.reminderOverride
    val chosen = j.reminderOverride?.takeIf { it.mode != "inherit" } ?: routine?.takeIf { it.mode != "inherit" }
    if (chosen?.mode == "off") return emptyList()
    val day = bookingDay(j)
    if (chosen?.mode == "custom") {
        chosen.schedule?.let { return schedule(day, it) }
        return byClock(day, chosen.times, clockFor(chosen.clock, rulesOf(j).opensAt))
    }
    if (j.bookingType == "tatkal") return schedule(day, tatkalSchedule(s, j.tatkalClass == "non_ac"))
    s.bookingSchedule?.let { return schedule(day, it) }
    return byClock(day, s.reminderTimes, clockFor(s.reminderClock, rulesOf(j).opensAt))
}

/**
 * The daily "cancel your ticket" times for the next week, never past the travel day. Each one that fires schedules the
 * next, so they carry on without the app being opened.
 */
private fun cancellationTimes(s: Settings, j: Journey, today: String): List<Instant> {
    val own = j.cancellationReminder
    if (!(own?.enabled ?: s.cancellationEnabled)) return emptyList()
    (if (own != null) own.schedule else s.cancellationSchedule)?.let { return schedule(j.date, it) }
    return (0..6).map { addDays(today, it) }.filter { it <= j.date }.map { instant(it, own?.time ?: s.cancellationTime) }
}

/** The Tatkal schedule in use: the saved one, or the evening before, half an hour before and five minutes before it opens. */
fun tatkalSchedule(s: Settings, nonAc: Boolean): List<ScheduleRow> = (if (nonAc) s.tatkalNonAcSchedule else s.tatkalSchedule)
    ?: tatkalClock(rulesOf(s), nonAc).let { listOf(ScheduleRow(1, "20:00"), ScheduleRow(0, minutesBefore(it, 30)), ScheduleRow(0, minutesBefore(it, 5))) }

private fun byClock(day: String, times: List<String>, clock: ReminderClock) = times.mapNotNull { t ->
    when (t) { "previous_evening" -> instant(addDays(day, -1), clock.previous_evening); "morning" -> instant(day, clock.morning); "opening" -> instant(day, clock.opening); else -> null }
}.distinct().sorted()

/** Moves a time inside quiet hours to their end (IST), the same day or the next. */
fun outsideQuietHours(at: Instant, q: QuietHours?): Instant {
    if (q == null || !q.enabled || q.start == q.end) return at
    val local = at.toLocalDateTime(dev.railwatch.shared.IST)
    val minutes = local.hour * 60 + local.minute
    fun m(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3, 5).toInt()
    val start = m(q.start); val end = m(q.end)
    val inside = if (start < end) minutes in start until end else minutes >= start || minutes < end
    if (!inside) return at
    val day = local.date.toString()
    val endDay = if (start < end || minutes < end) day else addDays(day, 1)
    return instant(endDay, q.end)
}

/**
 * PNR nudges for a booked trip still waitlisted or RAC: 09:00 each day in the five days before travel, and 15 minutes
 * after the chart is usually prepared, when the status becomes final. The person runs the check; RailWatch only reminds.
 */
fun pnrNudgeTimes(j: Journey, today: String): List<Instant> {
    if (j.status != JourneyStatus.Booked || j.pnr.isEmpty()) return emptyList()
    val summary = j.pnrStatus?.takeIf { it.pnr == j.pnr }?.let(::pnrSummary) ?: effectiveTicketStatus(j)
    if (summary != "WL" && summary != "RAC") return emptyList()
    val days = (5 downTo 0).map { addDays(j.date, -it) }.filter { it >= today }
    val depart = chartTime(j)?.plus(kotlin.time.Duration.parse("15m"))
    return (days.map { instant(it, "09:00") } + listOfNotNull(depart)).distinct().sorted()
}

/** The countdown notification starts 15 minutes before a booking window opens. */
fun countdownTime(j: Journey): Instant? =
    if (j.status == JourneyStatus.NeedsBooking) bookingInstant(j) - kotlin.time.Duration.parse("15m") else null

/** Snooze choices, as on the web: 30 minutes, an hour or a day. */
val SNOOZE_MINUTES = listOf(30, 60, 1440)

/** Whether a trip has reminders worth snoozing: to cancel, or its first booking reminder is within a day or has passed. */
fun canSnooze(p: Planner, j: Journey, today: String, now: Instant): Boolean = j.archivedAt == null && j.date >= today && when (j.status) {
    JourneyStatus.CancellationNeeded -> p.settings.cancellationEnabled
    JourneyStatus.NeedsBooking -> reminderTimes(p, j, today).minOrNull()?.let { it <= now + kotlin.time.Duration.parse("1d") } == true
    else -> false
}

/** When a trip's snooze ends, while it is still running; a snooze stops counting once the trip is booked or cancelled. */
fun snoozeEnd(j: Journey, now: Instant): Instant? =
    if (j.status != JourneyStatus.NeedsBooking && j.status != JourneyStatus.CancellationNeeded) null
    else j.snoozedUntil?.let { runCatching { Instant.parse(it) }.getOrNull() }?.takeIf { it > now }

/** Holds a trip's reminders for [minutes]; null resumes them. */
fun snooze(j: Journey, minutes: Int?, now: Instant): Journey =
    j.copy(snoozedUntil = minutes?.let { (now + kotlin.time.Duration.parse("${it}m")).toString() })

/**
 * Every reminder still ahead, across all upcoming journeys, after quiet hours (countdowns ignore quiet hours: the window
 * opens regardless). [delivered] holds the keys already shown: an inexact alarm can come a few minutes early, and must
 * not be set again for the same time.
 */
fun upcomingReminders(p: Planner, today: String, now: Instant, delivered: Set<String> = emptySet()): List<Reminder> =
    upcoming(p, today).flatMap { j ->
        val kind = if (j.status == JourneyStatus.CancellationNeeded) Reminder.Kind.Cancellation else Reminder.Kind.Booking
        val main = reminderTimes(p, j, today).map { outsideQuietHours(it, p.settings.quietHours) }.distinct().map { it to kind }
        val pnr = if (p.settings.pnrNudges) pnrNudgeTimes(j, today).map { outsideQuietHours(it, p.settings.quietHours) }.distinct().map { it to Reminder.Kind.Pnr } else emptyList()
        val countdown = if (p.settings.bookingCountdown) listOfNotNull(countdownTime(j)?.let { it to Reminder.Kind.Countdown }) else emptyList()
        val tatkal = if (p.settings.pnrNudges) listOfNotNull(tatkalBackupTime(j)?.let { it to Reminder.Kind.TatkalBackup }) else emptyList()
        val pack = if (p.settings.checklistNudge && checklistLeft(p, j).isNotEmpty()) listOfNotNull(checklistNudgeTime(j)?.let { it to Reminder.Kind.Checklist }) else emptyList()
        val second = if (ticketsToCancel(j).isNotEmpty() && j.status != JourneyStatus.CancellationNeeded) cancellationTimes(p.settings, j, today)
            .map { outsideQuietHours(it, p.settings.quietHours) }.distinct().map { it to Reminder.Kind.SecondTicket } else emptyList()
        val all = main + pnr + countdown + tatkal + pack + second
        // A snoozed trip stays quiet until the snooze ends, then reminds once; later reminders keep their times.
        val until = snoozeEnd(j, now)
        val due = if (until == null) all else listOf(until to kind) + all.filter { it.first > until }
        due.filter { it.first > now }.map { (at, k) -> Reminder("${j.id}@$at#$k", j.id, at, k) }
    }.filter { it.key !in delivered }.sortedBy { it.at }

/** How long a reminder that was due but hasn't been shown is still worth showing. */
private val LATE = 15.minutes

/**
 * What to schedule now: everything ahead, and any reminder in [scheduled] that came due in the last minutes without
 * being shown yet. Each reminder that fires reschedules the rest, so two due together must not cancel each other.
 */
fun remindersToSchedule(p: Planner, today: String, now: Instant, scheduled: Set<String>, delivered: Set<String>): List<Reminder> =
    upcomingReminders(p, today, now - LATE, delivered).filter { it.at > now || it.key in scheduled }

/** The delivered keys worth keeping: those that [remindersToSchedule] could still bring back. */
fun stillAhead(delivered: Set<String>, now: Instant): Set<String> =
    delivered.filter { key -> runCatching { Instant.parse(key.substringAfterLast('@').substringBeforeLast('#')) > now - LATE }.getOrDefault(false) }.toSet()

/** Whether a class books Tatkal with the AC classes: the ticket's Tatkal class, else the travel class. */
fun isAcClass(j: Journey): Boolean = j.tatkalClass?.let { it != "non_ac" }
    ?: (j.travelClass.uppercase().replace(" ", "") !in setOf("SL", "2S", "FC", "UR", "GN"))

/**
 * A backup chance for a booked trip that's still waitlisted or RAC (no confirmed berth): Tatkal for the same
 * train opens the day before it starts, unless the settings say otherwise. Reminds 15 minutes before.
 */
fun tatkalBackupTime(j: Journey): Instant? {
    if (j.status != JourneyStatus.Booked || j.bookingType == "tatkal") return null
    if (effectiveTicketStatus(j) !in setOf("WL", "RAC")) return null
    val opens = instant(addDays(j.trainOriginDate ?: j.date, -rulesOf(j).tatkalDaysBefore), tatkalClock(rulesOf(j), !isAcClass(j)))
    return opens - kotlin.time.Duration.parse("15m")
}
