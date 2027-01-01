package dev.railwatch.shared.domain

import dev.railwatch.shared.parsing.TicketDetails

/**
 * Attaches a read ticket to a journey: the journey becomes booked and takes the ticket's train, PNR, class, coach,
 * seat, berth, status, fare and times (a value already on the journey is kept when the ticket lacks it).
 */
fun applyTicket(j: Journey, d: TicketDetails, file: Attachment, today: String): Journey {
    val base = if (j.status == JourneyStatus.NeedsBooking || j.status == JourneyStatus.Skipped) transition(j, JourneyStatus.Booked, today) else j
    return base.copy(
        attachments = base.attachments.orEmpty().filter { it.id != file.id } + file,
        readTickets = (base.readTickets.orEmpty() + file.id).distinct(),
        pnr = d.pnr ?: base.pnr,
        trainNumber = d.trainNumber ?: base.trainNumber, trainName = d.trainName ?: base.trainName, train = d.trainNumber ?: base.train,
        travelClass = d.travelClass ?: base.travelClass, coach = d.coach ?: base.coach, seat = d.seat ?: base.seat, berth = d.berth ?: base.berth,
        ticketStatus = d.ticketStatus ?: base.ticketStatus, fare = d.fare ?: base.fare,
        departure = d.departure ?: base.departure, departureConfirmed = if (d.departure != null) true else base.departureConfirmed,
        arrival = d.arrival ?: base.arrival, arrivalDate = d.arrivalDate ?: base.arrivalDate,
        bookingType = d.bookingType ?: base.bookingType,
    )
}

/*
 * Two tickets for one trip: usually a waitlisted one, then a Tatkal one bought to be safe. The trip shows the ticket
 * being travelled on; the rest sit in `otherTickets` until they are cancelled. Same JSON and rules as the web's
 * src/lib/second-ticket.ts.
 */

/** Ticket files: each PDF and all of them together, and the size of an exported file. */
const val MAX_TICKET_BYTES = 10L * 1024 * 1024
const val MAX_ALL_TICKETS_BYTES = 50L * 1024 * 1024
const val MAX_EXPORT_BYTES = 80L * 1024 * 1024

fun ticketBytes(p: Planner): Long = p.journeys.flatMap { it.attachments.orEmpty() }.distinctBy { it.id }.sumOf { it.size }

/** Whether this ticket is a second one for a trip that already has a different PNR. */
fun isSecondTicket(j: Journey, pnr: String?): Boolean = !pnr.isNullOrEmpty() && j.pnr.isNotEmpty() && pnr != j.pnr &&
    (j.status == JourneyStatus.Booked || j.status == JourneyStatus.CancellationNeeded) && j.otherTickets.orEmpty().none { it.pnr == pnr }

/** Other tickets of an upcoming trip that still have to be cancelled. */
fun ticketsToCancel(j: Journey): List<OtherTicket> = j.otherTickets.orEmpty().filter { it.status == JourneyStatus.CancellationNeeded }

/** Files that belong to the ticket the trip is showing. */
fun mainFiles(j: Journey): List<Attachment> {
    val others = j.otherTickets.orEmpty().flatMap { it.files.orEmpty() }.toSet()
    return j.attachments.orEmpty().filter { it.id !in others }
}

/** The ticket the trip is showing, set aside as one of its other tickets. */
private fun asOther(j: Journey, id: String, files: List<String>) = OtherTicket(
    id = id, status = JourneyStatus.CancellationNeeded, pnr = j.pnr, trainNumber = j.trainNumber, trainName = j.trainName,
    travelClass = j.travelClass.ifEmpty { null }, coach = j.coach, seat = j.seat, berth = j.berth,
    ticketStatus = effectiveTicketStatus(j)?.takeIf { it in setOf("CNF", "RAC", "WL") }, currentStatus = j.currentStatus, fare = j.fare, files = files.ifEmpty { null },
)

/** Nothing of the previous ticket may show on the next one. */
private fun cleared(j: Journey) = j.copy(
    pnr = "", trainNumber = null, trainName = null, train = "", coach = null, seat = null, berth = null, ticketStatus = null, currentStatus = null,
    statusLog = null, pnrStatus = null, pnrLastAttemptAt = null, pnrLastError = null, fare = null, arrival = null, arrivalDate = null,
)

/**
 * Adds a ticket PDF to a trip. A different PNR on a trip that is already booked is kept beside the first ticket: the
 * confirmed one is shown, and the other is marked to cancel.
 */
