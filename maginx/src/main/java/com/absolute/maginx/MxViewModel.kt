package com.absolute.maginx

import com.absolute.maginx.voice.VoicePreset
import com.absolute.maginx.voice.VoicePresets
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.absolute.maginx.ai.ChatEngine
import com.absolute.maginx.ai.Gateways
import com.absolute.maginx.ai.ImageGen
import com.absolute.maginx.ai.Knowledge
import com.absolute.maginx.ai.LiveTools
import com.absolute.maginx.ai.Personas
import com.absolute.maginx.ai.PromptBuilder
import com.absolute.maginx.ai.SlashCommands
import com.absolute.maginx.ai.Speaker
import com.absolute.maginx.ai.Template
import com.absolute.maginx.ai.Templates
import com.absolute.maginx.ai.TopicRouter
import com.absolute.maginx.ai.WebSearch
import android.net.Uri
import com.absolute.maginx.data.Backup
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.data.ChatThread
import com.absolute.maginx.data.FirestoreChatRepository
import com.absolute.maginx.data.LibItem
import com.absolute.maginx.data.Memory
import com.absolute.maginx.data.Project
import com.absolute.maginx.data.SavedPrompt
import com.absolute.maginx.data.Source
import com.absolute.maginx.data.Store
import com.absolute.maginx.data.Cloud
import com.absolute.maginx.data.GoogleAuth
import com.absolute.maginx.data.MxAccount
import com.absolute.maginx.data.SyncMerge
import com.absolute.maginx.util.Media
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Settings that have a sensible default when the user hasn't set them. */
private val KEY_DEFAULTS = mapOf("NINEROUTER_URL" to "http://127.0.0.1:20128/v1")

/** Keys baked from .env(.example) via the secrets plugin; read by reflection so a missing field never breaks the build. */
object BuildKeys {
    fun get(name: String): String = runCatching {
        BuildConfig::class.java.getField(name).get(null) as? String
    }.getOrNull().orEmpty().trim().takeUnless { it.endsWith("_DEFAULT_VALUE") }.orEmpty()
}

class MxViewModel(app: Application) : AndroidViewModel(app) {

    val store = Store(app)
    private val engine = ChatEngine { name -> keyFor(name) }
    /** Chosen voice preset id ("auto" = matches the personality). Default: the Shadow Monarch voice. */
    var voiceChoice by mutableStateOf(store.str("voice_preset", "shadow"))
    val speaker = Speaker(app) { VoicePresets.resolve(voiceChoice, effectivePersonaId) }
    val activeVoice: VoicePreset get() = VoicePresets.resolve(voiceChoice, effectivePersonaId)
    /** The personality actually answering: Auto resolves to what it last picked. */
    val effectivePersonaId: String get() = currentPersonaId.let { if (it == "auto") lastAutoPersona else it }

    val threads = mutableStateListOf<ChatThread>()
    val projects = mutableStateListOf<Project>()
    val memories = mutableStateListOf<Memory>()
    val library = mutableStateListOf<LibItem>()
    val savedPrompts = mutableStateListOf<SavedPrompt>()

    var currentId by mutableStateOf<String?>(null)
    /** Default personality for new chats. "auto" = TopicRouter picks the mode per message (4 Dec: the new default). */
    var draftPersona by mutableStateOf(
        store.str("persona", "auto").let { p ->
            if (!store.bool("auto_mode_v1", false)) {
                store.putBool("auto_mode_v1", true)
                if (p == "default") "auto".also { store.putStr("persona", it) } else p
            } else p
        }
    )
    var draftProject by mutableStateOf<String?>(null)
    var draftInput by mutableStateOf("")
    var streaming by mutableStateOf(false)
    var status by mutableStateOf("")
    var webToggle by mutableStateOf(store.bool("web_auto", false))
    var imageMode by mutableStateOf(false)
    val pendingPhotos = mutableStateListOf<String>()
    var pendingFile by mutableStateOf<File?>(null)

    var gateway by mutableStateOf(store.str("gateway", "auto"))
    var deep by mutableStateOf(store.bool("deep", false))
    var memoryOn by mutableStateOf(store.bool("memory_on", true))
    var autoSpeak by mutableStateOf(store.bool("auto_speak", false))
    var aboutName by mutableStateOf(store.str("about_name"))
    var aboutWork by mutableStateOf(store.str("about_work"))
    var aboutMore by mutableStateOf(store.str("about_more"))
    var style by mutableStateOf(store.str("style"))
    var welcomeDone by mutableStateOf(store.bool("welcome_done", false))
    var heat by mutableStateOf(store.str("heat", "Spicy").ifBlank { "Spicy" })

    /** Engine Status screen: gateway id -> "✅ 1.2 s" / "❌" / "…". */
    val engineStatus = mutableStateMapOf<String, String>()
    var testingEngines by mutableStateOf(false)

    /** Bumped whenever a template preview lands on disk, so tiles recompose. */
    var previewTick by mutableIntStateOf(0)
    private var previewJob: Job? = null
    private val assetPreviews: Set<String> = runCatching {
        app.assets.list("tpl")?.map { it.removeSuffix(".jpg") }?.toSet()
    }.getOrNull() ?: emptySet()

    /** Knowledge packs bundled in assets/knowledge (Psychology playbook, Psychology 2e textbook, classic studies, Roast). */
    private val knowledge: List<Knowledge.Section> by lazy {
        listOf("psychology", "psych2e", "psychideas", "roast").flatMap { pack ->
            runCatching {
                Knowledge.parse(pack, app.assets.open("knowledge/$pack.md").bufferedReader().use { it.readText() })
            }.getOrDefault(emptyList())
        }
    }

    /** Text of the last crash (shown once in Settings so it can be copied and sent). */
    var crashReport by mutableStateOf(runCatching { File(app.filesDir, "crash.txt").takeIf { it.exists() }?.readText() }.getOrNull())

    var imageBusy by mutableStateOf(false)
    var imageError by mutableStateOf<String?>(null)
    var lastImage by mutableStateOf<String?>(null)

    private var job: Job? = null

    init {
        projects.addAll(store.loadProjects())
        memories.addAll(store.loadMemories())
        savedPrompts.addAll(store.loadSavedPrompts())
        refreshLibrary()
    }

    val current: ChatThread? get() = threads.firstOrNull { it.id == currentId }

    val currentPersonaId: String get() = current?.persona ?: draftPersona

    /** What Auto mode picked for the latest message (drives the voice and the header chip). */
    var lastAutoPersona by mutableStateOf("default")

    fun keyFor(name: String): String = store.str("key_$name").trim().ifBlank { BuildKeys.get(name) }.ifBlank { KEY_DEFAULTS[name].orEmpty() }

