package com.vasilispngs.appupdater.ui

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

private const val HEAP_FRACTION = 8L
private const val MIN_CACHE_BYTES = 4L * 1024 * 1024
private const val BYTES_PER_PIXEL = 4

private val cacheBytes = (Runtime.getRuntime().maxMemory() / HEAP_FRACTION)
    .coerceIn(MIN_CACHE_BYTES, Int.MAX_VALUE.toLong())
    .toInt()

internal object AppIconCache {

    private val cache = object : LruCache<String, ImageBitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * BYTES_PER_PIXEL
    }

    fun peek(packageName: String): ImageBitmap? = cache[packageName]

    fun evict(packageName: String) {
        cache.remove(packageName)
    }

    fun load(context: Context, packageName: String, sizePx: Int): ImageBitmap? =
        cache[packageName] ?: runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
        }.getOrNull()?.also { cache.put(packageName, it) }
}
