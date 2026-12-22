package dev.railwatch.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.railwatch.app.data.AppModel
import dev.railwatch.app.ui.components.Grouped
import dev.railwatch.app.ui.components.JourneyRow
import dev.railwatch.app.ui.components.MonthHeader
import dev.railwatch.app.ui.components.RoundIcon
import dev.railwatch.app.ui.components.RowDivider
import dev.railwatch.app.ui.components.RwIcons
import dev.railwatch.app.ui.components.SecondaryButton
import dev.railwatch.app.ui.components.Segmented
import dev.railwatch.app.ui.dayMonth
import dev.railwatch.app.ui.dayNum
import dev.railwatch.app.ui.journeyLine
import dev.railwatch.app.ui.longDay
import dev.railwatch.app.ui.monthLabel
import dev.railwatch.app.ui.shortDay
import dev.railwatch.app.ui.statusLabel
import dev.railwatch.app.ui.theme.Rw
import dev.railwatch.app.ui.weekdayShort
import dev.railwatch.shared.domain.CalendarDay
import dev.railwatch.shared.domain.Journey
import dev.railwatch.shared.domain.addDays
import dev.railwatch.shared.domain.bookingClock
import dev.railwatch.shared.domain.calendarDays
import dev.railwatch.shared.domain.weekStart

private enum class CalendarMode { Month, Week, Agenda }

/** Calendar: Month (tap a day), Week (every day of one week) and Agenda (only the days with something on). */
@Composable
fun CalendarView(model: AppModel, open: (Journey) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(CalendarMode.Month) }
    Column {
        Segmented(CalendarMode.entries.map { it to it.name }, mode) { mode = it }
        when (mode) {
            CalendarMode.Month -> MonthView(model, open)
            CalendarMode.Week -> WeekView(model, open)
            CalendarMode.Agenda -> AgendaView(model, open)
        }
    }
}

/** One week at a time: each day with its trips, booking windows and time off. */
@Composable
private fun WeekView(model: AppModel, open: (Journey) -> Unit) {
    val today = model.today; val p = model.planner
    var picked by rememberSaveable { mutableStateOf(today) }
    val first = weekStart(picked, p.settings.weekStartsOn); val last = addDays(first, 6)
    val days = remember(p, first) { calendarDays(p, first, last) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${dayMonth(first)} – ${dayMonth(last)}", style = MaterialTheme.typography.titleLarge, color = Rw.colors.text, modifier = Modifier.weight(1f).padding(start = 4.dp))
        RoundIcon(RwIcons.ChevronLeft, "Previous week") { picked = addDays(first, -7) }
        Spacer(Modifier.size(8.dp))
        RoundIcon(RwIcons.ChevronRight, "Next week") { picked = addDays(first, 7) }
    }
    days.forEach { d ->
        DayHeading(d.date, today)
        if (d.isEmpty) Text("Nothing planned", color = Rw.colors.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp))
        else DayItems(d, today, open)
    }
}

private const val AGENDA_DAYS = 60

/** What's ahead, day by day from today, leaving out empty days; Show More looks another 60 days on. */
@Composable
private fun AgendaView(model: AppModel, open: (Journey) -> Unit) {
    val today = model.today; val p = model.planner
    var span by rememberSaveable { mutableIntStateOf(AGENDA_DAYS) }
    val end = addDays(today, span)
    val days = remember(p, today, span) { calendarDays(p, today, end).filterNot { it.isEmpty } }
    if (days.isEmpty()) Text("Nothing up to ${longDay(end)}.", color = Rw.colors.muted, modifier = Modifier.padding(top = 20.dp, start = 4.dp))
    days.forEachIndexed { i, d ->
        val month = d.date.take(7)
        if (i == 0 || days[i - 1].date.take(7) != month) MonthHeader(monthLabel(month, today))
        DayHeading(d.date, today)
        DayItems(d, today, open)
    }
    SecondaryButton("Show More", { span += AGENDA_DAYS }, Modifier.fillMaxWidth().padding(top = 16.dp))
}

@Composable
private fun DayHeading(day: String, today: String) =
    Text(if (day == today) "Today · ${shortDay(day)}" else shortDay(day), style = MaterialTheme.typography.titleMedium, color = if (day == today) Rw.colors.brand else Rw.colors.text,
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp, start = 4.dp))

