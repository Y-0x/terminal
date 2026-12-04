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

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.vtfx.compose.TerminalFont
import com.google.vtfx.font.gate.FontLimits
import com.google.vtfx.font.gate.SanitizedFamily
import com.google.vtfx.font.gate.SanitizedFont
import com.terminal.logging.Logger
import java.io.File
import java.util.concurrent.Executors

/** Which Material theme the app uses. */
internal enum class ThemeMode {
    System,
    Light,
    Dark,
}

/**
 * The app's settings, held in Compose state and written to [SharedPreferences] immediately so that
 * a process death keeps them. Imported fonts are canonical bytes on disk, loaded and re-checked on
 * a background thread; the terminal font is derived from the list.
 *
 * Lives as long as the process (one instance in `TerminalApplication`). Reads of [fontSize],
 * [themeMode], [schemeId], and [fonts] are observed by Compose.
 */
internal class TerminalSettings(context: Context) {
    private val appContext = context.applicationContext
    private val preferences =
        appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val fontStore = FontStore(File(appContext.filesDir, "fonts"), FontLimits())
    private val fontExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "terminal-fonts").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** The terminal font size in sp. */
    var fontSize: Float by mutableFloatStateOf(readFontSize())
        private set

    var themeMode: ThemeMode by mutableStateOf(readThemeMode())
        private set

    /** The id of the [TerminalScheme]; the default is used if it is unknown. */
    var schemeId: String? by mutableStateOf(preferences.getString(KEY_SCHEME, null))
        private set

    /** The user's imported font families, in order. Empty means the system monospace font. */
    var fonts: List<SanitizedFont> by mutableStateOf(emptyList())
        private set

    /** A short message for the settings screen, such as the result of a font import. */
    var fontMessage: String? by mutableStateOf(null)
        private set

    var fontsLoaded: Boolean by mutableStateOf(false)
        private set

    val scheme: TerminalScheme
        get() = TerminalSchemes.byId(schemeId)

    /** The font that the terminal style uses. */
    val font: TerminalFont
        get() {
            val families = fonts
            return if (families.isEmpty()) {
                TerminalFont.System()
            } else {
                TerminalFont.Sanitized(families.map { SanitizedFamily(it) })
            }
        }

    init {
        Logger.i(
            Logger.SETTINGS,
            "loaded settings: theme=$themeMode, scheme=${scheme.id}, fontSize=$fontSize",
        )
        fontExecutor.execute {
            val loaded = fontStore.load()
            if (
                !mainHandler.post {
                    fonts = loaded.fonts
                    fontsLoaded = true
                    fontMessage =
                        if (loaded.problems.isEmpty()) null else loaded.problems.joinToString("\n")
                }
            ) {
                Logger.w(Logger.SETTINGS, "the loaded fonts could not be posted to the main thread")
            }
        }
    }

    fun updateFontSize(value: Float) {
        val clamped = clampFontSize(value)
        if (clamped == fontSize) return
        fontSize = clamped
        preferences.edit().putFloat(KEY_FONT_SIZE, clamped).apply()
        Logger.i(Logger.SETTINGS, "font size set to $clamped sp")
    }

    fun updateThemeMode(mode: ThemeMode) {
        if (mode == themeMode) return
        themeMode = mode
        preferences.edit().putString(KEY_THEME, mode.name).apply()
        Logger.i(Logger.SETTINGS, "theme mode set to $mode")
    }

    fun setScheme(scheme: TerminalScheme) {
        if (scheme.id == schemeId) return
        schemeId = scheme.id
        preferences.edit().putString(KEY_SCHEME, scheme.id).apply()
        Logger.i(Logger.SETTINGS, "terminal scheme set to ${scheme.id}")
    }

    /** Imports [uri] on the font thread, sanitizing it; only the canonical font is saved. */
    fun importFont(uri: Uri) {
        Logger.i(Logger.SETTINGS, "importing a font file")
        val resolver = appContext.contentResolver
        fontExecutor.execute {
            val result = fontStore.import({ resolver.openInputStream(uri) }, face = null)
            if (
                !mainHandler.post {
                    when (result) {
                        is FontStore.ImportResult.Imported -> {
                            fonts = result.fonts
                            fontMessage = "Font imported: ${result.fonts.size} families in use."
                            Logger.i(Logger.FONTS, result.report.trim())
                        }
                        is FontStore.ImportResult.Failed -> {
                            fontMessage = result.message
                            Logger.w(Logger.FONTS, result.message)
                        }
                        FontStore.ImportResult.Cancelled -> Unit
                    }
                }
            ) {
                Logger.w(
                    Logger.SETTINGS,
                    "the font import result could not be posted to the main thread",
                )
            }
        }
    }

    /** Removes every imported font, returning the terminal to the system monospace font. */
    fun resetFonts() {
        fontExecutor.execute {
            fontStore.save(emptyList())
            if (
                !mainHandler.post {
                    fonts = emptyList()
                    fontMessage = "Imported fonts removed; using the system monospace font."
                    Logger.i(Logger.FONTS, "imported fonts reset")
                }
            ) {
                Logger.w(Logger.SETTINGS, "the font reset could not be posted to the main thread")
            }
        }
    }

    fun clearFontMessage() {
        fontMessage = null
    }

    private fun readFontSize(): Float =
        clampFontSize(preferences.getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE))

    private fun readThemeMode(): ThemeMode {
        val stored = preferences.getString(KEY_THEME, null) ?: return ThemeMode.System
        return ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.System
    }

    companion object {
        const val DEFAULT_FONT_SIZE = 14f
        const val MIN_FONT_SIZE = 8f
        const val MAX_FONT_SIZE = 32f

        private const val PREFERENCES_NAME = "terminal-settings"
        private const val KEY_FONT_SIZE = "font-size"
        private const val KEY_THEME = "theme-mode"
        private const val KEY_SCHEME = "terminal-scheme"

        /** Bounds a font size to what the settings screen offers. */
        fun clampFontSize(value: Float): Float = value.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
    }
}
