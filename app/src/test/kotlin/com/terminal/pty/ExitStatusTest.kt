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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class ExitStatusTest {
    @Test
    fun `a zero status is a successful exit`() {
        val status = ExitStatus.fromWaitStatus(0)

        assertEquals(0, status.exitCode)
        assertNull(status.signal)
        assertTrue(status.isSuccess)
        assertEquals("exit code 0", status.description)
    }

    @Test
    fun `the exit code is the second byte of the wait status`() {
        assertEquals(1, ExitStatus.fromWaitStatus(1 shl 8).exitCode)
        assertEquals(127, ExitStatus.fromWaitStatus(127 shl 8).exitCode)
    }

    @Test
    fun `a low signal number means the process was killed`() {
        val status = ExitStatus.fromWaitStatus(9)

        assertNull(status.exitCode)
        assertEquals(9, status.signal)
        assertEquals("killed by signal 9", status.description)
    }

    @Test
    fun `a core dump bit does not change the signal`() {
        val status = ExitStatus.fromWaitStatus(11 or 0x80)

        assertNull(status.exitCode)
        assertEquals(11, status.signal)
    }

    @Test
    fun `a failed waitpid has no exit code or signal`() {
        val status = ExitStatus.fromWaitStatus(-1)

        assertNull(status.exitCode)
        assertNull(status.signal)
        assertEquals("unknown status", status.description)
    }
}
