# PTY backend

`terminal` runs the regular Android shell, `/system/bin/sh`, in a pseudo-terminal and wires it to
`TerminalSession` in both directions. vtfx deliberately does not start processes (its module
boundaries forbid `Process`, `ProcessBuilder`, `Runtime`, and `ProcessHandle`), so the app owns this
part. The implementation is one C file plus a small Kotlin wrapper:

- `app/src/main/cpp/terminal_pty.c`: `posix_openpt`, `fork`, `execve`, `waitpid`, signals.
- `app/src/main/kotlin/com/terminal/pty/`: the JNI declarations and reader/writer/wait threads.

## Why this approach

`java.lang.ProcessBuilder` cannot provide a terminal: it connects the child to pipes, not a PTY, so
line editing, job control, `isatty()`, `SIGWINCH`, and the terminal escape output that vtfx expects
do not work. Root is not needed to open a PTY for the app's own user; no root is requested or used.

The obvious native call is `forkpty()`. This app implements the same sequence explicitly instead:

1. `posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC)`, `grantpt`, `unlockpt`, `ptsname_r`.
2. `pipe2(O_CLOEXEC)` for the child's `execve` error.
3. `fork()`.
4. In the child: `setsid()`, open the slave, `ioctl(TIOCSCTTY)`, `dup2` to stdin/stdout/stderr,
   reset `SIGPIPE` and the signal mask, `chdir`, close inherited descriptors, `execve`.
5. In the parent: read the error pipe; if the child wrote an errno, reap it and fail with that
   error instead of showing an empty terminal.

The explicit version has two properties `forkpty` does not give for free here: a reliable report
when `execve` fails (otherwise indistinguishable from a shell that exits immediately), and no
dependency on `libutil`'s `forkpty` in the NDK sysroot. Only async-signal-safe calls run between
`fork` and `exec`; JNI string conversion and allocation happen before the fork.

The library is built by CMake through the NDK (`app/src/main/cpp/CMakeLists.txt`), with
`-DANDROID_STL=none` because the helper is plain C.

## Threads and flow

- **Reader**: blocking `read()` of up to 64 KiB, then `session.feed(buffer, 0, count)`. Bytes in are
  counted and logged every 64 KiB and at close. A parser exception is logged with its stack trace
  and does not kill the reader.
- **Writer**: a 256-entry queue drained by its own thread and written to the master. `HostConnection.write`
  must not block, so the session only enqueues. A full queue drops bytes and counts them; it never
  blocks the UI or reorders accepted input.
- **Waiter**: blocking `waitpid(pid, &status, 0)` on a dedicated thread, decoding the raw status into
  an exit code or signal. The app shows "Session ended · exit code N" and offers Restart.
- **Close**: closing the master hangs up the terminal; then `SIGHUP` goes to the child's process
  group (`kill(-pid, …)`), and after 500 ms `SIGKILL` if the waiter is still blocked. Teardown
  therefore does not run on the main thread.

## Resize

`TerminalSessionListener.onResize` reports columns, rows, and (once a `Terminal` has measured its
cells) pixels. The tab calls `ioctl(master, TIOCSWINSZ, &ws)` with `ws_col`, `ws_row`, `ws_xpixel`,
and `ws_ypixel`. The kernel sends `SIGWINCH` to the foreground process group; no extra signal is
needed. The initial size is 80×24 until the first Compose layout, which reports the real size
immediately (vtfx guarantees the first resize is reported even when unchanged).

## Environment and working directory

The child gets `TERM=xterm-256color`, `COLORTERM=truecolor`, `HOME=<filesDir>/home`,
`PATH=/system/bin:/system/xbin:/vendor/bin:/product/bin`, `LANG`/`LC_ALL=en_US.UTF-8`,
`TMPDIR=<cacheDir>`, `PWD=<home>`, and `SHELL=/system/bin/sh`, with the working directory set to
`HOME`. The home and cache directories are the app's own, so the shell can write without any
storage permission.

## Lifecycle and limits

Tabs live in the `Application` (not the activity) and are kept alive by a foreground service while
any tab is open. Rotation therefore keeps the PTY and scrollback. Process death kills the shell
with the process; the activity restores the tab count and reopens fresh shells. vtfx has no API to
serialize a screen, so scrollback is not restored, and this is stated in the settings screen.

A PTY is the app's own UID: the shell can read and write the app's data and nothing else. It is not
a root shell, and `su` is used only if the user's device provides it and they run it themselves.

## Verification

The JVM-testable parts (exit-status decoding, environment, font-size bounds, schemes) have unit
tests under `app/src/test`. The JNI code and the actual shell cannot be compiled or run on the
development machine for this task; they are compiled by the NDK in GitHub Actions, and on-device
behaviour is listed as not verified in the final report.
