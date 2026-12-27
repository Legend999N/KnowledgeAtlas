# Knowledge Atlas

**Knowledge Atlas** is an Android learning and study companion that turns messy notes and long reading lists into interactive, visual knowledge maps. Instead of scrolling through flat folders, you can see how every topic connects, import full learning roadmaps, track what you've mastered, and study with built-in flashcards, quizzes, and a focus timer — all working offline on your phone.

> **Latest Release:** [Download Knowledge Atlas v2.0.0](https://github.com/Legend999N/KnowledgeAtlas/releases/tag/v2.0.0) (Android 7.0+)

---

## What It's For

Whether you're teaching yourself software development, preparing for exams, or organizing a personal hobby, Knowledge Atlas helps you answer three questions at a glance:
1. **What should I learn next?** — See your whole subject as a connected map or step-by-step roadmap, marked with recommended, alternative, and optional topics.
2. **Where did I put my notes and links?** — Keep summaries, checklists, web links, PDFs, and images attached directly to each topic.
3. **How much do I actually remember?** — Review due flashcards, test yourself with quick quizzes, run focused study sessions, and watch your mastery grow.

---

## Key Features

### Interactive Knowledge Maps
- **Multiple maps without clutter:** Keep each major subject (for example, *Backend*, *DSA*, or *Exam Prep*) in its own separate map session. Switch between them in one tap from the top bar, and each map remembers your preferred layout, zoom position, and expanded branches.
- **Three ways to explore your map:**
  - **Radial View:** Clean concentric rings that spring and move when you drag a topic — pulling a branch stretches its subtopics, nudges nearby topics aside, and bounces smoothly back into place when you let go.
  - **Roadmap View:** A top-to-bottom structured spine laid out like a learning roadmap, making it easy to follow subjects in order.
  - **3D Globe View:** Spin your entire map as an interactive 3D sphere — drag to orbit, pinch to zoom, tap a topic on the back to rotate it to the front, and double-tap or tap again to open it.
- **Built for big roadmaps:** Collapse or expand any branch with `−` / `+` badges (large maps with 20+ topics automatically collapse deeper branches on first open), read long titles across two wrapped lines, and use the automatic corner **minimap** whenever you zoom or pan past the screen edge.
- **Clear visual progress:** Every node displays a completion ring, percentage, or checkmark, plus optional priority badges (**★ Recommended**, **◆ Alternative**, **○ Optional**).
- **Fast gestures & starter map:** Pinch to zoom, double-tap to focus or fit the map, tap **Recenter** to snap back, and press-and-hold any topic for quick actions (Open, Add Child, Mark Learned, Edit, Export, or Delete). First-time accounts start with a small example map so you can try everything right away.
- **Instant resume:** Returning to an already-open app from Recents, the launcher, or a reminder takes you straight back in without replaying the splash screen.

### Roadmap Import, Export & Sharing
- **Convert `roadmap.sh` PDFs offline:** Pick a PDF downloaded from [roadmap.sh](https://roadmap.sh) and Knowledge Atlas turns its sections, subtopics, connections, and priority markers into an editable knowledge map right on your phone — no internet, no AI service, and no API key required. Regular text-based PDFs also import using their headings.
- **Ready-made starter roadmaps:** Start instantly from four built-in templates: **Backend Developer**, **Frontend Developer**, **Android Developer**, and **Data Structures & Algorithms**.
- **Preview before importing:** Expand or collapse sections, uncheck topics you don't need, rename items, adjust priorities, and merge neatly into existing maps without creating duplicates.
- **Backup & share:** Export your full atlas or any single branch as a shareable `.atlas.json` backup or a clean Markdown (`.md`) outline.

### Built-In Study Tools
- **Notes with clickable checklists:** Write structured notes with headings, bullets, bold text, code blocks, and interactive checklists (`- [ ]` / `- [x]`) you can tap right in reading mode.
- **Link cards & attachments:** Web links added to a topic automatically appear as clean cards with **Open** and **Copy** buttons alongside your local PDF and image attachments.
- **Spaced repetition flashcards:** Flip through flashcards per topic or across a single global *Due* queue, rate each card (*Again*, *Hard*, *Good*, *Easy*) so harder cards return sooner, and auto-generate cards from your notes and subtopics.
- **Topic-linked Focus Timer:** Run Pomodoro sessions right inside any topic with four presets in Settings (**15/3**, **25/5**, **45/10**, or **50/10** minutes). Plays a chime and vibrates when time is up — even if the app is minimized or your screen is locked — and logs your study minutes automatically.
- **Self-check quizzes:** Create multiple-choice questions (2–4 options with explanations) for any topic. Scoring 80% or higher offers a one-tap option to mark the topic complete.
- **Home-screen widget:** Add the *Continue Learning* widget to your phone's home screen to see your next topic, progress bar, and current streak — and tap it to jump straight back in.
- **Optional daily study reminders:** Off by default. Pick your reminder time, choose whether to skip days you've already studied, and tap **Send Test** in Settings to verify notifications and sound right away.

### Progress, Search & Navigation
- **Home:** See each roadmap as a summary card with rolled-up completion progress across all subtopics, plus a *Continue Learning* shortcut.
- **Search:** Filter across topic titles, descriptions, and notes in real time with quick status chips.
- **Dashboard (Cards):** Swipe through topics as study cards from the side menu, with quick **+10%** and **Complete** buttons.
- **Progress & Streaks:** Track your overall mastery bar, total focused minutes, calm daily study streaks, and four milestone badges (*First Step*, *First Mastery*, *Momentum*, and *Branch Complete*).
- **Favorites & Safe Editing:** Star important topics, nest subtopics as deeply as you like, and delete topics safely (subtopics automatically move up one level so you never lose your work).

### Personalization, Accounts & Privacy
- **5 themes in Light & Dark mode:** Switch between **Neon**, **Ocean**, **Forest**, **Sunset**, and **Royal** palettes with live previews in Settings, plus System/Light/Dark appearance modes.
- **Redesigned Profile & Settings:** View your initials avatar or local profile photo, email verification status, and a 6-metric learning snapshot; manage theme colors, map display toggles, focus timer presets, reminders, local storage usage, export cache cleanup, password reset, and account deletion in one place.
- **Private & offline-first:** Sign in with Email/Password or Google. Your maps, notes, flashcards, quizzes, attachments, and profile photo stay stored locally on your device and separated per account.

---

## Install the App

1. Open the [Releases page](https://github.com/Legend999N/KnowledgeAtlas/releases/tag/v2.0.0) and download `app-debug.apk`.
2. Open the downloaded file on your Android device (Android 7.0 or newer) and allow installation if prompted.
3. Sign in with **Google** or create an account with **Email & Password** — your interactive sample map will be waiting.

*(Optional: On Android 12+, allow **Alarms & reminders** in App Info if you want exact-minute delivery for daily reminders and the Focus Timer.)*

---

## For Developers (Build from Source)

- **Stack:** Java 11, Android SDK (`minSdk 24`, `targetSdk 36`), Material Design 3, Room (local SQLite), WorkManager, AlarmManager, Firebase Authentication + Google Credential Manager, and pure-JVM unit tests (39 passing tests).
- **Secrets kept out of git:** `app/google-services.json`, keystores, and IDE files are ignored; copy `app/google-services.json.example` as a reference.

### Local Build Steps
1. Clone the repository.
2. Create a Firebase project with **Email/Password** and **Google** sign-in enabled, register Android package `io.github.legend999n.knowledgeatlas` (with your SHA-1 fingerprint), and place the downloaded file at `app/google-services.json`.
3. Open the project in Android Studio and sync Gradle.
4. Build and run unit tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
5. Install on a device or emulator running Android 7.0 (API 24) or higher.

---

## License

The source code for this project is licensed under the [MIT License](LICENSE). Custom branding and logo assets are excluded.
