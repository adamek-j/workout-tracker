# Workout Tracker

An offline Android demo for logging gym workouts. The Kotlin Android app displays
the existing React interface in WebView and stores workout days, exercise snapshots,
and sets in a local Room/SQLite database. No Spring Boot process, hosting, or internet
connection is needed to use the installed app.

## Projects

- `android/`: Kotlin, AndroidX WebView, Room, Gradle Kotlin DSL.
- `frontend/`: React, TypeScript, Vite; the 30-entry exercise catalog is bundled locally.
- `backend/`: original Java/Spring Boot/Maven project, retained for future work.

The calendar is the home screen. Select a day, muscle group, and exercise, then enter
weight/reps and save each set. Finish day classifies the day by total reps; the second
group is included if it has at least half the leading group's reps and at least three
sets. Reopen day allows further changes. Each set counts toward the group selected
when it was entered, rather than counting twice for multi-group exercises.

## Build the Android APK (Windows)

Prerequisites: Node.js compatible with this project's Vite version (22.12+ on the
Node 22 line), Android Studio, Android SDK Platform 35, and JDK 17 or 21.
Dependencies need internet access on the first build; the installed app does not.

1. Install frontend dependencies once:

   ```powershell
   cd frontend
   npm ci
   cd ..
   ```

2. Open **the `android/` folder** in Android Studio and allow Gradle sync to finish.
   Configure Gradle JDK to JDK 17 or 21. Android Studio creates the ignored
   `android/local.properties` SDK path file for your machine.

3. Select your USB-connected phone and click Run, or build from PowerShell:

   ```powershell
   cd android
   .\gradlew.bat assembleDebug
   ```

   For terminal builds, `JAVA_HOME` must point to JDK 17 or 21. The Gradle Wrapper
   downloads the required Gradle version; no global Gradle installation is needed.

The APK is at `android/app/build/outputs/apk/debug/app-debug.apk`.
Every Android build runs the frontend build when its inputs change and copies the
bundle into APK assets. No manual copying of `dist/` is necessary.

On the phone, enable Developer options and USB debugging, connect a data-capable USB
cable, and accept the debugging prompt. Android Studio can then install/run the app.
Alternatively, `./gradlew.bat installDebug` installs it on a connected device; launch
Workout Tracker from its icon. Disconnect the cable afterwards and use it offline.

The project targets API 35 and can run on Android 8+ including Android 16. The WebView
must support AndroidX web messages (a current Android System WebView does).

## Local data and storage

- Android: Room database `workouts.db` in the app's private storage. Save completes
  only after its SQLite transaction commits. Initial history loading and in-flight
  writes disable mutation controls. Read/write failures block further writes until
  restart, preventing an empty or stale UI from replacing saved history.
- Browser: existing `localStorage` key `workout-tracker-v1` and version-1 JSON shape
  are preserved. Run `npm run dev` in `frontend/`; no backend is required.
- Browser and Android histories are separate. There is no import/export or sync yet.
  Uninstalling/clearing app data removes the phone history; this demo disables OS backup.
- Missing `loggedGroup` in older sets falls back to the exercise's first muscle group.

For simplicity, the frontend sends a complete history snapshot. Kotlin validates it
before replacing the normalized rows in a single transaction. Names, muscle groups,
and ordering are preserved. Room schema version 1 is exported to `android/app/schemas/`;
future schema changes must use explicit migrations, not destructive fallback.

## Verification

```powershell
cd frontend
npm run build
npm run lint
npm run test:storage
cd ../android
.\gradlew.bat assembleDebug assembleDebugAndroidTest lintDebug
# Requires a connected phone or running emulator:
.\gradlew.bat connectedDebugAndroidTest
```

The Android tests check disk persistence across a database reopen, set deletion,
day reopening, clearing history, and rejection of invalid snapshots without erasing
existing history. Frontend tests check browser compatibility and native save acknowledgements.

Manual device check: save multiple sets, finish a day, close/reopen the app, check the
calendar label, reopen the day, remove a set, and restart again. Repeat in airplane
mode. Check keyboard layout, rotation, and Back (day → calendar → exit).
