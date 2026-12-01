package com.chuahws.mayalanguageapp.integration.glyph

import org.junit.Assert.*
import org.junit.Test

class GlyphWhitespaceDetectorTest {
    private fun panel(rows: Int, columns: Int): Triple<IntArray,Int,Int> {
        val w=columns*100+40;val h=rows*100+40
        val gray=IntArray(w*h){255}
        for(r in 0 until rows)for(c in 0 until columns)
            for(y in 30+r*100 until 90+r*100)for(x in 30+c*100 until 90+c*100)
                if(x%100<38 || x%100>81 || y%100<38 || y%100>81)gray[y*w+x]=0
        return Triple(gray,w,h)
    }
    @Test fun detectsTwoByTwoAndSingleRowWithoutRequiringDarkGridSeams() {
        for((rows,cols) in listOf(2 to 2,1 to 3,3 to 1)) {
            val(g,w,h)=panel(rows,cols); val found=GlyphWhitespaceDetector.detect(g,w,h)
            assertEquals(rows*cols,found.size)
            assertEquals(rows,found.maxOf{it.row});assertEquals(cols,found.maxOf{it.column})
        }
    }
    @Test fun keepsOneExtraRegionWhenTheLayoutExceedsTheScanLimit() {
        for ((rows, columns) in listOf(6 to 8, 7 to 7, 8 to 8)) {
            val width = columns * 100
            val height = rows * 100
            val gray = IntArray(width * height) { 255 }
            for (row in 0 until rows) for (column in 0 until columns) {
                for (y in row * 100 + 30 until row * 100 + 60) {
                    for (x in column * 100 + 30 until column * 100 + 60) gray[y * width + x] = 0
                }
            }
            assertEquals(minOf(rows * columns, MAX_GLYPH_SCAN_REGIONS + 1),
                GlyphWhitespaceDetector.detect(gray, width, height).size)
        }
    }

    @Test fun lightStrokesOnNearBlackHaveTheSameLayoutAsDarkStrokesOnWhite() {
        for ((rows, columns) in listOf(2 to 2, 1 to 3, 3 to 1)) {
            val (gray, width, height) = panel(rows, columns)
            val expected = GlyphWhitespaceDetector.detect(gray, width, height)
            val inverted = IntArray(gray.size) { if (gray[it] == 255) 20 else 210 }
            assertEquals(expected, GlyphWhitespaceDetector.detect(inverted, width, height))
        }
    }

    @Test fun ignoresNonUniformDarkBackground() {
        val (gray, width, height) = panel(2, 2)
        val textured = IntArray(gray.size) {
            when {
                gray[it] == 0 -> 210
                it % 4 == 0 -> 73
                else -> 18
            }
        }
        assertTrue(GlyphWhitespaceDetector.detect(textured, width, height).isEmpty())
    }

    @Test fun smallLightOrnamentOnDarkDoesNotSplitASingleGlyph() {
        val (gray, width, height) = panel(1, 1)
        for (y in 104..124) for (x in 49..69) gray[y * width + x] = 0
        val inverted = IntArray(gray.size) { 255 - gray[it] }
        assertTrue(GlyphWhitespaceDetector.detect(inverted, width, height).isEmpty())
    }

    @Test fun blankAndSingleRingHaveNoInventedMultipleRegions() {
        assertTrue(GlyphWhitespaceDetector.detect(IntArray(200*200){255},200,200).isEmpty())
        val(g,w,h)=panel(1,1);assertTrue(GlyphWhitespaceDetector.detect(g,w,h).isEmpty())
    }
    @Test fun refusesDarkTexturedBackground() {
        val(g,w,h)=panel(2,2)
        for(i in g.indices)g[i]=if(g[i]==255)100 else 0
        assertTrue(GlyphWhitespaceDetector.detect(g,w,h).isEmpty())
    }
    @Test fun tinyDetachedMarkDoesNotBecomeAnotherGlyph() {
        val(g,w,h)=panel(1,1)
        for(y in 110..114)for(x in 30..34)g[y*w+x]=0
        assertTrue(GlyphWhitespaceDetector.detect(g,w,h).isEmpty())
    }
    @Test fun thinStrokedGlyphIsNotMergedIntoItsDenseNeighbour() {
        val w=240;val h=140;val gray=IntArray(w*h){255}
        for(c in 0..1)for(y in 30 until 90)for(x in 30+c*100 until 90+c*100) {
            val thickness=if(c==0)1 else 12
            if(x<30+c*100+thickness || x>=90+c*100-thickness || y<30+thickness || y>=90-thickness)
                gray[y*w+x]=0
        }
        assertEquals(2,GlyphWhitespaceDetector.detect(gray,w,h).size)
    }

    @Test fun lowDetailFragmentIsPreservedForReviewInsteadOfOversegmented() {
        val w=240;val h=140;val gray=IntArray(w*h){255}
        for(t in 0 until 20) {
            gray[(30+t)*w+30+t]=0
            gray[(66+t)*w+30+t]=0
        }
        for(y in 30 until 90)for(x in 130 until 190)
            if(x<138 || x>=182 || y<38 || y>=82)gray[y*w+x]=0
        assertEquals(2,GlyphWhitespaceDetector.detect(gray,w,h).size)
    }

}
