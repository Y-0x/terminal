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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.vtfx.compose.Terminal
import com.google.vtfx.compose.TerminalLink
import com.google.vtfx.compose.TerminalState
import com.google.vtfx.compose.TerminalStyle
import com.google.vtfx.compose.rememberTerminalState
import com.google.vtfx.gate.OpenUrlResult
import com.google.vtfx.session.TerminalSession
import com.terminal.R
import com.terminal.logging.Logger
import com.terminal.session.SessionManager
import com.terminal.session.TerminalTab
import com.terminal.settings.TerminalSettings
import kotlinx.coroutines.launch

/**
 * The main screen: the top bar, the tab strip, the focused terminal, its extra keys, and the
 * dialogs that a link needs. All sending, copying, pasting, and opening goes through the session's
 * gate; the UI decides only whether the user asked for it.
 */
@Composable
internal fun TerminalScreen(
    sessions: SessionManager,
    settings: TerminalSettings,
    onOpenSettings: () -> Unit,
) {
    val tabs = sessions.tabs
    val selectedIndex =
        if (tabs.isEmpty()) -1 else sessions.selectedIndex.coerceIn(0, tabs.lastIndex)
    val selected = tabs.getOrNull(selectedIndex)
    val stateHolder = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var searching by rememberSaveable { mutableStateOf(false) }
    var pendingLink by remember { mutableStateOf<PendingLink?>(null) }
    val notify: (String) -> Unit = { message ->
        val job = scope.launch {
            val result = snackbar.showSnackbar(message)
            Logger.d(Logger.UI, "snackbar result=$result")
        }
        Logger.d(Logger.UI, "snackbar job active=${job.isActive}")
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        TerminalTopBar(
            hasTab = selected != null,
            onNewTab = {
                Logger.i(Logger.UI, "new tab from the top bar")
                sessions.addTab()
            },
            onToggleSearch = {
                if (selected != null) {
                    searching = !searching
                    Logger.d(Logger.UI, "search visible=$searching")
                }
            },
            onRestart = {
                selected?.restart()
                searching = false
            },
            onClearScrollback = {
                selected?.session?.clearScrollback()
                Logger.i(Logger.UI, "scrollback cleared by the user")
            },
            onCloseTab = {
                if (selectedIndex >= 0) sessions.closeTab(selectedIndex)
            },
            onCloseAll = {
                sessions.closeAll()
                searching = false
            },
            onSettings = onOpenSettings,
        )
        if (tabs.isNotEmpty()) {
            TabStrip(sessions, tabs, selectedIndex)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (selected == null) {
                EmptyState(onNew = { sessions.addTab() })
            } else {
                stateHolder.SaveableStateProvider(selected.id) {
                    ActiveTerminal(
                        tab = selected,
                        settings = settings,
                        searching = searching,
                        tabIndex = selectedIndex,
                        sessions = sessions,
                        onCloseSearch = { searching = false },
                        onOpenSearch = { searching = true },
                        onOpenSettings = onOpenSettings,
                        notify = notify,
                        onLinkClick = { session, link ->
                            if (session.canOpenUrl(link.url)) {
                                Logger.i(Logger.GATE, "link click allowed; asking for confirmation")
                                pendingLink = PendingLink(session, link.text, link.url)
                            } else {
                                Logger.i(Logger.GATE, "link click denied by the URL policy")
                                notify("This link cannot be opened.")
                            }
                        },
                    )
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }
        if (selected != null) {
            ExtraKeysBar(selected, onFind = { searching = true })
        }
    }

    pendingLink?.let { link ->
        OpenLinkDialog(
            link = link,
            onDismiss = { pendingLink = null },
            notify = notify,
        )
    }
}

@Composable
private fun ActiveTerminal(
    tab: TerminalTab,
    settings: TerminalSettings,
    searching: Boolean,
    tabIndex: Int,
    sessions: SessionManager,
    onCloseSearch: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    notify: (String) -> Unit,
    onLinkClick: (TerminalSession, TerminalLink) -> Unit,
) {
    val state = rememberTerminalState()
    val font = remember(settings.fonts) { settings.font }
    val style =
        remember(font, settings.fontSize, settings.scheme.id) {
            TerminalStyle(
                colors = settings.scheme.colors,
                font = font,
                fontSize = settings.fontSize.sp,
                cursorBlinking = true,
                padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = searching,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            SearchRow(state, onClose = onCloseSearch)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Terminal(
                session = tab.session,
                modifier = Modifier.fillMaxSize(),
                state = state,
                style = style,
                onLinkClick = { click -> onLinkClick(tab.session, click.link) },
                onPreImeKeyEvent = { event ->
                    handleShortcut(
                        event = event,
                        tab = tab,
                        state = state,
                        sessions = sessions,
                        tabIndex = tabIndex,
                        onOpenSearch = onOpenSearch,
                        onOpenSettings = onOpenSettings,
                        notify = notify,
                    )
                },
            )
            SessionBanner(tab)
        }
    }
}

/** The state of a link whose confirmation dialog is open. */
private data class PendingLink(val session: TerminalSession, val text: String, val url: String)

@Composable
private fun OpenLinkDialog(link: PendingLink, onDismiss: () -> Unit, notify: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open link?") },
        text = {
            Column {
                val text = if (link.text.isBlank()) "(no link text)" else link.text
                Text("Link text: $text", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(
                    link.url,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    val result = link.session.openUrl(link.url)
                    Logger.i(Logger.GATE, "open URL result: $result")
                    // The URL is not logged: it can contain a token or other secret.
                    val message =
                        when (result) {
                            OpenUrlResult.Opened -> null
                            OpenUrlResult.NotAllowed -> "This kind of link is not allowed."
                            OpenUrlResult.NoApp -> "No app can open this link."
                            OpenUrlResult.Refused -> "The system did not allow the app to open it."
                        }
                    if (message != null) notify(message)
                }
            ) {
                Text("Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun TerminalTopBar(
    hasTab: Boolean,
    onNewTab: () -> Unit,
    onToggleSearch: () -> Unit,
    onRestart: () -> Unit,
    onClearScrollback: () -> Unit,
    onCloseTab: () -> Unit,
    onCloseAll: () -> Unit,
    onSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "terminal",
                modifier = Modifier.padding(start = 10.dp).weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onNewTab) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "New tab")
            }
            IconButton(onClick = onToggleSearch, enabled = hasTab) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = "Search")
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more), contentDescription = "More")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    MenuEntry("Restart session", hasTab) {
                        menuOpen = false
                        onRestart()
                    }
                    MenuEntry("Clear scrollback", hasTab) {
                        menuOpen = false
                        onClearScrollback()
                    }
                    MenuEntry("Close tab", hasTab) {
                        menuOpen = false
                        onCloseTab()
                    }
                    MenuEntry("Close all tabs", hasTab) {
                        menuOpen = false
                        onCloseAll()
                    }
                    HorizontalDivider()
                    MenuEntry("Settings", true) {
                        menuOpen = false
                        onSettings()
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuEntry(label: String, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, onClick = onClick, enabled = enabled)
}

@Composable
private fun TabStrip(
    sessions: SessionManager,
    tabs: List<TerminalTab>,
    selectedIndex: Int,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                TabItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { sessions.selectTab(index) },
                    onClose = { sessions.closeTab(index) },
                )
            }
            IconButton(onClick = { sessions.addTab() }, modifier = Modifier.size(36.dp)) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    contentDescription = "New tab",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: TerminalTab,
    selected: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
) {
    val background by
        animateColorAsState(
            targetValue =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            label = "tabBackground",
        )
    val foreground =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(10.dp)) {
        Row(
            Modifier.clickable(onClick = onClick)
                .padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tab.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
            if (tab.exit != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                )
            }
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier.size(26.dp).clip(CircleShape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Close ${tab.title}",
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.SessionBanner(tab: TerminalTab) {
    val error = tab.error
    val exit = tab.exit
    AnimatedVisibility(
        visible = error != null || exit != null,
        modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 6.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (error != null) "Could not start the shell" else "Session ended",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        error ?: exit?.description.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { tab.restart() }) { Text("Restart") }
            }
        }
    }
}

