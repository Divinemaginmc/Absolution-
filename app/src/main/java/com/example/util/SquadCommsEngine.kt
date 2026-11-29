package com.example.util

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.OnlineHuman
import com.example.model.SquadConnectionStatus
import com.example.model.SquadInvite
import com.example.model.SquadMessage
import com.example.model.SquadPinPayload
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Strictly real human-to-human MQTT WebSocket client backed by mqtt@5.10.1
 * over WSS (`wss://broker.emqx.io:8084/mqtt` with automatic failover to
 * `wss://broker.hivemq.com:8884/mqtt`). Zero bots, zero fake auto-replies.
 */
object SquadJsonCodec {

    fun messageToJson(msg: SquadMessage): JSONObject {
        val obj = JSONObject()
        obj.put("id", msg.id)
        obj.put("roomCode", msg.roomCode)
        obj.put("senderHandle", msg.senderHandle)
        obj.put("senderName", msg.senderHandle)
        obj.put("senderId", msg.senderId)
        if (!msg.senderAvatar.isNullOrBlank()) obj.put("senderAvatar", msg.senderAvatar)
        obj.put("text", msg.text)
        obj.put("timestampMillis", msg.timestampMillis)
        obj.put("ts", msg.timestampMillis)
        obj.put("delivered", msg.delivered)

        msg.sharedPin?.let { pin ->
            val pinObj = JSONObject()
            pinObj.put("title", pin.title)
            pinObj.put("content", pin.content)
            pinObj.put("category", pin.category)
            if (!pin.youtubeUrl.isNullOrBlank()) pinObj.put("youtubeUrl", pin.youtubeUrl)
            if (!pin.photoUri.isNullOrBlank()) pinObj.put("photoUri", pin.photoUri)
            if (!pin.elementMood.isNullOrBlank()) pinObj.put("elementMood", pin.elementMood)
            obj.put("sharedPin", pinObj)
        }

        val reactObj = JSONObject()
        msg.reactions.forEach { (key, handles) ->
            val arr = JSONArray()
            handles.distinct().forEach { arr.put(it) }
            reactObj.put(key, arr)
        }
        obj.put("reactions", reactObj)
        return obj
    }

    fun messageFromJson(raw: String, fallbackRoomCode: String = ""): SquadMessage? {
        return runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val roomCode = obj.optString("roomCode").ifBlank { fallbackRoomCode }
                .trim().uppercase().takeIf { it.isNotBlank() } ?: return null
            val senderHandle = obj.optString("senderName")
                .ifBlank { obj.optString("senderHandle") }
                .ifBlank { "Shadow_01" }
            val senderId = obj.optString("senderId").ifBlank { senderHandle }
            val senderAvatar = obj.optString("senderAvatar").takeIf { it.isNotBlank() && it != "null" }
            val text = obj.optString("text", "")
            val timestamp = when {
                obj.has("ts") && obj.optLong("ts") > 0L -> obj.optLong("ts")
                obj.has("timestampMillis") && obj.optLong("timestampMillis") > 0L -> obj.optLong("timestampMillis")
                else -> System.currentTimeMillis()
            }
            val delivered = obj.optBoolean("delivered", true)

            val pinObj = obj.optJSONObject("sharedPin")
            val sharedPin = if (pinObj != null && pinObj.optString("title").isNotBlank()) {
                SquadPinPayload(
                    title = pinObj.optString("title"),
                    content = pinObj.optString("content", ""),
                    category = pinObj.optString("category", "YOUTUBE"),
                    youtubeUrl = pinObj.optString("youtubeUrl").takeIf { it.isNotBlank() && it != "null" },
                    photoUri = pinObj.optString("photoUri").takeIf { it.isNotBlank() && it != "null" },
                    elementMood = pinObj.optString("elementMood").takeIf { it.isNotBlank() && it != "null" }
                )
            } else null

            val reactions = mutableMapOf<String, List<String>>()
            val reactObj = obj.optJSONObject("reactions")
            if (reactObj != null) {
                val keys = reactObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = reactObj.optJSONArray(key) ?: continue
                    val list = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val h = arr.optString(i)
                        if (h.isNotBlank()) list.add(h)
                    }
                    if (list.isNotEmpty()) {
                        reactions[key] = list.distinct()
                    }
                }
            }

            SquadMessage(
                id = id,
                roomCode = roomCode,
                senderHandle = senderHandle,
                senderId = senderId,
                senderAvatar = senderAvatar,
                text = text,
                timestampMillis = timestamp,
                sharedPin = sharedPin,
                reactions = reactions,
                delivered = delivered
            )
        }.getOrNull()
    }

    fun chatHistoryMapToJson(map: Map<String, List<SquadMessage>>): JSONObject {
        val root = JSONObject()
        map.forEach { (room, msgs) ->
            val arr = JSONArray()
            msgs.takeLast(80).forEach { arr.put(messageToJson(it)) }
            root.put(room, arr)
        }
        return root
    }

    fun chatHistoryMapFromJson(raw: String?): Map<String, List<SquadMessage>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val out = mutableMapOf<String, List<SquadMessage>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val room = keys.next()
                val arr = root.optJSONArray(room) ?: continue
                val msgs = buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        messageFromJson(item.toString(), fallbackRoomCode = room)?.let(::add)
                    }
                }
                if (msgs.isNotEmpty()) out[room] = msgs
            }
            out
        }.getOrDefault(emptyMap())
    }
}

