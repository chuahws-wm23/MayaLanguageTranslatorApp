# Maya Translate FYP test and demonstration guide

## Project summary

Maya Translate supports the study of Maya glyphs by comparing a photo or drawing with an offline reference catalogue. A user can scan a single glyph or a panel, inspect the boxed regions, read possible Maya readings and English glosses, and trace the drawings to their catalogue records. History, Favourites, research notes and PDF reports help record what the app found and what still needs checking. The forum supports questions, replies and likes.

The automatic scanner proposes regions before matching. If it finds no reliable suggestion, the user can open **Adjust crop and rescan**, redraw the box around one complete glyph, and compare the same photo again. **Browse dictionary references** opens the dictionary for manual investigation. The saved result retains the full-image preview and region coordinates so that readers can see what was compared.

## Implementation overview

| Stage | Implementation |
| --- | --- |
| Photo input | Android gallery or camera supplies an image. The app orients it and fits the preview without changing the selected region's coordinates. |
| Region selection | The automatic path proposes boxes for one glyph or a panel. The recovery editor applies the user-selected box to the same image. |
| Reference lookup | The app normalises the drawing and searches local TWKM reference assets. The result may include an exact drawing match, a visual suggestion, or an abstention. |
| Research record | A saved scan records the preview, region bounds, and reference candidates. Favourites use independent records, and PDF exports combine scan evidence with catalogue citations and optional research notes. |
| Account and community | Firebase Authentication identifies the user. Firestore stores account records, saved activity, and forum discussions. Android keeps the recognition comparison available offline. |

## Reading the results

| Result | How to interpret it |
| --- | --- |
| Reference drawing matched | The normalised image matches a stored drawing. The surrounding inscription determines whether the proposed reading is appropriate. |
| Closest reference found | The app found a visually similar reference that passed its checks. The score measures visual resemblance to that reference. A confirmed reading needs inscription context. |
| No match or no readable glyph | The app could not offer a suitable reference. Check the region, redraw it if needed, search the dictionary, or try a clearer photo. |

The scanner uses catalogue fixtures to check software behaviour. Measuring camera-photo accuracy requires independently labelled photographs, documented sample selection, and a record of incorrect suggestions and abstentions.

## Demonstration

1. Sign in with a test account. From **Scan a glyph**, open `01-fire-twkm-122bv.png` from the demo kit and tap **Scan picture**. Show the box, the proposed reading **K’AK’**, the English gloss **fire**, and the reference comparison.
2. Open the reference in the dictionary. Show the drawing ID and follow the source link. The sign can appear in different contexts, so a gloss alone gives only part of an inscription's meaning.
3. Open `02-four-glyph-panel.png`, run a scan, and tap the numbered regions to show how the comparison changes. Show **K’UH** as a second example. Its glyph entry uses the gloss **god / idol** and explains its religious context.
4. Use the kit's unfamiliar image or the recorded recovery example to show a no-match outcome. Tap **Adjust crop and rescan**, keep the entire glyph inside the new box if one is present, or use **Browse dictionary references**. The recovery screenshots show the deliberate blank crop and the corrected fire crop from the same test image.
5. Save the successful scan to **Favourites**. In **Reports**, select it and preview a PDF containing the full scan, the crop and the reference. Add a note describing the image source or what to verify.
6. Use **My activity** to show the scan chart and published forum discussion count. In **Community**, a useful demo question is “Which details distinguish the two K’AK’ drawings?” To demonstrate replies, use a second test account.

## Demo dictionary sources

| Example | Source |
| --- | --- |
| K’AK’ · fire · TWKM #122, drawing 122bv | [TWKM drawing](https://classicmayan.org/portal/sc/client/data/images/graphs/3r4st.0.jpg) |
| K’UH · god / idol · TWKM #32, drawing 32vb | [TWKM drawing](https://classicmayan.org/portal/sc/client/data/images/graphs/3r83n.0.jpg) |

The drawings come from the Text Database and Dictionary of Classic Mayan (TWKM), University of Bonn. Standardised drawings by Christian Prager are licensed under CC BY 4.0. The catalogue and both drawing links returned HTTP 200 during release preparation. [TWKM catalogue](https://classicmayan.org/portal/signcatalog) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

## Release test evidence

Tests used a software Android emulator with a 360 × 740 viewport for the main flows and a 320 × 650 viewport for the dark-mode crop check. Firestore tests ran against a local test project.

| Check | Evidence |
| --- | --- |
| Build and unit tests | The debug app and Android test APK compiled. All 195 unit tests passed. |
| Single reference and no-readable-image outcome | The K’AK’ reference matched TWKM #122 on the drawing fixture. In the scanner journey, the blank low-contrast input offered photo guidance without a reference. |
| Simulated screen photo and multi-glyph panel | The textured single-image fixture returned its expected sign. The four-glyph fixture returned TWKM signs 32, 44, 548 and 4 in four separate regions, in the expected order. This case passed on an emulator rerun after the initial timeout. |
| Visual similarity display | The result test verified the existing decision boundary and displayed a similarity percentage only for an eligible suggestion. |
| Crop recovery | The first attempt compared a blank region. Dragging the box to the glyph found K’AK’ on the same photo. The test checked that the corrected region was recorded and that cancelling the editor kept the previous box. |
| Compact dark mode | The crop dialog, recovery actions and matched reference remained readable at the smaller viewport. The crop and its reference drawing loaded after rescanning. |
| Dictionary | The scanner opened the matching catalogue drawing. The artwork check verified the resolved reference image and the attribution attached to the fire variants. |
| Account journey | A local test account registered, signed in, scanned a glyph, saved a Favourite, opened History and the dictionary, and signed back in. The scan and Favourite were still present. |
| PDF export | The emulator saved an illustrated scan PDF, shared a text-only report, and exported an activity summary on one page. |
| Forum | The Android editor, photo and text discussion cards, and back navigation passed. Five Firebase tests covered account persistence, permissions, scan history clearance, forum counts, publishing, replies, and likes. |

## Physical Android phone checklist

Physical camera and small-screen testing remains pending. Use the release branch and the supplied images. Record the Android version, device model, lighting, expected outcome, actual outcome, and one screenshot per case.

| Case | Input and expected behaviour |
| --- | --- |
| Gallery single glyph | Open `01-fire-twkm-122bv.png`. Look for one region and the fire reference. |
| Gallery panel | Open `02-four-glyph-panel.png`. Select each region and check its crop and reference. |
| Camera pointed at a screen | Enlarge the fire image on a computer screen, then photograph it with the app. Record whether the box includes the whole glyph and whether the suggestion is correct. |
| Unrelated image | Open `03-unrelated-dashboard.png`. Check for an abstention and verify that recovery actions are visible. Record any false suggestion. |
| No-match recovery | Use `04-crop-practice.png` or a difficult photo. When the app abstains, choose the glyph area and rescan. Check that the new box is saved with the attempt. |
| Small screen and themes | Open the crop dialog and a dictionary entry in light and dark mode. Check that the crop actions fit and the back controls return to the expected screen from a dictionary entry, scan details and a forum post. |
| Account persistence | Save a Favourite, export a report, and publish a test discussion. Reopen the app and sign in. Check History, Favourites and the forum count. |
