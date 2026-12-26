# Knowledge Atlas

Knowledge Atlas is a personal knowledge management and learning app for Android. It replaces flat note lists with an interactive, spatial knowledge map so you can connect ideas, import structured roadmaps, study with flashcards and quizzes, track focus sessions, and review progress from one place.

---

## Highlights (v2.0.0)

### Interactive Knowledge Map, Per-Root Sessions & 3D Globe
Opening the app after a cold-start splash lands directly on the map (returning from Recents or the launcher skips the splash immediately), powered by a custom GPU-accelerated Canvas view (`KnowledgeMapView`):
- **Isolated per-root map sessions:** Switch cleanly between independent root roadmaps via top session chips (plus **+ New Map** and **Delete Current Map**) so multiple maps never overlap; each session remembers its own layout mode, collapsed branches, and camera zoom/position.
- **3 interactive view modes:**
  - **Radial (Concentric + Elastic Physics):** Non-overlapping sector-weighted concentric rings paired with live spring physics — dragging any node stretches its children, flexes its parent, nudges nearby nodes aside, and springs smoothly back on release.
  - **Roadmap Spine:** Root-at-top `roadmap.sh`-style vertical spine layout sorted by `orderIndex` with horizontal elbows and readable initial zoom.
  - **3D Globe Explore:** Pure-Canvas 3D sphere with Fibonacci branch distribution, wireframe rings, 1-finger orbit + inertia, pinch-to-zoom, Z-sorted depth fade, back-hemisphere label hiding, tap-to-spin-front, and collapse badges.
- **Corner minimap & readability:** Rounded bottom-left minimap appears automatically in 2D modes when zoomed/panned beyond the viewport, paired with 2-line label wrapping, collapsible branches (`−` / `+N` badges, auto-collapsing maps with 20+ topics), and color-blind-safe priority badges (`★`, `◆`, `○`).
- **First-time example map & smooth gestures:** New accounts start with a 3-level onboarding tree; supports focal-point pinch zoom, double-tap to focus/fit, **Recenter**, dismissible gesture hint, and long-press quick-action sheets.

### Roadmap Import, Export & Sharing
- **Direct `roadmap.sh` PDF conversion (offline, on-device):** Upload any vector PDF downloaded from `roadmap.sh` via `OpenDocument` — parses PDF streams, `ToUnicode` CMaps, color-coded section/subtopic boxes, priority badges (purple/green/grey), group containers, and connector paths directly on-device with zero external libraries or API keys. Falls back to font-size heading extraction for regular text PDFs.
- **Starter templates & `.atlas.json` import:** Also import offline bundled templates (*Backend Developer*, *Frontend Developer*, *Android Developer*, *Data Structures & Algorithms*) or any `.atlas.json` / `.json` file.
- **Editable preview tree:** Expand/collapse branches, check/uncheck subtrees, rename nodes or change priorities inline, and automatically merge duplicates under existing topics before importing.
- **Backup & sharing:** Export the full atlas or any single branch as versioned `.atlas.json` or nested Markdown (`.md`) via `CreateDocument`, or share directly via a scoped `FileProvider` (`files/exports/`).

### Active Study Tools
- **Interactive Markdown notes & checklists:** Renders headings (`#`/`##`/`###`), clickable `- [ ]` / `- [x]` checklists persisted straight back to Room, bullets, inline `**bold**` / `` `code` ``, and fenced code blocks — using pure Android views with no `WebView`.
- **Rich web-link cards:** Parses URLs in the *Resources* tab into styled link cards with domain badges, clean titles, and **Open** / **Copy** actions alongside local PDF/image attachments.
- **Spaced repetition flashcards (SM-2 lite):** Dedicated `FlashcardsActivity` with per-topic and global due queues, flip animation (respecting animator settings), auto-generation from notes/subtopics, CRUD management, and *Again / Hard / Good / Easy* scheduling.
- **Topic-linked Focus Timer (Pomodoro):** Bottom-sheet timer with customizable Settings presets (`15/3`, `25/5`, `45/10`, `50/10`) persisted via `SystemClock.elapsedRealtime()`; plays an alarm chime + vibration on completion, fires via `AlarmManager` with a high-priority notification in the background, logs minutes exactly once into Room, and surfaces totals in *Progress*.
- **Quick self-check quizzes:** Author 2–4 option MCQs per topic with explanations, instant feedback, score summary, and a one-tap **Mark 100% Learned** prompt on scores of 80% or higher.
- **Home-screen widget:** Adaptive light/dark `ContinueLearningWidgetProvider` showing the next *Continue Learning* topic, progress bar, and streak with a 1-tap deep link to `TopicDetailActivity`.
- **Opt-in daily study reminders:** Disabled by default in *Settings*; uses `AlarmManager` (`setExactAndAllowWhileIdle` with `setAndAllowWhileIdle` fallback) plus boot/time-change rescheduling, an optional *"Skip if I already studied today"* toggle, and a **Send Test** button.

