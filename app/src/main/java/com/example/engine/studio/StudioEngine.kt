package com.example.engine.studio

import android.content.Context
import androidx.compose.ui.geometry.Rect
import com.example.core.telemetry.OwnerAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * **Absolution Director**: the Theme engine's admin level. Holds the live [StudioPack] (every element
 * override + Motion Lab + welcome), the live-edit session (selection, undo/redo, element bounds) and
 * publishing. Editing needs the owner passphrase (OwnerAccess); everyone receives the published design.
 *
 * Layers: the published pack (from the server, cached) is the base for everyone. On the owner's phone the
 * local working copy replaces it, so the owner sees their edits immediately and publishes when ready.
 */
object StudioEngine {
    private const val PREFS = "absolution_studio"
    private const val K_LOCAL = "local_pack"
    private const val K_PUBLISHED = "published_pack"
    private const val K_USE_LOCAL = "use_local"

    data class Registered(val id: String, val label: String, val bounds: Rect, val text: Boolean)

    private val _pack = MutableStateFlow(StudioPack())
    /** What the app renders right now. */
    val pack: StateFlow<StudioPack> = _pack.asStateFlow()

    private val _editing = MutableStateFlow(false)
    val editing: StateFlow<Boolean> = _editing.asStateFlow()

    /** "Use app" during an edit session: touches go to the app (to switch tabs) instead of selecting. */
    private val _passThrough = MutableStateFlow(false)
    val passThrough: StateFlow<Boolean> = _passThrough.asStateFlow()

    private val _selected = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = _selected.asStateFlow()

    /** Elements on screen right now (only tracked while editing). */
    private val _registry = MutableStateFlow<Map<String, Registered>>(emptyMap())
    val registry: StateFlow<Map<String, Registered>> = _registry.asStateFlow()

    /** Bumped by "Replay" so enter animations play again. */
    private val _replay = MutableStateFlow(0)
    val replay: StateFlow<Int> = _replay.asStateFlow()

    /** Studio asks MainActivity to show the welcome intro again. */
    private val _welcomePreview = MutableStateFlow(false)
    val welcomePreview: StateFlow<Boolean> = _welcomePreview.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val history = History<StudioPack>()
    private var published: StudioPack = StudioPack()
    private var local: StudioPack? = null
    @Volatile private var app: Context? = null
    @Volatile private var loaded = false

