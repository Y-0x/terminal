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

import androidx.compose.ui.graphics.Color
import com.google.vtfx.compose.TerminalColors

/** A named palette for the terminal itself, separate from the Material theme around it. */
internal data class TerminalScheme(
    val id: String,
    val label: String,
    val colors: TerminalColors,
    val isDark: Boolean,
)

/**
 * The schemes that the settings screen offers. The 16 ANSI colors are the only thing that varies
 * beyond foreground, background, and cursor; search and selection keep vtfx's translucent defaults
 * so that they read on both light and dark backgrounds.
 */
internal object TerminalSchemes {
    private fun palette(vararg values: Long): List<Color> = values.map { Color(it) }

    val all: List<TerminalScheme> =
        listOf(
            TerminalScheme("xterm-dark", "Xterm dark", TerminalColors.Dark, isDark = true),
            TerminalScheme("xterm-light", "Xterm light", TerminalColors.Light, isDark = false),
            TerminalScheme(
                id = "solarized-dark",
                label = "Solarized dark",
                colors =
                    TerminalColors.Dark.copy(
                        foreground = Color(0xFF839496),
                        background = Color(0xFF002B36),
                        cursor = Color(0xFF93A1A1),
                        palette =
                            palette(
                                0x073642,
                                0xDC322F,
                                0x859900,
                                0xB58900,
                                0x268BD2,
                                0xD33682,
                                0x2AA198,
                                0xEEE8D5,
                                0x002B36,
                                0xCB4B16,
                                0x586E75,
                                0x657B83,
                                0x839496,
                                0x6C71C4,
                                0x93A1A1,
                                0xFDF6E3,
                            ),
                    ),
                isDark = true,
            ),
            TerminalScheme(
                id = "solarized-light",
                label = "Solarized light",
                colors =
                    TerminalColors.Light.copy(
                        foreground = Color(0xFF657B83),
                        background = Color(0xFFFDF6E3),
                        cursor = Color(0xFF586E75),
                        palette =
                            palette(
                                0x073642,
                                0xDC322F,
                                0x859900,
                                0xB58900,
                                0x268BD2,
                                0xD33682,
                                0x2AA198,
                                0xEEE8D5,
                                0x002B36,
                                0xCB4B16,
                                0x586E75,
                                0x657B83,
                                0x839496,
                                0x6C71C4,
                                0x93A1A1,
                                0xFDF6E3,
                            ),
                    ),
                isDark = false,
            ),
            TerminalScheme(
                id = "nord",
                label = "Nord",
                colors =
                    TerminalColors.Dark.copy(
                        foreground = Color(0xFFD8DEE9),
                        background = Color(0xFF2E3440),
                        cursor = Color(0xFFD8DEE9),
                        palette =
                            palette(
                                0x3B4252,
                                0xBF616A,
                                0xA3BE8C,
                                0xEBCB8B,
                                0x81A1C1,
                                0xB48EAD,
                                0x88C0D0,
                                0xE5E9F0,
                                0x4C566A,
                                0xBF616A,
                                0xA3BE8C,
                                0xEBCB8B,
                                0x81A1C1,
                                0xB48EAD,
                                0x8FBCBB,
                                0xECEFF4,
                            ),
                    ),
                isDark = true,
            ),
            TerminalScheme(
                id = "dracula",
                label = "Dracula",
                colors =
                    TerminalColors.Dark.copy(
                        foreground = Color(0xFFF8F8F2),
                        background = Color(0xFF282A36),
                        cursor = Color(0xFFF8F8F2),
                        palette =
                            palette(
                                0x21222C,
                                0xFF5555,
                                0x50FA7B,
                                0xF1FA8C,
                                0xBD93F9,
                                0xFF79C6,
                                0x8BE9FD,
                                0xF8F8F2,
                                0x6272A4,
                                0xFF6E6E,
                                0x69FF94,
                                0xFFFFA5,
                                0xD6ACFF,
                                0xFF92DF,
                                0xA4FFFF,
                                0xFFFFFF,
                            ),
                    ),
                isDark = true,
            ),
        )

    val default: TerminalScheme = all.first()

    /** The scheme with [id], or the default if it is unknown (for example from old settings). */
    fun byId(id: String?): TerminalScheme = all.firstOrNull { it.id == id } ?: default
}
