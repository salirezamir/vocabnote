# Vocab Notebook

An editorial, offline-first **Android 7-Column Vocabulary Notebook** built with Kotlin, Jetpack Compose, and Material 3. Organize vocabulary notebooks with bring-your-own offline dictionary compatibility , online dictionary APIs, optional Gemini AI smart-fill, word-to-voice pronunciation, flashcards, cloud sync, and printable study sheets.

[![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)



---

## Screenshots

> Drop your app screenshots into `docs/screenshots/` using the filenames below to populate the gallery.

| 7-Column Notebook Table | Slide-Up Word Detail Sheet | Flashcard Study Studio | Offline Dictionary & Sync |
| :---: | :---: | :---: | :---: |
| ![7-Column Table](docs/screenshots/table_view.png) | ![Word Detail Sheet](docs/screenshots/word_detail.png) | ![Flashcard Studio](docs/screenshots/flashcard_studio.png) | ![Offline Dictionary & Sync](docs/screenshots/settings.png) |
| *Frozen headword column, quick-jump strip & zebra striping* | *IPA, audio playback, 3-segment mastery & full notes* | *Interactive flip cards, shuffle & mastery grading* | *BYO SQLite importer & Local/Cloud sync status* |

---

## Key Features

### 7-Column Academic Vocabulary Sheet
- **Structured Columns:** Word, IPA Pronunciation, Word Family, Meaning, Synonyms & Antonyms, Collocations, and Bolded Example Sentences.
- **Smooth Table Reading:** Frozen headword column, interactive column quick-jump strip (`IPA`, `Family`, `Meaning`, `Syn / Ant`, `Colloc.`, `Example`), zebra row striping, and horizontal scroll shadow cues.
- **Word Detail Sheet:** Tap any word in Table or Cards view to open a clean slide-up detail sheet with audio playback, a 3-segment Mastery control (`New`, `Learning`, `Mastered`), complete linguistic sections, Edit, Auto-Fill, and confirmed Delete actions.
- **Quiz Mode:** Hide selected columns (such as Meanings or Examples) and tap individual cells to peek during self-testing.


### Online Dictionary, Gemini AI Smart-Fill & Audio
- **Flexible Lookup Pipeline:** Uses your imported local SQLite dictionary first when enabled (or Free Dictionary + Datamuse APIs online), with optional Gemini AI smart-fill to fill missing word families, collocations, antonyms, or examples.
- **Word-to-Voice Audio:** Plays real dictionary audio when available with automatic built-in Android TTS fallback and configurable speech speed.

### Offline-First Storage, Cloud Sync & Study Export
- **Start Without Sign-In:** Use **Continue Offline** on launch to store all notebooks privately on-device using Room SQLite.
- **Optional Google Cloud Sync & Merge:** Sign in with Google anytime from the top status pill, drawer, or Settings to automatically merge your local notebooks into Firebase Firestore without losing offline work.
- **Anki-Style Flashcard Study Studio:** Configurable batch sessions (default 10 words, ~80% Learning/New fallback and ~20% Mastered reviews) with SM-2 spaced repetition grading (`Again`, `Hard`, `Good`, `Easy`), live next-interval previews, repeat-until-passed loop for missed cards, and full-snapshot undo.
- **Export & Print:** Generate timestamped black-and-white printable PDF study sheets, export individual notebooks to CSV, or export/import full JSON backups.

---

## Architecture Overview

```
┌──────────────────────────────────────────────────────────────────────┐
│                   Jetpack Compose UI (Material 3)                    │
│  Auth Welcome • 7-Column Table • Summary Cards • Word Detail Sheet   │
│  Flashcard Study Studio • Quick-Add Sheet • Settings & Sync Status   │
└──────────────────────────────────┬───────────────────────────────────┘
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│               VocabNotebookViewModel (StateFlow / MVVM)              │
└───────────┬──────────────────────┬───────────────────────┬───────────┘
            ▼                      ▼                       ▼
┌────────────────────┐  ┌─────────────────────┐  ┌─────────────────────┐
│   Vocab Storage    │  │  Dictionary & AI    │  │   Audio & Export    │
│ • Room Local DB    │  │ • BYO SQLite        │  │ • Android TTS &     │
│ • Firestore Cloud  │  │                     │  │   Audio Playback    │
│ • Local→Cloud      │  │ • Free Dict /       │  │ • Timestamped PDF   │
│   Merge Service    │  │   Datamuse APIs     │  │ • CSV / JSON Backup │
│ • DataStore Prefs  │  │ • Firebase AI Logic │  │                     │
└────────────────────┘  └─────────────────────┘  └─────────────────────┘
```

### Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3, locally bundled SIL OFL 1.1 fonts (`Newsreader`, `Plus Jakarta Sans`, `JetBrains Mono`)
- **Local Persistence:** Room Database (KSP), Android `SQLiteDatabase` (user-supplied offline dictionary reader), Jetpack DataStore Preferences
- **Compression & Parsing:** `org.tukaani:xz` (streaming XZ decompression), JDK `GZIPInputStream` / `ZipInputStream`, DOM XML parser
- **Networking & Cloud:** Retrofit, OkHttp, Moshi, Firebase Authentication (Jetpack Credential Manager Google Sign-In), Cloud Firestore, Firebase AI Logic

---

## Getting Started

### Prerequisites
- **Android Studio** (Ladybug or newer recommended)
- **JDK 21** (Temurin / OpenJDK)
- **Android SDK 36** (`minSdk 24`, `targetSdk 36`)

### Build Locally

```bash
# Clone the repository
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>

# Run pure-JVM unit tests
./gradlew :app:testDebugUnitTest \
  --tests com.example.DatabaseArchiveDecompressorTest \
  --tests com.example.DictionaryPipelineTest \
  --tests com.example.LocalCloudMergePlannerTest \
  --tests com.example.VocabWordUniquenessTest \
  --tests com.example.AnkiStudySchedulerTest

# Build a debug APK
./gradlew :app:assembleDebug
```

> **Note on Firebase (`google-services.json`):** The app runs completely offline out of the box via **Continue Offline**. If you fork this project and want your own Firebase Cloud Sync / AI Logic backend, replace `app/google-services.json` with your own Firebase project configuration and never commit private service-account keys or upload keystores.

### Importing Your Own Compatible Offline Dictionary (Optional)
> *We do not provide or distribute any dictionary file. Only import database files that you lawfully own.*

1. Open **Settings → Dictionary & AI**.
2. Tap **Import DB** and select your own compatible SQLite file (uncompressed SQLite 3, XZ-compressed `.sqlite` / `.xz`, `.gz`, or `.zip`).
3. Wait for automatic decompression and index building to complete—your local file stays strictly in app-private storage on your device.

---

## Automated GitHub Releases (APK)

This repository includes a GitHub Actions workflow (`.github/workflows/release.yml`) that automatically runs unit tests, builds an Android APK with version metadata derived from your Git tag, generates a SHA-256 checksum, and publishes a GitHub Release.

### Publish a New Version

Create and push a semantic version tag starting with `v`:

```bash
git tag v1.1.0
git push origin v1.1.0
```

- `versionName` is set automatically from the tag (e.g., `v1.1.0` → `1.1.0`).
- `versionCode` is computed automatically (`major * 10000 + minor * 100 + patch`, e.g., `v1.1.0` → `10100`).
- Tags containing a hyphen (such as `v1.2.0-beta.1`) are automatically marked as **Pre-releases**.
- You can also trigger a release manually from **Actions → Release Android APK → Run workflow**.

### Release Signing vs. Automatic Debug Fallback

- **Out of the box (no secrets configured):** The workflow automatically falls back to building an installable **Debug APK** (`VocabNotebook-v1.1.0-debug.apk`) so releases work immediately.
- **Production Signed Release APKs:** Add the following **Repository Secrets** under **Settings → Secrets and variables → Actions** to publish signed **Release APKs** (`VocabNotebook-v1.1.0-release.apk`):

| Secret Name | Required For | Description |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | Signed Release APK | Base64-encoded `.jks` upload keystore containing key alias `upload` |
| `STORE_PASSWORD` | Signed Release APK | Keystore password |
| `KEY_PASSWORD` | Signed Release APK | Key password for the `upload` key alias |
| `GOOGLE_SERVICES_JSON_BASE64` | Optional (Firebase) | Base64-encoded `app/google-services.json` if excluded from Git |

Generate `KEYSTORE_BASE64` locally with:

```bash
base64 -w 0 my-upload-key.jks
```

*(On macOS, use `base64 -i my-upload-key.jks | tr -d '\n'`.)*

---

## How This Project Was Built

This application was developed through an iterative, human-directed AI coding workflow—combining product direction and review by the maintainer with AI-assisted engineering and automated build verification.

### AI Models & Coding Platform
- **Development Environment:** Built in **Google AI Studio** (AI-assisted Android app builder with live streaming Android emulator preview).
- **AI Coding Models:** Developed with **Google Gemini** coding models for Kotlin architecture, Jetpack Compose Material 3 UI/UX design, Room & Firestore persistence, streaming XZ/GZIP/ZIP SQLite decompression, XML dictionary parsing, unit test authoring, and GitHub Actions automation.
- **Visual Assets:** Custom adaptive launcher icon and editorial UI artwork were created using Gemini image generation tools and bundled as static Android drawable resources.
- **In-App Optional AI:** Separate from development tooling, the app's optional runtime **AI Smart-Fill** feature connects via **Firebase AI Logic (Gemini)** when configured.

### Engineering Tools & Workflow
- **Language & Frameworks:** Kotlin, Jetpack Compose, Material Design 3, Coroutines & Flow, ViewModel (MVVM), and Jetpack Credential Manager.
- **Build & Codegen Toolchain:** Gradle (Kotlin DSL) with a centralized Version Catalog (`gradle/libs.versions.toml`), Android Gradle Plugin, and KSP (Kotlin Symbol Processing) for Room database code generation.
- **Testing & Quality Verification:** Verified iteratively via Gradle compilation checks and pure-JVM **JUnit 4** unit test suites covering archive decompression,  XML parsing, dictionary text quality, offline-to-cloud merge planning, and global word uniqueness.
- **CI/CD & Packaging:** Automated via **GitHub Actions** (`ubuntu-latest`, Temurin JDK 21) to run unit tests, derive Android version metadata from Git tags, build signed Release or fallback Debug APKs, generate SHA-256 checksums, and publish GitHub Releases.

---

## Legal Notices, Trademarks & Privacy

### No Dictionary Content Provided
- **Vocab Notebook does not bundle, host, link to, or distribute any third-party commercial dictionary data.**
- Compatibility with the  SQLite format is provided solely as an interoperability feature for users who already hold a lawful copy of their own database file. Users are solely responsible for ensuring they have the legal right to use any external dictionary file they import.

### Trademarks & Non-Affiliation
- **Android**, **Google**, **Firebase**, and **Gemini** are trademarks of **Google LLC**.
- **Supabase** is a trademark of **Supabase, Inc.**
- All other product names, logos, and brands are property of their respective owners. Use of these names is strictly for identification of compatibility and does not imply endorsement, sponsorship, or affiliation.

### Third-Party APIs & AI Output Disclaimer
- Optional online lookup, sync, and AI smart-fill features connect to third-party services (Free Dictionary API, Datamuse API, Firebase / Gemini AI, or user-configured Supabase endpoints). Users and self-hosters are responsible for complying with the applicable Terms of Service, rate limits, and usage policies of each provider.
- Optional AI-generated definitions, word families, collocations, and examples may contain errors or inaccuracies; always verify critical academic or exam material against authoritative references.

### Privacy & Data Handling
- **Offline Mode:** Notebooks, vocabulary entries, settings, and any imported local SQLite dictionary remain strictly on your device and are not uploaded to any server.
- **Optional Online Features:** When enabled by the user, looked-up words may be sent to the selected online dictionary or AI service, and signing in with Google syncs your notebooks to your Firebase Cloud Firestore account.

---

## Licenses & Third-Party Notices

- **Application Source Code:** Licensed under the **MIT License** — see [LICENSE](LICENSE).
- **Bundled Fonts & Third-Party Libraries:** The bundled fonts (`Newsreader`, `Plus Jakarta Sans`, `JetBrains Mono`) are licensed separately under the **SIL Open Font License 1.1 (OFL-1.1)**, not MIT. See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for full copyright notices, font licenses, and open-source dependency attributions.
> **Important Dictionary Notice:** **Vocab Notebook does NOT include, host, distribute, or provide any dictionary database or copyrighted dictionary content.** The app includes a local SQLite reader compatible with the  database schema so that if you already lawfully possess your own compatible database file, you can import and use it offline on your device. This project is independent.
