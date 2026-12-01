# Closer 💞

> A private, battery-friendly Android couple proximity app featuring live spectacles home-screen widgets that show real-time distance between partners.

[![Latest Release](https://img.shields.io/github/v/release/Udbhav7002/Couple_Distance?color=%23FF6B81&label=Download%20APK&logo=android)](https://github.com/Udbhav7002/Couple_Distance/releases/latest)
[![Android CI](https://github.com/Udbhav7002/Couple_Distance/actions/workflows/ci.yml/badge.svg)](https://github.com/Udbhav7002/Couple_Distance/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

<p align="center">
  <img src="assets/demo.gif" alt="Closer Spectacles Widget Demo" width="600"/>
</p>

[**📥 Download Latest APK (v1.4.0)**](https://github.com/Udbhav7002/Couple_Distance/releases/latest/download/Closer-v1.4.0.apk)

Two frosted lenses on your Android home screen — your initials and your partner's — joined by a bridge line with the live distance sitting on it like a bead, shaped like a pair of spectacles. Battery-friendly, private, and zero cloud lock-in. When you cross within range (100 m / 200 m / 500 m), you both get a gentle nudge to meet up.

---

## ⚡ Quick Install (One Command)

### Via ADB (Direct Download & Install)
```bash
curl -sL https://github.com/Udbhav7002/Couple_Distance/releases/latest/download/Closer-v1.4.0.apk -o closer.apk && adb install -r closer.apk
```

### From Source (Developer Install)
```bash
./gradlew installDebug
```

---

## 🌐 Instant Live Pairing Demo

Closer includes an instant out-of-the-box live pairing relay. No cloud account or Firebase setup is needed to test:
1. Install the app on two devices (or one device and an emulator).
2. Device 1: Enter your name and tap **Create our couple**. Share the 6-character code.
3. Device 2: Enter your name, select **Join**, and enter the code.
4. Add the **Spectacles** widget to your launcher home screen!

---

## Features

- **Multi-size spectacles widgets** (selectable sizes: 1×2, 2×3, 1×3, and 4×3 with frosted glass styling)
  - States: **Live ⚡** · **Connected** · **Nearby 💞** (rose glow) · **Paused** · **Last seen**
  - Distance formatting: `87 cm` under a metre · `420 m` · `3.4 km` · `26 km`
- **Eco mode (default)** — no persistent background service: refresh on tap, on app open, every 15 min (WorkManager), plus passive location hints. ~zero battery consumption.
- **Live mode (toggle)** — a quiet foreground service keeps your side fresh while moving (pushes on ≥10 m of movement, or a 60 s heartbeat), so your partner's widget stays current. After ~5 minutes without movement it drops to low-power GPS, so leaving it on costs almost nothing.
- **Nearby alerts** — edge-triggered notification when entering proximity radius, with quiet hours presets (Off / Night 23–7 / Late 22–8).
- **Privacy First** — everything sent over the public relay is sealed with AES‑256‑GCM using a key derived from your pairing code, so only the two devices that know the code can read it — the relay itself only ever sees ciphertext. Only the latest point is exchanged (no location history/trail), with one-tap pause sharing. Prefer your own infrastructure? Point the app at a self-hosted [Closer Relay Server](#tech-stack) or your private Firestore rules.
- **Live Relay Backend** — out-of-the-box live partner pairing and real-time SSE sync over [ntfy.sh](https://ntfy.sh), with end-to-end encrypted payloads and incremental sync (each refresh fetches only what changed).

---

## Tech Stack

Kotlin · Jetpack Compose (Material 3) · RemoteViews widget with runtime-drawn gradient canvas bitmaps · FusedLocationProvider · WorkManager · DataStore · Firebase (Auth + Firestore, optional).

```
app/src/main/java/com/closer/app/
  ui/          Onboarding · Home · SettingsSheet · SpectaclesVisual (Compose)
  data/        Models · SettingsStore (DataStore) · SnapshotStore (widget cache)
  backend/     Backend interface · FirebaseBackend · LiveRelayBackend (RelayServer / SSE)
  location/    LocationEngine · DistanceMath · LiveModeService
  widget/      SpectaclesWidgetProvider · BootReceiver · WidgetRenderer · WidgetUpdater
  refresh/     Refresher (single update path) · PeriodicWorker
  notify/      Notifier · ProximityChecker (edge-triggered alerts)
```

---

## Build & Test

```bash
./gradlew test                   # Run full unit & Robolectric test suite (228 tests)
./gradlew :app:assembleDebug     # Build debug APK
./gradlew :app:assembleRelease   # Build signed release APK
```

---

## Going live with your private Firebase project (Optional)

1. Create a free Firebase project → https://console.firebase.google.com
2. Add an Android app with package name **`com.closer.app`** → download **`google-services.json`** → place in `app/`.
3. In Firebase console:
   - Enable **Authentication → Anonymous**.
   - Enable **Firestore Database**.
4. Paste these **Firestore security rules**:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /couples/{coupleId} {
      allow read, update: if request.auth != null
        && request.auth.uid in resource.data.members;
      allow create: if request.auth != null;
      match /members/{uid} {
        allow read: if request.auth != null
          && firestore.get(/databases/$(database)/documents/couples/$(coupleId)).data.members.hasAny([request.auth.uid]);
        allow write: if request.auth != null && request.auth.uid == uid;
      }
    }
  }
}
```

5. Rebuild — Firebase activates automatically the moment `google-services.json` is present.

---

## License

This project is licensed under the [MIT License](LICENSE).