    /** Admin level = owner passphrase unlocked on this phone. */
    val admin: StateFlow<Boolean> get() = OwnerAccess.unlocked

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        app = ctx.applicationContext
        val p = prefs(ctx)
        published = StudioCodec.decode(p.getString(K_PUBLISHED, null)) ?: StudioPack()
        local = if (p.getBoolean(K_USE_LOCAL, false)) StudioCodec.decode(p.getString(K_LOCAL, null)) else null
        _pack.value = effective()
        loaded = true
    }

    private fun effective(): StudioPack = if (OwnerAccess.unlocked.value) local ?: published else published

    fun style(id: String): ElementStyle = _pack.value.style(id)

    /** Owner unlocked / locked on this phone: switch between the working copy and the published design. */
    fun refreshEffective() { if (!_editing.value) _pack.value = effective() else if (!OwnerAccess.unlocked.value) { stopEditing(); _pack.value = effective() } }

    // ── Editing ─────────────────────────────────────────────────────────────────────────────────────

    /** Change the working copy. [record] = add an undo point (false while a drag/slider is in progress). */
    fun edit(record: Boolean = true, change: (StudioPack) -> StudioPack) {
        if (!OwnerAccess.unlocked.value) return
        val before = _pack.value
        val next = change(before)
        if (next == before) return
        if (record) history.record(before)
        local = next
        _pack.value = next
        syncHistory()
        save()
    }

    fun editStyle(id: String, record: Boolean = true, change: (ElementStyle) -> ElementStyle) =
        edit(record) { it.with(id, change(it.style(id))) }

    /** Call once when a drag starts so the whole drag is one undo step. */
    fun beginGesture() { history.record(_pack.value); syncHistory() }

    fun undo() { history.undo(_pack.value)?.let { apply(it) } }
    fun redo() { history.redo(_pack.value)?.let { apply(it) } }

    private fun apply(p: StudioPack) {
        local = p; _pack.value = p; syncHistory(); save()
    }

    private fun syncHistory() { _canUndo.value = history.canUndo; _canRedo.value = history.canRedo }

    fun resetElement(id: String) = edit { it.with(id, ElementStyle()) }
    fun resetAll() = edit { StudioPack(motion = it.motion, welcome = it.welcome) }

    /** Throw away local edits and go back to what everyone sees. */
    fun revertToPublished() = edit { published }

    fun startEditing(): Boolean {
        if (!OwnerAccess.unlocked.value) return false
        _pack.value = effective()
        _passThrough.value = false
        _editing.value = true
        return true
    }

    fun stopEditing() {
        _editing.value = false
        _selected.value = null
        _passThrough.value = false
        _registry.value = emptyMap()
    }

    fun select(id: String?) { _selected.value = id }
    fun setPassThrough(on: Boolean) { _passThrough.value = on; if (on) _selected.value = null }
    fun replay() { _replay.value++ }
    fun previewWelcome(on: Boolean) { _welcomePreview.value = on }

    fun register(id: String, label: String, bounds: Rect, text: Boolean) {
        val cur = _registry.value[id]
        if (cur != null && cur.bounds == bounds && cur.label == label) return
        _registry.value = _registry.value + (id to Registered(id, label, bounds, text))
    }

    fun unregister(id: String) {
        if (id in _registry.value) _registry.value = _registry.value - id
    }

    // ── Motion Lab (Animation engine admin) ─────────────────────────────────────────────────────────

    fun setMotion(record: Boolean = true, change: (MotionLab) -> MotionLab) = edit(record) { it.copy(motion = change(it.motion).clamped()) }
    fun setWelcome(change: (WelcomeConfig) -> WelcomeConfig) = edit { it.copy(welcome = change(it.welcome)) }

    // ── Share / publish ─────────────────────────────────────────────────────────────────────────────

    fun export(): String = StudioCodec.encode(_pack.value)

    /** @return false if [text] isn't a studio pack. */
    fun import(text: String): Boolean {
        val p = StudioCodec.decode(text) ?: return false
        edit { p }
        return true
    }

    /** Pushes the working copy to every user. @return null on success, else an error for the UI. */
    suspend fun publish(note: String): String? {
        val text = StudioCodec.encode(_pack.value)
        val err = OwnerAccess.publishStudioPack(text, note)
        if (err == null) {
            published = _pack.value
            app?.let { prefs(it).edit().putString(K_PUBLISHED, text).apply() }
        }
        return err
    }

    suspend fun unpublish(): String? {
        val err = OwnerAccess.unpublishStudioPack()
        if (err == null) {
            published = StudioPack()
            app?.let { prefs(it).edit().remove(K_PUBLISHED).apply() }
            if (!OwnerAccess.unlocked.value || local == null) _pack.value = effective()
        }
        return err
    }

    /** Boot (deferred, IO): fetch the published design so every user gets the owner's latest. */
    suspend fun refreshPublished() = withContext(Dispatchers.IO) {
        val raw = com.example.core.telemetry.SupabaseRpc.rpc("studio_pack_get", JSONObject()) ?: return@withContext
        val text = runCatching { JSONObject(raw).optString("pack") }.getOrNull()
        val p = if (text.isNullOrBlank()) StudioPack() else StudioCodec.decode(text) ?: return@withContext
        if (p == published) return@withContext
        published = p
        app?.let { prefs(it).edit().putString(K_PUBLISHED, if (text.isNullOrBlank()) "" else text).apply() }
        withContext(Dispatchers.Main) { if (!_editing.value) _pack.value = effective() }
    }

    private fun save() {
        val c = app ?: return
        prefs(c).edit().putString(K_LOCAL, local?.let { StudioCodec.encode(it) }).putBoolean(K_USE_LOCAL, local != null).apply()
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
