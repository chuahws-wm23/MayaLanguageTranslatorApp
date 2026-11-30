package com.chuahws.mayalanguageapp.presentation.dictionary

import android.content.Context
import com.chuahws.mayalanguageapp.integration.glyph.GlyphDrawingSource
import org.json.JSONObject

private const val DRAWING_EVIDENCE_ASSET = "maya_dictionary_evidence.json"
internal const val LA_AMELIA_PAPER = "https://classicmayan.org/portal/doc/3"
internal const val FIRE_GUIDE = "https://mayaglyphs.org/CWLhtml/K%27AHK%27logo.html"
internal const val FIRE_ENTRY_GUIDE = "https://mayaglyphs.org/CWLhtml/OCH%20K%27AHK%27logo.html"

internal data class CatalogueExample(val name: String, val start: Int?, val end: Int?) {
    fun dateLabel(): String? {
        if (start == null && end == null) return null
        fun year(value: Int) = if (value < 0) "${-value} BCE" else "$value CE"
        return when {
            start == null -> "by ${year(requireNotNull(end))}"
            end == null -> "from ${year(start)}"
            start == end -> year(start)
            start >= 0 && end >= 0 -> "$start–$end CE"
            else -> "${year(start)} to ${year(end)}"
        }
    }
}

internal data class StudySource(val title: String, val url: String, val pages: String? = null)
internal data class DrawingEvidence(
    val source: GlyphDrawingSource,
    val clues: List<String>,
    val occurrences: Int?,
    val objectCount: Int,
    val examples: List<CatalogueExample>,
    val publication: StudySource?,
    val snapshotUrl: String,
)

internal object GlyphDrawingEvidence {
    @Volatile private var cached: JSONObject? = null

    /** Caller loads from a worker dispatcher. All subsequent reads use the shared offline index. */
    fun find(context: Context, graph: String): DrawingEvidence? {
        val index = cached ?: synchronized(this) {
            cached ?: runCatching {
                JSONObject(context.assets.open(DRAWING_EVIDENCE_ASSET).bufferedReader().use { it.readText() })
                    .also { require(it.getInt("version") == 1) }
            }.getOrNull()?.also { cached = it }
        } ?: return null
        val row = index.getJSONObject("drawings").optJSONObject(graph) ?: return null
        val clues = row.optJSONArray("clues")
        val examples = row.optJSONArray("examples")
        return DrawingEvidence(
            source = GlyphDrawingSource(row.getString("creator"), row.getString("license"),
                row.getString("source_url"), row.optString("adaptation")),
            clues = List(clues?.length() ?: 0) { requireNotNull(clues).getString(it) },
            occurrences = row.optInt("occurrences", -1).takeIf { it >= 0 },
            objectCount = row.optInt("object_count"),
            examples = List(examples?.length() ?: 0) {
                val example = requireNotNull(examples).getJSONObject(it)
                CatalogueExample(example.getString("name"),
                    example.optInt("start").takeUnless { example.isNull("start") },
                    example.optInt("end").takeUnless { example.isNull("end") })
            },
            publication = row.optJSONObject("publication")?.let {
                StudySource(it.getString("name"), it.getString("url"), it.optString("pages").ifBlank { null })
            },
            snapshotUrl = index.getString("snapshot"),
        )
    }
}

internal data class DrawingStudyNote(
    val appearance: String,
    val contextTitle: String? = null,
    val context: String? = null,
    val source: StudySource? = null,
)

private val fireShapes = StudySource("Fire sign variants · Learner’s Maya Glyph Guide", FIRE_GUIDE)
private val royalNames = StudySource("Vepretskii and Davletshin · TWKM Research Note 22", LA_AMELIA_PAPER)

