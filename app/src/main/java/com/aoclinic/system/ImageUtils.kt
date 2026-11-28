package com.aoclinic.system

import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import java.io.File

/**
 * Centralized Image utility for AO Clinic.
 * Configures Coil with optimized disk caching and downsampling for medical images.
 */
object ImageUtils {

    fun getImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("medical_images_cache"))
                    .maxSizePercent(0.1) // Use 10% of available space
                    .build()
            }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }

    /**
     * Creates a standard image request for medical thumbnails or full images.
     * Implements downsampling to save memory.
     */
    fun createRequest(
        context: Context,
        data: Any?,
        isThumbnail: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ): ImageRequest {
        val builder = ImageRequest.Builder(context)
            .data(data)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .precision(Precision.AUTOMATIC)
            .listener(onSuccess = { _, _ -> onSuccess?.invoke() })

        if (isThumbnail) {
            builder.size(Size(400, 400)) // Standard thumbnail size
        }

        return builder.build()
    }
}
