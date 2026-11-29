package com.chuahws.mayalanguageapp.presentation.community

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import com.chuahws.mayalanguageapp.data.repository.COMMUNITY_IMAGE_LIMIT
import com.chuahws.mayalanguageapp.integration.glyph.GlyphImageLoader
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal data class CommunityPhoto(val jpeg: String, val preview: Bitmap)
private const val MAX_PHOTO_EDGE = 960

/** Normalize and strip camera metadata before showing or uploading the same JPEG. */
internal fun prepareCommunityPhoto(context: Context, uri: Uri): CommunityPhoto {
    val source = GlyphImageLoader.load(context, uri)
    try {
        val scale = minOf(1f, MAX_PHOTO_EDGE.toFloat() / maxOf(source.width, source.height))
        val width = (source.width * scale).roundToInt().coerceAtLeast(25)
        val height = (source.height * scale).roundToInt().coerceAtLeast(25)
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(picture).apply {
                drawColor(Color.WHITE)
                drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            for (quality in listOf(82, 70, 56, 42)) {
                val bytes = ByteArrayOutputStream().use { stream ->
                    check(picture.compress(Bitmap.CompressFormat.JPEG, quality, stream))
                    stream.toByteArray()
                }
                if (bytes.size <= COMMUNITY_IMAGE_LIMIT) {
                    return CommunityPhoto(Base64.encodeToString(bytes, Base64.NO_WRAP),
                        requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)))
                }
            }
            error("Image exceeds upload limit")
        } finally {
            picture.recycle()
        }
    } finally {
        source.recycle()
    }
}

internal fun decodeCommunityPhoto(value: String, previewEdge: Int = MAX_PHOTO_EDGE): Bitmap? {
    val bytes = Base64.decode(value, Base64.NO_WRAP)
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth !in 1..MAX_PHOTO_EDGE || options.outHeight !in 1..MAX_PHOTO_EDGE) return null

    val edge = maxOf(options.outWidth, options.outHeight)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (edge / (options.inSampleSize * 2) >= previewEdge) {
        options.inSampleSize *= 2
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
