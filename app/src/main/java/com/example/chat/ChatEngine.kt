package com.example.chat

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Real-time user-to-user chat over MQTT-over-WSS (no API keys, no sign-up).
 *
 * Topics (QoS 1 for messages):
 *  - DM:        app_chat_v1/dm/<idA>_<idB>   (ids sorted alphabetically)
 *  - Room:      app_chat_v1/room/<roomId>
 *  - Inbox:     app_chat_v1/inbox/<myId>      (first-contact copies of DMs + delivery receipts)
 *  - Typing:    <conversation topic>/typing    (QoS 0, subscribed only while a thread is open)
 *  - Presence:  app_chat_v1/presence/<id>      (retained; last-will flips it to offline)
 */
class ChatEngine private constructor(
    context: Context,
    private val store: ChatStore,
    private val transportFactory: MqttTransportFactory
) {
    data class IncomingEvent(val conversationId: String, val title: String, val senderName: String, val text: String)

    private val appContext = context.applicationContext
    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chat-engine").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _connectionState = MutableStateFlow(MqttConnectionState.OFFLINE)
    val connectionState: StateFlow<MqttConnectionState> = _connectionState.asStateFlow()

    private val _brokerUrl = MutableStateFlow<String?>(null)
    val brokerUrl: StateFlow<String?> = _brokerUrl.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _totalUnread = MutableStateFlow(0)
    val totalUnread: StateFlow<Int> = _totalUnread.asStateFlow()

    /** conversationId → display name of whoever is typing there. */
    private val _typing = MutableStateFlow<Map<String, String>>(emptyMap())
    val typing: StateFlow<Map<String, String>> = _typing.asStateFlow()

    private val _presence = MutableStateFlow<Map<String, PeerPresence>>(emptyMap())
    val presence: StateFlow<Map<String, PeerPresence>> = _presence.asStateFlow()

    private val _incoming = MutableSharedFlow<IncomingEvent>(extraBufferCapacity = 16)
    val incoming: SharedFlow<IncomingEvent> = _incoming.asSharedFlow()

    private val revision = MutableStateFlow(0L)

    private var myId: String = ""
    private var myName: String = ""
    private var session: MqttSession? = null
    private var sessionUserId: String = ""
    private var foreground = false
    private var stopJob: Job? = null
    private var activeThread: String? = null
    private val threadTopics = mutableMapOf<String, List<String>>()
    private val pendingAcks = mutableMapOf<Int, String>() // packetId → message id
    private val lastTypingSentAt = mutableMapOf<String, Long>()
    private val typingExpiry = mutableMapOf<String, Job>()

    val currentUserId: String get() = myId

    init {
        scope.launch { refresh() }
    }

    // ================================================================== public API

    /** Sets (or changes) the local identity. Reconnects if the id changed. */
    fun configure(userId: String, displayName: String) = scope.launch {
        val id = ChatProtocol.normalizeId(userId)
        if (id.isBlank()) return@launch
        val name = displayName.trim().ifBlank { id }.take(40)
        val idChanged = id != myId
        myId = id
        myName = name
        if (idChanged) {
            teardownSession()
            if (foreground) buildAndStartSession()
        }
    }

    /** Connects while the app is visible; disconnects 30 s after it goes to the background. */
    fun setForeground(visible: Boolean) = scope.launch {
        foreground = visible
        stopJob?.cancel()
        if (visible) {
            if (session == null && myId.isNotBlank()) buildAndStartSession() else session?.forceReconnect()
        } else {
            stopJob = scope.launch {
                delay(30_000L)
                if (!foreground) teardownSession()
            }
        }
    }

    fun retryNow() = scope.launch {
        if (session == null && myId.isNotBlank()) buildAndStartSession() else session?.forceReconnect()
    }

    /** Creates (or reuses) a DM and returns its conversation id. */
    fun startDm(peerRaw: String, displayName: String? = null): String {
        val peer = ChatProtocol.normalizeId(peerRaw)
        val conversationId = ChatProtocol.dmConversationId(peer)
        scope.launch {
            if (peer.isBlank()) return@launch
            val title = displayName?.takeIf { it.isNotBlank() } ?: store.contactName(peer) ?: peer
            store.ensureConversation(conversationId, ChatKind.DM, peer, title)
            subscribeConversation(conversationId)
            refresh()
        }
        return conversationId
    }

    fun joinRoom(roomRaw: String): String {
        val room = ChatProtocol.normalizeId(roomRaw)
        val conversationId = ChatProtocol.roomConversationId(room)
        scope.launch {
            if (room.isBlank()) return@launch
            store.ensureConversation(conversationId, ChatKind.ROOM, room, "#$room")
            subscribeConversation(conversationId)
            refresh()
        }
        return conversationId
    }

    fun deleteConversation(conversationId: String) = scope.launch {
        topicFor(conversationId)?.let { session?.unsubscribe(listOf(it)) }
        store.deleteConversation(conversationId)
        refresh()
    }

    fun messages(conversationId: String): Flow<List<ChatMessage>> =
        revision.map { store.messages(conversationId) }.distinctUntilChanged().flowOn(dispatcher)

    fun send(conversationId: String, rawText: String) = scope.launch {
        val text = rawText.trim().take(4000)
        if (text.isEmpty() || myId.isBlank()) return@launch
        val conversation = store.conversation(conversationId) ?: return@launch
        val message = ChatMessage(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            senderId = myId,
            senderName = myName,
            text = text,
            timestampMillis = System.currentTimeMillis(),
            status = MessageStatus.SENDING,
            outgoing = true
        )
        store.insertMessage(message)
        store.touchConversation(conversationId, message.timestampMillis)
        refresh()
        sendTypingNow(conversation, typing = false)
        publishMessage(message, conversation)
    }

    /** Mount: subscribes the thread's typing (and peer presence) topics and marks it read. */
    fun openThread(conversationId: String) = scope.launch {
        activeThread = conversationId
        store.markRead(conversationId)
        refresh()
        val conversation = store.conversation(conversationId) ?: return@launch
        val topics = buildList {
            topicFor(conversationId)?.let { add(ChatProtocol.typingTopic(it)) }
            if (conversation.kind == ChatKind.DM) add(ChatProtocol.presenceTopic(conversation.targetId))
        }
        threadTopics[conversationId] = topics
        session?.subscribe(topics.associateWith { 0 })
    }

    /** Unmount: unsubscribes everything [openThread] subscribed. */
    fun closeThread(conversationId: String) = scope.launch {
        if (activeThread == conversationId) activeThread = null
        store.conversation(conversationId)?.let { sendTypingNow(it, typing = false) }
        threadTopics.remove(conversationId)?.let { topics -> session?.unsubscribe(topics) }
        typingExpiry.remove(conversationId)?.cancel()
        _typing.value = _typing.value - conversationId
    }

    fun markRead(conversationId: String) = scope.launch {
        store.markRead(conversationId)
        refresh()
    }

    /** Called on every keystroke; throttled to one "typing" signal per 2.5 s. */
    fun notifyTyping(conversationId: String, isTyping: Boolean) = scope.launch {
        val conversation = store.conversation(conversationId) ?: return@launch
        val now = System.currentTimeMillis()
        val last = lastTypingSentAt[conversationId] ?: 0L
        if (isTyping) {
            if (now - last > 2_500L) {
                lastTypingSentAt[conversationId] = now
                publishTyping(conversation, true)
            }
        } else if (last > 0L) {
            sendTypingNow(conversation, typing = false)
        }
    }

    // ================================================================== session

    private fun buildAndStartSession() {
        if (myId.isBlank()) return
        val will = MqttCodec.Will(
            topic = ChatProtocol.presenceTopic(myId),
            payload = presencePayload(online = false),
            qos = 1,
            retain = true
        )
        val newSession = MqttSession(
            brokerUrls = ChatProtocol.BROKERS,
            clientId = clientIdFor(myId),
            transportFactory = transportFactory,
            listener = sessionListener,
            cleanSession = false,
            keepAliveSeconds = 30,
            will = will
        )
        session = newSession
        sessionUserId = myId
        newSession.subscribe(baseSubscriptions())
        newSession.start()
    }

    private fun teardownSession() {
        val old = session ?: return
        session = null
        pendingAcks.clear()
        old.stop(finalPublish = Triple(ChatProtocol.presenceTopic(sessionUserId), presencePayload(online = false), true))
        old.shutdown()
        _connectionState.value = MqttConnectionState.OFFLINE
        _brokerUrl.value = null
    }

    private val sessionListener = object : MqttSessionListener {
        override fun onStateChanged(state: MqttConnectionState, brokerUrl: String?) {
            scope.launch {
                _connectionState.value = state
                _brokerUrl.value = brokerUrl
                if (state != MqttConnectionState.CONNECTED) pendingAcks.clear()
            }
        }

        override fun onConnected(sessionPresent: Boolean) {
            scope.launch {
                val s = session ?: return@launch
                // Thread-scoped topics are re-subscribed by the session; presence + outbox here.
                s.publish(ChatProtocol.presenceTopic(myId), presencePayload(online = true), qos = 1, retain = true)
                flushOutbox()
            }
        }

        override fun onMessage(topic: String, payload: ByteArray, retained: Boolean) {
            scope.launch { handleIncoming(topic, String(payload, Charsets.UTF_8), retained) }
        }

        override fun onPublishAcked(packetId: Int) {
            scope.launch {
                val messageId = pendingAcks.remove(packetId) ?: return@launch
                if (store.advanceStatus(messageId, MessageStatus.SENT)) refresh()
            }
        }
    }

    private fun baseSubscriptions(): Map<String, Int> {
        val topics = LinkedHashMap<String, Int>()
        topics[ChatProtocol.inboxTopic(myId)] = 1
        store.conversations().forEach { c -> topicFor(c.id)?.let { topics[it] = 1 } }
        activeThread?.let { id -> threadTopics[id]?.forEach { topics[it] = 0 } }
        return topics
    }

    private fun subscribeConversation(conversationId: String) {
        topicFor(conversationId)?.let { session?.subscribe(mapOf(it to 1)) }
    }

    private fun flushOutbox() {
        val pending = store.outbox()
        if (pending.isEmpty()) return
        val conversationsById = store.conversations().associateBy { it.id }
        pending.forEach { message ->
            conversationsById[message.conversationId]?.let { publishMessage(message, it) }
        }
    }

    private fun publishMessage(message: ChatMessage, conversation: Conversation) {
        val s = session ?: return // stays in the outbox until we reconnect
        val topic = topicFor(conversation.id) ?: return
        val wire = WireMessage(
            id = message.id,
            senderId = myId,
            senderName = myName,
            text = message.text,
            timestamp = message.timestampIso,
            status = MessageStatus.SENT.wire,
            kind = if (conversation.kind == ChatKind.DM) "dm" else "room",
            recipientId = conversation.targetId.takeIf { conversation.kind == ChatKind.DM },
            roomId = conversation.targetId.takeIf { conversation.kind == ChatKind.ROOM }
        )
        val bytes = wire.toJson().toByteArray(Charsets.UTF_8)
        s.publish(topic, bytes, qos = 1) { packetId ->
            if (packetId > 0) scope.launch { pendingAcks[packetId] = message.id }
        }
        if (conversation.kind == ChatKind.DM) {
            // First-contact copy: the peer might not be subscribed to our DM topic yet.
            s.publish(ChatProtocol.inboxTopic(conversation.targetId), bytes, qos = 1)
        }
    }

    // ================================================================== incoming

    private fun handleIncoming(topic: String, raw: String, retained: Boolean) {
        when {
            topic.endsWith("/typing") -> handleTyping(topic.removeSuffix("/typing"), raw)
            topic.startsWith("${ChatProtocol.ROOT}/presence/") -> handlePresence(topic.substringAfterLast('/'), raw)
            else -> {
                if (retained && raw.isBlank()) return
                val wire = WireMessage.parse(raw) ?: return
                if (wire.type == "receipt") {
                    handleReceipt(wire)
                } else {
                    handleChatMessage(topic, wire)
                }
            }
        }
    }

    private fun handleChatMessage(topic: String, wire: WireMessage) {
        val roomPrefix = "${ChatProtocol.ROOT}/room/"
        val fromMe = wire.senderId == myId
        val conversationId: String
        val kind: ChatKind
        val target: String
        if (topic.startsWith(roomPrefix)) {
            target = topic.removePrefix(roomPrefix)
            conversationId = ChatProtocol.roomConversationId(target)
            kind = ChatKind.ROOM
        } else {
            // DM via the dm topic or the inbox copy
            val peer = if (fromMe) wire.recipientId ?: return else wire.senderId
            if (!fromMe && wire.recipientId != null && wire.recipientId != myId) return
            target = peer
            conversationId = ChatProtocol.dmConversationId(peer)
            kind = ChatKind.DM
        }
        if (store.hasMessage(wire.id)) return // dedup

        val isNewConversation = store.conversation(conversationId) == null
        if (!fromMe) store.upsertContact(wire.senderId, wire.senderName, System.currentTimeMillis())
        store.ensureConversation(
            id = conversationId,
            kind = kind,
            targetId = target,
            title = if (kind == ChatKind.ROOM) "#$target" else if (fromMe) target else wire.senderName
        )
        if (kind == ChatKind.DM && !fromMe) store.updateConversationTitle(conversationId, wire.senderName)
        if (isNewConversation) subscribeConversation(conversationId)

        val now = System.currentTimeMillis()
        val ts = ChatProtocol.parseIso(wire.timestamp)?.coerceAtMost(now + 60_000L) ?: now
        val inserted = store.insertMessage(
            ChatMessage(
                id = wire.id,
                conversationId = conversationId,
                senderId = wire.senderId,
                senderName = wire.senderName,
                text = wire.text,
                timestampMillis = ts,
                status = if (fromMe) MessageStatus.SENT else MessageStatus.DELIVERED,
                outgoing = fromMe
            )
        )
        if (!inserted) return
        store.touchConversation(conversationId, ts)

        if (!fromMe) {
            if (activeThread != conversationId) store.incrementUnread(conversationId)
            typingExpiry.remove(conversationId)?.cancel()
            _typing.value = _typing.value - conversationId
            if (kind == ChatKind.DM) sendReceipt(wire.senderId, listOf(wire.id))
            val title = store.conversation(conversationId)?.title ?: wire.senderName
            if (activeThread != conversationId) {
                _incoming.tryEmit(IncomingEvent(conversationId, title, wire.senderName, wire.text))
            }
        }
        refresh()
    }

    private fun handleReceipt(wire: WireMessage) {
        var changed = false
        wire.receiptIds.forEach { id ->
            if (store.advanceStatus(id, MessageStatus.DELIVERED)) changed = true
        }
        if (changed) refresh()
    }

    private fun sendReceipt(toUser: String, ids: List<String>) {
        val s = session ?: return
        val receipt = WireMessage(
            id = UUID.randomUUID().toString(),
            senderId = myId,
            senderName = myName,
            text = "",
            timestamp = ChatProtocol.toIso(System.currentTimeMillis()),
            status = MessageStatus.DELIVERED.wire,
            type = "receipt",
            recipientId = toUser,
            receiptIds = ids
        )
        s.publish(ChatProtocol.inboxTopic(toUser), receipt.toJson().toByteArray(Charsets.UTF_8), qos = 1)
    }

    private fun handleTyping(conversationTopic: String, raw: String) {
        val signal = TypingSignal.parse(raw) ?: return
        if (signal.senderId == myId) return
        val conversationId = when {
            conversationTopic.startsWith("${ChatProtocol.ROOT}/room/") ->
                ChatProtocol.roomConversationId(conversationTopic.substringAfterLast('/'))
            else -> ChatProtocol.dmConversationId(signal.senderId)
        }
        typingExpiry.remove(conversationId)?.cancel()
        if (signal.typing) {
            _typing.value = _typing.value + (conversationId to signal.senderName)
            typingExpiry[conversationId] = scope.launch {
                delay(6_000L)
                _typing.value = _typing.value - conversationId
            }
        } else {
            _typing.value = _typing.value - conversationId
        }
    }

    private fun handlePresence(userId: String, raw: String) {
        val presence = runCatching {
            val o = JSONObject(raw)
            PeerPresence(online = o.optBoolean("online"), lastSeenMillis = ChatProtocol.parseIso(o.optString("lastSeen")))
        }.getOrNull() ?: return
        _presence.value = _presence.value + (ChatProtocol.normalizeId(userId) to presence)
    }

    // ================================================================== helpers

    private fun sendTypingNow(conversation: Conversation, typing: Boolean) {
        if (!typing) {
            if ((lastTypingSentAt[conversation.id] ?: 0L) == 0L) return
            lastTypingSentAt[conversation.id] = 0L
        }
        publishTyping(conversation, typing)
    }

    private fun publishTyping(conversation: Conversation, typing: Boolean) {
        val s = session ?: return
        val topic = topicFor(conversation.id) ?: return
        s.publish(
            ChatProtocol.typingTopic(topic),
            TypingSignal(myId, myName, typing).toJson().toByteArray(Charsets.UTF_8),
            qos = 0
        )
    }

    private fun topicFor(conversationId: String): String? = when {
        conversationId.startsWith("dm:") -> {
            val peer = conversationId.removePrefix("dm:")
            if (myId.isBlank() || peer.isBlank()) null else ChatProtocol.dmTopic(myId, peer)
        }
        conversationId.startsWith("room:") -> ChatProtocol.roomTopic(conversationId.removePrefix("room:"))
        else -> null
    }

    private fun presencePayload(online: Boolean): ByteArray = JSONObject().apply {
        put("online", online)
        put("name", myName)
        put("lastSeen", ChatProtocol.toIso(System.currentTimeMillis()))
    }.toString().toByteArray(Charsets.UTF_8)

    /** Stable per install + identity so the broker can keep our persistent (clean=false) session. */
    private fun clientIdFor(userId: String): String {
        val prefs = appContext.getSharedPreferences("absolution_chat", Context.MODE_PRIVATE)
        val suffix = prefs.getString("client_suffix", null) ?: UUID.randomUUID().toString()
            .replace("-", "").take(6).also { prefs.edit().putString("client_suffix", it).apply() }
        return "achat_${userId.take(20)}_$suffix"
    }

    private fun refresh() {
        _conversations.value = store.conversations()
        _totalUnread.value = store.totalUnread()
        revision.value = revision.value + 1
    }

    /** Stops the connection for good (tests / process teardown). */
    internal fun shutdown() = scope.launch { foreground = false; teardownSession() }

    companion object {
        @Volatile
        private var instance: ChatEngine? = null

        /** Non-singleton instance with injected storage + transport (unit tests). */
        internal fun createForTest(context: Context, store: ChatStore, transportFactory: MqttTransportFactory) =
            ChatEngine(context, store, transportFactory)

        fun get(context: Context): ChatEngine = instance ?: synchronized(this) {
            instance ?: ChatEngine(
                context = context,
                store = ChatStore(context),
                transportFactory = OkHttpWebSocketTransportFactory()
            ).also { instance = it }
        }
    }
}
