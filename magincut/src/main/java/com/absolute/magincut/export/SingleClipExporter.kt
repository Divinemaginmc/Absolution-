package com.absolute.magincut.export

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.absolute.magincut.data.ClipEntity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Exports one clipped video. Text layers and other clips are deliberately not rendered yet. */
@UnstableApi
class SingleClipExporter(private val context: Context) {
    suspend fun export(clip: ClipEntity, destination: Uri, progress: (Int?) -> Unit) {
        require(clip.inUs >= 0 && clip.outUs > clip.inUs) { "Invalid clip range." }
        val temp = File.createTempFile("magincut-export-", ".mp4", context.cacheDir)
        var writingDestination = false
        try {
            val sourceHasAudio = withContext(Dispatchers.IO) { inspectSource(Uri.parse(clip.uri)) }
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.inUs / 1000).setEndPositionMs(clip.outUs / 1000).build()
            val item = MediaItem.Builder().setUri(Uri.parse(clip.uri)).setClippingConfiguration(clipping).build()
            render(EditedMediaItem.Builder(item).build(), temp, progress)
            progress(null) // Validation and destination copy do not have a reliable percentage.
            withContext(Dispatchers.IO) { validateFile(temp, sourceHasAudio) }
            // Do not touch the user's destination until rendering and local validation have succeeded.
            writingDestination = true
            withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                temp.inputStream().use { input ->
                    val output = resolver.openOutputStream(destination, "wt") ?: error("Could not open the selected destination.")
                    output.use {
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            it.write(buffer, 0, n)
                        }
                        it.flush()
                    }
                }
                resolver.openFileDescriptor(destination, "r")?.use { fd ->
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(fd.fileDescriptor)
                        validateTracks(extractor, sourceHasAudio)
                    } finally { extractor.release() }
                } ?: error("The saved file could not be reopened for verification.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val suffix = if (writingDestination) " The selected destination may contain an incomplete file; check it before using it."
                else " The selected destination may contain an empty file."
            throw IllegalStateException((e.message ?: "Export failed.") + suffix, e)
        } finally {
            temp.delete()
        }
    }

    private suspend fun render(item: EditedMediaItem, output: File, progress: (Int?) -> Unit) =
        withContext(Dispatchers.Main.immediate) {
            var transformer: Transformer? = null
            try {
                coroutineScope {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        var reporter: Job? = null
                        val listener = object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                reporter?.cancel()
                                if (continuation.isActive) continuation.resume(Unit)
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                reporter?.cancel()
                                if (continuation.isActive) continuation.resumeWithException(exportException)
                            }
                        }
                        val engine = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(listener).build()
                        transformer = engine
                        reporter = launch {
                            val holder = ProgressHolder()
                            while (true) {
                                val state = engine.getProgress(holder)
                                progress(if (state == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress else null)
                                delay(250)
                            }
                        }
                        continuation.invokeOnCancellation { reporter?.cancel() }
                        try { engine.start(item, output.absolutePath) }
                        catch (e: Exception) {
                            reporter?.cancel()
                            if (continuation.isActive) continuation.resumeWithException(e)
                        }
                    }
                }
            } finally {
                // Transformer is thread-confined; always stop it before deleting the output file.
                withContext(NonCancellable + Dispatchers.Main.immediate) { transformer?.cancel() }
            }
        }

    private fun inspectSource(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var video = false
            var audio = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                video = video || mime.startsWith("video/")
                audio = audio || mime.startsWith("audio/")
            }
            require(video) { "The source has no readable video track." }
            return audio
        } finally { extractor.release() }
    }

    private fun validateFile(file: File, expectAudio: Boolean) {
        require(file.isFile && file.length() > 0) { "Export produced no video file." }
        val extractor = MediaExtractor()
        try { extractor.setDataSource(file.absolutePath); validateTracks(extractor, expectAudio) }
        finally { extractor.release() }
    }

    private fun validateTracks(extractor: MediaExtractor, expectAudio: Boolean) {
        var video = false
        var audio = false
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (mime == "video/avc" && duration > 0) video = true
            if (mime == "audio/mp4a-latm" && duration > 0) audio = true
        }
        check(video) { "Export validation failed: no playable H.264 video track." }
        check(!expectAudio || audio) { "Export validation failed: audio is missing or not AAC." }
    }
}
