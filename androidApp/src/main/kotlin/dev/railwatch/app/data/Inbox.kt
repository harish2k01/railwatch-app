package dev.railwatch.app.data

import android.content.Context
import dev.railwatch.shared.data.InboxCodec
import dev.railwatch.shared.data.InboxItem

/** The inbox behind the bell on Today: the last 100 items, kept on the phone. */
object Inbox {
    private fun prefs(c: Context) = c.getSharedPreferences("inbox", Context.MODE_PRIVATE)

    fun items(c: Context): List<InboxItem> = InboxCodec.decode(prefs(c).getString("items", null))

    fun add(c: Context, title: String, body: String, journeyId: String? = null) {
        val item = InboxItem(java.util.UUID.randomUUID().toString(), kotlin.time.Clock.System.now().toString(), title, body, journeyId)
        save(c, (listOf(item) + items(c)).take(100))
    }

    fun markAllRead(c: Context) = save(c, items(c).map { it.copy(read = true) })
    fun clear(c: Context) = save(c, emptyList())
    private fun save(c: Context, list: List<InboxItem>) = prefs(c).edit().putString("items", InboxCodec.encode(list)).apply()
}
