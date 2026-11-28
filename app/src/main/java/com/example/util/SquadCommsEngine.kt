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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.SquadConnectionStatus
import com.example.model.SquadMessage
import com.example.model.SquadPinPayload
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Real-time P2P / Room Sync Engine backed by Gun.js CDN + public relay peers
 * (`gun-manhattan.herokuapp.com/gun`, `peer.wallie.io/gun`) and an instant
 * BroadcastChannel + Kotlin state fallback so multi-device and single-device
 * messaging, pin sharing, and reactions work with zero API keys or backend setup.
 */
object SquadJsonCodec {

    fun messageToJson(msg: SquadMessage): JSONObject {
        val obj = JSONObject()
        obj.put("id", msg.id)
        obj.put("roomCode", msg.roomCode)
        obj.put("senderHandle", msg.senderHandle)
        obj.put("senderId", msg.senderId)
        obj.put("text", msg.text)
        obj.put("timestampMillis", msg.timestampMillis)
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

    fun messageFromJson(raw: String): SquadMessage? {
        return runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val roomCode = obj.optString("roomCode").takeIf { it.isNotBlank() } ?: return null
            val senderHandle = obj.optString("senderHandle").ifBlank { "Shadow_01" }
            val senderId = obj.optString("senderId").ifBlank { senderHandle }
            val text = obj.optString("text", "")
            val timestamp = obj.optLong("timestampMillis", System.currentTimeMillis())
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
                text = text,
                timestampMillis = timestamp,
                sharedPin = sharedPin,
                reactions = reactions,
                delivered = delivered
            )
        }.getOrNull()
    }
}

