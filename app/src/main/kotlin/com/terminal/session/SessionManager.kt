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

package com.terminal.session

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import com.terminal.logging.Logger
import com.terminal.service.TerminalService

/**
 * The app's tabs, which live in the `Application` and therefore survive configuration changes. All
 * functions are called on the main thread. The foreground service runs while at least one tab is
 * open, so that the shells and their output keep running when the activity is not visible.
 */
internal class SessionManager(private val appContext: Context) {
    private val tabsState = mutableStateListOf<TerminalTab>()
    private var nextId = 1L

    /** The open tabs, in tab order. Compose observes this list. */
    val tabs: List<TerminalTab>
        get() = tabsState

    var selectedIndex: Int by mutableIntStateOf(0)
        private set

    /** Adds a tab with a new shell, selects it, and keeps the service running. */
    fun addTab(select: Boolean = true): TerminalTab {
        val tab = TerminalTab(id = nextId++, index = tabsState.size + 1, context = appContext)
        tabsState += tab
        if (select) selectedIndex = tabsState.lastIndex
        Logger.i(Logger.SESSION, "added tab ${tab.id}; ${tabsState.size} open")
        updateService()
        return tab
    }

    fun selectTab(index: Int) {
        if (index !in tabsState.indices || index == selectedIndex) return
        selectedIndex = index
        Logger.d(Logger.SESSION, "selected tab ${tabsState[index].id} at $index")
    }

    /** Closes the tab at [index], stopping its shell. The last tab leaves an empty screen. */
    fun closeTab(index: Int) {
        if (index !in tabsState.indices) return
        val removed = tabsState.removeAt(index)
        removed.close()
        selectedIndex =
            when {
                tabsState.isEmpty() -> 0
                selectedIndex > index -> selectedIndex - 1
                selectedIndex == index -> index.coerceAtMost(tabsState.lastIndex)
                else -> selectedIndex
            }
        Logger.i(Logger.SESSION, "closed tab ${removed.id}; ${tabsState.size} open")
        updateService()
    }

    fun closeAll() {
        Logger.i(Logger.SESSION, "closing all ${tabsState.size} tabs")
        for (tab in tabsState) tab.close()
        tabsState.clear()
        selectedIndex = 0
        updateService()
    }

    /**
     * Recreates [count] tabs after the process was killed. Rotation does not come here, because the
     * Application and its list are still alive. Terminal contents cannot be restored: the shell and
     * its scrollback died with the process; the tabs reopen at a prompt.
     */
    fun restore(count: Int, selected: Int) {
        if (tabsState.isNotEmpty()) {
            Logger.d(Logger.SESSION, "not restoring tabs: ${tabsState.size} already open")
            return
        }
        val wanted = count.coerceIn(1, MAX_RESTORED_TABS)
        Logger.i(Logger.SESSION, "restoring $wanted tabs after process death")
        repeat(wanted) { addTab(select = false) }
        selectedIndex = selected.coerceIn(0, tabsState.lastIndex)
    }

    /** Makes sure there is at least one tab, for the first launch after a restore. */
    fun ensureTab() {
        if (tabsState.isEmpty()) addTab()
    }

    private fun updateService() {
        if (tabsState.isEmpty()) {
            TerminalService.stop(appContext)
        } else {
            TerminalService.start(appContext, tabsState.size)
        }
    }

    private companion object {
        /** A guard against a corrupted saved instance state asking for many shells at once. */
        const val MAX_RESTORED_TABS = 8
    }
}