@Composable
private fun EmptyState(onNew: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "terminal",
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "No open sessions",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onNew) { Text("New session") }
    }
}

/**
 * App shortcuts that must be handled before the IME and the terminal, as docs/usage.md section 4
 * describes. A key consumed on press is consumed on release too.
 */
private fun handleShortcut(
    event: KeyEvent,
    tab: TerminalTab,
    state: TerminalState,
    sessions: SessionManager,
    tabIndex: Int,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    notify: (String) -> Unit,
): Boolean {
    val press = event.type == KeyEventType.KeyDown
    if (event.isCtrlPressed && event.isShiftPressed) {
        val handled =
            when (event.key) {
                Key.T -> {
                    if (press) sessions.addTab()
                    true
                }
                Key.W -> {
                    if (press) sessions.closeTab(tabIndex)
                    true
                }
                Key.C -> {
                    if (press) {
                        val copied = state.copySelection()
                        Logger.i(Logger.GATE, "copy requested, selection=$copied")
                        notify(if (copied) "Copied to the clipboard" else "Nothing selected")
                    }
                    true
                }
                Key.V -> {
                    if (press) {
                        Logger.i(Logger.GATE, "user requested a paste from the clipboard")
                        tab.session.pasteFromClipboard()
                    }
                    true
                }
                Key.F -> {
                    if (press) onOpenSearch()
                    true
                }
                Key.L -> {
                    if (press) tab.session.clearScrollback()
                    true
                }
                Key.S -> {
                    if (press) onOpenSettings()
                    true
                }
                else -> false
            }
        if (handled) return true
    }
    if (event.isCtrlPressed && !event.isShiftPressed && event.key == Key.Tab) {
        val count = sessions.tabs.size
        if (press && count > 1) sessions.selectTab((tabIndex + 1) % count)
        return true
    }
    if (event.isShiftPressed && !event.isCtrlPressed) {
        when (event.key) {
            Key.PageUp -> {
                if (press) state.scrollByPages(-1)
                return true
            }
            Key.PageDown -> {
                if (press) state.scrollByPages(1)
                return true
            }
        }
    }
    return false
}
