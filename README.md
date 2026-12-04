# terminal

A real Android terminal: the regular `/system/bin/sh` in a PTY, rendered with Jetpack Compose and
Material 3. It is built on [vtfx](https://github.com/google/vtfx), Google's terminal emulation,
IME, rendering, font-sanitizing, and security-gate library.

No root, no network permission, no WebView, and no third-party services. The shell runs as the
app's own user.

## Features

- **A real shell.** `/system/bin/sh` in a native PTY (`posix_openpt` + `fork` + `setsid` + `execve`),
  with `TIOCSWINSZ`/`SIGWINCH`, exit codes, restart, and clean teardown.
- **Multiple sessions as tabs**, each with its own PTY and its own reused terminal display state.
- **A modern Material 3 UI**: dynamic color (Monet) on Android 12+, a teal fallback palette,
  light/dark/system modes, edge-to-edge with proper insets, animated tab colors, and a compact
  extra-keys bar (Esc, Ctrl, Alt, Tab, arrows, Home/End/PgUp/PgDn, symbols, paste, direct input,
  find).
- **The vtfx IME path**, including composing text, candidate positioning, hardware keys, and sticky
  Ctrl/Alt from the key bar.
- **Search** in the scrollback, **selection/copy/paste**, and clickable URLs that always show their
  destination and ask for confirmation.
- **Font import**: pick a font file, vtfx sanitizes it in Kotlin, and only its re-checked canonical
  form is saved and drawn. Font size and a small set of terminal color schemes are in Settings.
- **Sessions survive rotation** (they live in the `Application`) and are kept alive while the
  activity is in the background by a foreground service. If Android kills the process, the tabs
  reopen at a fresh prompt; terminal contents are not persisted.

## Download the APK

Every push builds a debug APK on GitHub Actions:

1. Open the **Actions** tab and the **build** workflow run you want.
2. Download the **terminal-debug** artifact and unzip it; the APK is `terminal-debug.apk`.
3. On the phone, allow installing apps from the browser or file manager that opens it, then open
   the APK. It is signed with the debug key, so it can coexist with no other copy signed
   differently.

Tagged releases attach the APK to the GitHub Release. A signed release build is produced only when
the repository's `TERMINAL_KEYSTORE_*` secrets are configured.

## Build

Requirements: JDK 21, Android SDK platform 37, build-tools 37.0.0, NDK `28.2.13676358`, and CMake
`3.22.1`.

```sh
./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # app unit tests
```

The full upstream library checks are still available with `scripts/check.sh` (needs Go and the
Android SDK). CI runs the app build, its unit tests, and the module-boundary security gate.

`applicationId` and namespace are `com.terminal`; the launcher label is `terminal`. minSdk is **29**,
the minimum of vtfx itself (its build convention and its use of API 29 font/rendering APIs); see
[docs/AUDIT.md](docs/AUDIT.md) section 6. targetSdk and compileSdk are 37.

## How it is put together

- `:app` — everything in this repository that is not the library:
  - `com.terminal.pty`: the JNI PTY helper, reader/writer/wait threads, environment, exit decoding.
  - `com.terminal.session`: one tab (a `TerminalSession` plus a PTY) and the process-wide tab list.
  - `com.terminal.ui`: Material 3 screens, tabs, extra keys, search, settings, about.
  - `com.terminal.settings`: persisted appearance settings and the sanitized font store.
  - `com.terminal.service`: the foreground service that keeps sessions alive.
- The vtfx modules are kept unchanged: `vtfx-core`, `vtfx-input`, `vtfx-gate`, `vtfx-gate-android`,
  `vtfx-session`, `vtfx-compose`, `vtfx-font`, `vtfx-font-gate`, `vtfx-font-gate-android`, and the
  upstream sample. Their package names and copyright headers are intact.

The PTY design, including why it does not use `ProcessBuilder` or `forkpty`, is in
[docs/PTY.md](docs/PTY.md). The upstream audit and the list of changes from upstream are in
[docs/AUDIT.md](docs/AUDIT.md) and [docs/CHANGES.md](docs/CHANGES.md).

## Security

- Everything sent to the shell, copied, pasted, or opened goes through vtfx's gate modules. The app
  does not call the clipboard or start an external activity itself.
- OSC 52 (host-driven clipboard access) keeps vtfx's default: denied. URLs are limited to
  http/https and are only opened after the destination is shown and the user confirms.
- The app declares no `INTERNET` permission. The shell is not root.
- Imported fonts are sanitized by vtfx and checked again before use.
- Logs contain lifecycle, byte counts, resize, and gate decisions, never terminal output, typed
  text, clipboard contents, or URL values.
- Dependencies are version-pinned and checksum-verified (`gradle/verification-metadata.xml`);
  GitHub Actions are pinned by commit SHA.

## Credits and license

Terminal emulation, input handling, the security gates, and the Compose terminal are
[google/vtfx](https://github.com/google/vtfx), Copyright 2026 Google LLC, licensed under the
Apache License 2.0. The character width tables come from the Unicode Character Database
(`third_party/unicode/LICENSE`).

This app is Copyright 2026 The terminal Authors and is licensed under the
[Apache License 2.0](LICENSE). It is not affiliated with Google.
