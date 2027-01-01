<p align="center">
  <img src="assets/logo.svg" alt="Closer logo" width="112" height="112"/>
</p>

<h1 align="center">Closer</h1>

<p align="center">A private, battery-friendly Android proximity app with live <strong>Spectacles</strong> home-screen widgets that show the real-time distance between partners.</p>

<p align="center">
  <a href="https://github.com/Udbhav7002/Couple_Distance/releases/latest"><img src="https://img.shields.io/github/v/release/Udbhav7002/Couple_Distance?color=%23FF375F&amp;label=Download%20APK&amp;logo=android" alt="Download APK"></a>
  <a href="https://github.com/Udbhav7002/Couple_Distance/actions/workflows/ci.yml"><img src="https://github.com/Udbhav7002/Couple_Distance/actions/workflows/ci.yml/badge.svg" alt="Android CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="License: MIT"></a>
</p>

<p align="center">
  <img src="assets/demo.gif" alt="Closer Spectacles widget demo" width="640"/>
</p>

<p align="center">
  <a href="https://github.com/Udbhav7002/Couple_Distance/releases/latest/download/Closer-v2.0.0.apk"><strong>Download latest APK (v2.0.0)</strong></a>
</p>

Two frosted lenses on your Android home screen — your initials and your partner's — joined by a bridge line with the live distance sitting on it like a bead, shaped like a pair of spectacles. Battery-friendly, private, and zero cloud lock-in. When you cross within range (100 m / 200 m / 500 m), you both get a gentle nudge to meet up.

---

## Quick install

### Via ADB (direct download and install)
```bash
curl -sL https://github.com/Udbhav7002/Couple_Distance/releases/latest/download/Closer-v2.0.0.apk -o closer.apk && adb install -r closer.apk
```

### From source (developer install)
```bash
./gradlew installDebug
```

---

## Instant live pairing

Closer includes an instant out-of-the-box live pairing relay. No cloud account or Firebase setup is needed to test:
1. Install the app on two devices (or one device and an emulator).
2. Device 1: Enter your name and tap **Create our couple**. Share the 8-character code. (Both devices need v1.5+; existing v1.4 ntfy pairings must re-pair because the relay topic derivation changed.)
3. Device 2: Enter your name, select **Join**, and enter the code.
4. Add the **Spectacles** widget to your launcher home screen. Tap the widget to refresh, or tap your partner's lens to send a playful nudge.

---

## Features

- **Afterglow UI** — an intentional nocturnal design language: an ink canvas with soft rose, violet, and ember aurora washes, translucent glass cards, bundled Plus Jakarta Sans typography, custom lens illustrations, a guided three-step onboarding flow, and a settings sheet with live widget preview.
- **Multi-size spectacles widgets** (selectable sizes: 1×2, 2×3, 1×3, and 4×3 with frosted glass styling)
  - States: **Live** · **Connected** · **Nearby** (rose glow) · **Paused** · **Last seen**
  - Distance formatting: `87 cm` under a metre · `420 m` · `3.4 km` · `26 km`
  - Tap the widget to refresh (with a subtle "making tracks…" bridge shimmer while updating), or tap your partner's lens to nudge them; unpaired widgets invite you to pair up.
