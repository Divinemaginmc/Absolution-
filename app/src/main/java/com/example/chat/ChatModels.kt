package com.example.chat

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ChatProtocol {
    const val ROOT = "app_chat_v1"
    const val PRIMARY_BROKER = "wss://broker.emqx.io:8084/mqtt"
    const val FALLBACK_BROKER = "wss://test.mosquitto.org:8081"
    val BROKERS = listOf(PRIMARY_BROKER, FALLBACK_BROKER)

    /** Lowercase, topic-safe id (no MQTT wildcards or separators). */
    fun normalizeId(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^a-z0-9_.-]"), "")
            .take(40)

    /** Deterministic DM key: both ids sorted alphabetically and joined, e.g. "alice_bob". */
    fun dmKey(a: String, b: String): String = listOf(normalizeId(a), normalizeId(b)).sorted().joinToString("_")

    fun dmTopic(a: String, b: String): String = "$ROOT/dm/${dmKey(a, b)}"
    fun roomTopic(roomId: String): String = "$ROOT/room/${normalizeId(roomId)}"
    fun inboxTopic(userId: String): String = "$ROOT/inbox/${normalizeId(userId)}"
    fun presenceTopic(userId: String): String = "$ROOT/presence/${normalizeId(userId)}"
    fun typingTopic(conversationTopic: String): String = "$conversationTopic/typing"

    fun dmConversationId(peerId: String): String = "dm:${normalizeId(peerId)}"
    fun roomConversationId(roomId: String): String = "room:${normalizeId(roomId)}"

    private val isoFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    private val isoFormatNoMillis = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun toIso(millis: Long): String = isoFormat.get()!!.format(Date(millis))

    fun parseIso(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching { isoFormat.get()!!.parse(value)?.time }.getOrNull()
            ?: runCatching { isoFormatNoMillis.get()!!.parse(value)?.time }.getOrNull()
    }
}

enum class ChatKind { DM, ROOM }

enum class MessageStatus(val wire: String) {
    SENDING("sending"), SENT("sent"), DELIVERED("delivered");

    companion object {
        fun fromWire(value: String?): MessageStatus = entries.firstOrNull { it.wire == value } ?: SENT
    }
}

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestampMillis: Long,
    val status: MessageStatus,
    val outgoing: Boolean
) {
    val timestampIso: String get() = ChatProtocol.toIso(timestampMillis)
}

data class Conversation(
    val id: String,
    val kind: ChatKind,
    /** Peer user id for DMs, room id for rooms. */
    val targetId: String,
    val title: String,
    val lastText: String,
    val lastSenderName: String,
    val lastTimestampMillis: Long,
    val lastOutgoing: Boolean,
    val lastStatus: MessageStatus?,
    val unread: Int
)

/** The JSON message payload exchanged over MQTT. */
data class WireMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestamp: String,
    val status: String,
    /** "msg" for chat messages, "receipt" for delivery receipts. */
    val type: String = "msg",
    val kind: String = "dm",
    val recipientId: String? = null,
    val roomId: String? = null,
    val receiptIds: List<String> = emptyList()
) {
    fun toJson(): String = JSONObject().apply {
        put("id", id)
        put("senderId", senderId)
        put("senderName", senderName)
        put("text", text)
        put("timestamp", timestamp)
        put("status", status)
        put("type", type)
        put("kind", kind)
        recipientId?.let { put("recipientId", it) }
        roomId?.let { put("roomId", it) }
        if (receiptIds.isNotEmpty()) put("receiptIds", JSONArray(receiptIds))
    }.toString()

    companion object {
        fun parse(raw: String): WireMessage? = runCatching {
            val o = JSONObject(raw)
            val id = o.optString("id")
            val senderId = ChatProtocol.normalizeId(o.optString("senderId"))
            if (id.isBlank() || senderId.isBlank()) return null
            val ids = o.optJSONArray("receiptIds")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                ?: emptyList()
            WireMessage(
                id = id.take(64),
                senderId = senderId,
                senderName = o.optString("senderName").ifBlank { senderId }.take(40),
                text = o.optString("text").take(4000),
                timestamp = o.optString("timestamp"),
                status = o.optString("status", "sent"),
                type = o.optString("type", "msg"),
                kind = o.optString("kind", "dm"),
                recipientId = o.optString("recipientId").takeIf { it.isNotBlank() }?.let(ChatProtocol::normalizeId),
                roomId = o.optString("roomId").takeIf { it.isNotBlank() }?.let(ChatProtocol::normalizeId),
                receiptIds = ids.filter { it.isNotBlank() }
            )
        }.getOrNull()
    }
}

data class TypingSignal(val senderId: String, val senderName: String, val typing: Boolean) {
    fun toJson(): String = JSONObject().apply {
        put("senderId", senderId)
        put("senderName", senderName)
        put("typing", typing)
        put("timestamp", ChatProtocol.toIso(System.currentTimeMillis()))
    }.toString()

    companion object {
        fun parse(raw: String): TypingSignal? = runCatching {
            val o = JSONObject(raw)
            val id = ChatProtocol.normalizeId(o.optString("senderId"))
            if (id.isBlank()) null else TypingSignal(id, o.optString("senderName").ifBlank { id }, o.optBoolean("typing"))
        }.getOrNull()
    }
}

data class PeerPresence(val online: Boolean, val lastSeenMillis: Long?)
