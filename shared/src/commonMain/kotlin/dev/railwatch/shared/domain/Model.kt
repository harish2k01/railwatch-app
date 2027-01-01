package dev.railwatch.shared.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * RailWatch's data, field for field the same JSON as the web app's planner (src/lib/travel-planner.ts), so an exported
 * file from either opens in the other. Dates are "YYYY-MM-DD" strings and times "HH:MM" (IST), exactly as stored there.
 */
@Serializable
enum class JourneyStatus {
    @SerialName("needs_booking") NeedsBooking,
    @SerialName("booked") Booked,
    @SerialName("skipped") Skipped,
    @SerialName("cancellation_needed") CancellationNeeded,
    @SerialName("cancelled") Cancelled,
    @SerialName("completed") Completed,
}

@Serializable data class Attachment(val id: String, val name: String, val type: String, val size: Long, val createdAt: String)

@Serializable data class Fare(
    val total: Double, val ticket: Double? = null, val convenience: Double? = null, val wallet: Double? = null,
    val insurance: Double? = null, val refund: Double? = null,
)

/** A change in PNR status; [detail] is what moved, e.g. "WL 12 → RAC 3" (older entries have none). */
@Serializable data class StatusEntry(val at: String, val status: String, val detail: String? = null)

@Serializable data class Journey(
    val id: String,
    val from: String,
    val to: String,
    val date: String,
    val departure: String,
    val train: String = "",
    val travelClass: String = "",
    val windowDays: Int = 60,
    val originOffset: Int = 0,
    val status: JourneyStatus = JourneyStatus.NeedsBooking,
    val pnr: String = "",
    val notes: String = "",
    val ruleId: String? = null,
    val leg: String? = null,
    val manualOverride: Boolean? = null,
    val timePreference: String? = null,
    val departureConfirmed: Boolean? = null,
    val bookingDateOverride: String? = null,
    val bookingType: String? = null,
    val tatkalClass: String? = null,
    val trainOriginDate: String? = null,
    val trainNumber: String? = null,
    val trainName: String? = null,
    val coach: String? = null,
    val seat: String? = null,
    val berth: String? = null,
    val arrival: String? = null,
    val arrivalDate: String? = null,
    val timeOffKept: Boolean? = null,
    val ticketStatus: String? = null,
    val currentStatus: String? = null,
    val statusLog: List<StatusEntry>? = null,
    val fare: Fare? = null,
    val readTickets: List<String>? = null,
    val completedAt: String? = null,
    val cancelledAt: String? = null,
    val archivedAt: String? = null,
    val attachments: List<Attachment>? = null,
    val reminderOverride: ReminderOverride? = null,
    val pnrStatus: PnrSnapshot? = null,
    val pnrLastAttemptAt: String? = null,
    val pnrLastError: String? = null,
    /** Marked as a one-way trip: no "no return planned" warning. */
    val oneWay: Boolean? = null,
    /** Checklist items ticked, marked not needed, and added just for this trip. */
    val checked: List<String>? = null,
    val checkSkipped: List<String>? = null,
    val checkExtra: List<String>? = null,
    /** Checklists added to this trip by hand, or left out of it (list ids), or no checklist at all. */
    val checkLists: List<String>? = null,
    val checkListsSkipped: List<String>? = null,
    val checkOff: Boolean? = null,
    /** Other tickets bought for the same trip, such as Tatkal taken while the first was waitlisted. Their PDFs are in [attachments]. */
    val otherTickets: List<OtherTicket>? = null,
    /** This trip's own cancel reminder; null uses the settings. */
    val cancellationReminder: CancellationReminder? = null,
    /** When booking opens, copied from the settings onto every trip; null while they are the usual times. */
    val bookingRules: BookingRules? = null,
    /** Reminders for this trip are held until this instant (ISO), then one is sent. Null when not snoozed. */
    val snoozedUntil: String? = null,
)

/** A ticket of the same trip that isn't the one being travelled on. [status] is Booked, CancellationNeeded or Cancelled. */
@Serializable data class OtherTicket(
    val id: String, val status: JourneyStatus = JourneyStatus.CancellationNeeded, val pnr: String = "",
    val trainNumber: String? = null, val trainName: String? = null, val travelClass: String? = null,
    val coach: String? = null, val seat: String? = null, val berth: String? = null,
    val ticketStatus: String? = null, val currentStatus: String? = null, val fare: Fare? = null, val files: List<String>? = null,
)

@Serializable data class CancellationReminder(val enabled: Boolean = true, val time: String = "09:00", val schedule: List<ScheduleRow>? = null)

