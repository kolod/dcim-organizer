# Changelog

All notable changes are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.2] - 2026-12-05

### Changed

- New app icon: a folder holding a photo, replacing the default Android Studio robot. It is a vector adaptive icon with a monochrome layer for themed icons; the raster launcher images are gone.

## [0.1.1] - 2026-12-05

### Fixed

- The app crashed when some photos belonged to other apps and needed write access ("All requested items must be Media items"). The write request now gets images or video URIs, and a refused request no longer crashes the app: those files stay where they are.

## [0.1.0] - 2026-12-05

### Added

- The folder is chosen from the EXIF shoot date of an image (`DateTimeOriginal`, then `DateTimeDigitized`) before MediaStore's `DATE_TAKEN` and `DATE_MODIFIED`. Unset, malformed and implausible EXIF dates are ignored.
- Every move is verified: the path, readability and size are read back and an unexpected result is reverted, so a photo is either moved successfully or stays where it was.
- Spec Kit: constitution and the specification of the app's behaviour.
- Signed release builds from a version tag (`dcim-organizer.apk`), so the app can be installed and updated with Updater.
- Unit tests check that every string and plural exists in all languages, with the plural categories each language needs.

### Changed

- The state lives in a `ViewModel`, so rotating the screen no longer loses a run in progress.
- The app is portrait only, and its theme follows the system's dynamic colours like Updater (the fixed teal button and the template purple palette are gone).
- A target that already holds a file with the same name is detected before the move, and the file stays; a failed move no longer disappears silently but is counted in "some skipped".
- Build set-up aligned with the other apps: JDK 25, Gradle 9.8, AGP 9.5, Kotlin 2.4.20, `compileSdk` 37, minified and shrunk release builds, Lint translation errors.
- The activity theme follows the system dark mode, so there is no white flash on start in dark mode.
- Backups are disabled; the app keeps no data.

### Fixed

- Spanish, French, Italian and Portuguese plurals now have the `many` category.
