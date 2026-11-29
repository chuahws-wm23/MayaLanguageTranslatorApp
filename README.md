# MayaLanguageTranslatorApp

> Glyph retrieval update: see [implementation, measured development results and
> testing instructions](docs/GLYPH_EMBEDDING_RETRIEVAL_AND_ARCHIVE_DESIGN.md).
> The scanner now offers five unconfirmed reference alternatives using pretrained
> visual embeddings. Independent camera-photo reliability remains unvalidated.


Android Final Year Project application focused on recognising supported Maya glyph drawings and showing proposed English meanings. Existing modern Yucatec Maya text tools are retained separately.

## Application

The fyp-development branch contains the application flow:

- account registration, login, logout and password reset
- camera and gallery input for experimental offline Maya glyph recognition
- single-glyph crop selection, EXIF orientation handling and manual rotation
- bundled TinyGlyphNet v1 model with unverified suggestions and a review fallback
- typed Yucatec Maya ↔ English dictionary/phrase lookup
- English speech recognition
- device text-to-speech playback
- translation history with search/filter/delete
- searchable dictionary browsing
- saved vocabulary
- usage analytics
- profile editing
- moderated Community Q&A for Maya glyph questions, replies and optional photos
- Firebase Authentication and Cloud Firestore repositories
- development-mode repositories for testing before Firebase setup

The sidebar groups navigation into Explore, Research and Account. Home links directly to the scanner, glyph dictionary, community and recent scans.

## Scope

New images selected through **Photo translation** now use the **Maya glyph recognition** screen, not Latin-script text OCR.

