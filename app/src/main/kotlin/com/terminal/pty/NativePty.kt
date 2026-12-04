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

package com.terminal.pty

import com.terminal.logging.Logger

/**
 * The JNI surface of `terminalpty`. Loaded once on first use. If the library is missing (for
 * example a build without the NDK), [isAvailable] is false and the app shows the error instead of
 * crashing.
 */
object NativePty {
    val isAvailable: Boolean

    init {
        var loaded = false
        try {
            System.loadLibrary("terminalpty")
            loaded = true
        } catch (error: UnsatisfiedLinkError) {
            Logger.e(Logger.PTY, "native library terminalpty is unavailable", error)
        }
        isAvailable = loaded
    }

    /**
     * Opens a PTY and starts [executable] with [argv] and [environment] in [directory]. Returns
     * `[masterFd, pid]`, or null if the PTY or the child could not be made. Everything before
     * `execve` runs in the native helper.
     */
    external fun create(
        executable: String,
        argv: Array<String>,
        environment: Array<String>,
        directory: String,
        columns: Int,
        rows: Int,
        widthPixels: Int,
        heightPixels: Int,
    ): IntArray?

    /** Sets the window size of [fd]; the kernel sends SIGWINCH to the foreground process group. */
    external fun resize(
        fd: Int,
        columns: Int,
        rows: Int,
        widthPixels: Int,
        heightPixels: Int,
    ): Int

    /** Sends [signalNumber] to the process group of [pid]. Returns 0 or a negative errno. */
    external fun signal(pid: Int, signalNumber: Int): Int

    /** Blocks until [pid] exits and returns the raw `waitpid` status, or -1. */
    external fun waitForExit(pid: Int): Int
}