    /** 9Router setup: lists the router's models for the Connect dialog. */
    fun loadRouterModels(url: String, key: String, done: (List<String>, String?) -> Unit) {
        viewModelScope.launch {
            val (ids, err) = engine.listModels(url, key)
            done(ids, err)
        }
    }

    fun gatewayReady(id: String): Boolean = Gateways.byId(id)?.let { engine.ready(it) } ?: false

    // ------------------------------------------------------------------ navigation-ish

    fun finishWelcome() { welcomeDone = true; store.putBool("welcome_done", true) }

    fun newChat(projectId: String? = null) {
        stop()
        currentId = null
        draftProject = projectId
        draftPersona = store.str("persona", "auto")
        pendingPhotos.clear()
        pendingFile = null
        imageMode = false
    }

    fun open(id: String) {
        stop()
        currentId = id
        pendingPhotos.clear()
        pendingFile = null
    }

    fun setPersona(id: String) {
        val t = current
        if (t == null || t.messages.isEmpty()) draftPersona = id
        if (t != null) replace(t.copy(persona = id))
    }

    fun setDefaultPersona(id: String) {
        store.putStr("persona", id)
        draftPersona = id
    }

    // ------------------------------------------------------------------ chats

    private fun replace(t: ChatThread, persist: Boolean = true) {
        val i = threads.indexOfFirst { it.id == t.id }
        if (i >= 0) threads[i] = t else threads.add(0, t)
        if (persist) { store.saveThread(t); markDirty(t.id) }
    }

    fun deleteThread(id: String) {
        if (currentId == id) newChat()
        threads.removeAll { it.id == id }
        store.deleteThread(id)
        markDirty(id)
    }

    fun renameThread(id: String, title: String) {
        threads.firstOrNull { it.id == id }?.let { replace(it.copy(title = title.ifBlank { it.title })) }
    }

    fun togglePin(id: String) {
        threads.firstOrNull { it.id == id }?.let { replace(it.copy(pinned = !it.pinned)) }
    }

    fun toggleArchive(id: String) {
        threads.firstOrNull { it.id == id }?.let {
            if (!it.archived && currentId == id) newChat()
            replace(it.copy(archived = !it.archived, pinned = if (!it.archived) false else it.pinned))
        }
    }

    fun setLocked(id: String, locked: Boolean) {
        threads.firstOrNull { it.id == id }?.let { replace(it.copy(locked = locked)) }
    }

    /** "Branch in new chat": copies the conversation up to and including [msgId] into a new chat and opens it. */
    fun branchFrom(msgId: String) {
        val t = current ?: return
        val idx = t.messages.indexOfFirst { it.id == msgId }
        if (idx < 0) return
        stop()
        val now = System.currentTimeMillis()
        val b = t.copy(
            id = UUID.randomUUID().toString(), title = "Branch · " + t.title, created = now, updated = now,
            pinned = false, archived = false, locked = false, messages = t.messages.take(idx + 1)
        )
        replace(b)
        currentId = b.id
    }

    /** "Edit message": drops [msgId] and everything after it, then sends [newText] in its place (photos kept). */
    fun editAndResend(msgId: String, newText: String) {
        val t = current ?: return
        if (streaming) return
        val idx = t.messages.indexOfFirst { it.id == msgId }
        if (idx < 0 || newText.isBlank()) return
        val old = t.messages[idx]
        replace(t.copy(messages = t.messages.take(idx)))
        pendingPhotos.clear()
        pendingPhotos.addAll(old.images.filter { File(it).exists() })
        send(newText)
    }

    /** Re-answers the user message before assistant message [msgId]; [web] forces a live web search ("Search the web"). */
    fun regenerateAt(msgId: String, web: Boolean = false, personaOverride: String? = null) {
        val t = current ?: return
        if (streaming) return
        val idx = t.messages.indexOfFirst { it.id == msgId }
        if (idx < 0) return
        val userIdx = (idx downTo 0).firstOrNull { t.messages[it].role == "user" } ?: return
        val trimmed = t.copy(messages = t.messages.take(userIdx + 1))
        replace(trimmed)
        if (web) webToggle = true
        runAssistant(trimmed, t.messages[userIdx], null, false, personaOverride)
    }

    // ------------------------------------------------------------------ bookmarks & prompts

    fun toggleBookmark(msgId: String) {
        val t = current ?: return
        replace(t.copy(messages = t.messages.map { if (it.id == msgId) it.copy(bookmarked = !it.bookmarked) else it }))
    }

    fun removeBookmark(threadId: String, msgId: String) {
        val t = threads.firstOrNull { it.id == threadId } ?: return
        replace(t.copy(messages = t.messages.map { if (it.id == msgId) it.copy(bookmarked = false) else it }))
    }

    fun bookmarkedMessages(): List<Pair<ChatThread, ChatMsg>> = threads
        .filter { !it.locked }
        .flatMap { t -> t.messages.filter { it.bookmarked }.map { t to it } }
        .sortedByDescending { it.second.time }

    fun addSavedPrompt(title: String, body: String, category: String = "Custom"): SavedPrompt? {
        val t = title.trim()
        val b = body.trim()
        if (t.isEmpty() || b.isEmpty()) return null
        val item = SavedPrompt(UUID.randomUUID().toString(), t, b, category.ifBlank { "Custom" })
        savedPrompts.add(0, item)
        store.saveSavedPrompts(savedPrompts)
        return item
    }

    fun deleteSavedPrompt(id: String) {
        savedPrompts.removeAll { it.id == id }
        store.saveSavedPrompts(savedPrompts)
    }

    fun exportChatMarkdown(thread: ChatThread? = current): String? {
        val t = thread ?: return null
        if (t.messages.isEmpty()) return null
        val pName = Personas.byId(t.persona).name
        return SlashCommands.exportThreadMarkdown(t, pName)
    }

    // ------------------------------------------------------------------ plugins

    var plugTick by mutableIntStateOf(0)
    fun plugOn(id: String): Boolean = store.bool("plug_$id", true)
    fun setPlug(id: String, on: Boolean) { store.putBool("plug_$id", on); plugTick++ }

    fun moveToProject(id: String, projectId: String?) {
        threads.firstOrNull { it.id == id }?.let { replace(it.copy(projectId = projectId)) }
    }

    fun clearAllChats() {
        newChat()
        val ids = threads.map { it.id }
        threads.clear()
        store.deleteAllThreads()
        synchronized(dirty) { dirty.clear() }
        saveDirty()
        val uid = firebaseUser?.uid
        val tok = sessionToken
        viewModelScope.launch {
            val repo = chatRepo
            if (uid != null && repo != null) {
                val res = repo.deleteAllChats(uid)
                if (res.isSuccess) {
                    cloudChatCount = 0
                    setSynced()
                }
            }
            if (tok != null && cloud.configured) {
                withContext(Dispatchers.IO) { ids.forEach { cloud.delete(tok, it, System.currentTimeMillis()) } }
            }
        }
    }

