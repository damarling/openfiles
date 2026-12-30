package io.github.openfiles

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class Glyph(val color: Long, val data: String) {
    Folder(0xFFF2B01E, "M10,4H4C2.9,4 2,4.9 2,6V18C2,19.1 2.9,20 4,20H20C21.1,20 22,19.1 22,18V8C22,6.9 21.1,6 20,6H12Z"),
    File(0xFF8A94A6, "M6,2H14L20,8V20C20,21.1 19.1,22 18,22H6C4.9,22 4,21.1 4,20V4C4,2.9 4.9,2 6,2Z"),
    Image(0xFFE5537A, "M3,5H21V19H3Z M5,17L9,12L12,15.5L15,11L19,17Z"),
    Video(0xFF8B5CF6, "M3,6H15V18H3Z M16,10L22,6V18L16,14Z"),
    Audio(0xFF0EA5A4, "M12,3V13.5A4,4 0 1 0 14,17V7H19V3Z"),
    Doc(0xFF3B82F6, "M5,2H19V22H5Z M8,7H16V9H8Z M8,11H16V13H8Z M8,15H13V17H8Z"),
    Apk(0xFF4CAF50, "M4,17A8,8 0 0 1 20,17Z M7,6L9,10H10.5L8,6Z M17,6L15,10H13.5L16,6Z"),
    Download(0xFF2F80ED, "M10,3H14V11H18L12,17L6,11H10Z M5,19H19V21H5Z"),
    Phone(0xFF64748B, "M7,2H17V22H7Z M9,5V18H15V5Z")
}

@Composable
fun GlyphIcon(glyph: Glyph) {
    val path = remember(glyph) {
        PathParser().parsePathString(glyph.data).toPath().apply { fillType = PathFillType.EvenOdd }
    }
    Canvas(Modifier.size(40.dp)) {
        scale(size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, Color(glyph.color))
        }
    }
}

private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

private fun sampled(decode: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(options)
    options.inSampleSize = (minOf(options.outWidth, options.outHeight) / 128).coerceAtLeast(1)
    options.inJustDecodeBounds = false
    return decode(options)
}

private fun thumbnail(file: File): Bitmap? = try {
    if (file.extension.lowercase() == "mp3") {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            reader.embeddedPicture?.let { art -> sampled { BitmapFactory.decodeByteArray(art, 0, art.size, it) } }
        } finally { reader.release() }
    } else if (Build.VERSION.SDK_INT >= 29) {
        ThumbnailUtils.createImageThumbnail(file, Size(128, 128), null)
    } else sampled { BitmapFactory.decodeFile(file.path, it) }
} catch (e: Throwable) { null } // damaged or oversized file: fall back to the flat icon

@Composable
fun FileIcon(file: File) {
    val extension = file.extension.lowercase()
    val key = "${file.path}:${file.lastModified()}"
    val bitmap by produceState<Bitmap?>(cache.get(key), key) {
        value = cache.get(key)
        if (value == null && file.isFile && extension in setOf("jpg", "jpeg", "png", "webp", "mp3"))
            value = withContext(Dispatchers.IO) { thumbnail(file)?.also { cache.put(key, it) } }
    }
    val image = bitmap
    if (image != null) Image(image.asImageBitmap(), null, Modifier.size(40.dp), contentScale = ContentScale.Crop)
    else GlyphIcon(
        if (file.isDirectory) Glyph.Folder
        else Category.entries.firstOrNull { extension in it.extensions }?.glyph ?: Glyph.File
    )
}