/** A day's time off, trips and booking windows as one group. */
@Composable
private fun DayItems(d: CalendarDay, today: String, open: (Journey) -> Unit) = Grouped {
    var any = false
    d.off?.let { Text("${it.name} · ${if (it.type == "leave") "Leave" else "Holiday"}", color = Rw.colors.timeoffInk, modifier = Modifier.fillMaxWidth().background(Rw.colors.timeoffBg).padding(16.dp)); any = true }
    d.travel.forEach { j -> if (any) RowDivider(); any = true; JourneyRow(dayNum(j.date), weekdayShort(j.date), "${j.from} → ${j.to}", journeyLine(j, today), toneOf(j), statusLabel(j)) { open(j) } }
    d.opens.forEach { j -> if (any) RowDivider(); any = true; JourneyRow(dayNum(j.date), weekdayShort(j.date), "Book ${j.from} → ${j.to}", "Opens ${bookingClock(j)} for ${dayMonth(j.date)}", dev.railwatch.app.ui.components.Tone.Info, "Opens") { open(j) } }
}

/**
 * A month of travel (purple), booking days (blue) and time off (shaded), the week starting on the chosen day; tapping
 * a day lists what happens on it.
 */
@Composable
private fun MonthView(model: AppModel, open: (Journey) -> Unit) {
    val today = model.today
    val p = model.planner
    var month by rememberSaveable { mutableStateOf(today.take(7)) }
    var picked by rememberSaveable { mutableStateOf(today) }
    val first = "$month-01"
    val lead = weekStart(first, p.settings.weekStartsOn)
    val days = remember(p, lead) { calendarDays(p, lead, addDays(lead, 41)).associateBy { it.date } }
    val start = p.settings.weekStartsOn
    val c = Rw.colors

    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(monthLabel(month, today), style = MaterialTheme.typography.titleLarge, color = c.text, modifier = Modifier.weight(1f).padding(start = 4.dp))
            RoundIcon(RwIcons.ChevronLeft, "Previous month") { month = shiftMonth(month, -1) }
            Spacer(Modifier.size(8.dp))
            RoundIcon(RwIcons.ChevronRight, "Next month") { month = shiftMonth(month, 1) }
        }
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i -> Text(listOf("S", "M", "T", "W", "T", "F", "S")[(start + i) % 7], color = c.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(vertical = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        var day = lead
        repeat(6) {
            if (day.take(7) > month) return@repeat
            Row(Modifier.fillMaxWidth()) {
                repeat(7) {
                    val d = day
                    val inMonth = d.take(7) == month
                    val bg = when { d == picked -> c.brand; days[d]?.off != null -> c.timeoffBg; else -> Color.Transparent }
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                        .then(if (d == today && d != picked) Modifier.border(1.5.dp, c.brand, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { picked = d; if (!inMonth) month = d.take(7) }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(d.takeLast(2).trimStart('0'), color = when { d == picked -> c.brandInk; !inMonth -> c.muted.copy(alpha = 0.5f); else -> c.text }, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(6.dp)) {
                                if (days[d]?.travel?.isNotEmpty() == true) Dot(if (d == picked) c.brandInk else c.brand)
                                if (days[d]?.opens?.isNotEmpty() == true) Dot(if (d == picked) c.brandInk else c.open)
                            }
                        }
                    }
                    day = addDays(day, 1)
                }
            }
        }
        Row(Modifier.padding(top = 8.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(c.brand, "Travel"); Legend(c.open, "Booking Opens"); Legend(c.timeoffBg, "Time Off")
        }
        Text(longDay(picked), style = MaterialTheme.typography.titleMedium, color = c.text, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp))
        val shown = remember(p, picked) { calendarDays(p, picked, picked).single() }
        if (shown.isEmpty) Text("Nothing on this day.", color = c.muted, modifier = Modifier.padding(start = 4.dp))
        else DayItems(shown, today, open)
    }
}

@Composable private fun Dot(color: Color) = Box(Modifier.size(5.dp).background(color, CircleShape))
@Composable private fun Legend(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(color, CircleShape)); Text(label, color = Rw.colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 5.dp))
}

private fun shiftMonth(m: String, by: Int): String {
    val total = m.take(4).toInt() * 12 + m.substring(5, 7).toInt() - 1 + by
    return "%04d-%02d".format(total / 12, total % 12 + 1)
}

/** The Calendar, opened from You. */
@Composable
fun CalendarScreen(model: AppModel, open: (Journey) -> Unit, contentPadding: androidx.compose.foundation.layout.PaddingValues, header: @Composable () -> Unit = { dev.railwatch.app.ui.components.LargeTitle("Calendar") }) {
    androidx.compose.foundation.lazy.LazyColumn(contentPadding = contentPadding) { item { header() }; item { CalendarView(model, open) } }
}