    fun rate(msgId: String, value: Int) {
        val t = current ?: return
        replace(t.copy(messages = t.messages.map { if (it.id == msgId) it.copy(rating = if (it.rating == value) 0 else value) else it }))
    }

    fun stop() {
        job?.cancel()
        job = null
        if (streaming) {
            streaming = false
            status = ""
            current?.let { store.saveThread(it); markDirty(it.id) }
        }
    }

    fun send(raw: String) {
        if (streaming) return
        val text = raw.trim()
        val photos = pendingPhotos.toList()
        val file = pendingFile
        if (text.isEmpty() && photos.isEmpty() && file == null) return
        val now = System.currentTimeMillis()

        val thread = current ?: ChatThread(
            id = UUID.randomUUID().toString(),
            title = PromptBuilder.titleFrom(text.ifBlank { file?.name ?: "Photo" }),
            created = now, updated = now,
            persona = draftPersona,
            projectId = draftProject
        ).also { currentId = it.id }

        val user = ChatMsg(
            id = UUID.randomUUID().toString(), role = "user", text = text, time = now,
            images = photos,
            fileName = file?.name,
            fileText = file?.let { Media.readText(it) }
        )
        pendingPhotos.clear()
        pendingFile = null

        val notes = mutableListOf<String>()
        if (memoryOn) {
            val facts = listOfNotNull(PromptBuilder.memoryCommand(text)) + PromptBuilder.autoFacts(text)
            var added = false
            facts.forEach { fact -> if (addMemory(fact)) added = true }
            if (added) notes += "Memory updated"
        }
        var vibe = thread.vibe
        PromptBuilder.vibeRequest(text)?.let { v ->
            vibe = v
            notes += if (v.isBlank()) "Back to normal" else "Vibe on: $v"
        }
        msgsSinceBeat++
        val withUser = thread.copy(messages = thread.messages + user, updated = now, vibe = vibe)
        replace(withUser)
        val forceImage = imageMode
        // Chips are one-shot: Image turns off after sending, Search goes back to the user's default.
        imageMode = false
        webToggle = store.bool("web_auto", false)
        runAssistant(withUser, user, notes.joinToString(" · ").ifBlank { null }, forceImage)
    }

    fun regenerate() {
        val t = current ?: return
        if (streaming) return
        val lastUser = t.messages.lastOrNull { it.role == "user" } ?: return
        val idx = t.messages.indexOfLast { it.id == lastUser.id }
        val trimmed = t.copy(messages = t.messages.take(idx + 1))
        replace(trimmed)
        runAssistant(trimmed, lastUser, null, false)
    }

    private fun updateMsg(threadId: String, msgId: String, persist: Boolean = false, f: (ChatMsg) -> ChatMsg) {
        val t = threads.firstOrNull { it.id == threadId } ?: return
        replace(t.copy(messages = t.messages.map { if (it.id == msgId) f(it) else it }, updated = System.currentTimeMillis()), persist)
    }

    private fun runAssistant(thread: ChatThread, user: ChatMsg, memoryNote: String?, forceImage: Boolean, personaOverride: String? = null) {
        val crisis = PromptBuilder.crisis(user.text)
        val reply = ChatMsg(
            id = UUID.randomUUID().toString(), role = "assistant", text = "", time = System.currentTimeMillis(),
            memoryNote = memoryNote, crisis = crisis
        )
        replace(thread.copy(messages = thread.messages + reply), persist = false)
        val threadId = thread.id
        // Auto mode: route this message to the best personality; a chosen personality stays locked.
        val chosen = personaOverride ?: thread.persona
        val autoMode = chosen == "auto"
        val persona = if (autoMode) {
            val prev = thread.messages.lastOrNull { it.role == "user" && it.id != user.id }?.text.orEmpty()
            Personas.byId(TopicRouter.route(user.text, prev))
        } else Personas.byId(chosen)
        if (autoMode) lastAutoPersona = persona.id
        streaming = true
        job = viewModelScope.launch {
            try {
                // Photo attached + "Image" chip on, or "turn this into…": edit the user's own photo.
                val photo = user.images.firstOrNull { File(it).exists() }
                if (photo != null && (forceImage || PromptBuilder.wantsPhotoEdit(user.text))) {
                    status = "Editing your photo…"
                    val instruction = user.text.ifBlank { "Enhance this photo: better light, colour and sharpness." }
                    val (f, via) = photoEdit(photo, instruction, ImageGen.aspects[0])
                    updateMsg(threadId, reply.id, persist = true) {
                        if (f != null) it.copy(text = "Here's your edited photo. Want another style? Try **Images → Your photo**.", images = listOf(f.absolutePath), via = via)
                        else it.copy(text = "I couldn't edit that photo right now. Tap Retry in a moment.", error = true)
                    }
                    refreshLibrary()
                    return@launch
                }
                val imgPrompt = if (forceImage && user.text.isNotBlank()) user.text else PromptBuilder.imagePrompt(user.text)
                if (imgPrompt != null) {
                    status = "Creating image…"
                    val (f, imgVia) = makeImage(imgPrompt, ImageGen.aspects[0])
                    updateMsg(threadId, reply.id, persist = true) {
                        if (f != null) it.copy(text = "Here's your image of **$imgPrompt**.", images = listOf(f.absolutePath), via = imgVia)
                        else it.copy(text = "I couldn't create that image right now. Tap Retry in a moment.", error = true)
                    }
                    refreshLibrary()
                    return@launch
                }

                var sources: List<Source> = emptyList()
                if (user.text.isNotBlank() && LiveTools.detect(user.text).any { plugOn(it.plug) }) {
                    val asks = LiveTools.detect(user.text).filter { plugOn(it.plug) }
                    status = when {
                        asks.any { it is LiveTools.Ask.Audit } -> "Auditing the site… (up to a minute)"
                        asks.any { it is LiveTools.Ask.Read } -> "Reading the page…"
                        asks.any { it is LiveTools.Ask.Repo } -> "Reading the repo…"
                        asks.any { it.plug == "grammar" } -> "Checking grammar…"
                        asks.any { it.plug == "translate" } -> "Translating…"
                        asks.any { it.plug == "memes" } -> "Making the meme…"
                        asks.any { it.plug == "qr" || it.plug == "chart" || it.plug == "avatars" } -> "Drawing it…"
                        asks.any { it.plug == "math" } -> "Calculating…"
                        asks.any { it.plug == "route" || it.plug == "places" } -> "Checking the map…"
                        asks.any { it.plug == "trivia" } -> "Getting quiz questions…"
                        else -> "Checking live data…"
                    }
                    sources = LiveTools.run(user.text) { plugOn(it) }
                }
                if (user.text.isNotBlank() && (webToggle || persona.alwaysSearch || PromptBuilder.wantsSearch(user.text))) {
                    status = "Searching the web…"
                    sources = (sources + WebSearch.search(user.text)).distinctBy { it.url }.take(9)
                }
                status = if (deep) "Thinking longer…" else "Thinking…"

                val project = projects.firstOrNull { it.id == thread.projectId }
                // Retrieval query = this message + the previous user message, so follow-ups ("explain more") still
                // find the right textbook pages. Runs off the main thread (the packs are large).
                val prevUser = thread.messages.lastOrNull { it.role == "user" && it.id != user.id }?.text.orEmpty()
                val (kMax, kBudget) = Knowledge.budgetFor(persona.id)
                val picked = withContext(Dispatchers.Default) {
                    Knowledge.pick(knowledge, user.text + " " + prevUser.take(300), Knowledge.packsFor(persona.id, user.text + " " + prevUser.take(300)), kMax, kBudget)
                }
                val system = PromptBuilder.system(
                    persona = persona,
                    name = aboutName,
                    about = listOf(aboutWork, aboutMore).filter { it.isNotBlank() }.joinToString(". "),
                    style = style,
                    memories = if (memoryOn) memories.map { it.text } else emptyList(),
                    projectInstructions = project?.instructions,
                    sources = sources,
                    today = SimpleDateFormat("EEEE d MMMM yyyy", Locale.ENGLISH).format(Date()),
                    vibe = threads.firstOrNull { it.id == threadId }?.vibe ?: thread.vibe,
                    knowledge = picked,
                    crisis = crisis,
                    heat = heat
                )
                val history = threads.firstOrNull { it.id == threadId }?.messages.orEmpty()
                    .filter { it.id != reply.id && !it.error }
                    .takeLast(24)
                val msgs = buildList {
                    add(ChatEngine.Msg("system", system))
                    history.forEach { m ->
                        val content = buildString {
                            append(m.text)
                            if (m.fileName != null) {
                                append("\n\n[Attached file: ").append(m.fileName).append("]")
                                m.fileText?.let { append("\n").append(it) }
                            }
                        }.ifBlank { if (m.images.isNotEmpty()) "What is in this image?" else "…" }
                        val imgs = if (m.id == user.id) m.images.mapNotNull { Media.base64Jpeg(it) } else emptyList()
                        add(ChatEngine.Msg(m.role, content, imgs))
                    }
                }
                val result = engine.complete(msgs, persona.temperature, gateway, deep) { text, thinking ->
                    if (text.isNotEmpty()) status = ""
                    updateMsg(threadId, reply.id) { it.copy(text = text, reasoning = thinking) }
                }
                if (result == null) {
                    updateMsg(threadId, reply.id, persist = true) {
                        it.copy(
                            text = "All free AI engines are busy or unreachable right now. Check your internet, then tap " +
                                "**Retry**. Settings → Customize → Connect → Test all engines shows which ones work.",
                            error = true
                        )
                    }
                } else {
                    updateMsg(threadId, reply.id, persist = true) {
                        it.copy(
                            text = result.text, reasoning = result.reasoning, ms = result.ms, sources = sources,
                            via = if (autoMode || personaOverride != null) "${persona.emoji} ${persona.name} · ${result.via}" else result.via
                        )
                    }
                    if (autoSpeak) speaker.speak(result.text)
                }
            } finally {
                streaming = false
                status = ""
                threads.firstOrNull { it.id == threadId }?.let { store.saveThread(it); markDirty(it.id) }
            }
        }
    }

