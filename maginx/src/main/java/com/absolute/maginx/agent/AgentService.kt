package com.absolute.maginx.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The FAST phone path ("Android Remote Control MCP" tier): Android hands the live UI tree to this service and
 * gestures go straight through it — no adb spawn, no `uiautomator dump`. Enabled with one toggle in the Phone tab
 * (Android's accessibility settings). Everything it offers is mirrored by the adb path in phone-mcp.py, which is
 * the automatic fallback whenever this service is off or a call fails (secure screens, no editable focus…).
 * The screen output uses the exact same `[T]/[C] 'label' (x,y)` lines the adb dump parser produces.
 */
class AgentService : AccessibilityService() {

    companion object {
        /** Set while Android has the service bound; null = the fast path is off and adb handles everything. */
        @Volatile
        var live: AgentService? = null

        private const val MAX_LINES = 60
        private const val MAX_DEPTH = 30

        private fun labelOf(n: AccessibilityNodeInfo): String? {
            val text = n.text?.toString()?.trim().orEmpty()
            val desc = n.contentDescription?.toString()?.trim().orEmpty()
            return when {
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> null
            }
        }

        private fun lineOf(n: AccessibilityNodeInfo): String? {
            val label = labelOf(n) ?: return null
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.width() <= 0 || r.height() <= 0) return null
            val tag = if (n.isClickable) "C" else "T"
            val x = (r.left + r.right) / 2
            val y = (r.top + r.bottom) / 2
            return "[$tag] '" + label.replace("\n", " ").take(60) + "' (" + x + "," + y + ")"
        }

        /** The whole visible UI as `[T]/[C] 'label' (x,y)` lines (same format as the adb dump), or null. */
        fun screenLines(): String? {
            val s = live ?: return null
            val root = s.rootInActiveWindow ?: return null
            val out = ArrayList<String>(MAX_LINES)
            fun walk(n: AccessibilityNodeInfo?, depth: Int) {
                if (n == null || out.size >= MAX_LINES || depth > MAX_DEPTH) return
                if (n.isVisibleToUser) lineOf(n)?.let { out.add(it) }
                for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
            }
            walk(root, 0)
            return if (out.isEmpty()) null else out.joinToString("\n")
        }

        /** Best node whose text or description matches the label: exact-ish beats contains. Screen bounds or null. */
        fun findNode(label: String): Rect? {
            val want = label.trim().lowercase()
            if (want.isEmpty()) return null
            val s = live ?: return null
            val root = s.rootInActiveWindow ?: return null
            var best: Rect? = null
            var bestScore = 2
            fun walk(n: AccessibilityNodeInfo?, depth: Int) {
                if (n == null || bestScore == 0 || depth > MAX_DEPTH) return
                if (n.isVisibleToUser) {
                    val hay = labelOf(n)?.lowercase()
                    if (!hay.isNullOrEmpty()) {
                        val score = if (hay == want || hay.startsWith(want) || hay.endsWith(want)) 0 else if (hay.contains(want)) 1 else 2
                        if (score < bestScore) {
                            val r = Rect()
                            n.getBoundsInScreen(r)
                            if (r.width() > 0 && r.height() > 0) {
                                best = Rect(r)
                                bestScore = score
                            }
                        }
                    }
                }
                for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
            }
            walk(root, 0)
            return best
        }

        /** Dispatches one gesture and waits for Android's verdict (a tap is ~40 ms). */
        private fun gesture(path: Path, ms: Long): Boolean {
            val s = live ?: return false
            val done = java.util.concurrent.CountDownLatch(1)
            val ok = booleanArrayOf(true)
            val dispatched = s.dispatchGesture(
                GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, ms.coerceIn(20L, 1000L)))
                    .build(),
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription?) {
                        ok[0] = true
                        done.countDown()
                    }

                    override fun onCancelled(g: GestureDescription?) {
                        ok[0] = false
                        done.countDown()
                    }
                },
                null
            )
            if (!dispatched) return false
            done.await(2, java.util.concurrent.TimeUnit.SECONDS)
            return ok[0]
        }

        fun tap(x: Int, y: Int): Boolean {
            val p = Path()
            p.moveTo(x.toFloat(), y.toFloat())
            return gesture(p, 40)
        }

        fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, ms: Long): Boolean {
            val p = Path()
            p.moveTo(x1.toFloat(), y1.toFloat())
            p.lineTo(x2.toFloat(), y2.toFloat())
            return gesture(p, ms)
        }

        /** Types into whatever field is focused (Android's SET_TEXT action); false → ADBKeyBoard fallback. */
        fun type(text: String): Boolean {
            val s = live ?: return false
            val root = s.rootInActiveWindow ?: return false
            val f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            if (!f.isEditable) return false
            val b = Bundle()
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text.take(2000))
            return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
        }

        /** Global keys only (home/back/recents); anything else falls back to adb keyevent. Codes = keyevents. */
        fun key(code: Int): Boolean {
            val s = live ?: return false
            return when (code) {
                3 -> s.performGlobalAction(GLOBAL_ACTION_HOME)
                4 -> s.performGlobalAction(GLOBAL_ACTION_BACK)
                187 -> s.performGlobalAction(GLOBAL_ACTION_RECENTS)
                else -> false
            }
        }

        /** Launches an app straight through the package manager (no monkey, no adb). */
        fun launch(pkg: String): Boolean {
            val s = live ?: return false
            if (pkg.isBlank() || pkg.contains(" ")) return false
            return runCatching {
                val i = s.packageManager.getLaunchIntentForPackage(pkg) ?: return false
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                s.startActivity(i)
                true
            }.getOrDefault(false)
        }

        /** The app the user is actually in right now (adb needs a dumpsys round-trip for this). */
        fun currentApp(): String? = live?.rootInActiveWindow?.packageName?.toString()

        fun batteryPct(): Int? = live?.let { s ->
            runCatching {
                val i = s.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
                val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (lvl >= 0 && sc > 0) lvl * 100 / sc else null
            }.getOrNull()
        }
    }

    override fun onServiceConnected() {
        live = this
    }

    override fun onDestroy() {
        if (live === this) live = null
    }

    /** On-demand reading only: the service never listens to event streams (nothing runs in the background). */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}
}