/** When IRCTC opens bookings (IST). IRCTC can change these, so they are settings; the advance days are bookingWindowDays. */
@Serializable data class BookingRules(
    val opensAt: String = "08:00", val tatkalDaysBefore: Int = 1, val tatkalAcAt: String = "10:00", val tatkalNonAcAt: String = "11:00",
)

@Serializable data class PnrPassenger(val number: Int = 1, val booking: String = "", val current: String = "", val coach: String = "", val berth: String = "")
@Serializable data class PnrSnapshot(val pnr: String, val checkedAt: String = "", val chartStatus: String = "", val passengers: List<PnrPassenger> = emptyList())

@Serializable data class Recurrence(
    val frequency: String, val interval: Int, val monthlyPattern: String = "date", val dayOfMonth: Int = 1,
    val ordinal: Int = 1, val weekday: Int = 1,
)

@Serializable data class Rule(
    val id: String,
    val name: String,
    val from: String,
    val to: String,
    val train: String = "",
    val travelClass: String = "",
    val windowDays: Int = 60,
    val originOffset: Int = 0,
    val start: String,
    val end: String? = null,
    val linkedRuleId: String? = null,
    val paused: Boolean = false,
    val excludedDates: List<String> = emptyList(),
    val timePreference: String? = null,
    val recurrence: Recurrence? = null,
    val weekdays: List<Int>,
    val intervalWeeks: Int = 1,
    val departure: String,
    val returnAfterDays: Int? = null,
    val returnDeparture: String = "",
    val returnTrain: String = "",
    val returnOriginOffset: Int = 0,
    val reminderOverride: ReminderOverride? = null,
)

/**
 * A journey's (or routine's) own reminders, as on the web: "inherit" uses the settings, "off" sends none, "custom"
 * uses its own times (evening / morning / opening at the clock given) or its own schedule rows.
 */
@Serializable data class ReminderOverride(val mode: String = "inherit", val times: List<String> = emptyList(), val clock: ReminderClock = ReminderClock(), val schedule: List<ScheduleRow>? = null)

@Serializable data class Holiday(val id: String, val name: String, val date: String, val type: String)

@Serializable data class ReminderClock(val previous_evening: String = "20:00", val morning: String = "07:00", val opening: String = "07:55")
@Serializable data class ScheduleRow(val daysBefore: Int, val time: String)
@Serializable data class QuietHours(val enabled: Boolean = false, val start: String = "22:00", val end: String = "07:00")

@Serializable data class Settings(
    /** Booking reminders: the evening before, the morning of, and just before opening (web defaults). */
    val reminderTimes: List<String> = listOf("previous_evening", "morning", "opening"),
    val reminderClock: ReminderClock = ReminderClock(),
    val bookingSchedule: List<ScheduleRow>? = null,
    val tatkalSchedule: List<ScheduleRow>? = null,
    val tatkalNonAcSchedule: List<ScheduleRow>? = null,
    val cancellationEnabled: Boolean = true,
    val cancellationTime: String = "09:00",
    val cancellationSchedule: List<ScheduleRow>? = null,
    val quietHours: QuietHours? = null,
    val bookingWindowDays: Int = 60,
    /** Null while they are the usual times, so files stay as they were. */
    val bookingRules: BookingRules? = null,
    val routineHorizonMode: String = "months",
    val routineMonthsAhead: Int = 6,
    val routineTicketCount: Int = 26,
    val cancelledArchiveDays: Int? = null,
    val ticketRetentionDays: Int? = null,
    val weekStartsOn: Int = 0,
    val weekendDays: List<Int> = listOf(0, 6),
    val theme: String = "dark",
    /** Remind to check PNR on waitlisted or RAC trips in the days before travel. */
    val pnrNudges: Boolean = true,
    /** A live countdown notification in the 15 minutes before a booking window opens. */
    val bookingCountdown: Boolean = true,
    /** The evening-before reminder when checklist items are still open. */
    val checklistNudge: Boolean = true,
)

@Serializable data class Planner(
    val version: Int = 1,
    val journeys: List<Journey> = emptyList(),
    val rules: List<Rule> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val settings: Settings = Settings(),
    /** Packing lists; null until the person edits them (then the default Every Trip list is used). */
    val checklists: List<Checklist>? = null,
)

/** A packing list used on every trip its [rule] matches. */
@Serializable data class Checklist(val id: String, val name: String, val items: List<String> = emptyList(), val rule: ChecklistRule = ChecklistRule())

/**
 * When a list applies: "always", "manual" (only trips it is added to), "routine" (values = routine ids), "route"
 * ("AAA>BBB", one direction), "class" (classes), "train" (numbers), "to" (station codes), "overnight" or "tatkal".
 */
@Serializable data class ChecklistRule(val kind: String = "always", val values: List<String> = emptyList())
