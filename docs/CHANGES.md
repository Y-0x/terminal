# Changes from upstream

This file records every change this repository makes to google/vtfx, so that the app can be
separated from the library again.

## 2026-12-04: Audit and style

- Added `docs/AUDIT.md` (module map, features actually implemented, KEEP/MODIFY/REMOVE decisions,
  license analysis) and `docs/STYLE.md` (the upstream conventions that new code follows).
- No code changed. The audit is written before any removal, as required.

## 2026-12-04: Removed upstream CI publishing

- Removed `.github/workflows/api-reference.yml`: it deploys the library's Dokka site to GitHub
  Pages, which this app repository does not use. The `:dokkaGenerate` task remains.
- Removed `.github/workflows/check.yml`: it runs the upstream release process, including Go,
  addlicense, doc-link checks, every library test, and Pages reporting. The scripts and tests it
  calls remain in the tree; `scripts/check.sh` can still be run by hand. The app workflow
  (`.github/workflows/build.yml`) runs the app tests and the module-boundary security check.
- No module, test, gate, spec, script, or document was removed. `vtfx-sample` is kept: it uses only
  the public API and is the library's e2e and benchmark host.

## 2026-12-04: Added the `:app` module

- Added `:app` with `applicationId` and namespace `com.terminal`, Kotlin and Jetpack Compose.
- Added the native PTY backend (`app/src/main/cpp`, JNI + CMake) and documented it in
  `docs/PTY.md`.
- Added the Material 3 UI, session manager, foreground service, settings, font import, tests, and
  the app's own CI workflow.
- Added Material 3 and its checksums to the version catalog and dependency verification metadata.
- Kept every vtfx module, package name, copyright header, and the Apache 2.0 license.
