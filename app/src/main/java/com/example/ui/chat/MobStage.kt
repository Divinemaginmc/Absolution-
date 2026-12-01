package com.example.ui.chat

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import org.json.JSONObject

/** How a chat bubble physically reacts to a mob (arrow thud, anticipation pulse, planted sign…). */
enum class BubbleKickKind { PULSE, RECOIL_LEFT, RECOIL_RIGHT, BOUNCE }

@Immutable
data class BubbleKick(val kind: BubbleKickKind, val nonce: Long)

/**
 * MOBS-3D stage: one transparent, touch-through WebView running the bundled three.js mob engine
 * (assets/mobs3d), laid over the whole activity above the Compose UI. It is created once (warm,
 * every model + shader pre-built) so a reaction starts on the very next frame.
 *
 * Kotlin → JS: [play]. JS → Kotlin: cues at the exact animation beats ([Bridge.cue]) so the chat
 * shake, bubble recoil and the (deliberately minimal) haptics land in sync with the 3D action.
 */
object MobStage {
    private const val TAG = "MobStage"
    private const val URL = "file:///android_asset/mobs3d/index.html"

    private val main = Handler(Looper.getMainLooper())
    private var webView: MobWebView? = null
    private var hostActivity: Activity? = null
    @Volatile private var ready = false
    private val pending = ArrayDeque<String>()
    private var active = false
    private var appContext: Context? = null

    /** messageId → latest physical kick (MessageBubble animates it). */
    val kicks = mutableStateMapOf<String, BubbleKick>()

