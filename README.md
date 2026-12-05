# DCIM Organizer

An Android utility that reorganizes the photos and videos in your `DCIM/` folder into a `DCIM/<year>/<month>/` layout, using each file's shoot date. One big dated pile becomes a browsable archive — no desktop, no cables, no cloud.

Free, ad-free and open source. No network access, no analytics.

> **Status:** early release (0.1.x). Install the signed `dcim-organizer.apk` from the [latest release](https://github.com/kolod/dcim-organizer/releases/latest), or let [Updater](https://github.com/kolod/updater) install and update it. You can also build from source (see **Build**). Back up `DCIM/` before the first run.

## What it does

- Scans every image and video under `DCIM/` on external storage via MediaStore.
- For each file, picks a target folder of `DCIM/<year>/<MM>/` from the most reliable date: the EXIF shoot date of an image (`DateTimeOriginal`, then `DateTimeDigitized`), then MediaStore `DATE_TAKEN`, then `DATE_MODIFIED`. Implausible EXIF dates (`0000:00:00`, before 1990, far in the future) are ignored.
- Moves the file by updating its `RELATIVE_PATH` through `ContentResolver.update()`. Files already in the correct folder are left alone.
- A photo is either moved successfully or stays where it was: after each move the app reads back the path, the readability and the size, and reverts anything unexpected. Nothing is deleted, copied or rewritten.
- For files the app doesn't own (e.g. photos taken by the stock Camera app), it collects the URIs and asks the user to grant write access in a single system dialog via `MediaStore.createWriteRequest()`, then re-runs to move them.
- Never overwrites: if the target path already contains a file with the same name, the source stays where it is.

## Permissions

The app is intentionally conservative about permissions:

- `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` — declared in the manifest and requested at runtime.
- No `MANAGE_EXTERNAL_STORAGE`. Write access for files owned by other apps is obtained per-batch through the standard `MediaStore.createWriteRequest()` flow, which shows the OS-supplied grant dialog.

If the user denies the read permissions, the app reports that reads are required and stops. If the user denies the write-access dialog, whatever moves already succeeded are kept and the rest are reported as skipped.

## Contributing

Development follows [Spec Kit](https://github.com/github/spec-kit). The project rules are in [.specify/memory/constitution.md](.specify/memory/constitution.md), and the specs are in [specs/](specs/).

## Requirements

- Android 13 (API 33) or newer.
- `compileSdk` / `targetSdk` 37 as configured in `app/build.gradle.kts`.
- JDK 25 (Gradle provisions it automatically, see `gradle/gradle-daemon-jvm.properties`) and an Android SDK with platform `android-37`.

## Usage

1. Build and install the app from source onto a device running Android 13+ (see **Build** below).
2. Launch it and tap the big **Organize** button.
3. Grant read access to photos and videos when prompted.
4. If any files need write access, approve them in the system dialog that appears.
5. The status line reports how many files were moved, or "Already organized" if nothing needed to change.

## Build

```
./gradlew installDebug          # build and install the debug APK on a connected device
./gradlew :app:assembleDebug    # just build the APK
./gradlew test lint             # JVM unit tests and Android Lint
```

Run a single unit test class:

```
./gradlew test --tests "io.github.kolod.dcimorganizer.PhotoOrganizerTest"
```

## Project layout

- `MainActivity.kt` — hosts the screen, the runtime-permission launcher and the launcher for the MediaStore write-request dialog.
- `OrganizerViewModel.kt` — the two-pass flow as a `StateFlow` of `OrganizerUiState`; survives rotation.
- `PhotoOrganizer.kt` — the only MediaStore code: lists media, reads EXIF, checks for name collisions, moves, verifies and reverts. Implements `Organizer` (`Ports.kt`), which the view model tests replace with a fake.
- `MediaRules.kt` — pure decisions: EXIF parsing, date priority, target folder, MIME filter, move verification.
- `ui/` — `OrganizeScreen` and the Material 3 theme with dynamic colours.
- `.specify/` and `specs/` — Spec Kit: the [constitution](.specify/memory/constitution.md) and the [specification](specs/001-organize-dcim-by-date/spec.md).
- `app/src/main/AndroidManifest.xml` — declares only the two `READ_MEDIA_*` permissions.
- `app/src/test/kotlin/` — unit tests: `MediaRulesTest` (pure rules), `OrganizerViewModelTest` (state machine with a fake organizer) and `LocaleCoverageTest` (every string and plural exists in every language, with the plural categories each language needs).

## How the two-pass flow works

1. The user taps **Organize**. If `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` are not already granted, the runtime permission dialog appears first.
2. `OrganizerViewModel` runs `PhotoOrganizer.organize()` on `Dispatchers.IO`. It moves every file it has write access to, and collects URIs that threw `SecurityException` into `pendingPermissionUris`.
3. If `pendingPermissionUris` is non-empty, the activity calls `MediaStore.createWriteRequest(resolver, uris)` and launches the returned `IntentSender`. The system shows a single dialog listing the affected files. This happens once per run.
4. If the user approves, `organize()` runs again — this time the previously-failing files succeed and are moved. Any still-blocked files are reported as skipped.
5. If the user denies, the running total is kept and the status line notes that some files were skipped.

## Languages

English, German, Spanish, French, Italian, Japanese, Korean, Polish, Portuguese, Turkish, Ukrainian and Simplified Chinese. The languages are listed in system Settings → App languages.

## Releasing (maintainer)

One-time setup in the GitHub repository: create an environment named `release` (require approval) and add the secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Keep the keystore safe: Updater can only update the app if every release is signed with the same key.

Then merge to `main` through a pull request and push a tag `vX.Y.Z`. The workflow builds and publishes `dcim-organizer.apk`.

## Notes & limitations

- Month folders are zero-padded (`01`..`12`).
- Videos have no EXIF; their `DATE_TAKEN` (from the container) is used.
- The app relies on the MediaStore index. If a file is present on disk but hasn't been indexed, it won't be seen.
- The app processes every volume reachable via `MediaStore.VOLUME_EXTERNAL`, not just the primary one.
- There's no undo. Once files are moved, you'd need to move them back yourself.