### Topic Management, Search & Dashboard
- **Hierarchical topics & safe deletion:** Arbitrary parent-child depth with cycle prevention; deleting reparents direct children, cleans up unreferenced attachments, and removes associated flashcards/quizzes.
- **Home branch rollups & *Continue Learning*:** Root cards compute true subtree descendant counts and rolled-up average progress.
- **Progress, study rhythm & milestones:** Animated mastery bar, calm per-user study streak tracker, total focus minutes, and 4 milestone cards (*First Step*, *First Mastery*, *Momentum*, *Branch Complete*).
- **Smarter search & 3D card dashboard:** Live search across titles/descriptions/notes with filter chips, plus `ViewPager2` study cards with **+10%** / **Complete** actions.

### Profile, Settings, Authentication & Visual Polish
- **Overhauled Profile & Settings:** Initials avatar fallback, email-verified pill, 6-metric learning snapshot, shortcuts, password reset, live System/Light/Dark + dual-dot theme swatches, map preference toggles, focus presets, storage usage + export cache cleanup, and confirmed destructive actions.
- **Firebase Auth + Credential Manager:** Email/password sign-in and registration (email verification & password reset) plus native **Sign in with Google**.
- **5 WCAG-checked themes (Light & Dark):** Neon, Ocean, Forest, Sunset, and Royal palettes with dedicated toolbar popup overlays (`ThemeOverlay.KnowledgeAtlas.Popup`), persisted night mode, dynamic moon/sun toolbar icons, and crisp full-resolution `drawable-nodpi/logo.png` + lossless adaptive launcher icons.

---

## Technical Architecture

- **Language & SDK:** Java 11, Android SDK (`minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`).
- **Persistence:** Room `2.6.1` (SQLite, DB version `8`) with explicit non-destructive migrations (`MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7`, `MIGRATION_7_8`) and exported schemas under `app/schemas/` (`5.json`–`8.json`).
- **Background & Alarms:** `AlarmManager` with `BroadcastReceiver`s (`StudyReminderReceiver`, `FocusTimerReceiver`) for timely daily reminders and background focus timer alerts, plus AndroidX `WorkManager` (`work-runtime:2.10.0`) compatibility fallback.
- **Authentication:** Firebase Authentication (BoM `34.15.0`) + AndroidX Credential Manager (`1.5.0`) + Google ID (`1.2.1`).
- **UI & Architecture:** Material Design 3 (`1.14.0`), `ViewPager2`, `BottomSheetDialog`, `MenuProvider`, `AppWidgetProvider`, shared `dimens.xml` 8dp tokens, and thread-safe `AppExecutors`.
- **Testing:** Dependency-free JVM unit tests in `app/src/test/` covering `AttachmentUtils`, `StudyTracker`, `RoadmapJsonUtils`, `RoadmapPdfParser`, `ExportUtils`, `NotesMarkdownUtils`, `FlashcardScheduler`, `FocusTimerHelper`, `QuizScoringUtils`, `StudyReminderScheduler`, and `MapLayoutMath`.

---

## Security & Data Privacy

- **Per-user isolation:** Room queries for topics, flashcards, and quiz questions filter by Firebase UID; profile photos are stored locally per user (`profile_<uid>.jpg`) outside `FileProvider`'s exposed directories.
- **Scoped file sharing:** `file_paths.xml` exposes only `files/attachments/` and `files/exports/`, and canonical path checks block traversal outside those directories.
- **Tracked secrets avoided:** `app/google-services.json`, keystores, and `.idea/` are excluded via `.gitignore`; use `app/google-services.json.example` as a template.

---

## Setup & Local Build

1. Clone the repository.
2. Create a Firebase project with **Email/Password** and **Google** sign-in enabled, register Android package `io.github.legend999n.knowledgeatlas` (with your debug/release SHA-1), and download `google-services.json` into `app/google-services.json` (see `app/google-services.json.example` for the expected shape).
3. Open the project in Android Studio and run **Sync Project with Gradle Files**.
4. Build and run tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
5. Install on an Android device or emulator running API 24+.

---

## License

The source code for this project is licensed under the [MIT License](LICENSE). Custom branding and logo assets are excluded.
