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

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class PtyEnvironmentTest {
    @Test
    fun `the environment asks for a truecolor xterm`() {
        val environment = PtyEnvironment.build(home = "/data/home", tmp = "/data/cache")

        assertEquals("xterm-256color", environment["TERM"])
        assertEquals("truecolor", environment["COLORTERM"])
    }

    @Test
    fun `home, temporary directory and working directory point at the app`() {
        val environment = PtyEnvironment.build(home = "/data/home", tmp = "/data/cache")

        assertEquals("/data/home", environment["HOME"])
        assertEquals("/data/home", environment["PWD"])
        assertEquals("/data/cache", environment["TMPDIR"])
        assertEquals(PtyEnvironment.PATH, environment["PATH"])
        assertEquals("/system/bin/sh", environment["SHELL"])
    }

    @Test
    fun `the locale is a UTF-8 locale that bionic has`() {
        val environment = PtyEnvironment.build(home = "/data/home", tmp = "/data/cache")

        assertEquals("en_US.UTF-8", environment["LANG"])
        assertEquals("en_US.UTF-8", environment["LC_ALL"])
    }

    @Test
    fun `the shell is the Android shell and runs interactively`() {
        assertEquals("/system/bin/sh", PtyEnvironment.SHELL)
        assertEquals(listOf("sh", "-i"), PtyEnvironment.argv())
    }

    @Test
    fun `toArray writes every entry as KEY=VALUE`() {
        val entries = PtyEnvironment.toArray(linkedMapOf("TERM" to "xterm", "HOME" to "/h"))

        assertEquals(listOf("TERM=xterm", "HOME=/h"), entries.toList())
        assertTrue(entries.all { it.contains('=') })
    }
}
