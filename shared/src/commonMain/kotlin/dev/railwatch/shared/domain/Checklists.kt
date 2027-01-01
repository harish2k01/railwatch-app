package dev.railwatch.shared.domain

import kotlin.time.Instant

const val TICKET_ITEM = "Ticket saved offline"

/** The list everyone starts with. */
val defaultChecklists = listOf(Checklist("every", "Every Trip", listOf(TICKET_ITEM, "ID proof", "Phone charger")))

fun checklistsOf(p: Planner): List<Checklist> = p.checklists ?: defaultChecklists

/** Arrives on a later day than it leaves (or arrives at an earlier clock time). */
fun isOvernight(j: Journey): Boolean =
    (j.arrivalDate != null && j.arrivalDate > j.date) || (j.arrival != null && j.departure.isNotEmpty() && j.arrival < j.departure)

private fun norm(s: String) = s.uppercase().replace(" ", "")

/** How a route is written in a list: "AAA>BBB", one direction. */
fun routeKey(from: String, to: String): String = "${from.trim()}>${to.trim()}"

fun ruleMatches(rule: ChecklistRule, j: Journey): Boolean = when (rule.kind) {
    "manual" -> false
    "routine" -> j.ruleId != null && j.ruleId in rule.values
    "route" -> norm(routeKey(j.from, j.to)) in rule.values.map(::norm)
    "class" -> norm(j.travelClass) in rule.values.map(::norm)
    "train" -> j.trainNumber?.trim()?.let { t -> rule.values.any { it.trim() == t } } == true
    "to" -> norm(j.to) in rule.values.map(::norm)
    "overnight" -> isOvernight(j)
    "tatkal" -> j.bookingType == "tatkal"
    else -> true
}

/** "Always", "When added", "Friday Home", "AAA → BBB", "SL, 2S", "Train 12345", "To BBB", "Overnight", "Tatkal". */
fun ruleLabel(rule: ChecklistRule, routines: List<Rule> = emptyList()): String = when (rule.kind) {
    "manual" -> "When added"
    "routine" -> rule.values.mapNotNull { id -> routines.firstOrNull { it.id == id }?.name }.joinToString(", ").ifEmpty { "Routine" }
    "route" -> rule.values.joinToString(", ") { it.replace(">", " → ") }.ifEmpty { "Route" }
    "class" -> rule.values.joinToString(", ").ifEmpty { "Class" }
    "train" -> "Train ${rule.values.joinToString(", ")}"
    "to" -> "To ${rule.values.joinToString(", ")}"
    "overnight" -> "Overnight"
    "tatkal" -> "Tatkal"
    else -> "Always"
}

data class CheckItem(val text: String, val done: Boolean, val skipped: Boolean)
/** A list on the trip; [id] is null for the trip's own items. */
data class CheckGroup(val name: String, val items: List<CheckItem>, val id: String? = null)

/** The lists on a trip: the ones that match it and the ones added by hand, less the ones left out. */
fun listsOn(p: Planner, j: Journey): List<Checklist> =
    checklistsOf(p).filter { (ruleMatches(it.rule, j) || it.id in j.checkLists.orEmpty()) && it.id !in j.checkListsSkipped.orEmpty() }

/** Lists that can still be added to a trip. */
fun listsToAdd(p: Planner, j: Journey): List<Checklist> = listsOn(p, j).map { it.id }.toSet().let { on -> checklistsOf(p).filter { it.id !in on } }

private fun without(list: List<String>?, id: String) = list?.filter { it != id }?.ifEmpty { null }
/** Adds a list to this trip only. */
fun addList(j: Journey, l: Checklist): Journey = j.copy(checkListsSkipped = without(j.checkListsSkipped, l.id),
    checkLists = if (ruleMatches(l.rule, j)) j.checkLists else without(j.checkLists, l.id).orEmpty() + l.id)
/** Leaves a list out of this trip only. */
fun leaveOutList(j: Journey, l: Checklist): Journey = j.copy(checkLists = without(j.checkLists, l.id),
    checkListsSkipped = if (ruleMatches(l.rule, j)) without(j.checkListsSkipped, l.id).orEmpty() + l.id else j.checkListsSkipped)

/**
 * The trip's checklist, grouped by the lists that matched (in list order) and then "This Trip" for one-off items.
 * An item that appears in several lists shows once, under the first. "Ticket saved offline" ticks itself.
 */
fun tripChecklist(p: Planner, j: Journey): List<CheckGroup> {
    if (j.checkOff == true) return emptyList()
    val seen = mutableSetOf<String>()
    val checked = j.checked.orEmpty().map(String::lowercase).toSet()
    val skipped = j.checkSkipped.orEmpty().map(String::lowercase).toSet()
    fun item(t: String) = CheckItem(t, t.lowercase() in checked || (t == TICKET_ITEM && hasTicket(j)), t.lowercase() in skipped)
    val groups = listsOn(p, j).map { list ->
        CheckGroup(list.name, list.items.filter { it.isNotBlank() && seen.add(it.trim().lowercase()) }.map { item(it.trim()) }, list.id)
    }.filter { it.items.isNotEmpty() }
    val extra = j.checkExtra.orEmpty().filter { seen.add(it.trim().lowercase()) }.map { item(it.trim()) }
    return groups + listOfNotNull(CheckGroup("This Trip", extra).takeIf { extra.isNotEmpty() })
}

/** Items still to do: not ticked and not marked as not needed. */
fun checklistLeft(p: Planner, j: Journey): List<String> = tripChecklist(p, j).flatMap { it.items }.filter { !it.done && !it.skipped }.map { it.text }

private fun toggle(list: List<String>?, item: String, on: Boolean): List<String> {
    val rest = list.orEmpty().filterNot { it.equals(item, ignoreCase = true) }
    return if (on) rest + item else rest
}

fun setChecked(j: Journey, item: String, on: Boolean) = j.copy(checked = toggle(j.checked, item, on), checkSkipped = if (on) toggle(j.checkSkipped, item, false) else j.checkSkipped)
fun setSkipped(j: Journey, item: String, on: Boolean) = j.copy(checkSkipped = toggle(j.checkSkipped, item, on), checked = if (on) toggle(j.checked, item, false) else j.checked)
fun addTripItem(j: Journey, item: String) = if (item.isBlank()) j else j.copy(checkExtra = toggle(j.checkExtra, item.trim(), true))
fun removeTripItem(j: Journey, item: String) = j.copy(checkExtra = toggle(j.checkExtra, item, false), checked = toggle(j.checked, item, false), checkSkipped = toggle(j.checkSkipped, item, false))

/** Whether a trip can have a checklist: planned or booked, and not over. */
fun hasChecklist(j: Journey, today: String): Boolean = j.status in setOf(JourneyStatus.Booked, JourneyStatus.NeedsBooking) && j.date >= today

/** The checklist opens by itself from two days before departure until the train leaves. */
fun showsChecklist(j: Journey, today: String): Boolean =
    j.status in setOf(JourneyStatus.Booked, JourneyStatus.NeedsBooking) && daysBetween(today, j.date) in 0..2

/** 20:00 the evening before a booked trip. */
fun checklistNudgeTime(j: Journey): Instant? =
    if (j.status == JourneyStatus.Booked) Instant.parse("${addDays(j.date, -1)}T20:00:00+05:30") else null
