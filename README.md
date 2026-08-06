# Knowledge Atlas 🌌

I built **Knowledge Atlas** because I wanted a better way to organize my learning than just using simple lists. It’s an Android app that lets you visualize everything you’re studying as an interactive map. Instead of just "knowing" you have a lot to do, you can actually see the connections between topics and track your mastery over time.

---

## 📸 App Preview

| Global Progress | 3D Dashboard | Knowledge Map |
| :---: | :---: | :---: |
| ![Progress](app/src/main/res/drawable/a1.png) | ![Dashboard](app/src/main/res/drawable/a2.png) | ![Map](app/src/main/res/drawable/a3.png) |

---

## 🚀 What it can do

*   **Interactive Map:** You can move nodes around, zoom in/out, and see how topics branch out from each other. I've fixed the physics so the root nodes stay organized and don't overlap.
*   **3D Dashboard:** If you want a quick summary, there's a card-flipper dashboard that shows your progress on every topic with some cool depth animations.
*   **Attach Everything:** You can write down detailed notes, save web links, and even upload PDFs or images from your phone directly to a topic.
*   **Custom Themes:** I've added 5 different color schemes (Neon, Ocean, Forest, Sunset, and Royal). You can switch them anytime in the settings if you want a change of pace.
*   **Track Growth:** The app calculates your "Knowledge Mastered" percentage by averaging the progress of every single thing you're learning.

## 🛠️ How I built it

*   **Java:** The core logic of the app.
*   **Room Database:** Everything is saved locally on your phone so it works offline.
*   **Firebase:** Handles the login and syncs your profile settings.
*   **Material 3:** Used for all the buttons, cards, and overall "modern" look.

## 🏃 Getting it running

If you want to try it out yourself:

1.  **Clone it:** `git clone https://github.com/Legend999N/KnowledgeAtlas.git`
2.  **Firebase:** You'll need to add your own `google-services.json` in the `app/` folder since I removed mine for security.
3.  **Sync & Run:** Just open it in Android Studio, let it sync, and hit the play button.

---

**Built for anyone who never wants to stop learning.**
