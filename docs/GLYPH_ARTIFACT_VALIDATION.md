# Glyph scanner reference expansion and artifact-photo check

The Android reference gallery adds four drawings for three existing readings. The scanner uses the same pretrained feature extractor and 85% minimum visual similarity for approximate matches.

| Reading | Added drawing | Source |
| --- | --- | --- |
| K’AK’ (fire), TWKM 122 | Isolated sign from vase K0955 | Sergei Vepretskii after Justin Kerr, figure 4b. [TWKM Research Note 22](https://classicmayan.org/portal/doc/3) |
| AJAW (lord or ruler), TWKM 168 | Two forms from the Palenque Central Tablet, G9, and Dresden Codex, page 53 | Sergei Vepretskii, figures 2a and 2e. [TWKM Research Note 22](https://classicmayan.org/portal/doc/3) |
| K’IN (day or sun), TWKM 1697 | Head form of the day sign | Sylvanus G. Morley, 1915, figure 34h. [An Introduction to the Study of the Maya Hieroglyphs](https://en.wikisource.org/wiki/An_Introduction_to_the_Study_of_the_Maya_Hieroglyphs/Chapter_3) |

The TWKM note licenses the drawings under CC BY 4.0, subject to the figure credits. Morley’s drawing is public domain. The app records the creator, license, source and crop for each drawing. [TWKM sign catalogue licensing](https://classicmayan.org/portal/doc/246)

The catalogue index also keeps fingerprints for two drawings the pinned TWKM export assigns to more than one sign. These fingerprints can withhold a suggestion when the uploaded drawing is nearly identical. The affected pairs are 184vc/544st and 1690bt/1691bt. The four source graphs are excluded from the ranked gallery. The regression uses Christian Prager’s CC BY 4.0 source artwork for 544st/184vc. [Bonn source image](https://classicmayan.org/portal/sc/client/data/images/graphs/3r9q3.0.jpg)

The gallery build workflow exports the index, bitplanes and embeddings together as a review artifact. Publishing a refreshed gallery requires committing and validating those assets together.

## Android before-and-after check

The baseline was `763179b`. Both builds scanned the same files through the automatic **Scan picture** path. The results report the sign the app would display. The stock fire percentage measures visual similarity.

| Cases | Baseline | Updated |
| --- | --- | --- |
| Stock fire image | K’AK’, 91.64% | K’AK’, 91.64% |
| Added fire and AJAW artwork, three inputs | No match on all three | K’AK’ for the K0955 drawing and AJAW for both title drawings |
| Published fire forms outside the added gallery, three inputs | No match on all three | No match on all three |
| Lintel 24 D1 and Lintel 26 H2, two crops per carved block | No match on all four | No match on all four |
| Princeton AJAW ornament and Carlos Museum ceramic motif | No match on either | No match on either |
| Catalogue drawing shared by 184vc and 544st | Incorrectly showed TWKM 504 | Withheld the suggestion |
| Stock controls for NAAB, PAS and EK’, exact bundled fire, light and dark panels | Expected signs displayed | Expected signs displayed |
| The fire lookalike syllable and two published lookalike drawings | Withheld suggestions | Withheld suggestions |

The photo check used **six inputs from four artifact groups**. The two views of each lintel block count as one artifact group. The published readings and museum labels establish what to look for in context. The crops were selected manually and have no independent exact-sign adjudication. Recognition of the supplied gallery drawings checks coverage only. No improvement was measured on these artifact photos.

## Photo provenance

- **Yaxchilan Lintel 24, D1.** A close crop and a larger block crop from Michel wal’s CC BY-SA 3.0 photograph. Sánchez Gamboa and Krempel identify fire in the block. [Photo](https://commons.wikimedia.org/wiki/File:Yaxchilan_Lintel_24.jpg) [Published reading](https://www.mesoweb.com/monuments/Yaxchilan/media/Lintel_24.pdf)
- **Yaxchilan Lintel 26, H2.** A lower-sign crop and a wider block crop from the frontal-edge photograph, Peabody accession 2004.15.5.5.26. At 1410 × 342 pixels, the crop bounds were `[684,183,758,244]` and `[668,158,759,244]`, in left/top/right/bottom order. Sánchez Gamboa and Krempel transcribe the block as OCH–K’AHK’. The archive photograph was used locally for evaluation. [Peabody corpus and photograph](https://peabody.harvard.edu/yaxchilan) [Published reading](https://www.mesoweb.com/monuments/Yaxchilan/media/Lintel_26.pdf)
- **Princeton University Art Museum y1983-51.** The museum identifies the pectoral as being in the form of AJAW. [Museum record](https://artmuseum.princeton.edu/art/collections/objects/32863)
- **Carlos Museum ceramic motif.** Gary Todd’s CC0 photo identifies the motif as “7 Ahau”. The same close-up is reproducible with the repository’s [public photo probe](../ml/logogram_expansion/public_photo_probe.py). [Photo](https://commons.wikimedia.org/wiki/File:Maya_Ceramic%2C_Late_Classic%2C_%227_Ahau%22_Glyph%2C_711-889_AD_%2810452410093%29.jpg)

A follow-up photo set needs more source-checked locations on separate artifacts and explicit review of sign boundaries. Evaluate correct suggestions, wrong suggestions and withheld results on that set before changing the display cutoff.
