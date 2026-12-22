package dev.railwatch.shared.domain

import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

/** One reminder to deliver on the phone. */
data class Reminder(val key: String, val journeyId: String, val at: Instant, val kind: Kind) {
    enum class Kind { Booking, Cancellation, Pnr, Countdown, TatkalBackup, Checklist }
}

private val DEFAULT_TATKAL = listOf(ScheduleRow(1, "20:00"), ScheduleRow(0, "09:30"), ScheduleRow(0, "09:55"))

private fun instant(day: String, time: String) = Instant.parse("${day}T$time:00+05:30")
private fun schedule(day: String, rows: List<ScheduleRow>) = rows.map { instant(addDays(day, -it.daysBefore), it.time) }.distinct().sorted()

/** When to remind about a journey (ported from the web's scheduledReminders): booking, or cancellation follow-up. */
fun reminderTimes(p: Planner, j: Journey, today: String): List<Instant> {
    val s = p.settings
    if (j.status == JourneyStatus.CancellationNeeded) return if (s.cancellationEnabled) listOf(instant(today, s.cancellationTime)) else emptyList()
    if (j.status != JourneyStatus.NeedsBooking) return emptyList()
    // The journey's own choice wins, then its routine's, then the settings (web effectiveReminders).
    val routine = p.rules.firstOrNull { it.id == j.ruleId }?.reminderOverride
    val chosen = j.reminderOverride?.takeIf { it.mode != "inherit" } ?: routine?.takeIf { it.mode != "inherit" }
    if (chosen?.mode == "off") return emptyList()
    val day = bookingDay(j)
    if (chosen?.mode == "custom") {
        chosen.schedule?.let { return schedule(day, it) }
        return byClock(day, chosen.times, chosen.clock)
    }
    if (j.bookingType == "tatkal") return schedule(day, tatkalSchedule(s, j.tatkalClass == "non_ac"))
    s.bookingSchedule?.let { return schedule(day, it) }
    return byClock(day, s.reminderTimes, s.reminderClock)
}

/** The Tatkal schedule in use: the saved one, or the default (non-AC opens an hour later, so it shifts by an hour). */
fun tatkalSchedule(s: Settings, nonAc: Boolean): List<ScheduleRow> =
    if (nonAc) s.tatkalNonAcSchedule ?: DEFAULT_TATKAL.map { if (it.daysBefore == 0) it.copy(time = it.time.replace("09:", "10:")) else it } else s.tatkalSchedule ?: DEFAULT_TATKAL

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

/** Every reminder still ahead, across all upcoming journeys, after quiet hours (countdowns ignore quiet hours: the window opens regardless). */
fun upcomingReminders(p: Planner, today: String, now: Instant): List<Reminder> =
    upcoming(p, today).flatMap { j ->
        val kind = if (j.status == JourneyStatus.CancellationNeeded) Reminder.Kind.Cancellation else Reminder.Kind.Booking
        val main = reminderTimes(p, j, today).map { outsideQuietHours(it, p.settings.quietHours) }.distinct().map { it to kind }
        val pnr = if (p.settings.pnrNudges) pnrNudgeTimes(j, today).map { outsideQuietHours(it, p.settings.quietHours) }.distinct().map { it to Reminder.Kind.Pnr } else emptyList()
        val countdown = if (p.settings.bookingCountdown) listOfNotNull(countdownTime(j)?.let { it to Reminder.Kind.Countdown }) else emptyList()
        val tatkal = if (p.settings.pnrNudges) listOfNotNull(tatkalBackupTime(j)?.let { it to Reminder.Kind.TatkalBackup }) else emptyList()
        val pack = if (p.settings.checklistNudge && checklistLeft(p, j).isNotEmpty()) listOfNotNull(checklistNudgeTime(j)?.let { it to Reminder.Kind.Checklist }) else emptyList()
        val all = main + pnr + countdown + tatkal + pack
        // A snoozed trip stays quiet until the snooze ends, then reminds once; later reminders keep their times.
        val until = snoozeEnd(j, now)
        val due = if (until == null) all else listOf(until to kind) + all.filter { it.first > until }
        due.filter { it.first > now }.map { (at, k) -> Reminder("${j.id}@$at#$k", j.id, at, k) }
    }.sortedBy { it.at }
/** Whether a class books Tatkal at 10:00 (AC) rather than 11:00: the ticket's Tatkal class, else the travel class. */
fun isAcClass(j: Journey): Boolean = j.tatkalClass?.let { it != "non_ac" }
    ?: (j.travelClass.uppercase().replace(" ", "") !in setOf("SL", "2S", "FC", "UR", "GN"))

/**
 * A backup chance for a booked trip that's still waitlisted or RAC (no confirmed berth): Tatkal for the same
 * train opens the day before it starts, at 10:00 for AC or 11:00 otherwise. Reminds 15 minutes before.
 */
fun tatkalBackupTime(j: Journey): Instant? {
    if (j.status != JourneyStatus.Booked || j.bookingType == "tatkal") return null
    if (effectiveTicketStatus(j) !in setOf("WL", "RAC")) return null
    val opens = instant(addDays(j.trainOriginDate ?: j.date, -1), if (isAcClass(j)) "10:00" else "11:00")
    return opens - kotlin.time.Duration.parse("15m")
}