fun addTicket(j: Journey, d: TicketDetails, file: Attachment, today: String, newId: () -> String): Journey {
    val stored = j.copy(attachments = j.attachments.orEmpty().filter { it.id != file.id } + file, readTickets = (j.readTickets.orEmpty() + file.id).distinct())
    if (d.pnr != null && j.otherTickets.orEmpty().any { it.pnr == d.pnr })
        return stored.copy(otherTickets = j.otherTickets.orEmpty().map { if (it.pnr == d.pnr) it.copy(files = it.files.orEmpty() + file.id) else it })
    if (!isSecondTicket(j, d.pnr)) return applyTicket(j, d, file, today)
    val keepFirst = (j.status == JourneyStatus.Booked && effectiveTicketStatus(j) == "CNF") || d.ticketStatus == "WL"
    if (keepFirst) {
        val other = asOther(applyTicket(cleared(j).copy(travelClass = ""), d, file, today), newId(), listOf(file.id))
        return stored.copy(otherTickets = j.otherTickets.orEmpty() + other)
    }
    val first = asOther(j, newId(), mainFiles(j).map { it.id })
    return applyTicket(cleared(j).copy(status = JourneyStatus.Booked), d, file, today).copy(otherTickets = j.otherTickets.orEmpty() + first)
}

/** Travels on another of the trip's tickets instead; the one shown until now is marked to cancel. */
fun travelOnOther(j: Journey, id: String, newId: () -> String): Journey {
    val t = j.otherTickets.orEmpty().firstOrNull { it.id == id } ?: return j
    return cleared(j).copy(
        status = JourneyStatus.Booked, pnr = t.pnr, trainNumber = t.trainNumber, trainName = t.trainName, train = t.trainName.orEmpty().take(80),
        travelClass = t.travelClass.orEmpty(), coach = t.coach, seat = t.seat, berth = t.berth, ticketStatus = t.ticketStatus, currentStatus = t.currentStatus, fare = t.fare,
        otherTickets = j.otherTickets.orEmpty().filter { it.id != id } + asOther(j, newId(), mainFiles(j).map { it.id }),
    )
}

/** Marks another ticket cancelled, to cancel, or kept (booked). */
fun markOtherTicket(j: Journey, id: String, status: JourneyStatus): Journey =
    j.copy(otherTickets = j.otherTickets?.map { if (it.id == id) it.copy(status = status) else it })

/** Takes a ticket off the trip. Its PDF stays with the trip, so nothing is lost. */
fun removeOtherTicket(j: Journey, id: String): Journey = j.copy(otherTickets = j.otherTickets?.filter { it.id != id }?.ifEmpty { null })

/** What the trip cost across its tickets, less refunds. */
fun tripSpend(j: Journey): Double = fares(j).sumOf { it.total - (it.refund ?: 0.0) }
fun tripRefund(j: Journey): Double = fares(j).sumOf { it.refund ?: 0.0 }
fun hasFare(j: Journey): Boolean = fares(j).isNotEmpty()
private fun fares(j: Journey): List<Fare> = listOfNotNull(j.fare) + j.otherTickets.orEmpty().mapNotNull { it.fare }

/** "12345 TEST EXPRESS · 3A · B2 / 41 · WL 12", whatever is known. */
fun ticketSummary(t: OtherTicket): String = listOf(listOfNotNull(t.trainNumber, t.trainName).joinToString(" "), t.travelClass.orEmpty(),
    listOfNotNull(t.coach, t.seat).joinToString(" / "), t.currentStatus ?: t.ticketStatus.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")

/** A booked one-off journey made from a ticket that matched nothing. Needs a date and both stations. */
fun journeyFromTicket(id: String, d: TicketDetails, file: Attachment, settings: Settings, today: String): Journey? {
    val date = d.date ?: return null; val from = d.from ?: return null; val to = d.to ?: return null
    val j = Journey(id = id, from = from, to = to, date = date, departure = d.departure ?: "00:00", departureConfirmed = d.departure != null, windowDays = settings.bookingWindowDays, status = JourneyStatus.Booked)
    return applyTicket(j, d, file, today)
}

/** Ticket files due for removal: PDFs of journeys that ended (travelled or cancelled) more than the retention days ago. */
fun expiredTicketFiles(p: Planner, today: String): Pair<Planner, List<String>> {
    val keep = p.settings.ticketRetentionDays ?: 7
    val removed = mutableListOf<String>()
    val journeys = p.journeys.map { j ->
        val ended = j.completedAt ?: j.cancelledAt.takeIf { j.status == JourneyStatus.Cancelled }
        if (ended == null || j.attachments.isNullOrEmpty() || daysBetween(ended, today) < keep) j
        else { removed += j.attachments.map { it.id }; j.copy(attachments = null, otherTickets = j.otherTickets?.map { it.copy(files = null) }) }
    }
    return (if (removed.isEmpty()) p else p.copy(journeys = journeys)) to removed
}
