package com.vasilispngs.appupdater.ui

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

private const val HEAP_FRACTION = 8L
private const val MIN_CACHE_BYTES = 4L * 1024 * 1024
private const val MAX_CACHE_BYTES = 16L * 1024 * 1024
private const val BYTES_PER_PIXEL = 4

private val cacheBytes = (Runtime.getRuntime().maxMemory() / HEAP_FRACTION)
    .coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
    .toInt()

internal object AppIconCache {

    private class Entry(val sizePx: Int, val bitmap: ImageBitmap)

    private val cache = object : LruCache<String, Entry>(cacheBytes) {
        override fun sizeOf(key: String, value: Entry): Int = value.bitmap.width * value.bitmap.height * BYTES_PER_PIXEL
    }

    fun peek(packageName: String, sizePx: Int): ImageBitmap? =
        cache[packageName]?.takeIf { it.sizePx == sizePx }?.bitmap

    fun evict(packageName: String) {
        cache.remove(packageName)
    }

    fun trim() {
        cache.evictAll()
    }

    fun load(context: Context, packageName: String, sizePx: Int): ImageBitmap? =
        peek(packageName, sizePx) ?: runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
        }.getOrNull()?.also { cache.put(packageName, Entry(sizePx, it)) }
}
