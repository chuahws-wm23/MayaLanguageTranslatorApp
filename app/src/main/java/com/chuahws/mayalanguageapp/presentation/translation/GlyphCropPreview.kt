package com.chuahws.mayalanguageapp.presentation.translation

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import kotlin.math.min
import kotlin.math.roundToInt

/** Drag a new rectangle; coordinates are relative to the fitted image, not its letterbox. */
@Composable
internal fun GlyphCropPreview(
    bitmap: Bitmap,
    crop: GlyphCrop,
    enabled: Boolean,
    modifier: Modifier = Modifier.height(320.dp),
    onCrop: (GlyphCrop) -> Unit,
) {
    val updateCrop by rememberUpdatedState(onCrop)
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    fun imageBounds(): Rect {
        val scale = min(canvasSize.width.toFloat() / bitmap.width, canvasSize.height.toFloat() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val x = (canvasSize.width - w) / 2
        val y = (canvasSize.height - h) / 2
        return Rect(x, y, x + w, y + h)
    }
    Canvas(
        modifier = modifier.fillMaxWidth().background(Color(0xFFEAEAEA))
            .semantics { contentDescription = "Crop preview. Drag around one glyph." }
            .onSizeChanged { canvasSize = it }
            .pointerInput(bitmap, canvasSize, enabled) {
                if (!enabled) return@pointerInput
                var start: Offset? = null
                detectDragGestures(
                    onDragStart = { position ->
                        val bounds = imageBounds()
                        start = if (bounds.width > 0 && bounds.height > 0 && bounds.contains(position)) position else null
                    },
                    onDragEnd = { start = null },
                    onDragCancel = { start = null },
                    onDrag = { change, _ ->
                        val anchor = start
                        if (anchor != null) {
                            change.consume()
                            val b = imageBounds()
                            GlyphCrop.between((anchor.x - b.left) / b.width, (anchor.y - b.top) / b.height,
                                (change.position.x - b.left) / b.width, (change.position.y - b.top) / b.height)
                                ?.let(updateCrop)
                        }
                    },
                )
            }
    ) {
        val b = imageBounds()
        if (b.width <= 0 || b.height <= 0) return@Canvas
        drawImage(image, dstOffset = IntOffset(b.left.roundToInt(), b.top.roundToInt()),
            dstSize = IntSize(b.width.roundToInt().coerceAtLeast(1), b.height.roundToInt().coerceAtLeast(1)))
        val l = b.left + crop.left * b.width
        val t = b.top + crop.top * b.height
        val r = b.left + crop.right * b.width
        val bottom = b.top + crop.bottom * b.height
        val shade = Color.Black.copy(alpha = .45f)
        drawRect(shade, Offset(b.left, b.top), Size(b.width, t - b.top))
        drawRect(shade, Offset(b.left, bottom), Size(b.width, b.bottom - bottom))
        drawRect(shade, Offset(b.left, t), Size(l - b.left, bottom - t))
        drawRect(shade, Offset(r, t), Size(b.right - r, bottom - t))
        drawRect(Color.White, Offset(l, t), Size(r - l, bottom - t), style = Stroke(3.dp.toPx()))
        drawRect(Color.Black, Offset(l, t), Size(r - l, bottom - t), style = Stroke(1.dp.toPx()))
    }
}

@Composable
internal fun GlyphCropDialog(bitmap: Bitmap, initialCrop: GlyphCrop, onDismiss: () -> Unit, onRescan: (GlyphCrop) -> Unit) {
    var bounds by rememberSaveable(initialCrop) {
        mutableStateOf(floatArrayOf(initialCrop.left, initialCrop.top, initialCrop.right, initialCrop.bottom))
    }
    val crop = GlyphCrop(bounds[0], bounds[1], bounds[2], bounds[3])
    val (_, _, width, height) = crop.pixels(bitmap.width, bitmap.height)
    val valid = width >= 25 && height >= 25
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Adjust glyph crop", style = MaterialTheme.typography.titleLarge)
                Text("Drag a box around one complete glyph. Leave a little space around its edges.",
                    style = MaterialTheme.typography.bodyMedium)
                GlyphCropPreview(bitmap, crop, enabled = true, modifier = Modifier.height(248.dp)) {
                    bounds = floatArrayOf(it.left, it.top, it.right, it.bottom)
                }
                if (!valid) Text("Make the crop larger to rescan.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { bounds = floatArrayOf(0f, 0f, 1f, 1f) }) { Text("Full image") }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
                Button(onClick = { onRescan(crop) }, enabled = valid, modifier = Modifier.fillMaxWidth()) {
                    Text("Rescan crop")
                }
            }
        }
    }
}