class SquadCommsBridge(
    private val onStatusChanged: (SquadConnectionStatus, Int) -> Unit,
    private val onMessageReceived: (SquadMessage) -> Unit,
    private val onPeerJoined: (handle: String, peerId: String) -> Unit,
    private val onOnlineHumansUpdated: (List<OnlineHuman>) -> Unit,
    private val onInviteReceived: (SquadInvite) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var jsReady: Boolean = false
    private val pendingScripts = mutableListOf<String>()

    fun attachWebView(view: WebView) {
        mainHandler.post { webView = view }
    }

    fun detachWebView(view: WebView) {
        mainHandler.post {
            if (webView === view) {
                webView = null
                jsReady = false
            }
        }
    }

    fun markJsReady() {
        mainHandler.post {
            jsReady = true
            val queued = pendingScripts.toList()
            pendingScripts.clear()
            queued.forEach { script ->
                runCatching { webView?.evaluateJavascript(script, null) }
            }
        }
    }

    fun configureIdentityAndRoom(
        userId: String,
        handle: String,
        avatarUrl: String?,
        activity: String,
        roomCode: String
    ) {
        if (userId.isBlank()) return
        val safeUid = JSONObject.quote(userId)
        val safeHandle = JSONObject.quote(handle.ifBlank { "Shadow_01" })
        val safeAvatar = JSONObject.quote(avatarUrl.orEmpty())
        val safeActivity = JSONObject.quote(activity.ifBlank { "In Absolution" })
        val safeRoom = JSONObject.quote(roomCode.trim().uppercase().ifBlank { "KAGE-904" })
        evalJs("window.__absolutionMqtt && window.__absolutionMqtt.configure($safeUid, $safeHandle, $safeAvatar, $safeActivity, $safeRoom);")
    }

    fun joinRoom(roomCode: String, handle: String, userId: String) {
        val safeRoom = JSONObject.quote(roomCode.trim().uppercase().ifBlank { "KAGE-904" })
        val safeHandle = JSONObject.quote(handle.ifBlank { "Shadow_01" })
        val safeUid = JSONObject.quote(userId)
        evalJs("window.__absolutionMqtt && window.__absolutionMqtt.joinRoom($safeRoom, $safeHandle, $safeUid);")
    }

    fun reconnect() {
        evalJs("window.__absolutionMqtt && window.__absolutionMqtt.reconnect();")
    }

    fun sendMessage(msg: SquadMessage) {
        val jsonLiteral = JSONObject.quote(SquadJsonCodec.messageToJson(msg).toString())
        evalJs("window.__absolutionMqtt && window.__absolutionMqtt.sendMessage($jsonLiteral);")
    }

    fun sendDirectInvite(
        targetUserId: String,
        roomCode: String,
        senderId: String,
        senderHandle: String,
        senderAvatar: String?
    ) {
        val payload = JSONObject().apply {
            put("roomCode", roomCode.trim().uppercase())
            put("senderId", senderId)
            put("senderHandle", senderHandle)
            put("senderAvatar", senderAvatar.orEmpty())
            put("ts", System.currentTimeMillis())
        }.toString()
        val safeTarget = JSONObject.quote(targetUserId)
        val safePayload = JSONObject.quote(payload)
        evalJs("window.__absolutionMqtt && window.__absolutionMqtt.sendInvite($safeTarget, $safePayload);")
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            val view = webView
            if (view != null && jsReady) {
                runCatching { view.evaluateJavascript(script, null) }
            } else {
                if (pendingScripts.size > 48) {
                    pendingScripts.removeAt(0)
                }
                pendingScripts.add(script)
            }
        }
    }

    @JavascriptInterface
    fun onEngineReady() {
        markJsReady()
    }

    @JavascriptInterface
    fun onStatusUpdate(statusKey: String, peerCount: Int) {
        val status = when (statusKey) {
            "CONNECTED_EMQX" -> SquadConnectionStatus.CONNECTED_EMQX
            "CONNECTED_HIVEMQ" -> SquadConnectionStatus.CONNECTED_HIVEMQ
            "CONNECTING" -> SquadConnectionStatus.CONNECTING
            else -> SquadConnectionStatus.OFFLINE
        }
        mainHandler.post {
            onStatusChanged(status, peerCount.coerceAtLeast(1))
        }
    }

    @JavascriptInterface
    fun onRemoteMessage(jsonStr: String) {
        val parsed = SquadJsonCodec.messageFromJson(jsonStr) ?: return
        mainHandler.post {
            onMessageReceived(parsed)
        }
    }

    @JavascriptInterface
    fun onRemotePeerJoined(handle: String, peerId: String) {
        if (handle.isBlank() || peerId.isBlank()) return
        mainHandler.post {
            onPeerJoined(handle, peerId)
        }
    }

    @JavascriptInterface
    fun onGlobalPresenceList(jsonArrayStr: String) {
        val humans = runCatching {
            val arr = JSONArray(jsonArrayStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uid = o.optString("userId").takeIf { it.isNotBlank() } ?: continue
                    val handle = o.optString("handle").ifBlank { "Shinobi" }
                    val avatar = o.optString("avatarUrl").takeIf { it.isNotBlank() && it != "null" }
                    val activity = o.optString("activity").ifBlank { "In Absolution" }
                    val ts = o.optLong("ts", System.currentTimeMillis())
                    add(OnlineHuman(userId = uid, handle = handle, avatarUrl = avatar, activity = activity, lastSeenTs = ts))
                }
            }
        }.getOrDefault(emptyList())
        mainHandler.post {
            onOnlineHumansUpdated(humans)
        }
    }

    @JavascriptInterface
    fun onInvitePayload(jsonStr: String) {
        val invite = runCatching {
            val o = JSONObject(jsonStr)
            val room = o.optString("roomCode").trim().uppercase().takeIf { it.isNotBlank() } ?: return@runCatching null
            val sid = o.optString("senderId").takeIf { it.isNotBlank() } ?: return@runCatching null
            val shandle = o.optString("senderHandle").ifBlank { "Shinobi" }
            val savatar = o.optString("senderAvatar").takeIf { it.isNotBlank() && it != "null" }
            val ts = o.optLong("ts", System.currentTimeMillis())
            SquadInvite(roomCode = room, senderId = sid, senderHandle = shandle, senderAvatar = savatar, ts = ts)
        }.getOrNull() ?: return
        mainHandler.post {
            onInviteReceived(invite)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SquadCommsWebViewHost(
    bridge: SquadCommsBridge,
    absUid: String,
    roomCode: String,
    shinobiHandle: String,
    avatarUrl: String?,
    currentActivity: String
) {
    var rendererCrashCount by remember { mutableStateOf(0) }
    val htmlDocument = remember { buildSquadMqttHtml() }

    LaunchedEffect(absUid, roomCode, shinobiHandle, avatarUrl, currentActivity, rendererCrashCount) {
        if (absUid.isNotBlank()) {
            bridge.configureIdentityAndRoom(
                userId = absUid,
                handle = shinobiHandle,
                avatarUrl = avatarUrl,
                activity = currentActivity,
                roomCode = roomCode
            )
        }
    }

    Box(
        modifier = Modifier
            .size(1.dp)
            .alpha(0.01f)
    ) {
        key(rendererCrashCount) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        WebViewSafety.configureLayerAndRenderer(
                            webView = this,
                            useSoftwareLayer = WebViewSafety.defaultUseSoftwareLayer()
                        )
                        WebViewSafety.applyStandardSettings(this, enableCookies = false)
                        addJavascriptInterface(bridge, "AbsolutionSquad")
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = true

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                bridge.markJsReady()
                                if (absUid.isNotBlank()) {
                                    bridge.configureIdentityAndRoom(
                                        userId = absUid,
                                        handle = shinobiHandle,
                                        avatarUrl = avatarUrl,
                                        activity = currentActivity,
                                        roomCode = roomCode
                                    )
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                WebViewSafety.destroyWebViewSafely(view, "AbsolutionSquad")
                                rendererCrashCount += 1
                                return true
                            }
                        }
                        bridge.attachWebView(this)
                        loadDataWithBaseURL(
                            "https://unpkg.com",
                            htmlDocument,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                update = { view ->
                    bridge.attachWebView(view)
                },
                onRelease = { view ->
                    bridge.detachWebView(view)
                    WebViewSafety.destroyWebViewSafely(view, "AbsolutionSquad")
                },
                modifier = Modifier.size(1.dp)
            )
        }
    }
}

