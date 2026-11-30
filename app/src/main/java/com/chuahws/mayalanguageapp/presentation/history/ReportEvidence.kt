package com.chuahws.mayalanguageapp.presentation.history

import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.presentation.dictionary.ResearchNote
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

internal data class ReportRegion(val label: String, val candidate: GlyphScanCandidate?)
internal data class ScanReportEvidence(val record: TranslationRecord, val regions: List<ReportRegion>) {
    val lead: GlyphScanCandidate? get() = regions.firstNotNullOfOrNull(ReportRegion::candidate)
    val matchedCount: Int get() = regions.count { it.candidate != null }
    val outcome: ReportOutcome get() = when {
        matchedCount == 0 -> ReportOutcome.UNMATCHED
        matchedCount < regions.size -> ReportOutcome.PARTIAL
        regions.all { it.candidate?.matchedReferenceDrawing == true } -> ReportOutcome.MATCHED
        else -> ReportOutcome.SUGGESTED
    }
}

internal fun TranslationRecord.reportEvidence(): ScanReportEvidence {
    val candidates = GlyphDisplayPolicy.visible(glyphCandidates)
    if (glyphScanKind !in setOf("BLOCKS", "COMPONENTS") && glyphRegionCount <= 1) {
        return ScanReportEvidence(this, listOf(ReportRegion("Glyph result", candidates.firstOrNull())))
    }
    val count = maxOf(glyphRegionCount, candidates.maxOfOrNull { it.regionIndex } ?: 0).coerceIn(1, 64)
    val numbered = candidates.filter { it.regionIndex in 1..count }.associateBy(GlyphScanCandidate::regionIndex)
    val unnumbered = candidates.filter { it.regionIndex <= 0 }.iterator()
    val regions = (1..count).map { number ->
        ReportRegion("Region $number", numbered[number] ?: if (unnumbered.hasNext()) unnumbered.next() else null)
    }
    return ScanReportEvidence(this, regions)
}

internal fun GlyphScanCandidate.reportText(includeSign: Boolean = true) = buildList {
    add("Proposed reading: ${reading.ifBlank { "Unavailable" }}")
    add("English meaning: ${englishGloss.ifBlank { "Unavailable" }}")
    if (includeSign && twkmSign > 0) add("TWKM #$twkmSign")
    if (matchedReferenceDrawing) add("A stored drawing matched this scan.")
    else if (GlyphDisplayPolicy.accepts(visualOverlap.toFloat())) {
        add("Visual similarity: ${GlyphDisplayPolicy.percent(visualOverlap.toFloat())}")
    }
}.joinToString("\n")

internal fun reportScanDate(scan: TranslationRecord): String =
    if (scan.createdAtMillis > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(scan.createdAtMillis))
    else "Date unavailable"

internal data class ReportResearchNote(val sign: Int, val reading: String, val note: ResearchNote)