class SquadCommsBridge(
    private val localPeerId: String,
    private val onStatusChanged: (SquadConnectionStatus, Int) -> Unit,
    private val onMessageReceived: (SquadMessage) -> Unit,
    private val onPeerJoined: (handle: String, peerId: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var jsReady: Boolean = false
    private val pendingScripts = mutableListOf<String>()

    fun attachWebView(view: WebView) {
        mainHandler.post {
            webView = view
        }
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
                webView?.evaluateJavascript(script, null)
            }
        }
    }

    fun joinRoom(roomCode: String, handle: String) {
        val safeRoom = JSONObject.quote(roomCode)
        val safeHandle = JSONObject.quote(handle)
        val safePeer = JSONObject.quote(localPeerId)
        evalJs("window.__absolutionSquad && window.__absolutionSquad.joinRoom($safeRoom, $safeHandle, $safePeer);")
    }

    fun sendMessage(msg: SquadMessage) {
        val jsonLiteral = JSONObject.quote(SquadJsonCodec.messageToJson(msg).toString())
        evalJs("window.__absolutionSquad && window.__absolutionSquad.sendMessage($jsonLiteral);")
    }

    fun updateReactions(messageId: String, roomCode: String, reactions: Map<String, List<String>>) {
        val reactObj = JSONObject()
        reactions.forEach { (key, handles) ->
            val arr = JSONArray()
            handles.distinct().forEach { arr.put(it) }
            reactObj.put(key, arr)
        }
        val safeMsgId = JSONObject.quote(messageId)
        val safeRoom = JSONObject.quote(roomCode)
        val safeReact = JSONObject.quote(reactObj.toString())
        evalJs("window.__absolutionSquad && window.__absolutionSquad.updateReactions($safeMsgId, $safeRoom, $safeReact);")
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            val view = webView
            if (view != null && jsReady) {
                view.evaluateJavascript(script, null)
            } else {
                if (pendingScripts.size > 40) {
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
            "P2P_SYNCED" -> SquadConnectionStatus.P2P_SYNCED
            "LOCAL_RELAY" -> SquadConnectionStatus.LOCAL_RELAY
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
        if (handle.isBlank() || peerId == localPeerId) return
        mainHandler.post {
            onPeerJoined(handle, peerId)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SquadCommsWebViewHost(
    bridge: SquadCommsBridge,
    roomCode: String,
    shinobiHandle: String
) {
    var rendererCrashCount by remember { mutableStateOf(0) }
    val htmlDocument = remember { buildSquadGunHtml() }

    LaunchedEffect(roomCode, shinobiHandle, rendererCrashCount) {
        bridge.joinRoom(roomCode = roomCode, handle = shinobiHandle)
    }

    Box(
        modifier = Modifier
            .size(1.dp)
            .alpha(0.01f)
    ) {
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
                            bridge.joinRoom(roomCode, shinobiHandle)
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
                        "https://cdn.jsdelivr.net",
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

fun generateSecretSquadRoomCode(): String {
    val prefixes = listOf("KAGE", "SHINOBI", "ANBU", "AKATSU", "VOID", "NEON")
    val prefix = prefixes.random()
    val num = (100..999).random()
    return "$prefix-$num"
}

fun generateLocalPeerId(): String = "peer_" + UUID.randomUUID().toString().take(8)

private fun buildSquadGunHtml(): String {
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
  var gun = null;
  var roomNode = null;
  var currentRoom = '';
  var currentHandle = 'Shadow_01';
  var currentPeerId = '';
  var channel = null;
  var seenPeers = {};
  var seenMsgTimestamps = {};
  var gunLoaded = false;

  function notifyStatus(statusKey, peersCount) {
    try {
      if (window.AbsolutionSquad) {
        window.AbsolutionSquad.onStatusUpdate(statusKey, peersCount || 1);
      }
    } catch (e) {}
  }

  function emitMessage(payload) {
    if (!payload || !payload.id || !payload.roomCode) return;
    try {
      var json = typeof payload === 'string' ? payload : JSON.stringify(payload);
      if (window.AbsolutionSquad) {
        window.AbsolutionSquad.onRemoteMessage(json);
      }
    } catch (e) {}
  }

  function initGunIfNeeded() {
    if (gun || typeof window.Gun !== 'function') return false;
    try {
      gun = window.Gun({
        peers: [
          'https://gun-manhattan.herokuapp.com/gun',
          'https://peer.wallie.io/gun'
        ],
        localStorage: true,
        radisk: false
      });
      gunLoaded = true;
      return true;
    } catch (e) {
      return false;
    }
  }

  function bindChannel(roomCode) {
    if (channel) {
      try { channel.close(); } catch (e) {}
      channel = null;
    }
    if (typeof BroadcastChannel !== 'undefined') {
      try {
        channel = new BroadcastChannel('absolution_squad_' + roomCode);
        channel.onmessage = function(evt) {
          var data = evt && evt.data;
          if (!data) return;
          if (data.type === 'msg' && data.payload) {
            emitMessage(data.payload);
          } else if (data.type === 'react' && data.payload) {
            emitMessage(data.payload);
          } else if (data.type === 'join' && data.handle && data.peerId) {
            if (!seenPeers[data.peerId]) {
              seenPeers[data.peerId] = data.handle;
              notifyStatus(gunLoaded ? 'P2P_SYNCED' : 'LOCAL_RELAY', Object.keys(seenPeers).length);
              if (window.AbsolutionSquad) {
                window.AbsolutionSquad.onRemotePeerJoined(data.handle, data.peerId);
              }
            }
          }
        };
      } catch (e) {}
    }
  }

  function subscribeGunRoom(roomCode) {
    if (!initGunIfNeeded()) {
      notifyStatus('LOCAL_RELAY', Math.max(1, Object.keys(seenPeers).length));
      return;
    }
    try {
      roomNode = gun.get('absolution-squad-v1').get(roomCode);
      roomNode.get('presence').map().on(function(data, key) {
        if (!data || !data.handle || !data.peerId) return;
        if (!seenPeers[data.peerId]) {
          seenPeers[data.peerId] = data.handle;
          notifyStatus('P2P_SYNCED', Object.keys(seenPeers).length);
          if (data.peerId !== currentPeerId && window.AbsolutionSquad) {
            window.AbsolutionSquad.onRemotePeerJoined(data.handle, data.peerId);
          }
        }
      });

      roomNode.get('messages').map().on(function(raw, key) {
        if (!raw || typeof raw !== 'object' || !raw.payloadJson) return;
        try {
          var parsed = JSON.parse(raw.payloadJson);
          if (parsed && parsed.id) {
            var reactMap = raw.reactionsJson ? JSON.parse(raw.reactionsJson) : (parsed.reactions || {});
            parsed.reactions = reactMap;
            emitMessage(parsed);
          }
        } catch (e) {}
      });

      if (currentPeerId) {
        roomNode.get('presence').get(currentPeerId).put({
          handle: currentHandle,
          peerId: currentPeerId,
          ts: Date.now()
        });
      }
      notifyStatus('P2P_SYNCED', Math.max(1, Object.keys(seenPeers).length));
    } catch (e) {
      notifyStatus('LOCAL_RELAY', Math.max(1, Object.keys(seenPeers).length));
    }
  }

  window.__absolutionSquad = {
    joinRoom: function(roomCode, handle, peerId) {
      if (!roomCode) return;
      currentRoom = String(roomCode);
      currentHandle = String(handle || 'Shadow_01');
      currentPeerId = String(peerId || '');
      seenPeers = {};
      if (currentPeerId) {
        seenPeers[currentPeerId] = currentHandle;
      }
      notifyStatus('CONNECTING', 1);
      bindChannel(currentRoom);
      if (channel && currentPeerId) {
        try { channel.postMessage({ type: 'join', handle: currentHandle, peerId: currentPeerId }); } catch (e) {}
      }
      subscribeGunRoom(currentRoom);
    },
    sendMessage: function(jsonStr) {
      try {
        var obj = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
        if (!obj || !obj.id) return;
        if (channel) {
          try { channel.postMessage({ type: 'msg', payload: obj }); } catch (e) {}
        }
        if (roomNode) {
          roomNode.get('messages').get(obj.id).put({
            id: obj.id,
            payloadJson: JSON.stringify(obj),
            reactionsJson: JSON.stringify(obj.reactions || {}),
            updatedAt: Date.now()
          });
        }
      } catch (e) {}
    },
    updateReactions: function(msgId, roomCode, reactionsJsonStr) {
      try {
        var reactions = typeof reactionsJsonStr === 'string' ? JSON.parse(reactionsJsonStr) : reactionsJsonStr;
        if (roomNode && msgId) {
          roomNode.get('messages').get(msgId).put({
            reactionsJson: JSON.stringify(reactions || {}),
            updatedAt: Date.now()
          });
        }
      } catch (e) {}
    }
  };

  var script = document.createElement('script');
  script.src = 'https://cdn.jsdelivr.net/npm/gun/gun.js';
  script.async = true;
  script.onload = function() {
    gunLoaded = true;
    if (currentRoom) {
      subscribeGunRoom(currentRoom);
    }
  };
  script.onerror = function() {
    notifyStatus('LOCAL_RELAY', Math.max(1, Object.keys(seenPeers).length));
  };
  document.head.appendChild(script);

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