TinyGlyphNet v1 supports five experimental reference categories: Deer (CHIJ), Hawk (MUWAAN), Jaguar (HIX), Star (EK') and Cacao (KAKAW), plus an OTHER category. KAKAW is treated as a whole-block example. This is not a general ancient Maya inscription translator. Proposed readings need specialist review, and real-world recognition accuracy has not been established.

The retained text, voice and dictionary features target modern Yucatec Maya written in Latin orthography. Those features and their stored text records are separate from glyph recognition. Older photo History items can still replay their original recognised text. New glyph scans are not automatically stored as verified dictionary entries or written into the existing text-history schema.

See `docs/GLYPH_ANDROID_INTEGRATION.md` and `docs/glyph_v1_training_report.json` for runtime details, provenance, limitations and phone-testing requirements. Earlier OCR-specific documents describe the previous photo workflow.

## Branches

- main — clean baseline
- fyp-development — active FYP application branch

## Run in Android Studio

1. Check that local changes are saved, then checkout fyp-development.
2. Pull the latest changes with `git pull --ff-only origin fyp-development`.
3. Sync Gradle.
4. Run the app configuration on an emulator or Android device.
5. Before Firebase is configured, create a temporary development account.
6. Open Home > Photo translation, choose or capture an image, crop one glyph and tap **Recognise glyph**.
7. For persistent account/text data, follow `docs/FIREBASE_SETUP.md`.

The 29,420-byte glyph model is bundled in `app/src/main/assets/maya_glyph_v1.mgl`. No separate model copy, Python installation, training dataset or model server is required on the phone. Recognition runs offline; account and Firestore features still have their existing connectivity requirements.

## Translation engines

The glyph screen uses custom Kotlin inference with the bundled TinyGlyphNet v1 weights. Outputs are labelled as possible, unverified meanings, not validated translations. Model scores are not shown as accuracy percentages.

The retained text/voice implementation uses verified dictionary / phrase lookup.

An experimental direct **Yucatec Maya ↔ English neural machine translation** pipeline is available under `ml/`. It is designed as a future fallback for text not found in the verified dictionary. That text model is not connected to the Android app until it has been trained and evaluated; it is separate from the bundled image-recognition model.

See:

- `ml/README.md`
- `docs/NMT_EXPERIMENT.md`
- `docs/GLYPH_ANDROID_INTEGRATION.md`

## Development sample dictionary

A small source-checked dictionary is included so the text interface can be tested before Firestore is ready.

Example English searches:

- water
- house
- tree
- moon
- green
- turtle
- papaya
- person
- cloud
- stone
- forest
- book
- make
- understand
- with

This sample is not the final dataset. See docs/DATA_SOURCES.md.

## Firebase collections

The application expects:

- users
- dictionary
- translations
- savedVocabulary
- analytics
- communityQuestions and their `replies` subcollections
- communityQuestionImages
- communitySubmissions and their private `items` subcollections

Security rules are included in firestore.rules.

Firebase configuration files and Admin service-account credentials must not be committed to Git.

## Dictionary dataset

The modern Yucatec Maya dictionary is prepared through the dataset scripts:

- dataset/scripts/convert_kaikki.py
- dataset/scripts/validate_dictionary.py
- dataset/scripts/import_firestore.py

See docs/DATA_SOURCES.md for the source and attribution notes. These text-dictionary scripts do not train the glyph recogniser.

## Dataset quality workflow

The repository separates three concepts for the text dictionary:

1. **Source data** — machine-readable Yucatec Maya data downloaded from Kaikki / English Wiktionary.
2. **Application dictionary** — cleaned CSV imported to Firestore. Automatically imported rows remain `verified=false`.
3. **Evaluation set** — a manually reviewed subset used to report translation accuracy/coverage. Only rows explicitly marked `verified=true` are scored.

Build the dictionary locally with:

```bash
python dataset/scripts/download_kaikki.py
python dataset/scripts/convert_kaikki.py dataset/raw/kaikki-yucatec-maya.jsonl dataset/processed/maya_english_dictionary.csv
python dataset/scripts/validate_dictionary.py dataset/processed/maya_english_dictionary.csv --report dataset/processed/validation_report.json
python dataset/scripts/prepare_evaluation_sample.py dataset/processed/maya_english_dictionary.csv dataset/evaluation/manual_evaluation.csv --size 200
```

After manually checking the evaluation CSV, score only the approved rows:

```bash
python dataset/scripts/evaluate_dictionary.py dataset/processed/maya_english_dictionary.csv dataset/evaluation/manual_evaluation.csv
```

A GitHub Actions workflow builds and validates the public Kaikki dataset and publishes the processed CSV as a workflow artifact. It does not establish glyph-recognition accuracy.

### Moderated Community Q&A

Only approved questions, approved replies, and their approved attachments are visible in the forum. The Android app sends text and any optional JPEG to the authenticated `submitCommunityPost` Cloud Function. The function checks text against the discussion, checks the picture separately when present, and queues uncertain or unavailable decisions for private review. Users can see their decisions in **My submissions**.

To enable the forum on an existing Firebase project with Functions billing enabled, set the Gemini API key as a Firebase secret, then deploy the function, rules, and indexes to the same project identified by `app/google-services.json`.

```sh
firebase functions:secrets:set GEMINI_API_KEY --project PROJECT_ID
firebase deploy --only functions:submitCommunityPost,firestore:rules,firestore:indexes --project PROJECT_ID
```

The default moderation model is `gemini-2.5-flash`. Set `MAYA_MODERATION_MODEL` in the Functions environment if the project uses another Gemini model that supports image input and structured JSON output.

Publish the new Android build after the indexes are ready. The updated Android client queries approved posts and submits through the function. Existing posts from the earlier board are hidden until reviewed. A maintainer with Application Default Credentials for the project can queue them, inspect text and an optional local JPEG, and record decisions without an in-app admin section.

```sh
npm --prefix functions ci
npm --prefix functions run review -- PROJECT_ID queue-legacy
npm --prefix functions run review -- PROJECT_ID list
npm --prefix functions run review -- PROJECT_ID show SUBMISSION_ID review-image.jpg
npm --prefix functions run review -- PROJECT_ID approve SUBMISSION_ID
npm --prefix functions run review -- PROJECT_ID reject SUBMISSION_ID "Explain which part is unrelated."
```

Review a question before its legacy replies. Only request a local JPEG path when an attachment is present. For development, run `npm --prefix functions test` for the ingestion and moderation decision tests, and `npm --prefix validation/firebase test` for Auth and Firestore emulator tests. These tests use controlled model responses.
