package com.mathis.mandala.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import com.mathis.mandala.core.Encoding
import com.mathis.mandala.core.Image8
import com.mathis.mandala.core.ImageLoader
import com.mathis.mandala.editing.BackgroundCleanup
import java.io.File
import java.net.URI
import java.util.Base64

/**
 * Background pictures: a picked photo is copied into the app's files (at most [MAX_SIDE] pixels a
 * side) and referenced by a `file:` URL, like the macOS app stores its image path. Each favourite and
 * history entry keeps its own picture; [removeUnused] deletes the ones nothing refers to any more.
 */
object BackgroundImages {
    private const val MAX_SIDE = 2048

    private fun folder(context: Context) = File(context.filesDir, "backgrounds")

    /** Copies the picked picture and returns its `file:` URL. */
    fun import(context: Context, uri: Uri): String {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val side = maxOf(info.size.width, info.size.height)
            if (side > MAX_SIDE) decoder.setTargetSampleSize((side + MAX_SIDE - 1) / MAX_SIDE)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val dir = folder(context).apply { mkdirs() }
        // A new name per pick so the settings change and the preview renders. Older pictures stay: favourites
        // and the history may still show them (REV-6 finding 17); removeUnused clears them at the next start.
        val file = File(dir, "background-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) { "Could not store the picture." } }
        return file.toURI().toString()
    }

    /** The picture behind a stored URL as base64 JPEG, for a saved settings file; null when it is gone (REV-6). */
    fun base64(url: String): String? =
        runCatching { Base64.getEncoder().encodeToString(File(URI(url)).readBytes()) }.getOrNull()

    /**
     * Stores the picture a settings file carried (base64 JPEG, PortablePhoto) as a background picture and
     * returns its `file:` URL; null when the data is no picture. A picture larger than [MAX_SIDE] is
     * scaled down like a picked one.
     */
    fun importCarried(context: Context, base64: String): String? {
        val bytes = runCatching { Base64.getMimeDecoder().decode(base64) }.getOrNull() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val dir = folder(context).apply { mkdirs() }
        val file = File(dir, "background-${System.currentTimeMillis()}.jpg")
        val tmp = File(dir, file.name + ".tmp")
        try {
            val side = maxOf(bounds.outWidth, bounds.outHeight)
            if (side <= MAX_SIDE && bounds.outMimeType == "image/jpeg") {
                tmp.writeBytes(bytes)
            } else {
                val options = BitmapFactory.Options().apply { inSampleSize = (side + MAX_SIDE - 1) / MAX_SIDE }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
                try {
                    tmp.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) return null }
                } finally {
                    bitmap.recycle()
                }
            }
            if (!tmp.renameTo(file)) return null
        } finally {
            tmp.delete()
        }
        return file.toURI().toString()
    }

    /**
     * Deletes the pictures that neither the current settings, the favourites, the history nor the live
     * wallpaper refer to any more (the rule is the shared [BackgroundCleanup]). Called once at the start,
     * off the main thread; a picture picked meanwhile is newer than the start and stays. A stored file that
     * exists but cannot be read stops the clean-up for this start, quietly; nothing is deleted then.
     */
    fun removeUnused(context: Context) {
        val startedAt = System.currentTimeMillis()
        val dir = folder(context)
        val names = dir.list()?.toList() ?: return
        if (names.isEmpty()) return
        var unreadable = false
        // Null for a missing file; an existing file that cannot be read marks the run as unreadable.
        fun text(name: String): String? {
            val file = File(context.filesDir, name)
            if (!file.exists()) return null
            return try {
                file.readText()
            } catch (e: Exception) {
                unreadable = true
                null
            }
        }
        val settings = listOf(text("last-settings.json"), text(LiveWallpaper.MANDALA_FILE))
        val favorites = text("favorites.json")
        val history = text("history.json")
        val unused = BackgroundCleanup.unusedFromStores(names, settings, favorites, history, startedAt, unreadable)
        unused.forEach { runCatching { File(dir, it).delete() } }
    }
}

/** Loads `file:` pictures stretched to the square, keeping the last one, since every preview asks again. */
class AndroidImageLoader : ImageLoader {
    private var cached: Triple<String, Int, Image8>? = null

    @Synchronized
    override fun load(url: String, size: Int): Image8? {
        cached?.let { (u, s, img) -> if (u == url && s == size) return img }
        val path = runCatching { File(java.net.URI(url)).path }.getOrNull() ?: return null
        // Decode at the smallest power-of-two reduction that still covers the requested size.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scaled = Bitmap.createScaledBitmap(decoded, size, size, true)
        // The source can go before the copy; createScaledBitmap hands back the same bitmap when no scaling is needed.
        if (scaled !== decoded) decoded.recycle()
        val out = Image8(size, size, Encoding.SRGB)
        try {
            // Row by row: a full-size IntArray beside the bitmap and the result would add about 90 MB at the
            // 4779 px square of a Pro portrait wallpaper (REV-6 finding 37).
            val row = IntArray(size)
            for (y in 0 until size) {
                scaled.getPixels(row, 0, size, 0, y, size, 1)
                val o = y * size * 3
                for (x in 0 until size) {
                    val c = row[x]
                    out.data[o + x * 3] = (c shr 16).toByte()
                    out.data[o + x * 3 + 1] = (c shr 8).toByte()
                    out.data[o + x * 3 + 2] = c.toByte()
                }
            }
        } finally {
            scaled.recycle()
        }
        cached = Triple(url, size, out)
        return out
    }
}
