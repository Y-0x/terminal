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

package com.terminal.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.terminal.session.SessionManager
import com.terminal.settings.TerminalSettings
import com.terminal.ui.theme.TerminalTheme

private enum class Screen {
    Terminal,
    Settings,
}

/** The app's Compose root: the theme, then either the terminal or settings. */
@Composable
internal fun TerminalApp(
    sessions: SessionManager,
    settings: TerminalSettings,
    onPickFont: () -> Unit,
) {
    var screenName by rememberSaveable { mutableStateOf(Screen.Terminal.name) }
    val screen = Screen.entries.firstOrNull { it.name == screenName } ?: Screen.Terminal
    TerminalTheme(settings.themeMode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen",
            ) { current ->
                when (current) {
                    Screen.Terminal ->
                        TerminalScreen(
                            sessions = sessions,
                            settings = settings,
                            onOpenSettings = { screenName = Screen.Settings.name },
                        )
                    Screen.Settings ->
                        SettingsScreen(
                            settings = settings,
                            onBack = { screenName = Screen.Terminal.name },
                            onPickFont = onPickFont,
                        )
                }
            }
        }
    }
}
