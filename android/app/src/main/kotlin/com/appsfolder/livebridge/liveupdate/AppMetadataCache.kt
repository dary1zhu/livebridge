package com.appsfolder.livebridge.liveupdate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.LruCache
import androidx.core.graphics.drawable.IconCompat

/** Bounded cache of application assets; source notification icons and album art remain live. */
internal object AppMetadataCache {
    private val entries = LruCache<String, Entry>(32)
    private val bitmaps = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private const val TTL_MS = 5 * 60_000L
    private const val DEFAULT_LARGE_ICON_PX = 192
    private const val MAX_LARGE_ICON_PX = 192
    private const val MONOCHROME_ICON_PX = 96

    @Synchronized
    fun get(context: Context, packageName: String): Entry {
        val config = context.resources.configuration
        val key = "$packageName|${config.locales.toLanguageTags()}|${config.densityDpi}|${config.uiMode}"
        val now = SystemClock.elapsedRealtime()
        entries.get(key)?.takeIf { now - it.createdAt < TTL_MS }?.let { return it }
        bitmaps.remove(key)
        return Entry(context.applicationContext, packageName, key, now).also { entries.put(key, it) }
    }

    @Synchronized
    private fun largeIcon(context: Context, packageName: String, key: String): Bitmap? {
        bitmaps.get(key)?.let { return it }
        return runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = renderDrawableBounded(drawable, DEFAULT_LARGE_ICON_PX, MAX_LARGE_ICON_PX)
            bitmaps.put(key, bitmap)
            bitmap
        }.getOrNull()
    }

    private fun loadMonochromeSmallIcon(context: Context, packageName: String): IconCompat? {
        return runCatching {
            val appIcon = context.packageManager.getApplicationIcon(packageName)
            if (appIcon !is AdaptiveIconDrawable) return@runCatching null
            val monochrome = appIcon.monochrome?.mutate() ?: return@runCatching null
            // Adaptive icons use a 108dp canvas with a 72dp viewport (18dp safe margin per side).
            val pad = (MONOCHROME_ICON_PX * 0.25f).toInt()
            val bitmap = Bitmap.createBitmap(MONOCHROME_ICON_PX, MONOCHROME_ICON_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            monochrome.setBounds(-pad, -pad, MONOCHROME_ICON_PX + pad, MONOCHROME_ICON_PX + pad)
            monochrome.draw(canvas)
            IconCompat.createWithBitmap(bitmap)
        }.getOrNull()
    }

    private fun renderDrawableBounded(drawable: Drawable, defaultSize: Int, maxSize: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            val longest = maxOf(src.width, src.height)
            if (longest <= maxSize) return src
            val scale = maxSize.toFloat() / longest.toFloat()
            val w = (src.width * scale).toInt().coerceAtLeast(1)
            val h = (src.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(src, w, h, true)
        }
        val rawW = drawable.intrinsicWidth
        val rawH = drawable.intrinsicHeight
        val (w, h) = if (rawW > 0 && rawH > 0) {
            val longest = maxOf(rawW, rawH)
            if (longest > maxSize) {
                val scale = maxSize.toFloat() / longest.toFloat()
                (rawW * scale).toInt().coerceAtLeast(1) to (rawH * scale).toInt().coerceAtLeast(1)
            } else {
                rawW to rawH
            }
        } else {
            defaultSize to defaultSize
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
        }
    }

    class Entry(
        private val context: Context,
        private val packageName: String,
        private val key: String,
        val createdAt: Long
    ) {
        val label: String by lazy {
            runCatching {
                val info = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
            }.getOrDefault(packageName)
        }
        // Returns null when the app has no Material You monochrome layer so LiveUpdateNotifier
        // falls back to the source notification's monochrome small icon on Pixel/AOSP.
        val smallIcon: IconCompat? by lazy { loadMonochromeSmallIcon(context, packageName) }
        val largeIcon: Bitmap? get() = largeIcon(context, packageName, key)
    }
}
