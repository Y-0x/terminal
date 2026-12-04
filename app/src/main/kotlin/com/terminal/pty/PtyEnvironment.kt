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

/**
 * The environment that the app gives the Android shell. Kept separate from [PtyProcess], so that
 * the values can be checked without starting a process.
 */
internal object PtyEnvironment {
    /** The shell of Android. */
    const val SHELL = "/system/bin/sh"

    /** The search path of the Android system, which is the same on every current release. */
    const val PATH = "/system/bin:/system/xbin:/vendor/bin:/product/bin"

    /**
     * The environment of the shell. `TERM` and `COLORTERM` are what vtfx documents for a truecolor
     * terminal (docs/usage.md), and the locales are what Android's bionic supports.
     */
    fun build(home: String, tmp: String, path: String = PATH): Map<String, String> =
        linkedMapOf(
            "TERM" to "xterm-256color",
            "COLORTERM" to "truecolor",
            "HOME" to home,
            "PATH" to path,
            "LANG" to "en_US.UTF-8",
            "LC_ALL" to "en_US.UTF-8",
            "TMPDIR" to tmp,
            "PWD" to home,
            "SHELL" to SHELL,
        )

    /** The arguments of the shell. `-i` makes it interactive even before the first read. */
    fun argv(): List<String> = listOf("sh", "-i")

    /** The shell environment as the `KEY=VALUE` strings that `execve` takes. */
    fun toArray(environment: Map<String, String>): Array<String> =
        environment.map { (key, value) -> "$key=$value" }.toTypedArray()
}
