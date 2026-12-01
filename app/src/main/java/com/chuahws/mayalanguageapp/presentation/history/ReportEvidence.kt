package com.chuahws.mayalanguageapp.presentation.history

import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.presentation.dictionary.ResearchNote
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import com.chuahws.mayalanguageapp.presentation.components.fragmentStatus
import java.text.DateFormat
import java.util.Date

internal const val REPORT_READING_NOTE =
    "A drawing match compares shapes. Check the inscription before treating a proposed reading or meaning as confirmed."
internal const val REPORT_CATALOGUE_URL = "https://classicmayan.org/portal/signcatalog"

internal enum class ReportOutcome(val label: String) {
    MATCHED("Reference drawing matched"),
    SUGGESTED("Reference suggested"),
    PARTIAL("Partial results"),
    UNMATCHED("No match found"),
}

internal data class ReportRegion(
    val label: String,
    val candidate: GlyphScanCandidate?,
    val number: Int,
    val crop: GlyphCrop?,
    val damaged: Boolean,
)
internal data class ScanReportEvidence(val record: TranslationRecord, val regions: List<ReportRegion>) {
    val lead: GlyphScanCandidate? get() = regions.firstNotNullOfOrNull(ReportRegion::candidate)
    val matchedCount: Int get() = regions.count { it.candidate != null }
    val outcome: ReportOutcome get() = when {
        matchedCount == 0 -> ReportOutcome.UNMATCHED
        matchedCount < regions.size -> ReportOutcome.PARTIAL
        regions.all { !it.damaged && it.candidate?.matchedReferenceDrawing == true } -> ReportOutcome.MATCHED
        else -> ReportOutcome.SUGGESTED
    }
    val resultLabel: String get() = if (regions.singleOrNull()?.damaged == true) fragmentStatus(lead != null) else outcome.label
}

internal fun TranslationRecord.reportEvidence(): ScanReportEvidence {
    val candidates = GlyphDisplayPolicy.visible(glyphCandidates)
    val boxes = glyphRegions.asSequence().filter { it.number in 1..64 }.mapNotNull { region ->
        runCatching {
            region.number to GlyphCrop(region.left.toFloat(), region.top.toFloat(), region.right.toFloat(), region.bottom.toFloat())
        }.getOrNull()
    }.toMap()
    val count = maxOf(glyphRegionCount, candidates.maxOfOrNull { it.regionIndex } ?: 0,
        boxes.keys.maxOrNull() ?: 0).coerceIn(1, 64)
    if (glyphScanKind !in setOf("BLOCKS", "COMPONENTS") && count == 1) {
        return ScanReportEvidence(this, listOf(ReportRegion("Glyph result", candidates.firstOrNull(), 1, boxes[1], 1 in glyphDamagedRegions)))
    }
    val numbered = candidates.filter { it.regionIndex in 1..count }.associateBy(GlyphScanCandidate::regionIndex)
    val unnumbered = candidates.filter { it.regionIndex <= 0 }.iterator()
    val regions = (1..count).map { number ->
        val candidate = numbered[number] ?: if (unnumbered.hasNext()) unnumbered.next() else null
        ReportRegion("Region $number", candidate, number, boxes[number], number in glyphDamagedRegions)
    }
    return ScanReportEvidence(this, regions)
}

internal fun GlyphScanCandidate.reportText(includeSign: Boolean = true, damaged: Boolean = false) = buildList {
    add("Proposed reading: ${reading.ifBlank { "Unavailable" }}")
    add("English meaning: ${englishGloss.ifBlank { "Unavailable" }}")
    if (includeSign && twkmSign > 0) add("TWKM #$twkmSign")
    if (damaged) add(fragmentStatus(true))
    else if (matchedReferenceDrawing) add("A stored drawing matched this scan.")
    else if (GlyphDisplayPolicy.accepts(visualOverlap.toFloat())) {
        add("Visual similarity: ${GlyphDisplayPolicy.percent(visualOverlap.toFloat())}")
    }
}.joinToString("\n")

internal fun reportScanDate(scan: TranslationRecord): String =
    if (scan.createdAtMillis > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(scan.createdAtMillis))
    else "Date unavailable"

internal data class ReportResearchNote(val sign: Int, val reading: String, val note: ResearchNote, val drawingId: String? = null) {
    val label: String get() = listOfNotNull(reading, "TWKM #$sign", drawingId).joinToString(" · ")
}

internal data class ReportStudyNotes(val source: String = "", val followUp: String = "")
