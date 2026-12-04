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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.vtfx.core.KeyModifiers
import com.google.vtfx.core.KeyStroke
import com.google.vtfx.core.TerminalKey
import com.terminal.logging.Logger
import com.terminal.session.TerminalTab

/**
 * The keys that a software keyboard does not have. Every key goes through the session's public API
 * (docs/usage.md section 5): [com.google.vtfx.session.TerminalSession.sendKey] for special keys,
 * `sendText` for characters, sticky Ctrl/Alt for the next key, and `pasteFromClipboard` so that the
 * gate decides what reaches the host.
 */
@Composable
internal fun ExtraKeysBar(tab: TerminalTab?, onFind: () -> Unit, modifier: Modifier = Modifier) {
    if (tab == null) return
    val session = tab.session
    // The session is the source of truth for direct input; this only mirrors it for the chip.
    var directInput by remember(tab) { mutableStateOf(session.directInput) }
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyButton("Esc") { sendKey(tab, TerminalKey.Escape) }
            KeyButton("Tab") { sendKey(tab, TerminalKey.Tab) }
            KeyButton("Ctrl", active = tab.stickyModifiers.ctrl) {
                toggleCtrl(tab, !tab.session.stickyModifiers.ctrl)
            }
            KeyButton("Alt", active = tab.stickyModifiers.alt) {
                toggleAlt(tab, !tab.session.stickyModifiers.alt)
            }
            KeyButton("←") { sendKey(tab, TerminalKey.Left) }
            KeyButton("↓") { sendKey(tab, TerminalKey.Down) }
            KeyButton("↑") { sendKey(tab, TerminalKey.Up) }
            KeyButton("→") { sendKey(tab, TerminalKey.Right) }
            KeyButton("Home") { sendKey(tab, TerminalKey.Home) }
            KeyButton("End") { sendKey(tab, TerminalKey.End) }
            KeyButton("PgUp") { sendKey(tab, TerminalKey.PageUp) }
            KeyButton("PgDn") { sendKey(tab, TerminalKey.PageDown) }
            KeyButton("Enter") { sendKey(tab, TerminalKey.Enter) }
            for (symbol in SYMBOLS) {
                KeyButton(symbol) {
                    Logger.d(Logger.UI, "extra key sends a symbol")
                    tab.session.sendText(symbol)
                }
            }
            KeyButton("Paste") {
                Logger.i(Logger.GATE, "user requested a paste from the clipboard")
                tab.session.pasteFromClipboard()
            }
            KeyButton("Direct", active = directInput) {
                val next = !tab.session.directInput
                tab.session.directInput = next
                directInput = next
                Logger.i(Logger.UI, "direct input set to $next")
            }
            KeyButton("Find") { onFind() }
        }
    }
}

private fun sendKey(tab: TerminalTab, key: TerminalKey) {
    Logger.d(Logger.UI, "extra key ${key.name}")
    tab.session.sendKey(KeyStroke.Special(key))
}

private fun toggleCtrl(tab: TerminalTab, ctrl: Boolean) {
    val current = tab.session.stickyModifiers
    val next =
        KeyModifiers.of(
            shift = current.shift,
            alt = current.alt,
            ctrl = ctrl,
            meta = current.meta,
        )
    tab.session.stickyModifiers = next
    Logger.i(Logger.UI, "sticky modifiers set to $next")
}

private fun toggleAlt(tab: TerminalTab, alt: Boolean) {
    val current = tab.session.stickyModifiers
    val next =
        KeyModifiers.of(
            shift = current.shift,
            alt = alt,
            ctrl = current.ctrl,
            meta = current.meta,
        )
    tab.session.stickyModifiers = next
    Logger.i(Logger.UI, "sticky modifiers set to $next")
}

@Composable
private fun KeyButton(label: String, active: Boolean = false, onClick: () -> Unit) {
    val background =
        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val foreground =
        if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Text(
        label,
        modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
                .background(background)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
        color = foreground,
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        style = MaterialTheme.typography.labelLarge,
    )
}

private val SYMBOLS = listOf("|", "-", "/", "~", "$", "*", "\\", "\"", "'")