- **Distance milestones** — when you cross into a closer tier (`Same city` · `Within reach` · `Same room`), the home screen softly celebrates with a rose lens glow, haptic, and a popping label. Each tier is celebrated once per pairing.
- **Playful nudges** — send a timestamp-only nudge from the Home screen (**Send a nudge**) or by tapping your partner's lens on the widget. Your partner gets a gentle notification and a fresh nudge state on the widget, respecting notification permission and quiet hours. No message content is stored or sent.
- **Eco mode (default)** — no persistent background service: refresh on tap, on app open, every 15 min (WorkManager), plus passive location hints. ~zero battery consumption.
- **Live mode (toggle)** — a quiet foreground service keeps your side fresh while moving (pushes on ≥10 m of movement, or a 60 s heartbeat), so your partner's widget stays current. After ~5 minutes without movement it drops to low-power GPS, so leaving it on costs almost nothing.
- **Nearby alerts** — edge-triggered notification when entering proximity radius, with quiet hours presets (Off / Night 23–7 / Late 22–8). Quiet hours also silence nudges.
- **Privacy First** — every payload sent over the public relay is sealed with AES‑256‑GCM using a key derived from your pairing code (PBKDF2‑HMAC‑SHA256, 120k iterations, fresh random IV per message). The ntfy topic is itself an opaque PBKDF2 derivation of the code, so `ntfy.sh` never sees the code, the key, or plaintext location data. Because the code is human-shareable (8 characters ≈ 40 bits), a determined observer who records a topic could still attempt offline guessing; the PBKDF2 work factor makes that expensive, but it is not a formal cryptographic guarantee. Only the latest point is exchanged (no location history/trail), with one-tap pause sharing. Prefer your own infrastructure? Point the app at a self-hosted [Closer Relay Server](#self-hosting-the-relay-server) or your private Firestore rules.
- **Live Relay Backend** — out-of-the-box live partner pairing and real-time SSE sync over [ntfy.sh](https://ntfy.sh), with sealed payloads, opaque PBKDF2-derived topics, a persisted local state fold (survives app restarts and cached-history expiry), and incremental sync (each refresh fetches only what changed).
- **Hardened by default** — cloud backup/device transfer disabled, release cleartext traffic limited to loopback/emulator hosts, invite codes expire 24 h (only for *joins*; existing pairings keep working), and the bundled RelayServer requires bearer tokens with bounded requests.

---

## Tech stack

Kotlin · Jetpack Compose (Material 3) · RemoteViews widget with runtime-drawn gradient canvas bitmaps · FusedLocationProvider · WorkManager · DataStore · Firebase (Auth + Firestore, optional).

```
app/src/main/java/com/closer/app/
  ui/          theme/ · components/ · Home · Onboarding · SettingsSheet · SpectaclesVisual
  data/        Models · SettingsStore (DataStore) · SnapshotStore (widget cache)
  backend/     Backend interface · FirebaseBackend · LiveRelayBackend (RelayServer / SSE)
  location/    LocationEngine · DistanceMath · DistanceMilestone · LiveModeService
  widget/      SpectaclesWidgetProvider · BootReceiver · WidgetRenderer · WidgetUpdater
  refresh/     Refresher (single update path) · PeriodicWorker
  notify/      Notifier · ProximityChecker (edge-triggered alerts)
```

---

## Build and test

```bash
./gradlew test                              # Run unit & Robolectric tests (live ntfy test is opt-in)
./gradlew :app:assembleDebug                # Build debug APK
./gradlew :app:assembleRelease              # Build signed release APK
CLOSER_LIVE_NTFY_TEST=1 ./gradlew test \   # Opt-in: live pairing over public ntfy.sh
  --tests "com.closer.app.NtfyLiveIntegrationTest"
```

The live ntfy test is skipped by default so CI never depends on a third-party relay or posts test data to it.

---

## Self-hosting the Relay Server

`RelayServer` speaks a small HTTP + SSE API on port 8765 and is meant for local/LAN use (use a TLS reverse proxy if it is reachable beyond a trusted network).

- Every couple endpoint requires `Authorization: Bearer <token>` issued by `POST /api/auth`. The caller's `uid` is always taken from the token — request-body `uid` values are ignored.
- `/api/couples/join` enforces the 24 h invite expiry and the two-member cap; existing members' snapshot/stream/location endpoints keep working after the invite expires.
- Request bodies are capped at 64 KB, header lines at 8 KB / 100 headers, sockets have a 15 s read timeout, and concurrent connections are capped at 128.
- Release builds block cleartext HTTP except to `localhost` / `127.0.0.1` / `10.0.2.2`; use `./gradlew installDebug` when testing against a LAN relay over plain HTTP, or put HTTPS in front of it.

---

## Going live with Firebase (Google Sign-In, Email/Password & Cloud Firestore)

Closer v2.0 ships fully ready for Firebase Auth (Google Sign-In via Credential Manager + Email/Password) and persistent Cloud Firestore sync — with zero Cloud Functions or Blaze billing required. Until `app/google-services.json` is added, the app automatically falls back to the hardened E2E-encrypted local relay so you can test right away.

1. Create a free Firebase project → https://console.firebase.google.com
2. Add an Android app with package name **`com.closer.app`**.
3. Get your debug (and release) **SHA-1 fingerprint** and add it to Project Settings → Your Android app (required for Google Sign-In):
   ```bash
   ./gradlew signingReport
   ```
4. In **Authentication → Sign-in method**:
   - Enable **Google** (pick your support email).
   - Enable **Email/Password**.
5. Download **`google-services.json`** and place it at **`app/google-services.json`** (gitignored by default).
6. In **Firestore Database**, create a database and paste these **security rules**:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // Per-user index so returning sign-ins restore their pairing automatically.
    match /users/{userId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }

    match /couples/{coupleId} {
      // Any signed-in user who knows the pairing code (= document id) may read
      // the couple header to join. Listing couples is denied.
      allow get: if request.auth != null;
      allow list: if false;

      allow create: if request.auth != null
        && coupleId == request.resource.data.code
        && request.resource.data.members == [request.auth.uid]
        && request.resource.data.keys().hasOnly(['code', 'radiusM', 'createdAt', 'members'])
        && request.resource.data.code is string
        && request.resource.data.radiusM is int
        && request.resource.data.createdAt is int;

      allow update: if request.auth != null && (
        // Existing member: update radius OR leave/unpair themselves.
        (request.auth.uid in resource.data.members
          && request.resource.data.members == resource.data.members
          && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['radiusM']))
        ||
        (request.auth.uid in resource.data.members
          && request.resource.data.members == resource.data.members.removeAll([request.auth.uid])
          && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['members']))
        ||
        // Second partner joins: adds only themselves, hard cap of two members.
        (!(request.auth.uid in resource.data.members)
          && resource.data.members.size() < 2
          && request.resource.data.members == resource.data.members.concat([request.auth.uid])
          && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['members']))
      );

      allow delete: if false;

      match /members/{memberId} {
        // Names, avatar badges, battery status, nudges, and live locations are visible only to the two members.
        allow get, list: if request.auth != null
          && request.auth.uid in get(/databases/$(database)/documents/couples/$(coupleId)).data.members;

        allow create, update: if request.auth != null
          && request.auth.uid == memberId
          && request.auth.uid in get(/databases/$(database)/documents/couples/$(coupleId)).data.members;

        allow delete: if false;
      }
    }
  }
}
```

7. Rebuild (`./gradlew :app:assembleDebug`) — Firebase Auth, Google Sign-In, Email/Password, and Cloud Firestore activate automatically the moment `app/google-services.json` is present.

> Note: Keep `app/google-services.json` out of git (already in `.gitignore`). For release builds signed with `closer-release.jks`, register the release SHA-1 fingerprint in Firebase as well so Google Sign-In works in release APKs.

---

## License

This project is licensed under the [MIT License](LICENSE).
