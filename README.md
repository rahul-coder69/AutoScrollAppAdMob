<div align="center">

# 📲 AutoScroll

### Reels & Shorts on autopilot

Automatically scroll to the next **YouTube Short**, **Instagram Reel**, or **Facebook Reel** — only **after the current video genuinely finishes**. No fixed timers, no guessing.

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Flutter](https://img.shields.io/badge/Flutter-3.x-02569B?logo=flutter&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin%20%2B%20Dart-purple)
![minSdk](https://img.shields.io/badge/minSdk-24-orange)

</div>

---

## ✨ Overview

AutoScroll watches the **real playback progress** of the reel/short currently on screen and advances to the next one when it actually ends. It uses an Android **Accessibility Service** to read playback position and dispatch swipe gestures, plus an optional **floating button** for manual control on top of any app.

It is built with a **Flutter** UI front-end and a **native Kotlin** engine for the parts that must run at the system level (accessibility + overlay).

---

## 🚀 Features

- **Real completion detection** — scrolls only when a reel truly finishes (progress bar / timestamp based), per-app tuned.
  - **Instagram & Facebook**: read the real seek-bar/progress and detect end + loop.
  - **YouTube**: reads the video's real length and advances after that exact duration (handles builds where the live position freezes) — never a fixed/assumed time.
- **Vertical swipe that always goes up** — reliable bottom-to-top advance (no accidental sideways scroll).
- **Floating control button** — draggable bubble: tap = next, double-tap = previous, long-press = speed.
- **Live status panel** — pulsing live indicator, real session timer, animated equalizer, and chips of the apps being watched.
- **Per-app toggles** — enable only the apps you want.
- **Adjustable settings** — scroll mode, swipe speed, completion point, and post-completion delay.
- **Polished dark UI** — layered surfaces, brand gradient, smooth entrance animations and spring-press feedback.

---

## 🧱 Tech Stack

| Layer | Technology |
|------|------------|
| UI | Flutter (Material 3, `provider` state management) |
| Native engine | Kotlin — `AccessibilityService`, `GestureDescription`, overlay `Service` |
| Storage | `shared_preferences` (shared between Dart & Kotlin) |
| Min Android | API 24 (Android 7.0) · Adaptive icon on API 26+ |

---

## 📦 Prerequisites

- [Flutter SDK](https://docs.flutter.dev/get-started/install) (Dart `^3.12.0`)
- Android SDK + a device/emulator (physical device recommended — accessibility features behave best on real hardware)
- JDK 17

Verify your setup:

```bash
flutter doctor
```

---

## 🛠️ Setup & Run

1. **Clone the repository**
   ```bash
   git clone https://github.com/<your-username>/auto_scroll_app.git
   cd auto_scroll_app
   ```

2. **Install dependencies**
   ```bash
   flutter pub get
   ```

3. **Run on a connected device**
   ```bash
   flutter run
   ```

### Build an APK

```bash
# Debug
flutter build apk --debug

# Release (uses debug signing by default — see "Release signing" below)
flutter build apk --release
```

### Install a built APK manually

```bash
flutter install
# or
adb install -r build/app/outputs/flutter-apk/app-debug.apk
```

> ⚠️ **Native (Kotlin) changes require a full rebuild** — hot reload won't pick them up. Re-run `flutter build apk` and reinstall.

---

## 🔐 Permissions

AutoScroll needs the following. Grant them in-app via the **Permissions** tab:

| Permission | Why it's needed |
|-----------|-----------------|
| **Accessibility Service** | Read video progress and perform swipe gestures (core engine) |
| **Draw Over Apps (overlay)** | Keep the floating button on top of other apps |
| **Foreground Service / Notifications** | Keep the engine alive in the background (granted at install) |

> 🔁 After **reinstalling** the app, Android **disables the Accessibility Service** — re-enable it under **Settings → Accessibility → AutoScroll**.

---

## 🎯 Usage

1. Open the app and grant permissions (Permissions tab).
2. On **Home**, enable a function:
   - **Auto Timestamp** — automatic scroll on real completion.
   - **Floating Button** — manual control bubble.
3. In the **Apps** tab (or the Active Apps row), enable YouTube / Instagram / Facebook.
4. Tap **START**. The **live status panel** appears with the session timer and monitored apps.
5. Open a target app and start watching — reels will advance automatically when they finish.
6. Tap **PAUSE** to hold monitoring, **STOP** to end the session.

---

## 🧠 How it works

The native `AutoScrollAccessibilityService` samples the foreground app a few times a second and decides when to advance:

- **Progress reading** — first via `RangeInfo` on the seek/progress bar, then by parsing an *elapsed / total* timestamp (e.g. `0:18 / 0:59` or `"18 seconds of 59 seconds"`).
- **Completion** — detected by reaching the end, by a *loop* (position wraps back to start after a full play), or by a *stall* at the end (Facebook). No fixed clocks.
- **YouTube** — because some builds freeze the reported position, the service anchors the moment a video starts and advances after the video's **real length** has elapsed.
- **Advancing** — Instagram & YouTube use a dispatched **vertical swipe-up** gesture (reliable, never sideways); Facebook uses the accessibility scroll action with a gesture fallback.

Per-app scroll strategy lives in `ScrollConstants.kt`.

---

## 📁 Project Structure

```
auto_scroll_app/
├── lib/                              # Flutter (Dart) UI
│   ├── main.dart                     # App entry
│   ├── app.dart                      # Theme + navigation shell
│   ├── providers/                    # App state (provider)
│   ├── screens/                      # Home, Apps, Settings, Permissions
│   ├── widgets/                      # Reusable UI (cards, live panel, selectors)
│   ├── services/                     # native_bridge.dart (MethodChannel)
│   └── utils/                        # constants.dart (design system)
│
├── android/app/src/main/kotlin/com/autoscrollapp/
│   ├── accessibility/                # AutoScrollAccessibilityService.kt (engine)
│   ├── overlay/                      # FloatingButtonService.kt
│   ├── modules/                      # AutoScrollPlugin.kt (Dart <-> native)
│   └── common/                       # ScrollConstants.kt (per-app strategy)
│
├── android/app/src/main/res/         # Launcher icon (adaptive) + resources
├── pubspec.yaml
└── README.md
```

---

## 🖊️ Release signing (optional)

The release build is signed with the **debug** key by default so `flutter build apk --release` works out of the box. For a real release:

1. Create a keystore:
   ```bash
   keytool -genkey -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Create `android/key.properties` (this file is **git-ignored** — never commit it):
   ```properties
   storePassword=********
   keyPassword=********
   keyAlias=upload
   storeFile=../upload-keystore.jks
   ```
3. Wire it into `android/app/build.gradle.kts` signing config.

> 🔒 `*.jks`, `key.properties`, `local.properties`, `.env`, and `google-services.json` are already excluded by `.gitignore`.

---

## 🧯 Troubleshooting

| Problem | Fix |
|--------|-----|
| Nothing scrolls after reinstall | Re-enable **Accessibility → AutoScroll** (Android disables it on reinstall) |
| YouTube doesn't advance | Make sure YouTube is enabled and START is active; check logs (below) |
| Floating button missing | Grant **Draw over other apps** in Permissions |
| Native change not reflected | Run a full `flutter build apk` + reinstall (not hot reload) |

**View engine logs:**
```bash
adb logcat -s AutoScrollA11y
```

---

## 🤝 Contributing

Issues and pull requests are welcome. Please keep native and Dart changes consistent with the existing structure and run `flutter analyze` before submitting.

```bash
flutter analyze
flutter test
```

---

## 📜 License

This project is provided as-is for personal use. Add a license of your choice (e.g. MIT) before distributing.

> **Disclaimer:** AutoScroll automates on-screen gestures via Android accessibility APIs. It is not affiliated with YouTube, Instagram, or Facebook. Use responsibly and in line with each platform's terms of service.
