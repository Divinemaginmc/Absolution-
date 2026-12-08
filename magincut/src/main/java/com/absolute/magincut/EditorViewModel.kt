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
    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _export = MutableStateFlow(ExportState())
    val export: StateFlow<ExportState> = _export
    private var exportJob: Job? = null

    fun dismissExport() { if (!_export.value.running) _export.value = ExportState() }
    fun cancelExport() { exportJob?.cancel() }
    fun exportClip(clip: ClipEntity, destination: Uri) {
        if (_export.value.running || _busy.value) return
        _export.value = ExportState(running = true)
        exportJob = viewModelScope.launch {
            try {
                SingleClipExporter(getApplication()).export(clip, destination) { percent ->
                    _export.value = ExportState(running = true, progress = percent)
                }
                _export.value = ExportState(message = "Clip exported and verified. Open the file you selected to review it. Motion titles and other clips were not included.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                _export.value = ExportState(message = "Export cancelled. An empty or incomplete file may remain in the selected location.")
                throw e
            } catch (e: Exception) {
                _export.value = ExportState(message = e.message ?: "Export failed.")
            }
        }
    }

    fun dismissMessage() { _message.value = null }
    fun select(id: String) { _selectedId.value = id }
    fun open(id: String) { _selectedId.value = null; _projectId.value = id }
    fun home() { _projectId.value = null; _selectedId.value = null }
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

    fun importVideos(uris: List<Uri>) {
        val project = _projectId.value ?: return
        if (uris.isEmpty() || _busy.value) return
        _busy.value = true
        launchSafely {
            try {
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

    fun trimOneSecond(clipId: String) = launchSafely {
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            val range = SourceRange(clip.inUs, clip.outUs)
            require(range.durationUs > 1_000_000) { "Clip must be longer than one second to trim." }
            dao.updateClip(clip.copy(outUs = range.trimEnd(clip.outUs - 1_000_000).outUs))
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun layers(clipId: String) = dao.observeLayers(clipId)

    fun saveTitle(clipId: String, layerId: String?, text: String, preset: MotionPreset, placement: TitlePlacement) = launchSafely {
        val cleaned = text.trim()
        require(cleaned.isNotEmpty() && cleaned.length <= 160) { "Enter a title of up to 160 characters." }
        db.withTransaction {
            val clip = dao.clip(clipId) ?: error("The selected clip no longer exists.")
            val existing = layerId?.let { dao.layer(it) }
            if (layerId != null) {
                require(existing != null && existing.clipId == clipId) { "The selected title no longer exists." }
                dao.updateLayer(existing.copy(text = cleaned, preset = preset.name, placement = placement.name))
            } else {
                val next = (dao.layers(clipId).maxOfOrNull { it.zIndex } ?: -1) + 1
                dao.insertLayer(MotionLayerEntity(id(), clipId, cleaned, preset.name, placement.name, clip.inUs, clip.outUs, next))
            }
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun deleteTitle(clipId: String, layerId: String) = launchSafely {
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
            val layer = dao.layer(layerId) ?: return@withTransaction
            require(layer.clipId == clipId)
            dao.deleteLayer(layerId)
            dao.touch(clip.projectId, System.currentTimeMillis())
        }
    }

    fun splitAt(clipId: String, clipTimeUs: Long) = launchSafely {
        db.withTransaction {
            val clip = dao.clip(clipId) ?: return@withTransaction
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
