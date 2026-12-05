# Feature Specification: Organize DCIM by Date

**Feature Branch**: `001-organize-dcim-by-date`

**Created**: 2026-12-05

**Status**: Implemented (retrospective spec for the existing behaviour and the 2026-12 hardening)

**Input**: Move the photos and videos in `DCIM/` into `DCIM/<year>/<MM>/` by shoot date; use EXIF for a more exact date; a photo must be moved successfully or stay where it is.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Sort the camera folder in one tap (Priority: P1)

The user taps **Organize**. Every image and video under `DCIM/` that is not yet in the right folder is moved to `DCIM/<year>/<MM>/`; the status line says how many files were moved, or "Already organized".

**Why this priority**: This is the whole product.

**Independent Test**: With photos from several months in `DCIM/Camera`, tap Organize and check that each lands in its month folder and a second tap reports "Already organized".

**Acceptance Scenarios**:

1. **Given** photos from May 2024 in `DCIM/Camera/`, **When** the user taps Organize, **Then** they are in `DCIM/2024/05/` and the status counts them.
2. **Given** everything is already in place, **When** the user taps Organize, **Then** nothing changes and the status says "Already organized".
3. **Given** the read permissions are not granted, **When** the user taps Organize, **Then** the system asks for them; if denied, the status says read permission is required and nothing runs.
4. **Given** the device is rotated or the app is in the background during a run, **When** the user returns, **Then** the status is the same as before (the run is not restarted).

---

### User Story 2 - The date is the real shoot date (Priority: P1)

The folder is chosen from the most reliable date available: the EXIF shoot date (`DateTimeOriginal`, then `DateTimeDigitized`) of an image, then MediaStore `DATE_TAKEN`, then `DATE_MODIFIED`.

**Independent Test**: A photo whose file date is today but whose EXIF date is 2019-07 lands in `DCIM/2019/07/`.

**Acceptance Scenarios**:

1. **Given** an image with EXIF `2019:07:14 10:00:00` and a newer file date, **Then** it goes to `DCIM/2019/07/`.
2. **Given** an EXIF time of 23:59 on the last day of a month, **Then** it stays in that month in every time zone (the camera's own fields are used).
3. **Given** unset (`0000:00:00`), malformed, pre-1990 or far-future EXIF dates, **Then** they are ignored and MediaStore dates are used.
4. **Given** a video or an image without EXIF, **Then** `DATE_TAKEN`, then `DATE_MODIFIED` decide.

---

### User Story 3 - Never lose a photo (Priority: P1)

A photo is either moved successfully or left where it was.

**Acceptance Scenarios**:

1. **Given** the target already holds a file with the same name, **Then** the source stays and is reported as not moved.
2. **Given** a move whose result cannot be confirmed (wrong path, unreadable, size changed), **Then** it is reverted and reported as not moved.
3. **Given** a failed revert, **Then** the file is reported as failed, never as moved.
4. **Given** an exception during one file, **Then** the other files are still processed.
5. **Given** files owned by other apps, **Then** one system dialog asks for write access to all of them; if declined, those files stay and the status says some were skipped.
6. **Given** the app never deletes, copies, or rewrites file contents or EXIF.

## Requirements *(mandatory)*

- **FR-001**: Only images and videos (MIME `image/*`, `video/*`) under `DCIM/` are handled; month folders are zero-padded.
- **FR-002**: Date priority is EXIF → `DATE_TAKEN` → `DATE_MODIFIED`; EXIF fields are used as written (no time-zone conversion), implausible values are ignored.
- **FR-003**: A target name collision, or a failed collision lookup, leaves the source in place.
- **FR-004**: After each move the path, readability and size are read back; unexpected results are reverted.
- **FR-005**: Rows are read completely before any is updated.
- **FR-006**: Files needing write access are collected and requested in a single `createWriteRequest` dialog, once per run; a second pass moves what was granted.
- **FR-007**: The status line distinguishes: running, done (count), already organized, done with some not moved, read permission required, error.
- **FR-008**: State survives rotation (ViewModel); a late write-dialog answer with nothing pending is ignored.
- **FR-009**: Portrait only; Material 3 with dynamic colours.
- **FR-010**: All strings exist in the 12 supported languages.

## Success Criteria

- **SC-001**: No file is ever missing or changed after a run, whatever the failure.
- **SC-002**: A second run immediately after the first reports "Already organized".
- **SC-003**: Unit tests cover target selection, EXIF parsing, move verification and the view model's state machine; Lint and the release build pass.

## Assumptions

- Only the MediaStore index is used; unindexed files are not seen.
- All external volumes are processed, each file staying on its own volume.
- Videos have no EXIF; their container creation time (via `DATE_TAKEN`) is used.
- There is no undo.
