# Knowledge Atlas

Knowledge Atlas is a personal knowledge management and learning app for Android. It replaces flat note lists with an interactive, spatial knowledge map so you can connect ideas, track mastery across subtopics, attach study materials, and review progress from one place.

---

## Highlights (v1.2.0)

### Interactive Knowledge Map
Opening the app after splash lands directly on the map, powered by a custom GPU-accelerated Canvas view (`KnowledgeMapView`):
- **First-time example map:** New accounts start with a 3-level onboarding tree that demonstrates completed rings, partial progress, subtopics, and quick actions instead of unrelated placeholder topics.
- **Smooth, battery-friendly physics:** Uses `deltaTime`-scaled spring/repulsion physics with exponential damping that sleeps automatically when settled. Existing node positions stay put across reloads.
- **Fluid camera & gestures:** Pinch-to-zoom anchored to the focal point, scale-aware panning, double-tap to focus a node (or fit the full map), a mini **Recenter** button, and a dismissible gesture hint.
- **Progress rings & quick actions:** Every node displays a progress track/arc and a color-blind-safe checkmark when completed, backed by readable label pills. Long-press any node to open a quick-action sheet (*Open Details*, *Add Child Topic*, *Mark Learned / In Progress*, *Edit*, *Delete*).

### Topic Management & Attachments
- **Hierarchical topics:** Arbitrary parent-child depth with cycle prevention when editing (a topic cannot be parented to itself or any descendant).
- **Safe deletion:** Deleting a topic reparents its direct children up one level and removes unreferenced attachment files; clearing the map stays empty instead of re-seeding immediately.
- **Scrollable detail tabs:** *Overview*, *Notes*, and *Resources* sit inside a `NestedScrollView` with selectable long-form text, line spacing tuned for reading, and bottom clearance for the **Mark Learned** action.
- **Local attachments:** Attach PDFs and images via Storage Access Framework (`OpenDocument`), copied off the main thread into `files/attachments/` with sanitized UUID-prefixed names, removable Material 3 chips when editing, and styled attachment buttons opened securely through a scoped `FileProvider`.

### Learning Loops, Search & Dashboard
- **Home branch rollups & *Continue Learning*:** Root cards compute true subtree descendant counts and rolled-up average progress. A *Continue Learning* card surfaces the last visited or active incomplete topic, backed by clear empty-state CTAs.
- **Progress, study rhythm & milestones:** Animated overall mastery bar, a calm per-user study streak tracker (preserving best streak without nagging), and 4 milestone cards (*First Step*, *First Mastery*, *Momentum*, *Branch Complete*).
- **Smarter search & filters:** Live filtering across titles, descriptions, and notes — both in the collapsed screen and inside the fullscreen Material 3 `SearchView` — paired with filter chips (*All*, *Favorites*, *In Progress*, *Completed*).
- **Interactive 3D card dashboard:** `ViewPager2` study cards with status chips, animated circular progress indicators, and quick **+10%** / **Complete** buttons.

### Authentication, Themes & Polish
- **Firebase Auth + Credential Manager:** Email/password sign-in and registration (with email verification and password reset) plus native **Sign in with Google** via Android Credential Manager.
- **5 WCAG-checked themes (Light & Dark):** Neon, Ocean, Forest, Sunset, and Royal palettes with separate light/dark semantic tokens, persisted night-mode selection, dynamic moon/sun toolbar icons, and smooth theme refresh without restarting through the splash screen.
- **Adaptive launcher icon & layout polish:** Tree-and-compass adaptive icon (`@mipmap/ic_launcher`), optimized `drawable-nodpi/logo.png`, edge-to-edge system bar/cutout/IME insets across activities, and clean navigation drawer + profile stat cards.

---

## Technical Architecture

- **Language & SDK:** Java 11, Android SDK (`minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`).
- **Persistence:** Room `2.6.1` (SQLite, DB version `5`) with explicit non-destructive `MIGRATION_4_5` and exported schemas under `app/schemas/`.
- **Authentication:** Firebase Authentication (BoM `34.15.0`) + AndroidX Credential Manager (`1.5.0`) + Google ID (`1.2.1`).
- **UI & Architecture:** Material Design 3 (`1.14.0`), `ViewPager2`, `BottomSheetDialog`, `MenuProvider`, shared `dimens.xml` 8dp grid tokens, and thread-safe `AppExecutors` for disk I/O and main-thread updates.
- **Testing:** JVM unit tests in `app/src/test/` covering `StudyTracker` subtree rollups/cycles/priorities and `AttachmentUtils` filename sanitization/UUID display handling.

---

## Security & Data Privacy

- **Per-user isolation:** Room queries filter by Firebase UID; profile photos are stored locally per user (`profile_<uid>.jpg`) outside `FileProvider`'s exposed directory.
- **Scoped file sharing:** `file_paths.xml` exposes only `files/attachments/` (not all of internal storage), and canonical path checks block traversal outside that directory.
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
