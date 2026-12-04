# Audit of google/vtfx

This document records the state of the upstream repository before the `terminal` app was added.
It is the basis for the KEEP, MODIFY, and REMOVE decisions below.

- Upstream: <https://github.com/google/vtfx>
- Audited commit: `5d4b6ae` ("docs: Move the base of the protected path review to bd0175f")
- Upstream version: 0.11.0-SNAPSHOT
- License: Apache License 2.0 (`LICENSE`, copyright 2026 Google LLC)

## 1. License

Apache License 2.0 allows use, reproduction, modification, distribution, sublicensing, and
commercial use, and grants a patent license. It requires that recipients get a copy of the license,
that modified files carry prominent notices, and that copyright and attribution notices are kept.
It does not grant trademark rights. The upstream headers and the license text are kept unchanged in
every vtfx module; new app files carry their own Apache 2.0 header, and the README credits
google/vtfx.

## 2. Build system and versions

| Item | Version |
|---|---|
| Gradle | 9.8.1 (wrapper, checksum pinned) |
| Android Gradle Plugin | 9.4.1 |
| Kotlin | 2.4.21, language/API level 2.0 |
| Compose BOM | 2026.09.00 (Compose UI/foundation 1.12.1, Material3 1.4.0) |
| JDK | 21 (`gradle/gradle-daemon-jvm.properties`) |
| compileSdk | 37 |
| minSdk | 29 (libraries, sample and the app convention) |
| targetSdk | 37 (sample) |
| Test stack | JUnit 4, Robolectric 4.17, Roborazzi 1.76, Jazzer |

Conventions live in `build-logic/` (included build): `vtfx.android-library`, `vtfx.compose`,
`vtfx.jvm-library`, `vtfx.android-application`, `vtfx.robolectric`, `vtfx.screenshot-test`,
`vtfx.device-test`, `vtfx.fuzz`, `vtfx.ktfmt`, `vtfx.boundaries`, `vtfx.dokka`. All warnings are
errors, `explicitApi()` is on for libraries, and the return-value checker is on.

Three build gates matter to any change:

1. **Module boundaries** (`config/boundaries.toml`, `vtfx.boundaries`): every project must be listed
   with its allowed dependencies, and library classes are checked against allowlists of external
   classes and packages. Adding a project without updating this file fails `checkBoundaries`.
2. **Dependency verification** (`gradle/verification-metadata.xml`): every resolved artifact needs a
   SHA-256 entry, including Gradle module metadata. A new dependency without checksums fails the
   build.
3. **ABI dumps** (`api/*.api`): the public API of every library must not change silently.

## 3. Modules

| Module | Kind | Purpose | Public API | Dependencies | Tests |
|---|---|---|---|---|---|
| `vtfx-core` | JVM | Parser, terminal model, screen/scrollback, reflow, search, images, key types | `TerminalSnapshot`, `KeyStroke`, `TerminalLimits`, `LinkPattern`, ... | none | 25 JVM test files, fuzz, spec replay |
| `vtfx-input` | JVM | IME editing model | none (internal to session/compose) | core | 5 test files |
| `vtfx-gate` | JVM | Security boundary: builds host bytes, applies clipboard/URL policy | `HostConnection`, `GatePolicy`, `ClipboardAccess`, `UrlOpener` | core | 9 test files, fuzz |
| `vtfx-gate-android` | Android | Executes allowed clipboard and URL operations | `AndroidClipboard`, `AndroidUrlOpener` | gate | 3 Robolectric tests |
| `vtfx-session` | JVM | Ties terminal, input, and gate together | `TerminalSession`, `TerminalSessionListener` | core, input, gate | 2 test files |
| `vtfx-compose` | Android | Compose rendering, IME connection, touch/mouse/selection/links, extra-key API | `Terminal`, `TerminalStyle`, `TerminalFont`, `TerminalState` | core, input, gate, gate-android, session, font, font-gate, font-gate-android | 47 test files, screenshots, e2e |
| `vtfx-font` | JVM | Reads and canonicalizes user fonts | `FontFile` | font-gate | 11 test files, fuzz |
| `vtfx-font-gate` | JVM | Security boundary: verifies canonical fonts | `SanitizedFont`, `SanitizedFamily`, `FontLimits` | none | 2 test files, fuzz |
| `vtfx-font-gate-android` | Android | Makes typefaces from verified fonts | `SanitizedTypefaces` (internal) | font-gate, core | none |
| `vtfx-sample` | Android app | Demo with a pseudo host, e2e target, benchmarks | uses only public API | compose | 4 JVM tests |

