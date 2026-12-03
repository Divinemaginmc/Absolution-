package com.absolute.maginx

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.absolute.maginx.ai.ChatEngine
import com.absolute.maginx.ai.Gateways
import com.absolute.maginx.ai.ImageGen
import com.absolute.maginx.ai.Personas
import com.absolute.maginx.ai.PromptBuilder
import com.absolute.maginx.ai.Speaker
import com.absolute.maginx.ai.WebSearch
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.data.ChatThread
import com.absolute.maginx.data.LibItem
import com.absolute.maginx.data.Memory
import com.absolute.maginx.data.Project
import com.absolute.maginx.data.Source
import com.absolute.maginx.data.Store
import com.absolute.maginx.util.Media
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    val speaker = Speaker(app)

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

        var memoryNote: String? = null
        if (memoryOn) {
            PromptBuilder.memoryCommand(text)?.let { fact ->
                addMemory(fact)
                memoryNote = "Memory updated"
            }
        }
        val withUser = thread.copy(messages = thread.messages + user, updated = now)
        replace(withUser)
        runAssistant(withUser, user, memoryNote)
    }

    fun regenerate() {
        val t = current ?: return
        if (streaming) return
        val lastUser = t.messages.lastOrNull { it.role == "user" } ?: return
        val idx = t.messages.indexOfLast { it.id == lastUser.id }
        val trimmed = t.copy(messages = t.messages.take(idx + 1))
        replace(trimmed)
        runAssistant(trimmed, lastUser, null)
    }

    private fun updateMsg(threadId: String, msgId: String, persist: Boolean = false, f: (ChatMsg) -> ChatMsg) {
        val t = threads.firstOrNull { it.id == threadId } ?: return
        replace(t.copy(messages = t.messages.map { if (it.id == msgId) f(it) else it }, updated = System.currentTimeMillis()), persist)
    }

    private fun runAssistant(thread: ChatThread, user: ChatMsg, memoryNote: String?) {
        val reply = ChatMsg(id = UUID.randomUUID().toString(), role = "assistant", text = "", time = System.currentTimeMillis(), memoryNote = memoryNote)
        replace(thread.copy(messages = thread.messages + reply), persist = false)
        val threadId = thread.id
        val persona = Personas.byId(thread.persona)
        streaming = true
        job = viewModelScope.launch {
            try {
                val imgPrompt = if (imageMode && user.text.isNotBlank()) user.text else PromptBuilder.imagePrompt(user.text)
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
                if (user.text.isNotBlank() && (webToggle || persona.alwaysSearch || PromptBuilder.wantsSearch(user.text))) {
                    status = "Searching the web…"
                    sources = WebSearch.search(user.text)
                }
                status = if (deep) "Thinking longer…" else "Thinking…"

                val project = projects.firstOrNull { it.id == thread.projectId }
                val system = PromptBuilder.system(
                    persona = persona,
                    name = aboutName,
                    about = listOf(aboutWork, aboutMore).filter { it.isNotBlank() }.joinToString(". "),
                    style = style,
                    memories = if (memoryOn) memories.map { it.text } else emptyList(),
                    projectInstructions = project?.instructions,
                    sources = sources,
                    today = SimpleDateFormat("EEEE d MMMM yyyy", Locale.ENGLISH).format(Date())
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
                        it.copy(text = "All free AI engines are busy right now. Tap **Retry** in a few seconds.", error = true)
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

    fun addMemory(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || memories.any { it.text.equals(clean, ignoreCase = true) }) return
        memories.add(0, Memory(UUID.randomUUID().toString(), clean, System.currentTimeMillis()))
        store.saveMemories(memories)
    }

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
    fun setDeepPref(v: Boolean) { deep = v; store.putBool("deep", v) }
    fun setMemoryPref(v: Boolean) { memoryOn = v; store.putBool("memory_on", v) }
    fun setAutoSpeakPref(v: Boolean) { autoSpeak = v; store.putBool("auto_speak", v) }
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

    fun generateImage(prompt: String, aspect: ImageGen.Aspect) {
        if (imageBusy || prompt.isBlank()) return
        imageBusy = true
        imageError = null
        viewModelScope.launch {
            val f = ImageGen.generate(prompt, aspect, keyFor("POLLINATIONS_API_KEY"), store.imagesDir)
            imageBusy = false
            if (f == null) imageError = "Couldn't create the image. Try again in a moment."
            else lastImage = f.absolutePath
            refreshLibrary()
        }
    }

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
