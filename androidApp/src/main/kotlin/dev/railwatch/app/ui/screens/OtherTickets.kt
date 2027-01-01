package dev.railwatch.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.railwatch.app.data.AppModel
import dev.railwatch.app.ui.theme.Rw
import dev.railwatch.shared.domain.Journey
import dev.railwatch.shared.domain.JourneyStatus
import dev.railwatch.shared.domain.markOtherTicket
import dev.railwatch.shared.domain.removeOtherTicket
import dev.railwatch.shared.domain.ticketSummary
import dev.railwatch.shared.domain.travelOnOther

/** Other tickets bought for this trip, such as the waitlisted one after Tatkal came through: cancel it, or travel on it instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OtherTickets(j: Journey, model: AppModel, confirm: (String, () -> Unit) -> Unit, openPdf: (String) -> Unit) {
    j.otherTickets.orEmpty().forEach { t ->
        val waiting = t.status == JourneyStatus.CancellationNeeded
        val ahead = j.date >= model.today
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (waiting && ahead) Rw.colors.cancelBg else Rw.colors.surface2).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your Other Ticket", color = Rw.colors.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(when (t.status) { JourneyStatus.Cancelled -> "Cancelled"; JourneyStatus.Booked -> "Kept"; else -> "Still to Cancel" }, style = MaterialTheme.typography.labelMedium,
                    color = if (waiting) Rw.colors.cancelInk else Rw.colors.muted)
            }
            Text(listOfNotNull(ticketSummary(t).ifEmpty { null }, t.pnr.takeIf { it.isNotEmpty() }?.let { "PNR ••" + it.takeLast(4) }).joinToString(" · ").ifEmpty { "No details" },
                color = Rw.colors.text, style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (waiting) Link("Cancelled on IRCTC") { model.saveJourney(markOtherTicket(j, t.id, JourneyStatus.Cancelled)) }
                if (t.status != JourneyStatus.Cancelled && ahead) Link("Travel on This") {
                    confirm("Travel on this ticket instead? The other one will be marked to cancel.") { model.saveJourney(travelOnOther(j, t.id) { java.util.UUID.randomUUID().toString() }) }
                }
                t.files?.lastOrNull { id -> j.attachments.orEmpty().any { it.id == id } }?.let { id -> Link("Open PDF") { openPdf(id) } }
                Link("Remove") { confirm("Take this ticket off the trip? This doesn’t cancel it on IRCTC.") { model.saveJourney(removeOtherTicket(j, t.id)) } }
            }
        }
    }
}

@Composable
private fun Link(label: String, onClick: () -> Unit) = Text(label, color = Rw.colors.brand, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp))
