package com.absolute.magincut

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.CutDatabase
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.data.ProjectEntity
import com.absolute.magincut.export.SingleClipExporter
import com.absolute.magincut.motion.MotionPreset
import com.absolute.magincut.motion.TitlePlacement
import com.absolute.magincut.timeline.SourceRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ExportState(val running: Boolean = false, val progress: Int? = null, val message: String? = null)

/** Color filters offered by the clip filter tool; the exporter maps these to media3 effects. */
val ClipFilters = listOf("NONE", "MONO", "VIVID", "WARM", "COOL", "SOFT")

fun clipFilterLabel(name: String): String = when (name) {
    "MONO" -> "Mono"
    "VIVID" -> "Vivid"
    "WARM" -> "Warm"
    "COOL" -> "Cool"
    "SOFT" -> "Soft"
    else -> "None"
}

private const val HISTORY_LIMIT = 50

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val db = CutDatabase.get(application)
    private val dao = db.dao()
    val projects = dao.projects().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _projectId = MutableStateFlow<String?>(null)
    val projectId: StateFlow<String?> = _projectId
    val clips = _projectId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.clips(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Titles on every clip of the open project, for the multitrack timeline. */
    val allLayers = _projectId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.observeProjectLayers(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _export = MutableStateFlow(ExportState())
    val export: StateFlow<ExportState> = _export
    private var exportJob: Job? = null
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo

    /** A full copy of the project's clips and titles, taken before each mutating edit. */
    private data class Snapshot(val clips: List<ClipEntity>, val layers: Map<String, List<MotionLayerEntity>>)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    private fun refreshHistory() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        refreshHistory()
    }

    private fun pushHistory(before: Snapshot) {
        undoStack.addLast(before)
        while (undoStack.size > HISTORY_LIMIT) undoStack.removeFirst()
        redoStack.clear()
        refreshHistory()
    }

    private suspend fun snapshotOf(projectId: String): Snapshot {
        val clips = dao.clipsOnce(projectId)
        val layers = clips.associate { clip -> clip.id to dao.layers(clip.id) }
        return Snapshot(clips, layers)
    }

    private suspend fun restore(projectId: String, snapshot: Snapshot) {
        db.withTransaction {
            dao.clearClips(projectId)
            snapshot.clips.forEach { dao.insertClip(it) }
            snapshot.layers.values.forEach { list -> list.forEach { dao.insertLayer(it) } }
        }
    }

    /** Runs one mutating edit inside a single undo step; failures roll back without history noise. */
    private fun edit(block: suspend (projectId: String) -> Unit) = launchSafely {
        val projectId = _projectId.value ?: error("Open a project first.")
        val before = snapshotOf(projectId)
        block(projectId)
        pushHistory(before)
    }

    fun undo() = launchSafely {
        val projectId = _projectId.value ?: return@launchSafely
        if (undoStack.isEmpty()) return@launchSafely
        val current = snapshotOf(projectId)
        val target = undoStack.removeLast()
        restore(projectId, target)
        redoStack.addLast(current)
        while (redoStack.size > HISTORY_LIMIT) redoStack.removeFirst()
        refreshHistory()
    }

    fun redo() = launchSafely {
        val projectId = _projectId.value ?: return@launchSafely
        if (redoStack.isEmpty()) return@launchSafely
        val current = snapshotOf(projectId)
        val target = redoStack.removeLast()
        restore(projectId, target)
        undoStack.addLast(current)
        while (undoStack.size > HISTORY_LIMIT) undoStack.removeFirst()
        refreshHistory()
    }

    fun dismissExport() { if (!_export.value.running) _export.value = ExportState() }
    fun cancelExport() { exportJob?.cancel() }
    fun exportClip(clip: ClipEntity, destination: Uri) {
        if (_export.value.running || _busy.value) return
        _export.value = ExportState(running = true)
        exportJob = viewModelScope.launch {
            try {
                val titleLayers = dao.layers(clip.id)
                SingleClipExporter(getApplication()).export(clip, titleLayers, destination) { percent ->
                    _export.value = ExportState(running = true, progress = percent)
                }
                val titleNote = if (titleLayers.isEmpty()) "This clip has no titles."
                    else "Motion titles were burned into the video."
                _export.value = ExportState(message = "Clip exported and verified. Open the file you selected to review it. $titleNote")
            } catch (e: kotlinx.coroutines.CancellationException) {
                _export.value = ExportState(message = "Export cancelled. An empty or incomplete file may remain in the selected location.")
                throw e
            } catch (e: Exception) {
                _export.value = ExportState(message = e.message ?: "Export failed.")
            }
        }
    }

    fun dismissMessage() { _message.value = null }
    fun info(text: String) { _message.value = text }
    fun select(id: String) { _selectedId.value = id }
    fun open(id: String) { clearHistory(); _selectedId.value = null; _projectId.value = id }
    fun home() { clearHistory(); _projectId.value = null; _selectedId.value = null }
    private fun id() = UUID.randomUUID().toString()
    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { _message.value = e.message ?: "Something went wrong. Please try again." }
        }
    }

    fun createProject() = launchSafely {
        val project = ProjectEntity(id(), "Untitled project", System.currentTimeMillis())
        dao.insertProject(project)
        open(project.id)
    }

    fun deleteProject(projectId: String) = launchSafely { dao.deleteProject(projectId) }

    fun renameProject(projectId: String, name: String) = launchSafely {
        val cleaned = name.trim()
        require(cleaned.isNotEmpty()) { "Enter a project name." }
        dao.renameProject(projectId, cleaned.take(60))
        dao.touch(projectId, System.currentTimeMillis())
    }

    fun importVideos(uris: List<Uri>) {
        if (uris.isEmpty() || _busy.value) return
        _busy.value = true
        launchSafely {
            try {
                // Importing from the home screen starts a project first, so picked videos always have a home.
                val project = _projectId.value ?: run {
                    val created = ProjectEntity(id(), "Untitled project", System.currentTimeMillis())
                    dao.insertProject(created)
                    _selectedId.value = null
                    _projectId.value = created.id
                    created.id
                }
                val before = snapshotOf(project)
                var imported = 0
                val failures = mutableListOf<String>()
                for (uri in uris.distinct()) {
                    try {
                        val clip = withContext(Dispatchers.IO) { readVideo(uri, project) }
                        db.withTransaction {
                            val position = dao.maxPosition(project) + 1
                            dao.insertClip(clip.copy(position = position))
                            dao.touch(project, System.currentTimeMillis())
                        }
                        imported++
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { failures.add(e.message ?: "Unable to read a video") }
                }
                if (imported > 0) pushHistory(before)
                if (failures.isNotEmpty()) _message.value = "Imported $imported. ${failures.size} file(s) could not be imported: ${failures.first()}"
            } finally { _busy.value = false }
        }
    }

    private fun readVideo(uri: Uri, projectId: String): ClipEntity {
        val resolver = getApplication<Application>().contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: "Video"
        val retriever = MediaMetadataRetriever()
        val durationMs = try {
            retriever.setDataSource(getApplication(), uri)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            require(hasVideo && duration != null && duration > 0 && duration <= Long.MAX_VALUE / 1000) {
                "$name is not a supported video with a readable duration."
            }
            duration
        } finally { retriever.release() }
        // Do not save clips whose provider does not permit durable read access.
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return ClipEntity(id(), projectId, uri.toString(), name, 0, durationMs * 1000, 0)
    }

    private suspend fun mutateClip(clipId: String, transform: (ClipEntity) -> ClipEntity) {
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            dao.updateClip(transform(clip))
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun trimOneSecond(clipId: String) = edit {
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            val range = SourceRange(clip.inUs, clip.outUs)
            require(range.durationUs > 1_000_000) { "Clip must be longer than one second to trim." }
            dao.updateClip(clip.copy(outUs = range.trimEnd(clip.outUs - 1_000_000).outUs))
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    /** Removes everything before (keepLeft) or after the playhead inside one clip. */
    fun deleteSide(clipId: String, clipTimeUs: Long, keepLeft: Boolean) = edit { projectId ->
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            require(clip.projectId == projectId)
            val range = SourceRange(clip.inUs, clip.outUs)
            // Keep cuts aligned to milliseconds, the precision of Media3 clipping.
            val offset = (clipTimeUs / 1000) * 1000
            require(offset > 0 && offset < range.durationUs) { "Move the playhead inside the clip first." }
            val updated = if (keepLeft) clip.copy(outUs = clip.inUs + offset)
                else clip.copy(inUs = clip.inUs + offset)
            dao.updateClip(updated)
            dao.touch(projectId, System.currentTimeMillis())
        }
    }

    fun duplicateClip(clipId: String) = edit { projectId ->
        db.withTransaction {
            val clip = dao.clip(clipId) ?: error("The selected clip no longer exists.")
            require(clip.projectId == projectId)
            val clips = dao.clipsOnce(projectId)
            require(clips.any { it.id == clipId }) { "The selected clip no longer exists." }
            dao.shiftAfter(projectId, clip.position)
            val copy = clip.copy(id = id(), position = clip.position + 1)
            dao.insertClip(copy)
            dao.layers(clipId).forEach { layer -> dao.insertLayer(layer.copy(id = id(), clipId = copy.id)) }
            dao.touch(projectId, System.currentTimeMillis())
        }
    }

    fun deleteClip(clipId: String) = edit { projectId ->
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            require(clip.projectId == projectId)
            dao.deleteClip(clipId)
            dao.touch(projectId, System.currentTimeMillis())
        }
        if (_selectedId.value == clipId) _selectedId.value = null
    }

    /** Moves the selected clip one slot left (delta -1) or right (+1) in the sequence. */
    fun moveClip(clipId: String, delta: Int) = edit { projectId ->
        db.withTransaction {
            val clips = dao.clipsOnce(projectId)
            val from = clips.indexOfFirst { it.id == clipId }
            require(from >= 0) { "The selected clip no longer exists." }
            val to = from + delta
            if (to < 0 || to >= clips.size) return@withTransaction
            val reordered = clips.toMutableList().apply { val item = removeAt(from); add(to, item) }
            reordered.forEachIndexed { index, clip -> if (clip.position != index) dao.updateClip(clip.copy(position = index)) }
            dao.touch(projectId, System.currentTimeMillis())
        }
    }

    fun setSpeed(clipId: String, speed: Float) = edit {
        require(speed in 0.25f..4f) { "Speed must be between 0.25x and 4x." }
        mutateClip(clipId) { it.copy(speed = speed) }
    }

    fun setVolume(clipId: String, volume: Float) = edit {
        require(volume in 0f..1f) { "Volume must be between 0% and 100%." }
        mutateClip(clipId) { it.copy(volume = volume) }
    }

    fun setRotate(clipId: String, rotate: Int) = edit {
        val normalized = ((rotate % 360) + 360) % 360
        require(normalized == 0 || normalized == 90 || normalized == 180 || normalized == 270) {
            "Rotation must be a quarter turn."
        }
        mutateClip(clipId) { it.copy(rotate = normalized) }
    }

    fun setFilter(clipId: String, filter: String) = edit {
        require(filter in ClipFilters) { "Unknown filter." }
        mutateClip(clipId) { it.copy(filter = filter) }
    }

    fun layers(clipId: String) = dao.observeLayers(clipId)

    fun saveTitle(
        clipId: String,
        layerId: String?,
        text: String,
        preset: MotionPreset,
        placement: TitlePlacement,
        startOffsetUs: Long,
        durationUs: Long,
    ) = edit { _ ->
        val cleaned = text.trim()
        require(cleaned.isNotEmpty() && cleaned.length <= 160) { "Enter a title of up to 160 characters." }
        db.withTransaction {
            val clip = dao.clip(clipId) ?: error("The selected clip no longer exists.")
            var start = (clip.inUs + startOffsetUs.coerceAtLeast(0L)).coerceIn(clip.inUs, clip.outUs)
            var end = (start + durationUs.coerceAtLeast(0L)).coerceAtMost(clip.outUs)
            if (end <= start) { start = clip.inUs; end = clip.outUs }
            val existing = layerId?.let { dao.layer(it) }
            if (layerId != null) {
                require(existing != null && existing.clipId == clipId) { "The selected title no longer exists." }
                dao.updateLayer(
                    existing.copy(
                        text = cleaned, preset = preset.name, placement = placement.name,
                        startUs = start, endUs = end,
                    )
                )
            } else {
                val next = (dao.layers(clipId).maxOfOrNull { it.zIndex } ?: -1) + 1
                dao.insertLayer(MotionLayerEntity(id(), clipId, cleaned, preset.name, placement.name, start, end, next))
            }
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun deleteTitle(clipId: String, layerId: String) = edit { projectId ->
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            require(clip.projectId == projectId)
            val layer = dao.layer(layerId) ?: return@withTransaction
            require(layer.clipId == clipId)
            dao.deleteLayer(layerId)
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun splitAt(clipId: String, clipTimeUs: Long) = edit { projectId ->
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            require(clip.projectId == projectId)
            val range = SourceRange(clip.inUs, clip.outUs)
            require(range.durationUs >= 2_000) { "Clip is too short to split." }
            // Keep cuts aligned to milliseconds, the precision of Media3 clipping.
            val offset = (clipTimeUs / 1000) * 1000
            require(offset > 0 && offset < range.durationUs) { "Move the playhead inside the clip before splitting." }
            val (left, right) = range.splitAt(offset)
            dao.shiftAfter(clip.projectId, clip.position)
            dao.updateClip(clip.copy(outUs = left.outUs))
            val rightId = id()
            dao.insertClip(clip.copy(id = rightId, inUs = right.inUs, outUs = right.outUs, position = clip.position + 1))
            // Each half owns its layers, but source-relative bounds keep the animation phase continuous.
            dao.layers(clipId).forEach { layer -> dao.insertLayer(layer.copy(id = id(), clipId = rightId)) }
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }
}
