package dev.railwatch.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.railwatch.app.data.AppModel
import dev.railwatch.app.ui.components.SecondaryButton
import dev.railwatch.app.ui.shortDay
import dev.railwatch.app.ui.theme.Rw
import dev.railwatch.shared.IST
import dev.railwatch.shared.domain.Journey
import dev.railwatch.shared.domain.JourneyStatus
import dev.railwatch.shared.domain.SNOOZE_MINUTES
import dev.railwatch.shared.domain.bookingClock
import dev.railwatch.shared.domain.bookingDay
import dev.railwatch.shared.domain.bookingInstant
import dev.railwatch.shared.domain.canSnooze
import dev.railwatch.shared.domain.snooze
import dev.railwatch.shared.domain.snoozeEnd
import kotlinx.coroutines.delay
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Holds a trip's booking or cancellation reminders for a while, then reminds once; Resume ends the snooze early. */
@Composable
fun SnoozeCard(j: Journey, model: AppModel) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    val until = snoozeEnd(j, now)
    // Back to the choices when the snooze runs out with the sheet open.
    LaunchedEffect(j.snoozedUntil) { now = Clock.System.now(); snoozeEnd(j, now)?.let { delay(it - now); now = Clock.System.now() } }
    if (until == null && !canSnooze(model.planner, j, model.today, now)) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Rw.colors.surface2).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (until != null) {
            val t = until.toLocalDateTime(IST); val day = t.date.toString()
            Text("Reminders Snoozed", style = MaterialTheme.typography.titleMedium, color = Rw.colors.text)
            Text("Quiet until ${if (day == model.today) "" else shortDay(day) + " at "}${"%02d:%02d".format(t.hour, t.minute)}, then RailWatch reminds you again.", style = MaterialTheme.typography.bodyMedium, color = Rw.colors.muted)
            if (j.status == JourneyStatus.NeedsBooking && bookingInstant(j) > now && bookingInstant(j) <= until)
                Text("Booking opens before then, on ${shortDay(bookingDay(j))} at ${bookingClock(j)}.", style = MaterialTheme.typography.bodyMedium, color = Rw.colors.attentionInk)
            Choice("Resume Now", Modifier.fillMaxWidth()) { model.saveJourney(snooze(j, null, Clock.System.now())) }
        } else {
            Text("Snooze Reminders", style = MaterialTheme.typography.titleMedium, color = Rw.colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SNOOZE_MINUTES.forEach { m ->
                    Choice(when (m) { 60 -> "1 Hour"; 1440 -> "1 Day"; else -> "$m Min" }, Modifier.weight(1f)) { model.saveJourney(snooze(j, m, Clock.System.now())) }
                }
            }
        }
    }
}

/** A button that stands out on the card's own surface colour. */
@Composable
private fun Choice(label: String, modifier: Modifier, onClick: () -> Unit) = SecondaryButton(label, onClick, modifier, Rw.colors.surface)
