package com.example.ui.chat

import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.MemeFeed
import com.example.data.MemeItem

/**
 * TURBO image loader for chat + meme picker: animated GIFs, video frames, a big shared disk cache,
 * 25 % RAM cache and the meme feed's high-parallelism OkHttp client (20 connections per host
 * instead of OkHttp's default 5 — so a grid of i.redd.it thumbnails loads all at once).
 */
object ChatImages {
    @Volatile private var loader: ImageLoader? = null

    fun loader(context: Context): ImageLoader = loader ?: synchronized(this) {
        loader ?: ImageLoader.Builder(context.applicationContext)
            .okHttpClient { MemeFeed.client }
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache { MemoryCache.Builder(context.applicationContext).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.applicationContext.cacheDir.resolve("chat_images"))
                    .maxSizeBytes(300L * 1024 * 1024)
                    .build()
            }
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
            .also { loader = it }
    }

    /** Request for a grid thumbnail: small decode size, cached everywhere. */
    fun thumbRequest(context: Context, meme: MemeItem): ImageRequest =
        ImageRequest.Builder(context)
            .data(meme.gridUrl)
            .size(420)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(120)
            .build()

    /** Fire-and-forget warm-up of thumbnails (disk + memory) before they scroll into view. */
    fun warm(context: Context, memes: List<MemeItem>) {
        val l = loader(context)
        memes.forEach { l.enqueue(thumbRequest(context, it)) }
    }
}
