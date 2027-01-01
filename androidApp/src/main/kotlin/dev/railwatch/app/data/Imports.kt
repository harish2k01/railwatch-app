package dev.railwatch.app.data

import android.net.Uri
import dev.railwatch.shared.domain.Attachment
import dev.railwatch.shared.domain.Journey
import dev.railwatch.shared.parsing.TicketDetails
import dev.railwatch.shared.parsing.TicketMatch
import dev.railwatch.shared.parsing.matchTicket

/** One shared PDF being imported: what was read and which journey it fits. */
data class ImportRow(val file: Attachment, val details: TicketDetails, val match: TicketMatch, val choice: String?) {
    /** The journey to attach to, "create" for a new booked journey, or null to leave it out. */
    val ready get() = choice != null
}

/** What was read, how many files weren't ticket PDFs, and how many didn't fit in the space for tickets. */
data class ReadTickets(val rows: List<ImportRow>, val rejected: Int, val noSpace: Int)

/** Reads shared PDFs one by one and proposes a journey for each. */
suspend fun readShared(uris: List<Uri>, files: TicketFiles, reader: TicketReader, journeys: () -> List<Journey>, progress: (Int, Int) -> Unit): ReadTickets {
    val rows = mutableListOf<ImportRow>(); var rejected = 0; var noSpace = 0
    var used = journeys().flatMap { it.attachments.orEmpty() }.distinctBy { it.id }.sumOf { it.size }
    for ((i, uri) in uris.take(30).withIndex()) {
        progress(i + 1, uris.size)
        val file = runCatching { files.save(uri) }.getOrNull()
        if (file == null) { rejected++; continue }
        if (used + file.size > dev.railwatch.shared.domain.MAX_ALL_TICKETS_BYTES) { files.delete(file.id); noSpace++; continue }
        used += file.size
        val details = runCatching { reader.read(file.id) }.getOrDefault(TicketDetails())
        val match = matchTicket(details, journeys())
        rows += ImportRow(file, details, match, when (match) { is TicketMatch.Matched -> match.journey.id; TicketMatch.Create -> if (details.date != null && details.from != null && details.to != null) "create" else null; is TicketMatch.Check -> null })
    }
    return ReadTickets(rows, rejected, noSpace)
}
