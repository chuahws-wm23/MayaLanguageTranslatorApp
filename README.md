# MayaLanguageTranslatorApp

Maya Translate is an Android Final Year Project for studying Maya glyphs. The scanner compares photos or drawings with the bundled reference catalogue and shows proposed readings and English glosses. Users can inspect the scan regions, follow catalogue sources, save findings, and export research PDFs.

## Run in Android Studio

The current app is on the `forum-ui-redesign` branch.

```powershell
git switch forum-ui-redesign
git pull --ff-only origin forum-ui-redesign
```

Sync Gradle and run the app on an Android phone or emulator. Use **Scan a glyph** from Home to choose a gallery image or take a photo. The app uses bundled reference assets for offline matching. Account and forum features use the project's Firebase Authentication and Cloud Firestore configuration.

See the [FYP testing and demo guide](docs/FYP_TEST_AND_DEMO.md) for a walkthrough, test evidence, demo references, and the physical-phone checklist.

## App features

- **Scanner** for single glyphs and panels, with numbered comparison regions. If a region has no reliable suggestion, adjust the crop and rescan, browse the dictionary, or try another photo. **Mark as damaged** labels only the selected region and keeps any reference tentative.
- **Glyph dictionary** with word signs, syllables, alternate drawings, learning notes, and source links.
- **Research notes, Favourites, and History** for organising findings and revisiting scans.
- **Reports** for exporting scan evidence or a weekly activity summary as a PDF.
- **My activity** with scan totals, a seven-day chart, and a count of published forum discussions.
- **Community** for glyph questions, images, comments, and likes.

Visual similarity measures resemblance to a reference drawing. Even an identical normalised drawing needs inscription context before treating its proposed reading as a confirmed interpretation.

## Glyph dictionary drawing evidence

The drawing guide uses the selected drawing ID to show its source, visual clues, and available object records. Catalogue counts refer to the pinned TWKM snapshot. Each listed object belongs to the selected form’s catalogue record. Supplemental drawings show their own source and editorial treatment. [TWKM catalogue methodology](https://classicmayan.org/portal/doc/246)

To rebuild the offline evidence, download the graphs, artefacts, entities, and bibliography Parquet tables from the revision recorded in `app/src/main/assets/reference_art/index.json`. Name them `graphs.parquet`, `artefacts.parquet`, `entities.parquet`, and `bibliography.parquet` in one folder. Then run `python ml/logogram_expansion/build_dictionary_evidence.py SNAPSHOT_FOLDER` with PyArrow installed. [Pinned TWKM dataset](https://huggingface.co/datasets/tadad/twkm-maya-glyphs/tree/73fe9da1d975a5f1e588c7d42c952dfda53cefd0)

## Community Q&A on Firebase Spark

Signed-in members can post questions and comments immediately. Each member can like or unlike a question, and the discussion shows the total. The question form accepts an optional compressed JPEG and previews it before posting. The forum is for Maya glyph discussions. Relevance is not automatically screened.

Use the same project ID as in `app/google-services.json`. Deploy the Firestore rules with the Firebase CLI, or paste `firestore.rules` into **Firestore Database → Rules** and click **Publish**. The current rules also let scan owners save or remove a damage label and update their existing Favourite copy.

```sh
firebase deploy --only firestore:rules --project PROJECT_ID
```

This forum uses Firebase Authentication and Cloud Firestore. No function, storage bucket or API key is required. The normal Spark Firestore quotas apply. Existing public questions and replies remain readable as discussions and comments. Previously queued submissions, if any, stay private.

Run `npm --prefix validation/firebase test` to exercise posting, attachments, and ownership checks with the Firebase emulators.
