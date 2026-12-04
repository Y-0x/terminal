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

package com.terminal.settings

import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Test

class TerminalSettingsTest {
    @Test
    fun `font sizes outside the range are clamped`() {
        assertEquals(8f, TerminalSettings.clampFontSize(1f))
        assertEquals(32f, TerminalSettings.clampFontSize(200f))
        assertEquals(14f, TerminalSettings.clampFontSize(14f))
    }

    @Test
    fun `an unknown scheme id falls back to the default`() {
        assertSame(TerminalSchemes.default, TerminalSchemes.byId("removed-scheme"))
        assertSame(TerminalSchemes.default, TerminalSchemes.byId(null))
    }

    @Test
    fun `every scheme has sixteen ANSI colors and a unique id`() {
        assertEquals(
            TerminalSchemes.all.size,
            TerminalSchemes.all.map { it.id }.toSet().size,
        )
        for (scheme in TerminalSchemes.all) {
            assertEquals(16, scheme.colors.palette.size, scheme.id)
            assertTrue(scheme.label.isNotBlank(), scheme.id)
        }
    }

    @Test
    fun `the default scheme is the xterm dark palette`() {
        assertEquals("xterm-dark", TerminalSchemes.default.id)
    }
}
