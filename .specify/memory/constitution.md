<!--
Sync Impact Report
==================
Version change: (template) → 1.0.0
Bump rationale: initial ratification. The principles record what the app already did (README,
CLAUDE.md) and what the owner decided when aligning it with Updater, Whisker Grid and Circuitopedia.

Principles: I. Never Lose a Photo (NON-NEGOTIABLE) · II. Minimal Permissions, No Network ·
III. Simplicity · IV. Testability · V. Localization · VI. Version Control · VII. Distribution
Templates requiring updates: none (the Constitution Check in plan-template.md is derived from this file).
-->

# DCIM Organizer Constitution

DCIM Organizer is a free, ad-free, open-source Android app, written in Kotlin, that moves the photos
and videos in `DCIM/` into `DCIM/<year>/<month>/` folders by their shoot date. It is installed and
updated through Updater (`kolod/updater`).

## Core Principles

### I. Never Lose a Photo (NON-NEGOTIABLE)

- A file is either moved successfully or stays exactly where it was. A half-done move, a deleted
  file, an overwritten file or a changed file content is never acceptable.
- The app only changes the folder (`RELATIVE_PATH`) of a MediaStore row. It MUST NOT delete, copy,
  re-encode or rewrite file contents, and MUST NOT write EXIF.
- Before a move, a target that already holds a file with the same name, or whose lookup fails,
  leaves the source in place.
- After every move the new state MUST be read back (path, readability, size). Anything unexpected
  MUST be reverted; a failed revert MUST be reported as a failure, never as success.
- The decisions behind these rules MUST be pure functions covered by unit tests.

**Rationale**: Photos are irreplaceable; convenience never justifies a risk to them.

### II. Minimal Permissions, No Network

- Permissions: `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` only. No `MANAGE_EXTERNAL_STORAGE`, no
  `INTERNET`, no other permission unless the spec that introduces it justifies it.
- Write access to files owned by other apps is obtained per batch through
  `MediaStore.createWriteRequest()`, shown by the system.
- No ads, analytics, tracking or crash-reporting SDKs. Nothing leaves the device.

**Rationale**: An app that touches the whole photo library must be easy to trust and to audit.

### III. Simplicity

- One module, one screen, MediaStore only (`minSdk` 33, no `java.io.File` fallback). The user sees
  one action and one status line.
- Interfaces only at real boundaries with a real and a test implementation (`Organizer`).
- No dependency without a use in the code.

### IV. Testability

- Decision logic (target folder, date priority, EXIF parsing, move verification, the view model's
  state machine) MUST have JVM unit tests; MediaStore access stays thin.
- All tests, Lint and the release build MUST pass before any merge into `main` or release.

### V. Localization

- The development language (code, comments, commits, specs, docs) is English.
- Supported languages: English (base), German, Spanish, French, Italian, Japanese, Korean, Polish,
  Portuguese, Turkish, Ukrainian, Simplified Chinese.
- No hardcoded user-facing strings; counts use plurals with the categories each language needs.
  `LocaleCoverageTest` and Lint (`MissingTranslation` as error) enforce this.
- A feature is not complete until all languages contain its strings.

### VI. Version Control

- Git for all work; each spec on a branch named like the spec (`001-organize-dcim-by-date`),
  merged into `main` through a pull request only when its tasks are complete and tests pass.
- Small, focused commits in English, Conventional Commits (`feat:`, `fix:`, `docs:`).
- The repository MUST NEVER contain signing keys, passwords, local IDE settings or build artifacts.

### VII. Distribution

- Signed APK `dcim-organizer.apk` on GitHub Releases, built by CI from a `vX.Y.Z` tag that is on
  `main`; signing secrets live only in the approval-gated `release` environment.
- Semantic Versioning and an English changelog for every release. No Google Play dependencies.
- The Updater catalog entry (`dcimorganizer`) MUST stay in step with the `applicationId`
  `io.github.kolod.dcimorganizer` and the asset name.

## Technical Constraints

- Kotlin, Jetpack Compose with Material 3 and the system's dynamic colours (as Updater),
  `minSdk` 33, `targetSdk` 37, portrait only, edge-to-edge.
- UI state lives in a `ViewModel` exposing a `StateFlow`; string resources are resolved in the
  composable, never in the view model.
- Work on MediaStore runs off the main thread.
- Build set-up (Gradle wrapper, JDK, workflows, Dependabot) mirrors the sibling apps.

## Development Workflow & Quality Gates

1. `/speckit-specify` creates the spec on a numbered branch.
2. `/speckit-plan` MUST pass the Constitution Check; violations go into Complexity Tracking.
3. `/speckit-tasks` MUST include test-first tasks for decision logic and translation tasks for all languages.
4. Before merge: tasks done, tests and Lint green, release build succeeds, all languages translated.
5. Before release: version per SemVer, changelog written, signed APK built by CI from the tag.

## Governance

- This constitution supersedes other practices. Principles I and II are NON-NEGOTIABLE.
- Amendments need a rationale, an update of this file (with the Sync Impact Report) and a version
  bump: MAJOR removes or redefines a principle, MINOR adds one or expands guidance, PATCH clarifies.

**Version**: 1.0.0 | **Ratified**: 2026-12-05 | **Last Amended**: 2026-12-05
