package com.connectus.app.chat

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.connectus.app.data.Kind
import java.io.File
import kotlin.math.max

data class MediaMeta(
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val thumbPath: String? = null,
)

object MediaInfo {
    fun kindFor(mime: String): String = when {
        mime.startsWith("image/") -> Kind.IMAGE
        mime.startsWith("video/") -> Kind.VIDEO
        mime.startsWith("audio/") -> Kind.AUDIO
        else -> Kind.FILE
    }

    fun extension(name: String, mime: String?): String {
        val fromName = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(8)
        if (fromName.isNotEmpty()) return fromName
        return mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "bin"
    }

    fun mimeFor(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

    fun displayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** Dimensions, duration and a small preview frame for videos. */
    fun probe(file: File, kind: String, thumbFile: File): MediaMeta = runCatching {
        when (kind) {
            Kind.IMAGE -> {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, o)
                val rotation = runCatching {
                    ExifInterface(file.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                val swap = rotation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    rotation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    rotation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    rotation == ExifInterface.ORIENTATION_TRANSVERSE
                if (swap) MediaMeta(o.outHeight, o.outWidth) else MediaMeta(o.outWidth, o.outHeight)
            }

            Kind.VIDEO -> {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(file.absolutePath)
                    val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                    var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot == 90 || rot == 270) w = h.also { h = w }
                    val frame = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    val thumb = frame?.let { saveThumb(it, thumbFile) }
                    MediaMeta(w, h, dur, thumb)
                } finally {
                    runCatching { r.release() }
                }
            }

            Kind.AUDIO -> {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(file.absolutePath)
                    MediaMeta(
                        durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                    )
                } finally {
                    runCatching { r.release() }
                }
            }

            else -> MediaMeta()
        }
    }.getOrDefault(MediaMeta())

    private fun saveThumb(frame: Bitmap, out: File): String? = runCatching {
        val scale = 480f / max(frame.width, frame.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true)
        } else frame
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        out.absolutePath
    }.getOrNull()

    fun contentUri(ctx: Context, file: File): Uri =
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)

    /** Open a received file (video, document) in another app on this phone. */
    fun openExternally(ctx: Context, path: String, mime: String?) {
        val file = File(path)
        if (!file.exists()) return
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(contentUri(ctx, file), mime ?: mimeFor(file.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun humanSize(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> "%d KB".format(bytes / (1L shl 10))
        else -> "$bytes B"
    }

    fun duration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
    }
}
