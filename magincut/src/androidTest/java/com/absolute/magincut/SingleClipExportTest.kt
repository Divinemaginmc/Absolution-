package com.absolute.magincut

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.export.SingleClipExporter
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class SingleClipExportTest {
    @Test fun exportsClippedMp4WithAudioToMediaStore() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val fixture = File(context.cacheDir, "fixture-video.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sample.mp4").use { input ->
            fixture.outputStream().use { output -> input.copyTo(output) }
        }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "magincut-test-${System.nanoTime()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val destination = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create test media")
        try {
            val clip = ClipEntity("c", "p", Uri.fromFile(fixture).toString(), "fixture", 500_000, 1_500_000, 0)
            // Default clip settings keep the plain export path; titles are exercised in isolation.
            withTimeout(90_000) { SingleClipExporter(context).export(clip, emptyList(), destination) { } }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, destination, null)
                var videoDurationUs = 0L
                var audioFound = false
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    when (format.getString(MediaFormat.KEY_MIME)) {
                        "video/avc" -> videoDurationUs = format.getLong(MediaFormat.KEY_DURATION)
                        "audio/mp4a-latm" -> audioFound = true
                    }
                }
                assertTrue("Expected approximately 1 second, got $videoDurationUs us", videoDurationUs in 700_000..1_300_000)
                assertTrue("Expected an AAC audio track", audioFound)
            } finally { extractor.release() }
        } finally {
            context.contentResolver.delete(destination, null, null)
            fixture.delete()
        }
    }
}