    // ------------------------------------------------------------------ memory

    fun addMemory(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty() || memories.any { it.text.equals(clean, ignoreCase = true) }) return false
        memories.add(0, Memory(UUID.randomUUID().toString(), clean, System.currentTimeMillis()))
        store.saveMemories(memories)
        return true
    }

    // ------------------------------------------------------------------ vibes & heat

    fun clearVibe() {
        current?.let { replace(it.copy(vibe = "")) }
    }

    fun setHeatPref(v: String) { heat = v; store.putStr("heat", v) }

    fun deleteMemory(id: String) {
        memories.removeAll { it.id == id }
        store.saveMemories(memories)
    }

    fun clearMemories() {
        memories.clear()
        store.saveMemories(memories)
    }

    // ------------------------------------------------------------------ projects

    fun createProject(name: String, emoji: String, instructions: String): Project {
        val p = Project(UUID.randomUUID().toString(), name.ifBlank { "New project" }, emoji.ifBlank { "📁" }, instructions, System.currentTimeMillis())
        projects.add(0, p)
        store.saveProjects(projects)
        return p
    }

    fun updateProject(p: Project) {
        val i = projects.indexOfFirst { it.id == p.id }
        if (i >= 0) projects[i] = p
        store.saveProjects(projects)
    }

    fun deleteProject(id: String) {
        projects.removeAll { it.id == id }
        store.saveProjects(projects)
        threads.filter { it.projectId == id }.forEach { replace(it.copy(projectId = null)) }
    }

    // ------------------------------------------------------------------ settings

    fun saveInstructions(name: String, work: String, more: String, styleText: String) {
        aboutName = name; aboutWork = work; aboutMore = more; style = styleText
        store.putStr("about_name", name); store.putStr("about_work", work)
        store.putStr("about_more", more); store.putStr("style", styleText)
    }

    fun setGatewayPref(id: String) { gateway = id; store.putStr("gateway", id) }

    /** Engine Status: pings every ready engine in parallel and records ✅/❌ and speed. */
    fun testEngines() {
        if (testingEngines) return
        testingEngines = true
        Gateways.all.forEach { g -> engineStatus[g.id] = if (engine.ready(g)) "…" else "needs a key" }
        viewModelScope.launch {
            try {
                Gateways.all.filter { engine.ready(it) }.map { g ->
                    async {
                        val (ok, ms) = engine.ping(g)
                        engineStatus[g.id] = if (ok) "✅ ${"%.1f".format(ms / 1000.0)} s" else "❌ no answer"
                    }
                }.awaitAll()
            } finally {
                testingEngines = false
            }
        }
    }

    // ------------------------------------------------------------------ backup

    var backupMessage by mutableStateOf<String?>(null)

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { Backup.export(getApplication<Application>(), store, uri) }
            backupMessage = if (r == null) "Backup failed. Try another location." else "Backed up ${r.chats} chats and ${r.files} files ✓"
            if (r != null) store.putStr("last_backup", System.currentTimeMillis().toString())
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { Backup.restore(getApplication<Application>(), store, uri) }
            if (r == null) {
                backupMessage = "That file isn't a MAGIN X backup."
            } else {
                threads.clear(); threads.addAll(store.loadThreads())
                threads.forEach { markDirty(it.id) }
                memories.clear(); memories.addAll(store.loadMemories())
                projects.clear(); projects.addAll(store.loadProjects())
                refreshLibrary()
                backupMessage = "Restored ${r.chats} chats and ${r.files} files ✓"
            }
        }
    }

    fun lastBackupLabel(): String {
        val t = store.str("last_backup").toLongOrNull() ?: return "Never"
        val days = ((System.currentTimeMillis() - t) / 86_400_000L).toInt()
        return when (days) { 0 -> "Today"; 1 -> "Yesterday"; else -> "$days days ago" }
    }

    fun dismissCrash() {
        crashReport = null
        runCatching { File(getApplication<Application>().filesDir, "crash.txt").delete() }
    }
    fun setDeepPref(v: Boolean) { deep = v; store.putBool("deep", v) }
    fun setMemoryPref(v: Boolean) { memoryOn = v; store.putBool("memory_on", v) }
    fun setAutoSpeakPref(v: Boolean) { autoSpeak = v; store.putBool("auto_speak", v) }
    fun setVoicePref(id: String) { voiceChoice = id; store.putStr("voice_preset", id) }
    fun previewVoice(p: VoicePreset) = speaker.speak(p.sample, p)
    fun setKey(name: String, value: String) { store.putStr("key_$name", value.trim()) }
    fun userKey(name: String): String = store.str("key_$name")

    // ------------------------------------------------------------------ library & images

    fun refreshLibrary() {
        library.clear()
        library.addAll(store.library())
    }

    fun toggleFavorite(path: String) {
        val f = store.favorites().toMutableSet()
        if (!f.add(path)) f.remove(path)
        store.setFavorites(f)
        refreshLibrary()
    }

    fun isFavorite(path: String): Boolean = path in store.favorites()

    fun deleteLibraryItem(path: String) {
        File(path).delete()
        refreshLibrary()
    }

    /** Last photo-template run, so Retry / Regenerate on the Images screen repeat the edit. */
    var lastEdit by mutableStateOf<Pair<String, String>?>(null)

    /**
     * Edits the user's photo: Pollinations image-edit models first (keeps the real face), then a fallback that
     * asks a vision model to describe the photo and draws the style from that description.
     */
    private suspend fun photoEdit(photo: String, instruction: String, aspect: ImageGen.Aspect): Pair<File?, String> {
        val key = keyFor("POLLINATIONS_API_KEY")
        ImageGen.edit(File(photo), instruction, aspect, key, store.imagesDir)?.let { (f, model) -> return f to "Pollinations · $model" }
        val b64 = Media.base64Jpeg(photo, 768) ?: return null to ""
        val described = engine.complete(
            listOf(
                ChatEngine.Msg(
                    "system",
                    "You describe photos for an illustrator. In one paragraph under 90 words describe only what is visible: " +
                        "apparent age range, hair, skin tone, facial hair, glasses, expression, clothing and colours, pose, background. " +
                        "No names, no guesses about identity, no opinions."
                ),
                ChatEngine.Msg("user", "Describe this photo.", listOf(b64))
            ),
            0.2, "auto", false
        ) { _, _ -> }?.text?.trim()?.take(700)
        if (described.isNullOrBlank()) return null to ""
        val f = ImageGen.generate("$instruction The subject: $described", aspect, key, store.imagesDir, keyFor("CLOUDFLARE_API_TOKEN") to keyFor("CLOUDFLARE_ACCOUNT_ID"))
        return f to "Pollinations · flux (styled from a description)"
    }

    fun editPhoto(photo: String, instruction: String, aspect: ImageGen.Aspect) {
        if (imageBusy) return
        imageBusy = true
        imageError = null
        lastEdit = photo to instruction
        viewModelScope.launch {
            val (f, _) = photoEdit(photo, instruction, aspect)
            imageBusy = false
            if (f == null) imageError = "Couldn't restyle your photo. Check your internet and try again."
            else lastImage = f.absolutePath
            refreshLibrary()
        }
    }

    fun generateImage(prompt: String, aspect: ImageGen.Aspect) {
        if (imageBusy || prompt.isBlank()) return
        imageBusy = true
        imageError = null
        lastEdit = null
        viewModelScope.launch {
            val (f, _) = makeImage(prompt, aspect)
            imageBusy = false
            if (f == null) imageError = "Couldn't create the image. Try again in a moment."
            else lastImage = f.absolutePath
            refreshLibrary()
        }
    }

    /** Coil model for a template preview: bundled asset, else a preview made on this phone, else null (fallback tile). */
    fun previewModel(t: Template): Any? {
        if (previewTick < 0) return null
        if (t.id in assetPreviews) return "file:///android_asset/tpl/${t.id}.jpg"
        val f = File(store.previewDir, "${t.id}.jpg")
        return if (f.exists() && f.length() > 2_000) f else null
    }

    /** Renders missing previews one at a time (the free endpoint allows about one request at a time). */
    fun fillPreviews() {
        if (previewJob?.isActive == true) return
        previewJob = viewModelScope.launch {
            var failures = 0
            for (t in Templates.all) {
                if (failures >= 3) break
                if (previewModel(t) != null) continue
                val f = ImageGen.preview(t.prompt, t.seed, keyFor("POLLINATIONS_API_KEY"), File(store.previewDir, "${t.id}.jpg"))
                if (f == null) failures++ else { failures = 0; previewTick++ }
            }
        }
    }

    fun stopPreviews() { previewJob?.cancel() }

    /** Starts a new chat with a library file attached. */
    fun askAbout(item: LibItem) {
        newChat()
        if (item.kind == "image") pendingPhotos.add(item.path) else pendingFile = File(item.path)
    }

    // ------------------------------------------------------------------ account (Firebase Google Auth) + Firestore chat backup

    val cloud = Cloud(BuildKeys.get("SUPABASE_URL"), BuildKeys.get("SUPABASE_ANON_KEY"))
    val cloudReady: Boolean get() = cloud.configured
    private val webClientId: String get() = BuildKeys.get("MX_GOOGLE_WEB_CLIENT_ID")
    private val installId: String = store.str("mx_install").ifBlank {
        UUID.randomUUID().toString().also { store.putStr("mx_install", it) }
    }

    private val firebaseReady: Boolean = runCatching {
        FirebaseApp.getApps(app).isNotEmpty() || FirebaseApp.initializeApp(app) != null
    }.getOrDefault(false)
    private val firebaseAuth: FirebaseAuth? = if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
    private val chatRepo: FirestoreChatRepository? = if (firebaseReady) runCatching { FirestoreChatRepository(app) }.getOrNull() else null

    var firebaseUser by mutableStateOf<FirebaseUser?>(firebaseAuth?.currentUser)
    val isSignedIn: Boolean get() = firebaseUser != null
    var authChecking by mutableStateOf(firebaseUser == null && firebaseReady)
    var authError by mutableStateOf<String?>(null)

    private var sessionToken: String? = store.str("mx_tok").takeIf { it.startsWith("mxs_") }
    val hasSupabaseSession: Boolean get() = sessionToken != null
    var account by mutableStateOf<MxAccount?>(buildAccount(firebaseUser))
    var signingIn by mutableStateOf(false)
    var syncing by mutableStateOf(false)
    var syncLabel by mutableStateOf(store.str("mx_sync_label"))
    var cloudChatCount by mutableIntStateOf(-1)
    /** One-shot message shown as a toast anywhere in the app. */
    var toast by mutableStateOf<String?>(null)
    var usageStats by mutableStateOf(store.bool("usage_stats", true))
    var hdImages by mutableStateOf(store.bool("hd_images", true))
    var announcement by mutableStateOf<Cloud.Announcement?>(null)

    /** Chats changed on this phone but not uploaded yet: id -> change counter (persisted as ids only). */
    private val dirty = HashMap<String, Int>().apply {
        store.str("mx_dirty").split(',').filter { it.isNotBlank() }.forEach { put(it, 0) }
    }
    private var pushJob: Job? = null
    private var firestoreObserveJob: Job? = null
    private var beatJob: Job? = null
    private var msgsSinceBeat = 0
    private var lastSync = 0L
    private var newSession = true
    private var activeSyncedUid: String? = null
    private var autoSignInAttempted = false

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        firebaseUser = user
        account = buildAccount(user)
        if (user == null) {
            activeSyncedUid = null
            stopCloudSync()
            threads.clear()
            currentId = null
            cloudChatCount = -1
        } else if (activeSyncedUid != user.uid) {
            onAuthenticatedUser(user)
        }
    }

    init {
        firebaseAuth?.addAuthStateListener(authStateListener)
        firebaseUser?.let { onAuthenticatedUser(it) }
    }

    private fun buildAccount(user: FirebaseUser?): MxAccount? {
        if (user == null) return null
        val email = user.email.orEmpty().ifBlank { store.str("mx_email") }
        val name = user.displayName.orEmpty().ifBlank { store.str("mx_name") }.ifBlank { email.substringBefore("@") }.ifBlank { "MAGIN X User" }
        val pic = user.photoUrl?.toString().orEmpty().ifBlank { store.str("mx_pic") }
        return MxAccount(email = email, name = name, picture = pic)
    }

    private fun onAuthenticatedUser(user: FirebaseUser) {
        val uid = user.uid
        activeSyncedUid = uid
        welcomeDone = true
        store.putBool("welcome_done", true)
        account = buildAccount(user)
        if (aboutName.isBlank()) {
            val firstName = account?.name?.substringBefore(' ')?.trim().orEmpty()
            if (firstName.isNotBlank()) saveInstructions(firstName, aboutWork, aboutMore, style)
        }
        val prevOwner = store.str("mx_owner_uid")
        if (prevOwner.isNotBlank() && prevOwner != uid) {
            threads.clear()
            store.deleteAllThreads()
            newChat()
            synchronized(dirty) { dirty.clear() }
            saveDirty()
        } else if (threads.isEmpty()) {
            threads.addAll(store.loadThreads())
        }
        store.putStr("mx_owner_uid", uid)
        startCloudSync(uid)
    }

    fun attemptAutoSignInOnLaunch() {
        if (autoSignInAttempted || firebaseUser != null || !firebaseReady) {
            authChecking = false
            return
        }
        autoSignInAttempted = true
        viewModelScope.launch {
            try {
                when (val g = GoogleAuth.attemptAutoSignIn(getApplication(), webClientId)) {
                    is GoogleAuth.Result.Token -> {
                        val user = firebaseAuth?.currentUser
                        if (user != null) {
                            firebaseUser = user
                            if (g.idToken.isNotBlank()) syncSupabaseSessionInBackground(g.idToken)
                        }
                    }
                    else -> Unit
                }
            } finally {
                authChecking = false
            }
        }
    }

    private fun saveDirty() { store.putStr("mx_dirty", synchronized(dirty) { dirty.keys.joinToString(",") }) }

    private fun markDirty(id: String) {
        if (firebaseUser == null && sessionToken == null) return
        synchronized(dirty) { dirty[id] = (dirty[id] ?: 0) + 1 }
        saveDirty()
        schedulePush(delayMs = 1200)
    }

    private fun markAllDirty() {
        synchronized(dirty) { threads.forEach { dirty[it.id] = (dirty[it.id] ?: 0) + 1 } }
        saveDirty()
    }

    private fun schedulePush(delayMs: Long = 1500) {
        pushJob?.cancel()
        pushJob = viewModelScope.launch {
            kotlinx.coroutines.delay(delayMs)
            if (firebaseUser == null && sessionToken == null) return@launch
            if (pushDirty()) setSynced()
        }
    }

    private fun setSynced() {
        syncLabel = "Backed up " + SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date())
        store.putStr("mx_sync_label", syncLabel)
    }

    private fun stopCloudSync() {
        pushJob?.cancel()
        pushJob = null
        firestoreObserveJob?.cancel()
        firestoreObserveJob = null
    }

    private fun startCloudSync(uid: String) {
        firestoreObserveJob?.cancel()
        val repo = chatRepo ?: return
        var initialSnapshotHandled = false
        val knownRemoteIds = HashSet<String>()

        firestoreObserveJob = viewModelScope.launch {
            repo.observeChats(uid)
                .catch { e ->
                    syncLabel = "Offline · chats cached on phone"
                    syncing = false
                }
                .collect { remoteThreads ->
                    cloudChatCount = remoteThreads.size
                    val remoteMap = remoteThreads.associateBy { it.id }
                    val busy = synchronized(dirty) { dirty.keys.toHashSet() }.apply {
                        if (streaming) currentId?.let { add(it) }
                    }
                    var changed = false

                    // 1. Apply newer or missing threads from Firestore
                    for (r in remoteThreads) {
                        if (r.id in busy) continue
                        val idx = threads.indexOfFirst { it.id == r.id }
                        if (idx < 0) {
                            threads.add(r)
                            store.saveThread(r)
                            changed = true
                        } else {
                            val local = threads[idx]
                            if (r.updated > local.updated || (local.messages.isEmpty() && r.messages.isNotEmpty())) {
                                threads[idx] = r
                                store.saveThread(r)
                                changed = true
                            }
                        }
                    }

                    // 2. Apply deletions from another device cleanly
                    if (initialSnapshotHandled) {
                        val removedIds = knownRemoteIds.filter { it !in remoteMap.keys && it !in busy }
                        for (remId in removedIds) {
                            if (currentId == remId) newChat()
                            if (threads.removeAll { it.id == remId }) {
                                store.deleteThread(remId)
                                changed = true
                            }
                        }
                    }

                    knownRemoteIds.clear()
                    knownRemoteIds.addAll(remoteMap.keys)

                    if (changed) {
                        val sorted = threads.sortedByDescending { it.updated }
                        threads.clear()
                        threads.addAll(sorted)
                    }

                    // 3. On initial connect, upload any local threads absent or strictly newer than Firestore
                    if (!initialSnapshotHandled) {
                        initialSnapshotHandled = true
                        var queuedUploads = 0
                        threads.forEach { local ->
                            val remote = remoteMap[local.id]
                            if (remote == null || local.updated > remote.updated) {
                                synchronized(dirty) { dirty[local.id] = (dirty[local.id] ?: 0) + 1 }
                                queuedUploads++
                            }
                        }
                        if (queuedUploads > 0) {
                            saveDirty()
                            schedulePush(delayMs = 200)
                        } else if (syncLabel.isBlank() || syncLabel.startsWith("Offline") || syncLabel.startsWith("Sync")) {
                            setSynced()
                        }
                    } else if (synchronized(dirty) { dirty.isEmpty() }) {
                        setSynced()
                    }
                    lastSync = System.currentTimeMillis()
                }
        }
    }

    /** Uploads every pending chat (or its deletion) to Firestore (+ optional Supabase mirror). */
    private suspend fun pushDirty(): Boolean {
        val uid = firebaseUser?.uid
        val repo = chatRepo
        val tok = sessionToken
        if (uid == null && tok == null) return false

        val pending = synchronized(dirty) { dirty.toMap() }
        if (pending.isEmpty()) return true

        for ((id, rev) in pending) {
            if (streaming && id == currentId) continue
            val t = threads.firstOrNull { it.id == id }
            if (uid != null && repo != null) {
                val res = if (t == null) repo.deleteChat(uid, id) else repo.upsertChat(uid, t)
                if (res.isFailure) return false
            }
            if (tok != null && cloud.configured) {
                val blob = t?.let { store.threadBlob(it) }
                withContext(Dispatchers.IO) {
                    if (blob == null) cloud.delete(tok, id, System.currentTimeMillis())
                    else cloud.put(tok, id, System.currentTimeMillis(), blob)
                }
            }
            synchronized(dirty) { if (dirty[id] == rev) dirty.remove(id) }
        }
        saveDirty()
        return true
    }

    /** Push local changes to Firestore immediately. Safe to call any time. */
    fun syncNow(quiet: Boolean = false) {
        val uid = firebaseUser?.uid ?: return
        if (syncing) return
        syncing = true
        if (!quiet) syncLabel = "Backing up…"
        viewModelScope.launch {
            try {
                if (firestoreObserveJob?.isActive != true) {
                    startCloudSync(uid)
                }
                val ok = pushDirty()
                lastSync = System.currentTimeMillis()
                if (ok) {
                    setSynced()
                } else {
                    syncLabel = "Offline · will back up when online"
                }
            } finally {
                syncing = false
            }
        }
    }

    private fun syncSupabaseSessionInBackground(idToken: String) {
        if (!cloud.configured) return
        viewModelScope.launch {
            when (val r = withContext(Dispatchers.IO) { cloud.signInWithGoogle(idToken) }) {
                is Cloud.SignIn.Ok -> {
                    sessionToken = r.token
                    store.putStr("mx_tok", r.token)
                    store.putStr("mx_email", r.account.email)
                    store.putStr("mx_name", r.account.name)
                    store.putStr("mx_pic", r.account.picture)
                    account = buildAccount(firebaseUser) ?: r.account
                    heartbeatOnce()
                }
                is Cloud.SignIn.Fail -> Unit
            }
        }
    }

    fun signInWithGoogle(activity: android.app.Activity) {
        if (signingIn) return
        if (!firebaseReady) {
            authError = "Cloud sign-in isn't configured in this build."
            toast = authError
            return
        }
        authError = null
        signingIn = true
        viewModelScope.launch {
            try {
                when (val g = GoogleAuth.signIn(activity, webClientId)) {
                    is GoogleAuth.Result.Cancelled -> Unit
                    is GoogleAuth.Result.Error -> {
                        authError = g.message
                        toast = g.message
                    }
                    is GoogleAuth.Result.Token -> {
                        val user = firebaseAuth?.currentUser
                        if (user != null) {
                            firebaseUser = user
                            onAuthenticatedUser(user)
                            markAllDirty()
                            syncNow()
                            if (g.idToken.isNotBlank()) syncSupabaseSessionInBackground(g.idToken)
                            val label = user.email?.takeIf { it.isNotBlank() } ?: "Google"
                            toast = "Signed in as $label. Your chats are now backed up."
                        } else {
                            authError = "Firebase authentication could not be completed. Please try again."
                            toast = authError
                        }
                    }
                }
            } finally {
                signingIn = false
            }
        }
    }

    private fun clearSessionData() {
        sessionToken = null
        account = null
        cloudChatCount = -1
        listOf("mx_tok", "mx_email", "mx_name", "mx_pic", "mx_since", "mx_dirty", "mx_sync_label").forEach { store.putStr(it, "") }
        synchronized(dirty) { dirty.clear() }
        syncLabel = ""
    }

    /** Signs out and returns to the mandatory Sign-In screen. Chats stay backed up in Firestore. */
    fun signOut() {
        if (firebaseUser == null && sessionToken == null) return
        val tok = sessionToken
        viewModelScope.launch {
            withContext(NonCancellable) {
                pushDirty()
                activeSyncedUid = null
                stopCloudSync()
                if (tok != null && cloud.configured) {
                    withContext(Dispatchers.IO) { cloud.logout(tok) }
                }
                GoogleAuth.signOut(getApplication())
                clearSessionData()
                threads.clear()
                currentId = null
                firebaseUser = null
                toast = "Signed out. Your chats stay backed up in your Google account."
            }
        }
    }

    /** Deletes the cloud chats in Firestore (+ optional Supabase account) and signs out. */
    fun deleteAccount() {
        val uid = firebaseUser?.uid ?: return
        val tok = sessionToken
        viewModelScope.launch {
            withContext(NonCancellable) {
                activeSyncedUid = null
                stopCloudSync()
                val deletedCloud = chatRepo?.deleteAllChats(uid)?.isSuccess == true
                if (tok != null && cloud.configured) {
                    withContext(Dispatchers.IO) { cloud.deleteAccount(tok) }
                }
                store.deleteAllThreads()
                store.putStr("mx_owner_uid", "")
                threads.clear()
                currentId = null
                GoogleAuth.signOut(getApplication())
                clearSessionData()
                firebaseUser = null
                toast = if (deletedCloud) {
                    "Your cloud chats have been deleted and you are signed out."
                } else {
                    "Signed out. Check your internet connection if cloud cleanup needs another try."
                }
            }
        }
    }

    fun setUsageStatsPref(v: Boolean) { usageStats = v; store.putBool("usage_stats", v) }
    fun setHdPref(v: Boolean) { hdImages = v; store.putBool("hd_images", v) }

    fun dismissAnnouncement() {
        announcement?.let { store.putStr("mx_ann_seen", it.id.toString()) }
        announcement = null
    }

    /** Called by MainActivity on start/stop: heartbeat every 2 min while open, sync when coming back. */
    fun onForeground(visible: Boolean) {
        beatJob?.cancel()
        if (!visible) {
            if (firebaseUser != null || sessionToken != null) {
                if (synchronized(dirty) { dirty.isNotEmpty() }) viewModelScope.launch { pushDirty() }
            }
            return
        }
        val uid = firebaseUser?.uid
        if (uid != null && (firestoreObserveJob?.isActive != true || System.currentTimeMillis() - lastSync > 45_000)) {
            syncNow(quiet = true)
        }
        beatJob = viewModelScope.launch {
            while (true) {
                heartbeatOnce()
                kotlinx.coroutines.delay(120_000)
            }
        }
    }

    private fun heartbeatOnce() {
        if (!cloud.configured || !usageStats) return
        val msgs = msgsSinceBeat
        msgsSinceBeat = 0
        val fresh = newSession
        newSession = false
        viewModelScope.launch {
            val ann = withContext(Dispatchers.IO) {
                cloud.heartbeat(
                    installId, sessionToken, BuildConfig.MX_LABEL, "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                    android.os.Build.VERSION.RELEASE ?: "", Locale.getDefault().toLanguageTag(), fresh, msgs, currentPersonaId
                )
            }
            if (ann != null && ann.id.toString() != store.str("mx_ann_seen")) announcement = ann
        }
    }

    /** "Report" on a reply (Play policy for AI apps): sends the reply + the prompt to the owner console. */
    fun reportMessage(msgId: String, reason: String) {
        val t = current ?: return
        val i = t.messages.indexOfFirst { it.id == msgId }
        if (i < 0) return
        val m = t.messages[i]
        val prompt = t.messages.take(i).lastOrNull { it.role == "user" }?.text.orEmpty()
        val body = "Reason: $reason\nPersona: ${t.persona}\nEngine: ${m.via}\n\nUser asked:\n${prompt.take(1500)}\n\nMAGIN X replied:\n${m.text.take(3500)}"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { cloud.report(installId, sessionToken, "reply", body, BuildConfig.MX_LABEL) }
            toast = if (ok) "Thanks, reported. The team will review it." else "Couldn't send the report. Check your internet."
        }
    }

    /** Best image engine available: FLUX HD (signed in) first, then the free Pollinations engines. */
    private suspend fun makeImage(prompt: String, aspect: ImageGen.Aspect): Pair<File?, String> {
        val tok = sessionToken
        if (tok != null && hdImages && cloud.configured) {
            val shape = when { aspect.w == aspect.h -> "square"; aspect.w < aspect.h -> "portrait"; else -> "landscape" }
            val hd = withContext(Dispatchers.IO) { cloud.hdImage(tok, prompt, shape) }
            if (hd is Cloud.Hd.Ok) {
                val f = File(store.imagesDir, "mx_hd_${System.currentTimeMillis()}.jpg")
                val saved = withContext(Dispatchers.IO) { runCatching { f.writeBytes(hd.bytes); f }.getOrNull() }
                if (saved != null) return saved to "${hd.model} · HD"
            }
        }
        val f = ImageGen.generate(prompt, aspect, keyFor("POLLINATIONS_API_KEY"), store.imagesDir, keyFor("CLOUDFLARE_API_TOKEN") to keyFor("CLOUDFLARE_ACCOUNT_ID"))
        return f to "Pollinations"
    }

    // ------------------------------------------------------------------ owner console (hidden)

    var ownerToken by mutableStateOf(store.str("mx_owner_tok").takeIf { it.startsWith("ost_") })
    var ownerData by mutableStateOf<org.json.JSONObject?>(null)
    var ownerBusy by mutableStateOf(false)
    var ownerError by mutableStateOf<String?>(null)

    fun ownerUnlock(passphrase: String, onOk: () -> Unit) {
        if (ownerBusy || passphrase.isBlank()) return
        ownerBusy = true
        ownerError = null
        viewModelScope.launch {
            val (tok, err) = withContext(Dispatchers.IO) { cloud.ownerLogin(passphrase.trim()) }
            ownerBusy = false
            if (tok != null) {
                ownerToken = tok
                store.putStr("mx_owner_tok", tok)
                onOk()
                ownerRefresh()
            } else ownerError = err
        }
    }

    fun ownerRefresh() {
        val tok = ownerToken ?: return
        ownerBusy = true
        viewModelScope.launch {
            val o = withContext(Dispatchers.IO) { cloud.ownerOverview(tok) }
            ownerBusy = false
            when {
                o == null -> ownerError = "No connection"
                o.has("error") -> { ownerError = o.optString("error"); ownerLockLocal() }
                else -> { ownerData = o; ownerError = null }
            }
        }
    }

    private fun ownerLockLocal() {
        ownerToken = null
        ownerData = null
        store.putStr("mx_owner_tok", "")
    }

    fun ownerLock() {
        val tok = ownerToken
        ownerLockLocal()
        if (tok != null) viewModelScope.launch(Dispatchers.IO) { cloud.ownerLogout(tok) }
    }

    fun ownerAnnounce(title: String, body: String, hours: Int) {
        val tok = ownerToken ?: return
        viewModelScope.launch {
            val err = withContext(Dispatchers.IO) { cloud.ownerAnnounce(tok, title.trim(), body.trim(), hours) }
            toast = err ?: "Announcement is live for every MAGIN X user"
            ownerRefresh()
        }
    }

    fun ownerEndAnnouncement(id: Long?) {
        val tok = ownerToken ?: return
        viewModelScope.launch { withContext(Dispatchers.IO) { cloud.ownerEndAnnouncement(tok, id) }; ownerRefresh() }
    }

    fun ownerReportDone(id: Long) {
        val tok = ownerToken ?: return
        viewModelScope.launch { withContext(Dispatchers.IO) { cloud.ownerReportDone(tok, id) }; ownerRefresh() }
    }

    override fun onCleared() {
        firebaseAuth?.removeAuthStateListener(authStateListener)
        stopCloudSync()
        speaker.shutdown()
        super.onCleared()
    }
}
