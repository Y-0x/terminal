/*
 * Copyright 2026 The terminal Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.terminal.session

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.vtfx.core.KeyModifiers
import com.google.vtfx.gate.GatePolicy
import com.google.vtfx.gate.android.AndroidClipboard
import com.google.vtfx.gate.android.AndroidUrlOpener
import com.google.vtfx.session.TerminalSession
import com.google.vtfx.session.TerminalSessionListener
import com.terminal.logging.Logger
import com.terminal.pty.ExitStatus
import com.terminal.pty.PtyEnvironment
import com.terminal.pty.PtyProcess
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * One tab: a `TerminalSession` for the screen and input, and the PTY that runs `/system/bin/sh`.
 * The session outlives composables; the PTY is restarted with [restart] while the session keeps the
 * scrollback and the options.
 *
 * Created and restarted on the main thread. The PTY threads call back on their own threads, so
 * everything shared with them is either Compose state (safe to write from any thread) or volatile.
 */
internal class TerminalTab(
    val id: Long,
    index: Int,
    context: Context,
) {
    private val appContext = context.applicationContext
    private val home = File(appContext.filesDir, "home")
    private val defaultTitle = "shell $index"

    private var titleState by mutableStateOf(defaultTitle)
    private var exitState by mutableStateOf<ExitStatus?>(null)
    private var errorState by mutableStateOf<String?>(null)
    private var stickyState by mutableStateOf(KeyModifiers.None)

    /** The title that the shell set with OSC 0/2, or the default one. */
    val title: String
        get() = titleState

    /** The status of the last shell, or null while it runs. */
    val exit: ExitStatus?
        get() = exitState

    /** A message about a PTY that could not start, or null. */
    val error: String?
        get() = errorState

    val stickyModifiers: KeyModifiers
        get() = stickyState

    val session: TerminalSession

    private val closed = AtomicBoolean(false)
    private val sequence = AtomicInteger(0)
    private var latestSize = Size(DEFAULT_COLUMNS, DEFAULT_ROWS, 0, 0)

    @Volatile private var pty: PtyProcess? = null

    init {
        Logger.i(Logger.SESSION, "creating tab id=$id index=$index")
        if (!home.isDirectory && !home.mkdirs()) {
            Logger.w(Logger.SESSION, "could not create the home directory ${home.path}")
        }
        session = createSession()
        startShell()
    }

    private fun createSession(): TerminalSession =
        TerminalSession(
            connection = { bytes ->
                val process = pty
                if (process == null) {
                    Logger.d(Logger.GATE, "input dropped: the shell of tab $id is not running")
                } else {
                    process.write(bytes)
                }
            },
            clipboard = AndroidClipboard(appContext),
            urlOpener = AndroidUrlOpener(appContext),
            // The default policy is the safe one: OSC 52 reads and writes are denied, and only
            // http/https URLs can be opened, on an explicit user action through the UI.
            policy = GatePolicy(),
            listener =
                object : TerminalSessionListener {
                    override fun onResize(
                        columns: Int,
                        rows: Int,
                        widthPixels: Int,
                        heightPixels: Int,
                    ) {
                        latestSize = Size(columns, rows, widthPixels, heightPixels)
                        val process = pty
                        if (process == null) {
                            Logger.d(
                                Logger.SESSION,
                                "size ${columns}x$rows saved; no PTY of tab $id is running yet",
                            )
                        } else {
                            process.resize(columns, rows, widthPixels, heightPixels)
                        }
                    }

                    override fun onTitleChanged(title: String) {
                        titleState = title.ifBlank { defaultTitle }
                        Logger.d(Logger.SESSION, "tab $id title changed")
                    }

                    override fun onBell() {
                        Logger.d(Logger.SESSION, "tab $id bell")
                    }

                    override fun onStickyModifiersChanged(modifiers: KeyModifiers) {
                        stickyState = modifiers
                        Logger.d(Logger.SESSION, "tab $id sticky modifiers: $modifiers")
                    }
                },
        )

    /** Starts the Android shell with the last known size. */
    private fun startShell() {
        if (closed.get()) return
        exitState = null
        errorState = null
        val size = latestSize
        val current = sequence.incrementAndGet()
        Logger.i(
            Logger.SESSION,
            "starting shell for tab $id at ${size.columns}x${size.rows}",
        )
        try {
            if (!File(PtyEnvironment.SHELL).canExecute()) {
                Logger.w(Logger.PTY, "${PtyEnvironment.SHELL} is missing or not executable")
            }
            val process =
                PtyProcess.open(
                    executable = PtyEnvironment.SHELL,
                    argv = PtyEnvironment.argv(),
                    environment =
                        PtyEnvironment.build(home = home.path, tmp = appContext.cacheDir.path),
                    directory = home.path,
                    columns = size.columns,
                    rows = size.rows,
                    widthPixels = size.widthPixels,
                    heightPixels = size.heightPixels,
                    onOutput = { buffer, length ->
                        try {
                            session.feed(buffer, 0, length)
                        } catch (error: Throwable) {
                            // A parser failure must not take the app down; show that something went
                            // wrong and keep the session usable.
                            Logger.e(Logger.SESSION, "the session rejected shell output", error)
                            errorState = "The terminal could not process shell output."
                        }
                    },
                    onExit = { status ->
                        if (sequence.get() == current) {
                            onShellExit(status)
                        } else {
                            Logger.d(Logger.SESSION, "ignoring exit of an old shell of tab $id")
                        }
                    },
                )
            if (closed.get()) {
                process.close()
                return
            }
            pty = process
            Logger.i(Logger.SESSION, "shell running for tab $id, pid=${process.pid}")
        } catch (error: Throwable) {
            Logger.e(Logger.SESSION, "the shell of tab $id could not start", error)
            val message = "Could not start ${PtyEnvironment.SHELL}: ${error.message ?: error}"
            errorState = message
            exitState = ExitStatus(null, null)
            val line = "\r\n$message\r\n"
            try {
                session.feed(line.toByteArray(Charsets.UTF_8))
            } catch (feedError: Throwable) {
                Logger.e(Logger.SESSION, "could not show the start error", feedError)
            }
        }
    }

    private fun onShellExit(status: ExitStatus) {
        Logger.i(Logger.SESSION, "tab $id shell ended: ${status.description}")
        // Stop accepting input. The process object stays alive through its reader thread until the
        // last bytes of output are delivered, and is collected afterwards.
        pty = null
        exitState = status
    }

    /** Starts a new shell in this tab, keeping the scrollback. */
    fun restart() {
        if (closed.get()) return
        Logger.i(Logger.SESSION, "restarting tab $id")
        sequence.incrementAndGet()
        pty?.close()
        pty = null
        startShell()
    }

    /** Ends the shell and stops the threads; safe to call more than once. */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        sequence.incrementAndGet()
        Logger.i(Logger.SESSION, "closing tab $id")
        pty?.close()
        pty = null
    }

    private data class Size(
        val columns: Int,
        val rows: Int,
        val widthPixels: Int,
        val heightPixels: Int,
    )

    private companion object {
        /** The session's default until a Terminal is laid out and reports its real size. */
        const val DEFAULT_COLUMNS = 80
        const val DEFAULT_ROWS = 24
    }
}
