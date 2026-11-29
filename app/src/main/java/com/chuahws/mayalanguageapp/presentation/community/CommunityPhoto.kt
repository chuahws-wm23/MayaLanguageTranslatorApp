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

/** Normalize and strip camera metadata before showing or uploading the same JPEG. */
internal fun prepareCommunityPhoto(context: Context, uri: Uri): CommunityPhoto {
    val source = GlyphImageLoader.load(context, uri)
    try {
        val scale = minOf(1f, 960f / maxOf(source.width, source.height))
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

internal fun decodeCommunityPhoto(value: String): Bitmap? {
    val bytes = Base64.decode(value, Base64.NO_WRAP)
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
