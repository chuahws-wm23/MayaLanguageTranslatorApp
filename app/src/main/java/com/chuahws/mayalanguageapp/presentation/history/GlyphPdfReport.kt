package com.chuahws.mayalanguageapp.presentation.history

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.chuahws.mayalanguageapp.R
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.integration.glyph.GlyphReferenceArtwork
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.dictionary.GlyphDrawingEvidence
import com.chuahws.mayalanguageapp.presentation.components.fragmentStatus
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
    studyNotes: ReportStudyNotes = ReportStudyNotes(),
) {
    val document = PdfDocument()
    val catalogue = if (activity == null) {
        runCatching { GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context) }.getOrNull()
    } else null
    val left = 47f
    val right = 548f
    val bodyWidth = right - left
    val ink = Color.rgb(43, 49, 42)
    val jade = Color.rgb(36, 76, 61)
    val ochre = Color.rgb(133, 82, 44)
    val muted = Color.rgb(92, 86, 74)
    val rule = Color.rgb(211, 202, 182)
    val paper = Color.rgb(248, 245, 236)
    val serif = Typeface.create("serif", Typeface.NORMAL)
    val sans = ResourcesCompat.getFont(context, R.font.source_sans_regular) ?: Typeface.SANS_SERIF
    val semibold = ResourcesCompat.getFont(context, R.font.source_sans_semibold) ?: Typeface.DEFAULT_BOLD
    val italic = Typeface.create(serif, Typeface.ITALIC)
    val designPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    var y = 85f
    var pageOpen = true
    var continuedScan: String? = null

    fun type(size: Float, color: Int, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = face
    }
    val captionPaint = type(11f, jade, semibold)
    val smallPaint = type(10f, muted, sans)
    val imprintPaint = type(11f, jade, semibold)
    fun line(from: Float, to: Float, at: Float, color: Int = rule) {
        designPaint.color = color
        designPaint.strokeWidth = .8f
        page.canvas.drawLine(from, at, to, at, designPaint)
    }
    fun drawPageHeader() {
        val baseline = if (pageNumber == 1) 55f else 42f
        page.canvas.drawText("Maya Translate", left, baseline, imprintPaint)
        val detail = if (pageNumber == 1) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())
        else continuedScan
        detail?.let {
            page.canvas.drawText(it, right - smallPaint.measureText(it), baseline, smallPaint)
        }
        line(left, right, baseline + 9f)
        line(left, left + 34f, baseline + 9f, ochre)
    }
    drawPageHeader()
    fun finishPage() {
        line(left, right, 793f)
        val number = pageNumber.toString()
        page.canvas.drawText(number, right - smallPaint.measureText(number), 811f, smallPaint)
        document.finishPage(page)
        pageOpen = false
    }
    fun reserve(height: Float) {
        if (y + height <= 776f) return
        finishPage()
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        pageOpen = true
        drawPageHeader()
        y = 68f
    }
    fun textLayout(value: String, paint: TextPaint): StaticLayout =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, bodyWidth.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()

    fun textHeight(value: String, size: Float = 12f, face: Typeface = sans, gap: Float = 7f): Float =
        if (value.isBlank()) 0f else textLayout(value, type(size, ink, face)).height + gap

    fun paragraph(
        value: String,
        size: Float = 12f,
        heading: Boolean = false,
        color: Int = if (heading) jade else ink,
        gap: Float = 7f,
        face: Typeface = if (heading) serif else sans,
    ) {
        if (value.isBlank()) return
        val paint = type(size, color, face)
        val layout = textLayout(value, paint)
        for (line in 0 until layout.lineCount) {
            val height = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
            reserve(height)
            val text = value.substring(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd()
            page.canvas.drawText(text, left, y + layout.getLineBaseline(line) - layout.getLineTop(line), paint)
            y += height
        }
        y += gap
    }
    fun section(label: String) {
        reserve(55f)
        line(left, right, y)
        y += 10f
        paragraph(label, 18f, heading = true, gap = 8f)
    }
    fun drawImagePanel(
        bitmap: Bitmap?,
        label: String,
        x: Float,
        width: Float,
        height: Float,
        source: Rect? = null,
        regions: List<ReportRegion> = emptyList(),
    ) {
        val panel = RectF(x, y, x + width, y + height)
        designPaint.color = paper
        page.canvas.drawRect(panel, designPaint)
        if (bitmap == null) {
            val message = "Image unavailable"
            page.canvas.drawText(message, panel.centerX() - smallPaint.measureText(message) / 2,
                panel.centerY(), smallPaint)
        } else {
            val sourceWidth = source?.width() ?: bitmap.width
            val sourceHeight = source?.height() ?: bitmap.height
            val scale = minOf((panel.width() - 20f) / sourceWidth, (panel.height() - 20f) / sourceHeight)
            val w = sourceWidth * scale
            val h = sourceHeight * scale
            val destination = RectF(panel.centerX() - w / 2, panel.centerY() - h / 2,
                panel.centerX() + w / 2, panel.centerY() + h / 2)
            page.canvas.drawBitmap(bitmap, source, destination, imagePaint)
            for (region in regions) {
                val crop = region.crop ?: continue
                val box = RectF(
                    destination.left + crop.left * w,
                    destination.top + crop.top * h,
                    destination.left + crop.right * w,
                    destination.top + crop.bottom * h,
                )
                designPaint.style = Paint.Style.STROKE
                designPaint.strokeWidth = 2.5f
                designPaint.color = Color.WHITE
                page.canvas.drawRect(box, designPaint)
                designPaint.strokeWidth = 1.1f
                designPaint.color = jade
                page.canvas.drawRect(box, designPaint)
                designPaint.style = Paint.Style.FILL
                val number = region.number.toString()
                val badge = type(9f, Color.WHITE, semibold)
                val badgeWidth = badge.measureText(number) + 6f
                val badgeLeft = box.left.coerceAtMost(destination.right - badgeWidth)
                val badgeTop = box.top.coerceAtMost(destination.bottom - 12f)
                page.canvas.drawRect(badgeLeft, badgeTop, badgeLeft + badgeWidth, badgeTop + 12f, designPaint)
                page.canvas.drawText(number, badgeLeft + 3f, badgeTop + 9f, badge)
            }
        }
        line(panel.left, panel.right, panel.bottom)
        page.canvas.drawText(label, x, panel.bottom + 15f, captionPaint)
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
    fun fullScanImage(scan: ScanReportEvidence, image: Bitmap?) {
        reserve(159f)
        val hasRegions = scan.regions.any { it.crop != null }
        drawImagePanel(image, if (hasRegions) "Full scan · numbered regions" else "Saved scan image",
            left, bodyWidth, 132f, regions = scan.regions)
        y += 158f
        if (!hasRegions) {
            paragraph("Region coordinates are unavailable for this scan.", 10f, color = muted)
        }
    }
    try {
        paragraph(if (activity != null) "Maya glyph activity report" else "Maya glyph scan report",
            34f, heading = true, gap = 9f)
        if (activity != null) {
            if (activityDays.isNotEmpty()) {
                paragraph("${activityDays.first().rangeDate} to ${activityDays.last().rangeDate}", 12f, color = muted)
            }
            section("Activity at a glance")
            activity.forEach { paragraph(it) }
            if (activityDays.any { it.total > 0 }) {
                reserve(166f)
                section("Daily scan activity")
                val peak = activityDays.maxOf { it.total }.coerceAtLeast(1)
                val interval = bodyWidth / activityDays.size
                val bottom = y + 66f
                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 9f }
                activityDays.forEachIndexed { index, day ->
                    val x = left + 6f + index * interval
                    val topSuggested = bottom - 52f * day.suggested / peak
                    val topTotal = bottom - 52f * day.total / peak
                    designPaint.color = ochre
                    page.canvas.drawRect(x, topTotal, x + 24f, topSuggested, designPaint)
                    designPaint.color = jade
                    page.canvas.drawRect(x, topSuggested, x + 24f, bottom, designPaint)
                    page.canvas.drawText(day.total.toString(), x, topTotal - 4f, labelPaint)
                    page.canvas.drawText(day.date, x, bottom + 13f, labelPaint)
                }
                y = bottom + 23f
                paragraph("Green · at least one reference     Ochre · no reference", 10f)
            }
        } else {
            val outcomes = ReportOutcome.entries.mapNotNull { status ->
                val count = scans.count { it.outcome == status }
                if (count == 0) null else when (status) {
                    ReportOutcome.MATCHED -> "$count ${if (count == 1) "drawing match" else "drawing matches"}"
                    ReportOutcome.SUGGESTED -> "$count ${if (count == 1) "suggestion" else "suggestions"}"
                    ReportOutcome.PARTIAL -> "$count with partial results"
                    ReportOutcome.UNMATCHED -> "$count without a match"
                }
            }
            paragraph("${scans.size} ${if (scans.size == 1) "scan" else "scans"} · ${outcomes.joinToString(" · ")}",
                12f, color = muted, gap = 9f)
            paragraph(REPORT_READING_NOTE, 11f, color = muted, gap = 8f)
            paragraph("Text Database and Dictionary of Classic Mayan (TWKM), University of Bonn",
                10f, color = muted, gap = 2f)
            paragraph(REPORT_CATALOGUE_URL, 10f, color = muted, gap = 16f)
            scans.forEachIndexed { index, scan ->
                continuedScan = null
                reserve(if (includeImages) 264f else 112f)
                val scanLabel = if (scans.size > 1) "Scan ${index + 1} of ${scans.size}" else "Scan details"
                continuedScan = "$scanLabel · continued"
                val lead = scan.lead
                val multiple = scan.regions.size > 1
                line(left, right, y)
                y += 10f
                paragraph("$scanLabel · ${reportScanDate(scan.record)}", 11f, color = muted, gap = 4f)
                val reading = lead?.reading?.takeIf(String::isNotBlank)
                val title = when {
                    multiple -> "Multi-glyph scan"
                    reading != null -> reading
                    else -> "Unidentified glyph"
                }
                paragraph(title, 26f, heading = true, gap = 4f)
                if (!multiple) lead?.englishGloss?.let {
                    paragraph(it, 17f, color = ink, gap = 5f, face = italic)
                }
                val outcomeColor = if (scan.outcome == ReportOutcome.MATCHED) jade else ochre
                if (scan.regions.singleOrNull()?.damaged == true) {
                    paragraph("Damaged glyph", 11f, color = ochre, gap = 4f, face = semibold)
                }
                paragraph(scan.resultLabel, 12f, color = outcomeColor, gap = 8f, face = semibold)
                if (multiple) paragraph("${scan.matchedCount} of ${scan.regions.size} regions with a reference", 11f,
                    color = muted, gap = 12f)

                if (scan.outcome == ReportOutcome.UNMATCHED) {
                    scan.record.glyphResultNote.takeIf(String::isNotBlank)?.let { paragraph(it) }
                }
                val original = if (includeImages) GlyphScanPreviewCodec.decode(scan.record.glyphImageBase64) else null
                val cleaned = if (includeImages) GlyphScanPreviewCodec.decode(scan.record.glyphWorkingPreviewBase64) else null
                try {
                    if (includeImages) fullScanImage(scan, original)
                    for (region in scan.regions) {
                        val candidate = region.candidate
                        val reference = candidate?.let { catalogue?.referenceFor(it.twkmSign, it.referenceGraph) }
                        val crop = region.crop
                        val comparisonImage = cleaned ?: original
                        val hasCrop = crop != null && comparisonImage != null
                        val showImages = includeImages && (hasCrop || candidate != null)
                        reserve(when {
                            showImages && candidate != null -> 195f
                            showImages -> 164f
                            multiple -> 66f
                            else -> 42f
                        })
                        if (multiple) {
                            val heading = if (region.damaged) "${region.label} · Damaged glyph" else region.label
                            paragraph(heading, 16f, heading = true, gap = 4f)
                            if (region.damaged) paragraph(fragmentStatus(candidate != null), 11f, color = ochre, gap = 6f)
                            paragraph(candidate?.let {
                                "${it.reading.ifBlank { "Reading unavailable" }} · ${it.englishGloss.ifBlank { "Meaning unavailable" }}"
                            } ?: if (region.damaged) "" else "No reference recorded", 14f)
                            if (!region.damaged && candidate?.matchedReferenceDrawing == true) {
                                paragraph(ReportOutcome.MATCHED.label, 11f, color = jade, gap = 6f)
                            }
                        }
                        if (showImages) {
                            val column = (bodyWidth - 16f) / 2
                            if (hasCrop) {
                                val (x, top, width, height) = crop.pixels(comparisonImage.width, comparisonImage.height)
                                val label = when {
                                    region.damaged -> "Region ${region.number} · fragment crop"
                                    cleaned != null -> "Region ${region.number} · cleaned crop"
                                    else -> "Region ${region.number} · scan crop"
                                }
                                drawImagePanel(comparisonImage, label, left, if (candidate == null) bodyWidth else column,
                                    104f, Rect(x, top, x + width, top + height))
                            }
                            if (candidate != null) {
                                val label = if (reference?.graph == candidate.referenceGraph) "Catalogue reference"
                                else "Catalogue example"
                                val referenceX = if (hasCrop) right - column else left
                                if (reference == null || catalogue == null) {
                                    drawImagePanel(null, label, referenceX, column, 104f)
                                } else withReferenceImage(reference.graph, { catalogue.imageFor(reference) }) {
                                    drawImagePanel(it, label, referenceX, column, 104f)
                                }
                            }
                            y += 130f
                        }
                        if (candidate == null) continue
                        if (!region.damaged && !candidate.matchedReferenceDrawing && GlyphDisplayPolicy.accepts(candidate.visualOverlap.toFloat())) {
                            paragraph("Visual similarity ${GlyphDisplayPolicy.percent(candidate.visualOverlap.toFloat())}",
                                11f, color = muted, gap = 5f)
                        }
                        if (candidate.twkmSign > 0) {
                            val graph = reference?.graph ?: candidate.referenceGraph
                            val identifier = buildString {
                                append("TWKM #${candidate.twkmSign}")
                                if (graph.isNotBlank()) {
                                    val label = if (candidate.referenceGraph == graph) "Drawing ID" else "Catalogue example"
                                    append(" · $label $graph")
                                }
                            }
                            paragraph(identifier, 11f, color = jade, gap = 5f, face = semibold)
                        }
                        val attribution = reference?.let { drawing ->
                            GlyphDrawingEvidence.find(context, drawing.graph)?.source ?: drawing.drawingSource
                        }
                        if (attribution != null) {
                            val credit = "${attribution.creator} · ${attribution.license}"
                            reserve(textHeight(credit, 10f, gap = 3f) + textHeight(attribution.adaptation, 10f, gap = 3f) +
                                textHeight(attribution.sourceUrl, 10f, gap = 0f))
                            paragraph(credit, 10f, color = muted, gap = 3f)
                            paragraph(attribution.adaptation, 10f, color = muted, gap = 3f)
                            paragraph(attribution.sourceUrl, 10f, color = muted, gap = 10f)
                        }
                    }
                } finally {
                    original?.recycle()
                    cleaned?.recycle()
                }
                y += 12f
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
        if (activity != null && note.isNotBlank()) {
            section("Activity note")
            paragraph(note.trim().replace(Regex("\\s+"), " ").take(240))
        } else if (activity == null && (note.isNotBlank() || studyNotes.source.isNotBlank() || studyNotes.followUp.isNotBlank())) {
            val source = studyNotes.source.trim()
            val contextNote = note.trim().take(2000)
            val followUp = studyNotes.followUp.trim()
            val sourceLabel = "Image source or object ID"
            val followUpLabel = "To verify"
            val sourceHeight = if (source.isBlank()) 0f else textHeight(sourceLabel, face = semibold, gap = 3f) + textHeight(source)
            val followUpHeight = if (followUp.isBlank()) 0f else textHeight(followUpLabel, face = semibold, gap = 3f) + textHeight(followUp)
            reserve((textHeight("Research note", 18f, serif, 8f) + 10f +
                sourceHeight + textHeight(contextNote) + followUpHeight).coerceIn(55f, 150f))
            section("Research note")
            if (source.isNotBlank()) {
                paragraph(sourceLabel, face = semibold, gap = 3f)
                paragraph(source)
            }
            paragraph(contextNote)
            if (followUp.isNotBlank()) {
                reserve(textHeight(followUpLabel, face = semibold, gap = 3f) + 14f)
                paragraph(followUpLabel, face = semibold, gap = 3f)
                paragraph(followUp)
            }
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
