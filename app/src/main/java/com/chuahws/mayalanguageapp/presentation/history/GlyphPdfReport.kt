package com.chuahws.mayalanguageapp.presentation.history

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.integration.glyph.GlyphReferenceArtwork
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.dictionary.GlyphDrawingEvidence
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date

internal fun writeScanReport(context: Context, scan: TranslationRecord, note: String, output: OutputStream) {
    writeReport(context, listOf(scan.reportEvidence()), null, emptyList(), note, output)
}

internal fun writeReport(
    context: Context,
    scans: List<ScanReportEvidence>,
    activity: List<String>?,
    activityDays: List<ScanDay>,
    note: String,
    output: OutputStream,
    researchNotes: List<ReportResearchNote> = emptyList(),
    includeImages: Boolean = true,
) {
    val document = PdfDocument()
    val catalogue = if (activity == null) {
        runCatching { GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context) }.getOrNull()
    } else null
    var pageNumber = 0
    var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
    var y = 45f
    var pageOpen = true
    var continuedScan: String? = null
    val green = Color.rgb(21, 70, 56)
    val designPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun drawPageAccent() {
        designPaint.color = green
        page.canvas.drawRect(0f, 0f, 595f, 9f, designPaint)
        continuedScan?.let { label ->
            page.canvas.drawText(label, 40f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = green
                textSize = 10f
            })
        }
    }
    drawPageAccent()
    val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    fun finishPage() {
        designPaint.color = Color.rgb(205, 218, 210)
        page.canvas.drawRect(40f, 792f, 555f, 793f, designPaint)
        page.canvas.drawText("Maya Translate  •  $pageNumber", 40f, 810f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = green; textSize = 10f })
        document.finishPage(page)
        pageOpen = false
    }
    fun reserve(height: Float) {
        if (y + height <= 780f) return
        finishPage()
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        pageOpen = true
        drawPageAccent()
        y = 45f
    }
    fun paragraph(value: String, size: Float = 12f, heading: Boolean = false) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = if (heading) green else Color.DKGRAY
            isFakeBoldText = heading
        }
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, 515)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        for (line in 0 until layout.lineCount) {
            val height = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
            reserve(height)
            val text = value.substring(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd()
            page.canvas.drawText(text, 40f, y + layout.getLineBaseline(line) - layout.getLineTop(line), paint)
            y += height
        }
        y += 8
    }
    fun section(label: String) {
        reserve(46f)
        designPaint.color = Color.rgb(225, 236, 228)
        val band = RectF(40f, y, 555f, y + 29f)
        page.canvas.drawRoundRect(band, 6f, 6f, designPaint)
        page.canvas.drawText(label, 51f, y + 19f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = green
            textSize = 13f
            isFakeBoldText = true
        })
        y += 39f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = green; textSize = 11f; isFakeBoldText = true }
    val emptyImagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 10f }
    fun drawImagePanel(bitmap: Bitmap?, label: String, x: Float, width: Float, height: Float) {
        page.canvas.drawText(label, x, y + 12f, labelPaint)
        val panel = RectF(x, y + 18f, x + width, y + 18f + height)
        designPaint.color = Color.rgb(244, 247, 244)
        page.canvas.drawRoundRect(panel, 7f, 7f, designPaint)
        if (bitmap == null) {
            page.canvas.drawText("Image unavailable", panel.left + 10f, panel.centerY(), emptyImagePaint)
        } else {
            val scale = minOf((panel.width() - 16f) / bitmap.width, (panel.height() - 16f) / bitmap.height)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            page.canvas.drawBitmap(bitmap, null, RectF(panel.centerX() - w / 2, panel.centerY() - h / 2,
                panel.centerX() + w / 2, panel.centerY() + h / 2), imagePaint)
        }
    }
    fun withReferenceImage(graph: String, fallback: () -> Bitmap, display: (Bitmap) -> Unit) {
        val licensed = GlyphReferenceArtwork.load(context, graph)
        val bitmap = licensed ?: fallback()
        try {
            display(bitmap)
        } finally {
            if (licensed == null) bitmap.recycle()
        }
    }
    fun scanImages(scan: ScanReportEvidence) {
        val preview = GlyphScanPreviewCodec.decode(scan.record.glyphImageBase64)
        val lead = scan.lead
        val reference = lead?.let { catalogue?.referenceFor(it.twkmSign, it.referenceGraph) }
        try {
            val height = 142f
            reserve(height + 32f)
            drawImagePanel(preview, "Your scan image", 40f, if (lead == null) 515f else 250f, height)
            if (lead != null) {
                val label = if (reference?.graph == lead.referenceGraph) "Catalogue reference" else "Catalogue example"
                if (reference == null || catalogue == null) drawImagePanel(null, label, 305f, 250f, height)
                else withReferenceImage(reference.graph, { catalogue.imageFor(reference) }) {
                    drawImagePanel(it, label, 305f, 250f, height)
                }
            }
            y += height + 29f
        } finally {
            preview?.recycle()
        }
    }
    try {
        paragraph(if (activity != null) "Maya Glyph Activity Report" else "Maya Glyph Scan Report", 26f, true)
        if (activity != null) {
            section("Activity at a glance")
            paragraph("Generated ${DateFormat.getDateTimeInstance().format(Date())}")
            activity.forEach { paragraph(it) }
            if (activityDays.isNotEmpty()) {
                reserve(166f)
                section("Saved scans · last 7 days")
                val peak = activityDays.maxOf { it.total }.coerceAtLeast(1)
                val interval = 515f / activityDays.size
                val bottom = y + 66f
                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 9f }
                activityDays.forEachIndexed { index, day ->
                    val x = 46f + index * interval
                    val topSuggested = bottom - 52f * day.suggested / peak
                    val topTotal = bottom - 52f * day.total / peak
                    designPaint.color = Color.rgb(140, 102, 48)
                    page.canvas.drawRect(x, topTotal, x + 24f, topSuggested, designPaint)
                    designPaint.color = green
                    page.canvas.drawRect(x, topSuggested, x + 24f, bottom, designPaint)
                    page.canvas.drawText(day.total.toString(), x, topTotal - 4f, labelPaint)
                    page.canvas.drawText(day.date, x, bottom + 13f, labelPaint)
                }
                y = bottom + 23f
                paragraph("Green: suggested reference    Ochre: no suggestion", 10f)
            }
        } else {
            paragraph("${scans.size} selected ${if (scans.size == 1) "scan" else "scans"}")
            val outcomes = ReportOutcome.entries.mapNotNull { status ->
                scans.count { it.outcome == status }.takeIf { it > 0 }?.let { "${status.label} · $it" }
            }
            paragraph(outcomes.joinToString("   |   "), 11f, true)
            paragraph(REPORT_READING_NOTE)
            scans.forEachIndexed { index, scan ->
                continuedScan = null
                reserve(if (includeImages) 280f else 112f)
                val scanLabel = if (scans.size > 1) "Scan ${index + 1} of ${scans.size}" else "Scan details"
                section(scanLabel)
                continuedScan = "$scanLabel · continued"
                paragraph(scan.outcome.label, 16f, true)
                paragraph(reportScanDate(scan.record))
                if (scan.regions.size > 1) paragraph("${scan.matchedCount} of ${scan.regions.size} regions with a reference")
                if (includeImages) scanImages(scan)

                if (scan.outcome == ReportOutcome.UNMATCHED && scan.record.glyphResultNote.isNotBlank()) {
                    paragraph(scan.record.glyphResultNote)
                }
                scan.regions.forEach { (label, candidate) ->
                    reserve(if (candidate == null) 55f else 105f)
                    paragraph(label, 14f, true)
                    paragraph(candidate?.reportText() ?: "No match found in the saved results.")
                    val reference = candidate?.let { catalogue?.referenceFor(it.twkmSign, it.referenceGraph) }
                    if (reference != null && catalogue != null) {
                        val caption = if (candidate.referenceGraph == reference.graph) "Drawing ID" else "Catalogue example"
                        paragraph("$caption: ${reference.graph}", 10f, heading = true)
                        if (includeImages && candidate != scan.lead) {
                            reserve(107f)
                            withReferenceImage(reference.graph, { catalogue.imageFor(reference) }) {
                                drawImagePanel(it, "Catalogue reference", 40f, 180f, 82f)
                            }
                            y += 109f
                        }
                        val attribution = GlyphDrawingEvidence.find(context, reference.graph)?.source ?: reference.drawingSource
                        if (attribution != null) {
                            paragraph("${attribution.creator} · ${attribution.license}", 10f)
                            if (attribution.adaptation.isNotBlank()) paragraph(attribution.adaptation, 10f)
                            paragraph(attribution.sourceUrl, 10f)
                        }
                    }
                }
                y += 8f
            }
            continuedScan = null
        }
        if (researchNotes.isNotEmpty()) {
            reserve(70f)
            section("Saved research notes")
            researchNotes.forEach { entry ->
                reserve(48f)
                paragraph("${entry.reading} · TWKM #${entry.sign}", 14f, true)
                if (entry.note.text.isNotBlank()) paragraph(entry.note.text)
                if (entry.note.source.isNotBlank()) paragraph("Source recorded by the user: ${entry.note.source}", 10f)
            }
        }
        if (note.isNotBlank()) {
            reserve(64f)
            section("Research note")
            paragraph(note.trim().take(2000))
        }
        if (activity == null) {
            reserve(85f)
            section("Reference source")
            paragraph("Text Database and Dictionary of Classic Mayan (TWKM), University of Bonn")
            paragraph(REPORT_CATALOGUE_URL)
        }
        finishPage()
        document.writeTo(output)
    } finally {
        try {
            if (pageOpen) document.finishPage(page)
        } finally {
            document.close()
        }
    }
}