fun generateSecretSquadRoomCode(): String {
    val prefixes = listOf("KAGE", "SHINOBI", "ANBU", "AKATSU", "VOID", "NEON")
    val prefix = prefixes.random()
    val num = (100..999).random()
    return "$prefix-$num"
}

fun generateDirectRoomCode(uidA: String, uidB: String): String {
    val a = uidA.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "").take(10)
    val b = uidB.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "").take(10)
    return if (a <= b) "DM-$a-$b" else "DM-$b-$a"
}

fun generateLocalPeerId(): String = "abs_" + UUID.randomUUID().toString().replace("-", "").take(8)

private fun buildSquadMqttHtml(): String {
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
</head>
<body>
<script>
(function() {
  var BROKERS = [
    { name: 'EMQX', statusKey: 'CONNECTED_EMQX', url: 'wss://broker.emqx.io:8084/mqtt' },
    { name: 'HiveMQ', statusKey: 'CONNECTED_HIVEMQ', url: 'wss://broker.hivemq.com:8884/mqtt' }
  ];

  var brokerIndex = 0;
  var client = null;
  var mqttLoaded = false;
  var userId = '';
  var handle = 'Shadow_01';
  var avatarUrl = '';
  var activity = 'In Absolution';
  var currentRoom = 'KAGE-904';
  var subscribedRoom = '';
  var seenMsgIds = new Set();
  var globalHumans = {};
  var roomPeers = {};
  var presenceTimer = null;
  var roomPingTimer = null;
  var pruneTimer = null;
  var reconnectTimer = null;

  try {
    var cachedUid = localStorage.getItem('abs_uid');
    if (cachedUid) userId = cachedUid;
  } catch (e) {}

  function notifyStatus(statusKey) {
    try {
      var activeRoomCount = Math.max(1, Object.keys(roomPeers).length);
      if (window.AbsolutionSquad) {
        window.AbsolutionSquad.onStatusUpdate(statusKey, activeRoomCount);
      }
    } catch (e) {}
  }

  function pushPresenceSnapshot() {
    try {
      var now = Date.now();
      var list = [];
      Object.keys(globalHumans).forEach(function(uid) {
        var entry = globalHumans[uid];
        if (!entry || entry.status === 'offline' || (now - (entry.ts || 0)) > 60000) {
          delete globalHumans[uid];
          return;
        }
        if (uid !== userId) {
          list.push(entry);
        }
      });
      list.sort(function(a, b) { return (b.ts || 0) - (a.ts || 0); });
      if (window.AbsolutionSquad) {
        window.AbsolutionSquad.onGlobalPresenceList(JSON.stringify(list));
      }
    } catch (e) {}
  }

  function pruneRoomPeers() {
    var now = Date.now();
    Object.keys(roomPeers).forEach(function(id) {
      if ((now - (roomPeers[id].ts || 0)) > 35000 && id !== userId) {
        delete roomPeers[id];
      }
    });
  }

  function publishGlobalPresence() {
    if (!client || !client.connected || !userId) return;
    try {
      var payload = JSON.stringify({
        userId: userId,
        handle: handle || 'Shadow_01',
        avatarUrl: avatarUrl || '',
        status: 'online',
        activity: activity || 'In Absolution',
        ts: Date.now()
      });
      client.publish('absolution/global/presence/' + userId, payload, { qos: 1, retain: true });
    } catch (e) {}
  }

  function publishRoomPing() {
    if (!client || !client.connected || !currentRoom || !userId) return;
    try {
      var payload = JSON.stringify({
        senderId: userId,
        senderName: handle || 'Shadow_01',
        avatarUrl: avatarUrl || '',
        ts: Date.now()
      });
      client.publish('absolution/chat/' + currentRoom + '/ping', payload, { qos: 0 });
    } catch (e) {}
  }

  function subscribeRoomTopics(room) {
    if (!client || !client.connected || !room) return;
    var normalized = String(room).trim().toUpperCase();
    if (subscribedRoom && subscribedRoom !== normalized) {
      try {
        client.unsubscribe([
          'absolution/chat/' + subscribedRoom + '/msg',
          'absolution/chat/' + subscribedRoom + '/ping'
        ]);
      } catch (e) {}
    }
    subscribedRoom = normalized;
    roomPeers = {};
    if (userId) roomPeers[userId] = { handle: handle, ts: Date.now() };
    try {
      client.subscribe('absolution/chat/' + normalized + '/msg', { qos: 1 });
      client.subscribe('absolution/chat/' + normalized + '/ping', { qos: 0 });
      publishRoomPing();
      notifyStatus(BROKERS[brokerIndex].statusKey);
    } catch (e) {}
  }

  function startTimers() {
    stopTimers();
    presenceTimer = setInterval(publishGlobalPresence, 20000);
    roomPingTimer = setInterval(function() {
      publishRoomPing();
      pruneRoomPeers();
      if (client && client.connected) {
        notifyStatus(BROKERS[brokerIndex].statusKey);
      }
    }, 10000);
    pruneTimer = setInterval(pushPresenceSnapshot, 15000);
  }

  function stopTimers() {
    if (presenceTimer) { clearInterval(presenceTimer); presenceTimer = null; }
    if (roomPingTimer) { clearInterval(roomPingTimer); roomPingTimer = null; }
    if (pruneTimer) { clearInterval(pruneTimer); pruneTimer = null; }
  }

  function connectBroker(forceReset) {
    if (!mqttLoaded || typeof window.mqtt === 'undefined' || !userId) return;
    if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
    if (client && !forceReset && client.connected) return;
    if (client) {
      try { client.end(true); } catch (e) {}
      client = null;
    }

    var broker = BROKERS[brokerIndex % BROKERS.length];
    notifyStatus('CONNECTING');

    var clientId = 'abs_' + Math.random().toString(16).slice(2, 10);
    var willPayload = JSON.stringify({ userId: userId, status: 'offline' });

    try {
      client = window.mqtt.connect(broker.url, {
        clientId: clientId,
        clean: true,
        connectTimeout: 5000,
        reconnectPeriod: 0,
        will: {
          topic: 'absolution/global/presence/' + userId,
          payload: willPayload,
          qos: 1,
          retain: true
        }
      });

      var activeClient = client;

      activeClient.on('connect', function() {
        if (activeClient !== client) return;
        try {
          activeClient.subscribe('absolution/global/presence/+', { qos: 1 });
          activeClient.subscribe('absolution/global/invites/' + userId, { qos: 1 });
        } catch (e) {}
        publishGlobalPresence();
        subscribeRoomTopics(currentRoom);
        startTimers();
        notifyStatus(broker.statusKey);
      });

      activeClient.on('message', function(topic, messageBuffer) {
        if (activeClient !== client) return;
        try {
          var raw = messageBuffer ? messageBuffer.toString() : '';
          if (!raw) return;

          if (topic.indexOf('absolution/global/presence/') === 0) {
            var p = JSON.parse(raw);
            if (!p || !p.userId) return;
            if (p.status === 'offline') {
              delete globalHumans[p.userId];
            } else {
              globalHumans[p.userId] = {
                userId: p.userId,
                handle: p.handle || 'Shinobi',
                avatarUrl: p.avatarUrl || '',
                status: 'online',
                activity: p.activity || 'In Absolution',
                ts: p.ts || Date.now()
              };
            }
            pushPresenceSnapshot();
            return;
          }

          if (topic === ('absolution/global/invites/' + userId)) {
            var inv = JSON.parse(raw);
            if (inv && inv.roomCode && inv.senderId && inv.senderId !== userId) {
              if (window.AbsolutionSquad) {
                window.AbsolutionSquad.onInvitePayload(JSON.stringify(inv));
              }
            }
            return;
          }

          var msgTopic = 'absolution/chat/' + currentRoom + '/msg';
          var pingTopic = 'absolution/chat/' + currentRoom + '/ping';

          if (topic === pingTopic) {
            var ping = JSON.parse(raw);
            if (ping && ping.senderId) {
              var isNew = !roomPeers[ping.senderId];
              roomPeers[ping.senderId] = { handle: ping.senderName || 'Shinobi', ts: Date.now() };
              notifyStatus(broker.statusKey);
              if (isNew && ping.senderId !== userId && window.AbsolutionSquad) {
                window.AbsolutionSquad.onRemotePeerJoined(ping.senderName || 'Shinobi', ping.senderId);
              }
            }
            return;
          }

          if (topic === msgTopic) {
            var msg = JSON.parse(raw);
            if (!msg || !msg.id) return;
            if (seenMsgIds.has(msg.id)) return;
            seenMsgIds.add(msg.id);
            if (!msg.roomCode) msg.roomCode = currentRoom;
            if (window.AbsolutionSquad) {
              window.AbsolutionSquad.onRemoteMessage(JSON.stringify(msg));
            }
          }
        } catch (e) {}
      });

      var failoverHandler = function() {
        if (activeClient !== client) return;
        stopTimers();
        notifyStatus('OFFLINE');
        try { activeClient.end(true); } catch (e) {}
        client = null;
        brokerIndex = (brokerIndex + 1) % BROKERS.length;
        reconnectTimer = setTimeout(function() {
          connectBroker(true);
        }, 1800);
      };

      activeClient.on('error', failoverHandler);
      activeClient.on('close', function() {
        if (activeClient === client && (!client || !client.connected)) {
          failoverHandler();
        }
      });
    } catch (e) {
      notifyStatus('OFFLINE');
    }
  }

  window.__absolutionMqtt = {
    configure: function(uid, newHandle, newAvatar, newActivity, newRoom) {
      var uidChanged = uid && uid !== userId;
      if (uid) {
        userId = String(uid);
        try { localStorage.setItem('abs_uid', userId); } catch (e) {}
      }
      if (newHandle) handle = String(newHandle);
      avatarUrl = newAvatar ? String(newAvatar) : '';
      if (newActivity) activity = String(newActivity);
      var normalizedRoom = newRoom ? String(newRoom).trim().toUpperCase() : currentRoom;
      var roomChanged = normalizedRoom && normalizedRoom !== currentRoom;
      if (normalizedRoom) currentRoom = normalizedRoom;

      if (!client || uidChanged) {
        connectBroker(true);
      } else if (client.connected) {
        publishGlobalPresence();
        if (roomChanged) {
          subscribeRoomTopics(currentRoom);
        }
      }
    },
    joinRoom: function(roomCode, newHandle, uid) {
      if (uid) {
        userId = String(uid);
        try { localStorage.setItem('abs_uid', userId); } catch (e) {}
      }
      if (newHandle) handle = String(newHandle);
      var normalized = String(roomCode || 'KAGE-904').trim().toUpperCase();
      currentRoom = normalized;
      if (!client) {
        connectBroker(true);
      } else if (client.connected) {
        subscribeRoomTopics(currentRoom);
      }
    },
    reconnect: function() {
      brokerIndex = 0;
      connectBroker(true);
    },
    sendMessage: function(jsonStr) {
      try {
        var obj = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
        if (!obj || !obj.id) return;
        seenMsgIds.add(obj.id);
        var targetRoom = (obj.roomCode || currentRoom).trim().toUpperCase();
        var wireObj = {
          id: obj.id,
          roomCode: targetRoom,
          senderId: obj.senderId || userId,
          senderName: obj.senderName || obj.senderHandle || handle,
          senderHandle: obj.senderHandle || obj.senderName || handle,
          senderAvatar: obj.senderAvatar || avatarUrl || '',
          text: obj.text || '',
          sharedPin: obj.sharedPin || null,
          reactions: obj.reactions || {},
          ts: obj.ts || obj.timestampMillis || Date.now()
        };
        if (client && client.connected) {
          client.publish('absolution/chat/' + targetRoom + '/msg', JSON.stringify(wireObj), { qos: 1 });
        }
      } catch (e) {}
    },
    sendInvite: function(targetUid, payloadJsonStr) {
      try {
        if (client && client.connected && targetUid) {
          client.publish('absolution/global/invites/' + targetUid, String(payloadJsonStr), { qos: 1 });
        }
      } catch (e) {}
    }
  };

  var script = document.createElement('script');
  script.src = 'https://unpkg.com/mqtt@5.10.1/dist/mqtt.min.js';
  script.async = true;
  script.onload = function() {
    mqttLoaded = true;
    if (userId) {
      connectBroker(false);
    }
  };
  script.onerror = function() {
    notifyStatus('OFFLINE');
  };
  document.head.appendChild(script);

  function cleanupMqttEngine() {
    stopTimers();
    if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
    if (client) {
      try { client.end(true); } catch (e) {}
      client = null;
    }
  }
  window.addEventListener('pagehide', cleanupMqttEngine);
  window.addEventListener('beforeunload', cleanupMqttEngine);

  try {
    if (window.AbsolutionSquad) {
      window.AbsolutionSquad.onEngineReady();
    }
  } catch (e) {}
})();
</script>
</body>
</html>
""".trimIndent()
}