internal val drawingStudyNotes = mapOf(
    "122bv" to DrawingStudyNote(
        "Start with the two curls at the top. Below them is a rounded panel with a vertical strip down the middle and rows of lines and dots on both sides.",
        source = fireShapes,
    ),
    "122bt" to DrawingStudyNote(
        "Look for two joined curls. The left curl hooks inward and the right curl ends in a wave. This short form uses the top part of the full fire sign.",
        source = fireShapes,
    ),
    "122mp" to DrawingStudyNote(
        "Look for three curls in one narrow row. The middle curl folds inward and the curls on either end wave outward.",
        source = fireShapes,
    ),
    "122hp" to DrawingStudyNote(
        "The upper curls and striped panel sit above a large head shape. Look to the top and centre when you compare this form with the simpler fire drawings.",
        source = fireShapes,
    ),
    "122fc" to DrawingStudyNote(
        "Start at the small pair of curls above the head. Follow the design down to the full seated figure and its bent arms.",
    ),
    "122-crosshatched-study" to DrawingStudyNote(
        "The two curls and rows of dots follow the catalogue drawing. Notice the criss-cross pattern added to the strip in the centre.",
        "Modern study illustration",
        "This adaptation adds a texture for practice comparing drawings. The source image shows the original TWKM 122bv.",
    ),
    "122-gallet" to DrawingStudyNote(
        "The wavy curl sits on the left and the tighter spiral on the right. Look below them for two side panels made of short lines and dots.",
        "Modern reference illustration",
        "Hervé Gallet’s drawing illustrates the fire sign. Its source page provides the complete image and artwork credit.",
    ),
    "122-la-amelia" to DrawingStudyNote(
        "Trace the inward curve at the top left and the wavy line to the right. The dotted portions give you a way to compare this drawing with the cleaner catalogue forms.",
        "La Amelia hieroglyphic stairway · Step 1",
        "This drawing comes from a passage about the ruler’s birth. The authors read the fire sign near the start of his secondary name. See figure 3b, blocks B2–A3.",
        royalNames,
    ),
    "122-kerr-955" to DrawingStudyNote(
        "The brushwork is uneven. Start with the curl at the top, then follow the long curved stroke below it.",
        "Codex-style vase K0955",
        "This fire sign opens a name also found on other Classic Maya objects. The paper compares the spelling on this vase with one on Copán Stela N. See figure 4b.",
        royalNames,
    ),
    "168-dresden-53" to DrawingStudyNote(
        "Look for the two rounded compartments. One contains several small shapes, while the other has two short upright marks.",
        "Dresden Codex · page 53",
        "This drawing isolates AJAW from a spelling of ajawtaak, a plural form meaning lords. See figure 2e.",
        royalNames,
    ),
    "168-palenque-g9" to DrawingStudyNote(
        "Look for the small shape in the left compartment and the diagonal strokes in the lower right. Compare this layout with the thicker lines of the Dresden drawing.",
        "Palenque · Temple of the Inscriptions",
        "This is the AJAW part of a spelling of ajawtaak, meaning lords, on the Central Tablet at G9. See figure 2a.",
        royalNames,
    ),
    "1697-morley-head" to DrawingStudyNote(
        "Follow the face in profile. Then find the small sun-like mark on the rounded panel behind the eye.",
        "Published drawing · 1915",
        "Sylvanus G. Morley published this head form as a calendar day sign. See figure 34h for the other forms illustrated alongside it.",
    ),
)

internal data class SignUsage(val example: String, val explanation: String, val source: StudySource)

internal fun signUsage(entry: ArchiveEntry): SignUsage? {
    return when (entry.word?.twkmSign) {
        122 -> SignUsage(
            "Yaxchilan · Lintel 31, J4",
            "The guide reads the expression och k’ahk’ here. Its words describe fire entering, a phrase used for a ceremony. In this example the fire sign is one part of the expression.",
            StudySource("Fire-entering examples · Learner’s Maya Glyph Guide", FIRE_ENTRY_GUIDE),
        )
        168 -> SignUsage(
            "Palenque · Central Tablet, G9",
            "The tablet uses AJAW together with a plural ending to write ajawtaak, meaning lords.",
            royalNames,
        )
        548 -> SignUsage(
            "The Maya Long Count",
            "In a Long Count date haab can denote a unit of 360 days. The similarly named Haab calendar follows a separate cycle of 365 days.",
            StudySource("HAAB · Learner’s Maya Glyph Guide", "https://mayaglyphs.org/CWLhtml/HAABlogo.html"),
        )
        else -> if (entry.word == null && entry.title == "chi") {
            SignUsage(
                "Yaxchilan · Lintel 31, J4",
                "In the guide’s reading of och k’ahk’, the small chi sign helps spell ochi, the verb in the phrase. Look at the published block to see how the sound sign fits next to the larger signs.",
                StudySource("Fire-entering examples · Learner’s Maya Glyph Guide", FIRE_ENTRY_GUIDE),
            )
        } else null
    }
}
