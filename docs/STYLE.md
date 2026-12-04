# Code style

This records the conventions of the upstream vtfx code, read from its sources and tests. New code in
this repository follows them. The app is not a library, so it does not use `explicitApi()`, but it
keeps the same naming, structure, documentation, and error-handling idioms.

## Formatting

- Kotlin official style, formatted with ktfmt 0.64 (`./gradlew formatKotlin` in upstream).
- Four-space indentation, 100-column soft limit, trailing commas in multi-line argument lists.
- One import per line, alphabetically ordered, no wildcard imports. `java.*` and `kotlin.*` imports
  come after the project imports in the source, but ktfmt sorts all of them lexicographically.
- License header first, then `@file:` annotations, then `package`.

## Naming

- Packages are lower-case and describe a layer: `com.google.vtfx.core.parser`,
  `com.google.vtfx.compose`, `com.google.vtfx.gate.android`. The app mirrors this with
  `com.terminal.pty`, `com.terminal.session`, `com.terminal.ui`, `com.terminal.settings`.
- Types are nouns (`TerminalSession`, `HostWriter`); capabilities are verbs (`ClipboardAccess`,
  `UrlOpener`). Sealed hierarchies name their cases after the outcome (`Opened`, `NotAllowed`).
- Functions are imperative and specific (`feed`, `resize`, `clearScrollback`, `findNext`).
- Constants are `SCREAMING_SNAKE_CASE` in a `companion object`; the public ones are `val`, not
  `const`, so apps read the value of the library they run with.
- Log tags are short module names (`Pty`, `Session`, `Gate`, `Ui`, `Settings`, `Fonts`, `Service`).

## Types and state

- Immutable by default: `val`, immutable collections, defensive copies (`palette.toList()`), and
  data classes only where structural equality is wanted.
- Effects and variants are sealed hierarchies, not enums with payloads or nullable flags.
- Bounds are checked in `init` with `require(...) { "what and the value" }`.
- Absence is modelled as `null` only where the platform uses it; otherwise an empty collection or a
  dedicated object.
- Compose state is held in a small `State` holder or a view model, not in composables that are
  recreated. Callbacks are passed down, state is passed up.

## Documentation

- Public declarations have KDoc that states the contract: threads, ownership, when values change,
  and what `null` means. The "why" is a short comment above the declaration, often citing the
  relevant document by section.
- Comments explain non-obvious decisions, not what the line does.
- Long doc links are relative paths in documents and full URLs only for external resources.
- No TODOs, no placeholders, no commented-out code in shipped files.

## Errors and logging

- Library code throws `IllegalArgumentException`/`IllegalStateException` for programmer errors and
  returns explicit result types (`OpenUrlResult`, `FontStore.ImportResult`) for expected failures.
- Code at an app boundary (service, activity, I/O thread, JNI callback) catches exceptions, logs
  them with stack trace, and turns them into user-visible state; an exception on a background thread
  must not kill the process.
- Every meaningful transition logs once: session create/close, PTY open/close/exit, resize, byte
  totals (aggregated, not per byte), gate decisions, settings changes, and every caught exception.
- Logs never contain terminal output, typed text, clipboard content, or environment secrets.

## Tests

- JUnit 4 (and `com.google.testparameterinjector` where a case matrix helps) in `src/test/kotlin`.
- Test method names are descriptive sentences; assertions use `kotlin.test` (`assertEquals`,
  `assertTrue`, `assertFailsWith`).
- Pure logic is tested without Android; Robolectric only where the platform is the subject.
- Tests exercise public behaviour, prefer the real implementation, and use fakes only at the edges.
- Every new piece of app logic that can be tested on the JVM gets a test in `app/src/test`.
