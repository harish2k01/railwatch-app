package dev.railwatch.shared.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One item in the in-app inbox: a reminder that was sent, a PNR change, a cancellation. */
@Serializable data class InboxItem(val id: String, val at: String, val title: String, val body: String, val journeyId: String? = null, val read: Boolean = false)

/** How the inbox is stored. It lives here because only this module generates serializers. */
object InboxCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val items = ListSerializer(InboxItem.serializer())
    /** The stored items; damaged text counts as empty. */
    fun decode(text: String?): List<InboxItem> = text?.let { runCatching { json.decodeFromString(items, it) }.getOrNull() }.orEmpty()
    fun encode(list: List<InboxItem>): String = json.encodeToString(items, list)
}
