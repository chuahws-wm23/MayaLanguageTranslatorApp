package com.chuahws.mayalanguageapp.integration.glyph

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import org.json.JSONObject

/**
 * SOURCE-LINKED VISUAL SEARCH of English-glossed Classic Maya logograms.
 *
 * Not a trained classifier. The English readings come from the pinned TWKM
 * source catalogue, limited to scholarly confidence levels 1..3 and signs
 * with at least two explicitly CC BY 4.0 standardized graph drawings.
 * Pretrained feature similarity has NOT been calibrated on independent photos.
 */
internal class GlyphEnglishMeaningCatalogue private constructor(
    val references: List<GlyphEnglishReference>,
    private val bits: ByteArray,
    private val ambiguousDrawings: List<ByteArray>,
    private val embeddings: () -> GlyphEmbeddingIndex,
) {
    companion object {
        const val INDEX_ASSET = "maya_twkm_logogram_index.json"
        const val IMAGE_ASSET = "maya_twkm_logogram_bitmap.bin"
        private const val SIDE = 64
        private const val REF_BYTES = SIDE*SIDE/8
        @Volatile private var cached: GlyphEnglishMeaningCatalogue? = null

        fun fromAssetsOrNull(context: Context): GlyphEnglishMeaningCatalogue? {
            val app = context.applicationContext
            val available = app.assets.list("")?.toSet().orEmpty()
            if(INDEX_ASSET !in available || IMAGE_ASSET !in available) return null
            return cached ?: synchronized(this) {
                cached ?: load(app).also { cached=it }
            }
        }

        private fun load(context: Context): GlyphEnglishMeaningCatalogue {
            val index=JSONObject(context.assets.open(INDEX_ASSET)
                .bufferedReader().use { it.readText() })
            require(index.getInt("format_version")==1)
            require(index.getInt("side")==SIDE && index.getInt("bytes_per_image")==REF_BYTES)
            require(index.getString("drawing_license")=="CC BY 4.0")
            val n=index.getInt("count")
            val rows=index.getJSONArray("entries")
            require(n in 100..5000 && rows.length()==n)
            val imageBits=context.assets.open(IMAGE_ASSET).use { it.readBytes() }
            require(imageBits.size == n*REF_BYTES)
            val references=List(n) { indexInData ->
                val r=rows.getJSONObject(indexInData)
                val scholarlyLevel=r.getInt("level")
                val sign=r.getInt("sign")
                val gloss=r.getString("english")
                require(scholarlyLevel in 1..3 && sign>0 && gloss.isNotBlank())
                GlyphEnglishReference(
                    offset=indexInData,
                    twkmSign=sign,
                    reading=r.getString("reading"),
                    english=gloss,
                    kind=r.getString("category"),
                    scholarlyLevel=scholarlyLevel,
                    graph=r.getString("graph"),
                    drawingSource=r.optJSONObject("drawing_source")?.let { source ->
                        GlyphDrawingSource(source.getString("creator"), source.getString("license"),
                            source.getString("source_url"), source.getString("adaptation"))
                    },
                )
            }
            require(references.map { it.twkmSign }.toSet().size==
                index.getInt("meaning_sign_count"))
            val conflicts = index.optJSONArray("ambiguous_drawings")
            val ambiguousDrawings = List(conflicts?.length() ?: 0) { row ->
                Base64.decode(requireNotNull(conflicts).getJSONObject(row).getString("bitplane"), Base64.NO_WRAP)
                    .also { require(it.size == REF_BYTES) }
            }
            return GlyphEnglishMeaningCatalogue(references, imageBits, ambiguousDrawings) {
                GlyphEmbeddingIndex.fromAssets(context)
            }
        }

        /**
         * Uncalibrated cosine of binary shape masks, in [0..1].
         * Does not provide a percentage probability of correct translation.
         */
        internal fun overlap(left: ByteArray, right: ByteArray): Float =
            GlyphVisualCatalogue.binaryCosine(left,right)
    }

    /** Entries for browsing, one representative drawing per sign identity. */
    val distinctSigns: List<GlyphEnglishReference> =
        references.distinctBy { it.twkmSign }.sortedBy { it.english }

    fun referenceFor(sign: Int, graph: String): GlyphEnglishReference? =
        references.firstOrNull { it.twkmSign == sign && it.graph == graph }
            ?: distinctSigns.firstOrNull { it.twkmSign == sign }

    fun imageFor(reference: GlyphEnglishReference): Bitmap {
        val start = reference.offset*REF_BYTES
        require(start>=0 && start+REF_BYTES<=bits.size)
        val pixels=IntArray(SIDE*SIDE)
        for(i in pixels.indices) {
            val mask=bits[start+(i ushr 3)].toInt() and 255
            pixels[i]=if((mask and (0x80 ushr (i and 7)))!=0) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels,SIDE,SIDE,Bitmap.Config.ARGB_8888)
    }

    private val identities = references.map { it.twkmSign.toString() }

    private fun identicalRows(query: ByteArray): BooleanArray = BooleanArray(references.size) { row ->
        query.indices.all { query[it] == bits[row * REF_BYTES + it] }
    }

    /** An identical normalized drawing carries direct evidence without embedding inference. */
    fun searchForScan(singleSignCrop: Bitmap, phonograms: GlyphVisualCatalogue): List<GlyphEnglishMatch> {
        val query = phonograms.canonicalBitplane(singleSignCrop) ?: return emptyList()
        val identical = identicalRows(query)
        val exact = references.asSequence()
            .filter { identical[it.offset] }
            .distinctBy { it.twkmSign }
            .take(2)
            .map { reference ->
                GlyphEnglishMatch(
                    reference, 1f, identicalNormalizedDrawing = true,
                    syllableConflict = phonograms.hasIdenticalDrawingForDifferentSign(query, reference.twkmSign),
                )
            }.toList()
        return checkCatalogueConflict(query, exact.ifEmpty { searchRanked(query, phonograms, 5, identical) })
    }

    fun search(
        singleSignCrop: Bitmap,
        phonograms: GlyphVisualCatalogue,
        top: Int = 3,
    ): List<GlyphEnglishMatch> {
        require(top in 1..10)
        val query = phonograms.canonicalBitplane(singleSignCrop) ?: return emptyList()
        return checkCatalogueConflict(query, searchRanked(query, phonograms, top, identicalRows(query)))
    }

    private fun checkCatalogueConflict(query: ByteArray, matches: List<GlyphEnglishMatch>): List<GlyphEnglishMatch> {
        val best = matches.firstOrNull() ?: return matches
        // Allow small normalization differences for the same published drawing.
        val sharedDrawing = ambiguousDrawings.any { reference ->
            overlap(query, reference) >= .95f && GlyphStrokeAgreement.compare(query, reference, 0) >= .99f
        }
        if (!sharedDrawing) return matches
        return listOf(best.copy(catalogueConflict = true)) + matches.drop(1)
    }

    private fun searchRanked(
        query: ByteArray,
        phonograms: GlyphVisualCatalogue,
        top: Int,
        identical: BooleanArray,
    ): List<GlyphEnglishMatch> {
        val index = embeddings()
        val vector = index.embed(query)
        val scores = index.similarities(vector, "logogram")
        require(scores.size == references.size)
        // Examine one extra identity when callers only request the top reference.
        val ranked = GlyphReferenceRanking.bestRows(scores, identities, identical, maxOf(top, 2))
        val strokeScores = mutableMapOf<Int, Float>()
        fun strokes(row: Int) = strokeScores.getOrPut(row) {
            GlyphStrokeAgreement.compare(query, bits, row * REF_BYTES)
        }
        val resolved = if (ranked.size >= 2 && !identical[ranked.first()]) {
            GlyphReferenceRanking.resolveCloseTie(scores, identities, ranked[0], ranked[1], ::strokes)
        } else null
        val resultRows = if (resolved != null) {
            listOf(resolved) + ranked.filter { identities[it] != identities[resolved] }
        } else ranked
        val matches = resultRows.take(maxOf(top, 2)).mapIndexed { rank, row ->
            GlyphEnglishMatch(
                references[row], scores[row], identical[row],
                strokeAgreement = if (rank == 0 && !identical[row]) strokes(row) else null,
                selectedByStrokes = rank == 0 && resolved != null,
                syllableConflict = rank == 0 &&
                    phonograms.hasIdenticalDrawingForDifferentSign(query, references[row].twkmSign),
            )
        }
        val word = matches.displayableReference()
        if (word != null && !word.identicalNormalizedDrawing &&
            phonograms.hasStrongerSyllableReference(query, index.similarities(vector, "phonogram"), word)
        ) return (listOf(word.copy(syllableConflict = true)) + matches.drop(1)).take(top)
        return matches.take(top)
    }
}

/** Glosses are SOURCE-PROPOSED, not proved by the user's photograph. */
internal data class GlyphEnglishReference(
    val offset: Int,
    val twkmSign: Int,
    val reading: String,
    val english: String,
    val kind: String,
    /** TWKM reading-evidence scale 1=most established; 8=most speculative. */
    val scholarlyLevel: Int,
    val graph: String,
    val drawingSource: GlyphDrawingSource? = null,
)

internal data class GlyphDrawingSource(
    val creator: String,
    val license: String,
    val sourceUrl: String,
    val adaptation: String,
)

internal data class GlyphEnglishMatch(
    val reference: GlyphEnglishReference,
    /** Embedding cosine resemblance; NOT historical or model confidence. */
    val visualOverlap: Float,
    val identicalNormalizedDrawing: Boolean = false,
    /** Fraction of strokes supported in both directions, computed for the leading drawing only. */
    val strokeAgreement: Float? = null,
    val selectedByStrokes: Boolean = false,
    val syllableConflict: Boolean = false,
    val catalogueConflict: Boolean = false,
)