Supporting trees: `spec/` and `tools/ime-probe/traces/` are human-owned oracles; `scripts/` holds the
gates (`check.sh`, doc-link, KDoc, license, Unicode tables, e2e, benchmarks); `recordings/` holds
real-program output replayed by tests; `third_party/unicode/` holds the UCD source; `docs/` is the
design, requirements, and decision record.

## 4. What vtfx actually implements

Read from the parser, model, session, Compose code, and tests, not from the README:

- **Parser**: ECMA-48/DEC state machine with UTF-8 decoding (`vtfx-core/parser/`), CSI/OSC/DCS/APC,
  parameter and string limits, recovery from malformed input.
- **Emulation**: main and alternate screens, scrollback, cursor and DEC modes, SGR including
  truecolor, 256 colors, underline styles/colors, overline, OSC 8 hyperlinks, synchronized output,
  kitty keyboard protocol, kitty graphics (PNG decoded in Kotlin, verified in tests), reflow on
  resize, search in scrollback, title stack, bell. Character widths come from generated UCD tables.
- **Input**: physical keys, IME editing model with a documented contract, composing text, sticky
  modifiers, paste; key encoding lives in the gate.
- **Security**: replies to the host are built from constants and state numbers; OSC 52 is denied by
  default; only http/https URLs; URL opening requires an explicit user action; pastes are sanitized
  and bracketed; fonts from users are sanitized and verified before native code sees them; module
  boundaries are checked on compiled classes.
- **UI**: Compose Canvas rendering, IME connection, touch/mouse selection, links, accessibility,
  zoom, search API, extra-key API (the bar itself is not included).

What it does **not** implement: any process, shell, PTY, connection, tabs, Material 3 theming, or
persistence. `vtfx-sample` uses a fake `EchoHost`. Therefore the app must own the host side.

## 5. Classification

### KEEP

| Path | Reason |
|---|---|
| `vtfx-core` | The emulator the app displays. |
| `vtfx-input` | IME contract used by the Compose terminal. |
| `vtfx-gate`, `vtfx-gate-android` | Mandatory security boundary for host input, clipboard, URLs. |
| `vtfx-session` | The session type the app drives. |
| `vtfx-compose` | The terminal UI and input surface. |
| `vtfx-font`, `vtfx-font-gate`, `vtfx-font-gate-android` | Font import requirement and font security. |
| `vtfx-sample` | Uses only the public API; keeps the library's own e2e and benchmark surface, so it is not dead code. |
| `spec/`, `recordings/`, `third_party/` | Test oracles and data owned by humans. |
| `scripts/`, `tools/`, `config/` | Gates, boundary policy, license tooling. |
| `docs/` | Upstream design and decision record; attribution and rationale. |
| `LICENSE`, `README.md`, `CHANGELOG.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md` | Legal and project metadata. |

### MODIFY

| Path | Change |
|---|---|
| `settings.gradle.kts` | Add `:app`. |
| `config/boundaries.toml` | List `:app` and its allowed project dependencies. |
| `gradle/libs.versions.toml` | Add Material 3 (no version, the Compose BOM manages it). |
| `gradle/verification-metadata.xml` | Add checksums for the Material 3 artifacts. |
| `README.md` | Describe the app, build, download, and attribution. |
| `.gitignore` | Add Android, signing, and local properties entries. |
| `.github/workflows/check.yml`, `api-reference.yml` | Replaced by the app build workflow; upstream library checks stay available through `scripts/check.sh`. |

### REMOVE

| Path | Reason |
|---|---|
| `.github/workflows/api-reference.yml` | Publishes the library's Dokka site to GitHub Pages; this repository ships an app and has no Pages deployment. The Dokka task itself is kept. |
| `.github/workflows/check.yml` | Its upstream Gates (Go, addlicense, doc links, all module tests, Pages) are not the app's CI; `build.yml` runs the app build, its tests, and the boundary check. Removing the workflow does not remove any script or test. |

No Kotlin module, test, gate, spec, or script is removed. The audit found no dead module.

## 6. Risks for the Android app

1. The libraries are minSdk 29 and use APIs that do not exist below it (for example
   `Typeface.CustomFallbackBuilder`, `RenderNode`), so the app cannot support minSdk 26 without
   forking and weakening reviewed modules. The app therefore uses minSdk 29.
2. There is no host implementation. A native PTY helper is required; the app must not use
   `ProcessBuilder` (banned by the boundaries and inadequate: pipes are not a terminal).
3. Material 3 is not on the current classpath. Adding it requires dependency-verification entries.
4. The boundary check requires `:app` to declare its dependencies in `config/boundaries.toml`.
5. The build cannot be run on the development machine for this task; all compilation happens in
   GitHub Actions.