    /** Called from any screen that may show mobs soon (warms the engine in the background). */
    fun attach(activity: Activity) {
        appContext = activity.applicationContext
        if (webView != null && hostActivity === activity) return
        detach()
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val wv = runCatching { MobWebView(activity) }.getOrElse {
            Log.w(TAG, "WebView unavailable: ${it.message}")
            return
        }
        configure(wv)
        hostActivity = activity
        webView = wv
        ready = false
        content.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        wv.visibility = if (active) View.VISIBLE else View.INVISIBLE
        (activity as? LifecycleOwner)?.lifecycle?.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) { runCatching { webView?.onResume() } }
            override fun onPause(owner: LifecycleOwner) { runCatching { webView?.onPause() } }
            override fun onDestroy(owner: LifecycleOwner) {
                if (hostActivity === activity) detach()
                owner.lifecycle.removeObserver(this)
            }
        })
        wv.loadUrl(URL)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(wv: WebView) {
        wv.setBackgroundColor(AndroidColor.TRANSPARENT)
        wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        wv.isFocusable = false
        wv.isFocusableInTouchMode = false
        wv.isClickable = false
        wv.isLongClickable = false
        wv.isHapticFeedbackEnabled = false
        wv.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        wv.isVerticalScrollBarEnabled = false
        wv.isHorizontalScrollBarEnabled = false
        wv.overScrollMode = View.OVER_SCROLL_NEVER
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false // Web Audio synth starts without a tap
            allowFileAccess = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            textZoom = 100
            useWideViewPort = true
            loadWithOverviewMode = false
        }
        runCatching {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        }
        wv.addJavascriptInterface(Bridge, "MobBridge")
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                // Never let the mob layer take the app down: drop it, rebuild on next use.
                Log.w(TAG, "mob renderer gone (crash=${detail?.didCrash()})")
                main.post { detach() }
                return true
            }
        }
    }

    fun detach() {
        val wv = webView ?: return
        webView = null
        ready = false
        pending.clear()
        runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
        runCatching { wv.removeJavascriptInterface("MobBridge") }
        runCatching { wv.stopLoading(); wv.destroy() }
        hostActivity = null
    }

    /** A chat is on screen → the stage is visible (mobs are always part of the chat). */
    fun setActive(on: Boolean) {
        active = on
        val wv = webView ?: return
        wv.visibility = if (on) View.VISIBLE else View.INVISIBLE
        if (!on) eval("window.Mobs && window.Mobs.clear()")
    }

    val isReady: Boolean get() = ready

    /**
     * Plays one reaction. [rectPx] = target bubble in root (window) pixels.
     * [side] "left" for incoming bubbles, "right" for mine.
     */
    fun play(
        event: String,
        messageId: String? = null,
        rectPx: Rect? = null,
        side: String = "left",
        headerPx: Float = 0f,
        inputPx: Float = 0f,
        sign: String? = null,
        aura: Int = 0,
        savage: Boolean = false,
        sound: Boolean = true,
        emoji: String? = null
    ) {
        val wv = webView ?: return
        if (!active) return
        val d = wv.resources.displayMetrics.density.coerceAtLeast(0.5f)
        val o = JSONObject()
            .put("ev", event)
            .put("id", messageId.orEmpty())
            .put("side", side)
            .put("savage", savage)
            .put("sound", sound)
            .put("w", (wv.width / d).toDouble())
            .put("h", (wv.height / d).toDouble())
        if (headerPx > 0f) o.put("header", (headerPx / d).toDouble())
        if (inputPx > 0f) o.put("input", (inputPx / d).toDouble())
        if (!sign.isNullOrBlank()) o.put("sign", sign)
        if (aura != 0) o.put("aura", aura)
        if (!emoji.isNullOrBlank()) o.put("emoji", emoji)
        rectPx?.let { r ->
            if (r.width > 1f && r.height > 1f && r.left.isFinite() && r.top.isFinite()) {
                o.put("rect", JSONObject().put("l", (r.left / d).toDouble()).put("t", (r.top / d).toDouble()).put("r", (r.right / d).toDouble()).put("b", (r.bottom / d).toDouble()))
            }
        }
        val js = "window.Mobs && window.Mobs.play(${JSONObject.quote(o.toString())})"
        if (ready) eval(js) else {
            pending.addLast(js)
            while (pending.size > 2) pending.removeFirst()
        }
    }

    private fun eval(js: String) {
        val wv = webView ?: return
        main.post { runCatching { wv.evaluateJavascript(js, null) } }
    }

    private fun onCue(kind: String, id: String) {
        val now = System.nanoTime()
        val haptics = appContext?.let { ChatFxPrefs.haptics(it) } ?: true
        when (kind) {
            "anticip" -> if (id.isNotBlank()) kicks[id] = BubbleKick(BubbleKickKind.PULSE, now)
            "glasses" -> {
                ChatImpact.punch(0.03f, 320)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.TAP)
            }
            "boom" -> {
                ChatImpact.shake(0.7f, 620)
                ChatImpact.flash(Color(0xFF2EF2E2), 0.14f, 420)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.PULSE) // sound + one small buzz, nothing more
            }
            "hitL", "hitR" -> {
                if (id.isNotBlank()) kicks[id] = BubbleKick(if (kind == "hitL") BubbleKickKind.RECOIL_LEFT else BubbleKickKind.RECOIL_RIGHT, now)
                ChatImpact.shake(0.25f, 220)
                if (haptics) ChatImpact.haptic(ChatImpact.Haptic.TAP) // one crisp 25 ms tap
            }
            "plant", "laugh" -> if (id.isNotBlank()) kicks[id] = BubbleKick(BubbleKickKind.BOUNCE, now)
            "roar" -> ChatImpact.shake(0.35f, 900, freq = 0.8f)
            "beam" -> ChatImpact.flash(Color(0xFFB04DFF), 0.12f, 520)
            else -> Unit
        }
    }

    /** Arrow/recoil direction override from the director (incoming bubbles recoil left). */
    fun kick(id: String, kind: BubbleKickKind) {
        kicks[id] = BubbleKick(kind, System.nanoTime())
    }

    private object Bridge {
        @JavascriptInterface
        fun cue(kind: String?, id: String?) {
            val k = kind ?: return
            main.post { runCatching { onCue(k, id.orEmpty()) } }
        }

        @JavascriptInterface
        fun ready() {
            main.post {
                ready = true
                while (pending.isNotEmpty()) eval(pending.removeFirst())
            }
        }

        @JavascriptInterface
        fun idle() {
            main.post {
                // Old kicks are never needed again once the stage is quiet.
                if (kicks.size > 24) kicks.clear()
            }
        }

        @JavascriptInterface
        fun log(msg: String?) {
            Log.d(TAG, msg.orEmpty())
        }
    }
}

/** A WebView that never takes a touch: every gesture falls through to the chat underneath. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class MobWebView(context: Context) : WebView(context) {
    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = false
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
    override fun onGenericMotionEvent(event: MotionEvent?): Boolean = false
    override fun onCheckIsTextEditor(): Boolean = false
}
