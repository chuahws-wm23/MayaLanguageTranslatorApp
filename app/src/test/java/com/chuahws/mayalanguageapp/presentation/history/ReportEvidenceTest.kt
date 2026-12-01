package com.chuahws.mayalanguageapp.presentation.history

import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRegion
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportEvidenceTest {
    private val fire = GlyphScanCandidate(twkmSign = 122, reading = "K’AK’", englishGloss = "fire",
        visualOverlap = .99, referenceGraph = "122bv")

    @Test fun aHighVisualScoreDoesNotImplyAnIdenticalDrawing() {
        val scan = TranslationRecord(glyphCandidates = listOf(fire))
        assertEquals(ReportOutcome.SUGGESTED, scan.reportEvidence().outcome)
        val exact = scan.copy(glyphCandidates = listOf(fire.copy(matchedReferenceDrawing = true)))
        assertEquals(ReportOutcome.MATCHED, exact.reportEvidence().outcome)
        assertEquals(ReportOutcome.UNMATCHED, scan.copy(glyphCandidates = emptyList()).reportEvidence().outcome)
    }

    @Test fun aLegacyUnnumberedCandidateKeepsItsPlaceAlongsideNumberedRegions() {
        val third = fire.copy(twkmSign = 32, regionIndex = 3)
        val scan = TranslationRecord(glyphScanKind = "BLOCKS", glyphRegionCount = 3,
            glyphCandidates = listOf(third, fire),
            glyphRegions = listOf(GlyphScanRegion(2, .5, 0.0, 1.0, 1.0), GlyphScanRegion(3, 1.0, .5, .8, .9)))
        val evidence = scan.reportEvidence()
        assertEquals(ReportOutcome.PARTIAL, evidence.outcome)
        assertEquals(fire, evidence.regions[0].candidate)
        assertNull(evidence.regions[1].candidate)
        assertEquals(third, evidence.regions[2].candidate)
        assertNull(evidence.regions[0].crop)
        assertEquals(GlyphCrop(.5f, 0f, 1f, 1f), evidence.regions[1].crop)
        assertNull(evidence.regions[2].crop)
    }
    @Test fun damageChangesTheReportLabelWithoutChangingTheReferenceCandidate() {
        val exact = GlyphScanCandidate(twkmSign = 122, visualOverlap = 1.0, matchedReferenceDrawing = true)
        val scan = TranslationRecord(glyphCandidates = listOf(exact), glyphDamagedRegions = listOf(1))
        val evidence = scan.reportEvidence()
        assertEquals("Possible reference for this fragment", evidence.resultLabel)
        assertEquals(ReportOutcome.SUGGESTED, evidence.outcome)
        assertEquals(exact, evidence.lead)
        assertEquals("No reference found for this fragment", scan.copy(glyphCandidates = emptyList()).reportEvidence().resultLabel)
    }
}
