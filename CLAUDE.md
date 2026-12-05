# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Build and install debug APK:
```
./gradlew installDebug
```

Run unit tests and lint (what CI runs):
```
./gradlew test lint
```

Run a single unit test class:
```
./gradlew test --tests "io.github.kolod.dcimorganizer.MediaRulesTest"
```

## Architecture

Single-activity app, one module (`:app`). Layout, CI and release workflows follow the sibling apps (`circuitopedia`, `whiskergrid`, `updater`). The app is installable through `updater`, whose catalog entry (`dcimorganizer`, asset `dcim-organizer.apk`) must stay in step with the applicationId and the release asset name. Spec Kit is set up (`.specify/`, `specs/`); the constitution in `.specify/memory/constitution.md` is the rulebook.

- **`MainActivity.kt`** — hosts `OrganizeScreen`, the `RequestMultiplePermissions` launcher and the `StartIntentSenderForResult` launcher for the write dialog. Holds no state; everything goes through `OrganizerViewModel`.
- **`OrganizerViewModel.kt`** — the two-pass flow (organize → one write-access dialog → organize again) as a `StateFlow<OrganizerUiState>`. Strings are resolved in the composable, never here.
- **`PhotoOrganizer.kt`** — the only MediaStore code. Reads all rows first, reads EXIF dates for images, skips targets that already hold the name, updates `RELATIVE_PATH`, reads the result back and reverts when it is not as expected. Implements `Organizer` (`Ports.kt`).
- **`MediaRules.kt`** — pure, unit-tested decisions: EXIF parsing, date priority (EXIF → `DATE_TAKEN` → `DATE_MODIFIED`), target folder, MIME filter, `judgeMove`.

## Key Constraints

- `minSdk = 33` — the app is MediaStore-only; there is no `File` / `renameTo` fallback.
- Permissions are intentionally minimal: only `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` (declared in the manifest, requested at runtime). The app does NOT request `MANAGE_EXTERNAL_STORAGE`. Write access for files the app doesn't own is obtained per-batch via `MediaStore.createWriteRequest()`.
- Every string and plural must exist in all 12 languages (`LocaleCoverageTest`, plus Lint `MissingTranslation` as an error). Adding a language means adding it to the test.
- A photo is moved successfully or stays where it was (constitution principle I). Never delete, copy or rewrite file contents or EXIF; never overwrite. A collision (or a failed collision lookup) leaves the source in place, and every move is verified and reverted if unexpected.
- Portrait only; theme is Material 3 with dynamic colours, as in `updater`.