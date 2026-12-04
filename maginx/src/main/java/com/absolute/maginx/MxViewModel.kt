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
import com.absolute.maginx.ai.Speaker
import com.absolute.maginx.ai.Template
import com.absolute.maginx.ai.Templates
import com.absolute.maginx.ai.WebSearch
import android.net.Uri
import com.absolute.maginx.data.Backup
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.data.ChatThread
import com.absolute.maginx.data.LibItem
import com.absolute.maginx.data.Memory
import com.absolute.maginx.data.Project
import com.absolute.maginx.data.Source
import com.absolute.maginx.data.Store
import com.absolute.maginx.util.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Keys baked from .env(.example) via the secrets plugin; read by reflection so a missing field never breaks the build. */
object BuildKeys {
    fun get(name: String): String = runCatching {
        BuildConfig::class.java.getField(name).get(null) as? String
    }.getOrNull().orEmpty().trim()
}

class MxViewModel(app: Application) : AndroidViewModel(app) {

    val store = Store(app)
    private val engine = ChatEngine { name -> keyFor(name) }
    /** Chosen voice preset id ("auto" = matches the personality). Default: the Shadow Monarch voice. */
    var voiceChoice by mutableStateOf(store.str("voice_preset", "shadow"))
    val speaker = Speaker(app) { VoicePresets.resolve(voiceChoice, currentPersonaId) }
    val activeVoice: VoicePreset get() = VoicePresets.resolve(voiceChoice, currentPersonaId)

    val threads = mutableStateListOf<ChatThread>()
    val projects = mutableStateListOf<Project>()
    val memories = mutableStateListOf<Memory>()
    val library = mutableStateListOf<LibItem>()

    var currentId by mutableStateOf<String?>(null)
    var draftPersona by mutableStateOf(store.str("persona", "default"))
    var draftProject by mutableStateOf<String?>(null)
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
        threads.addAll(store.loadThreads())
        projects.addAll(store.loadProjects())
        memories.addAll(store.loadMemories())
        refreshLibrary()
    }

    val current: ChatThread? get() = threads.firstOrNull { it.id == currentId }

    val currentPersonaId: String get() = current?.persona ?: draftPersona

    fun keyFor(name: String): String = store.str("key_$name").trim().ifBlank { BuildKeys.get(name) }

    fun gatewayReady(id: String): Boolean = Gateways.byId(id)?.let { engine.ready(it) } ?: false

    // ------------------------------------------------------------------ navigation-ish

    fun finishWelcome() { welcomeDone = true; store.putBool("welcome_done", true) }

    fun newChat(projectId: String? = null) {
        stop()
        currentId = null
        draftProject = projectId
        draftPersona = store.str("persona", "default")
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
        if (persist) store.saveThread(t)
    }

    fun deleteThread(id: String) {
        if (currentId == id) newChat()
        threads.removeAll { it.id == id }
        store.deleteThread(id)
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
    fun regenerateAt(msgId: String, web: Boolean = false) {
        val t = current ?: return
        if (streaming) return
        val idx = t.messages.indexOfFirst { it.id == msgId }
        if (idx < 0) return
        val userIdx = (idx downTo 0).firstOrNull { t.messages[it].role == "user" } ?: return
        val trimmed = t.copy(messages = t.messages.take(userIdx + 1))
        replace(trimmed)
        if (web) webToggle = true
        runAssistant(trimmed, t.messages[userIdx], null, false)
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
        threads.clear()
        store.deleteAllThreads()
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
            current?.let { store.saveThread(it) }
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

    private fun runAssistant(thread: ChatThread, user: ChatMsg, memoryNote: String?, forceImage: Boolean) {
        val crisis = PromptBuilder.crisis(user.text)
        val reply = ChatMsg(
            id = UUID.randomUUID().toString(), role = "assistant", text = "", time = System.currentTimeMillis(),
            memoryNote = memoryNote, crisis = crisis
        )
        replace(thread.copy(messages = thread.messages + reply), persist = false)
        val threadId = thread.id
        val persona = Personas.byId(thread.persona)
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
                    val f = ImageGen.generate(imgPrompt, ImageGen.aspects[0], keyFor("POLLINATIONS_API_KEY"), store.imagesDir)
                    updateMsg(threadId, reply.id, persist = true) {
                        if (f != null) it.copy(text = "Here's your image of **$imgPrompt**.", images = listOf(f.absolutePath), via = "Pollinations · flux")
                        else it.copy(text = "I couldn't create that image right now. Tap Retry in a moment.", error = true)
                    }
                    refreshLibrary()
                    return@launch
                }

                var sources: List<Source> = emptyList()
                if (user.text.isNotBlank() && LiveTools.detect(user.text).any { plugOn(it.plug) }) {
                    status = "Checking live data…"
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
                        it.copy(text = result.text, reasoning = result.reasoning, via = result.via, ms = result.ms, sources = sources)
                    }
                    if (autoSpeak) speaker.speak(result.text)
                }
            } finally {
                streaming = false
                status = ""
                threads.firstOrNull { it.id == threadId }?.let { store.saveThread(it) }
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
        val f = ImageGen.generate("$instruction The subject: $described", aspect, key, store.imagesDir)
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
            val f = ImageGen.generate(prompt, aspect, keyFor("POLLINATIONS_API_KEY"), store.imagesDir)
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

    override fun onCleared() {
        speaker.shutdown()
        super.onCleared()
    }
}
