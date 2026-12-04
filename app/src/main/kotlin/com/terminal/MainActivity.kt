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

package com.terminal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.terminal.logging.Logger
import com.terminal.ui.TerminalApp

/**
 * The single activity. It owns nothing that must survive rotation: the sessions and settings live
 * in `TerminalApplication`. It handles the intents from the foreground notification and the two
 * pickers the UI needs (a font file and the notification permission).
 */
class MainActivity : ComponentActivity() {
    private val app: TerminalApplication
        get() = application as TerminalApplication

    private val pickFont =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                Logger.i(Logger.SETTINGS, "font picker cancelled")
            } else {
                Logger.i(Logger.SETTINGS, "font file chosen")
                app.settings.importFont(uri)
            }
        }

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            Logger.i(Logger.SERVICE, "notification permission granted=$granted")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Logger.i(Logger.UI, "activity created, restoring=$savedInstanceState")

        if (savedInstanceState == null) {
            app.sessions.ensureTab()
        } else {
            app.sessions.restore(
                count = savedInstanceState.getInt(KEY_TAB_COUNT, 1),
                selected = savedInstanceState.getInt(KEY_SELECTED_TAB, 0),
            )
        }
        consumeNewTabIntent(intent)
        requestNotificationPermissionIfNeeded()

        setContent {
            TerminalApp(
                sessions = app.sessions,
                settings = app.settings,
                onPickFont = { pickFont.launch(arrayOf("*/*")) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNewTabIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB_COUNT, app.sessions.tabs.size)
        outState.putInt(KEY_SELECTED_TAB, app.sessions.selectedIndex)
        super.onSaveInstanceState(outState)
    }

    private fun consumeNewTabIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_NEW_TAB, false) == true) {
            Logger.i(Logger.UI, "new tab requested from the notification")
            app.sessions.addTab()
            intent.removeExtra(EXTRA_NEW_TAB)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!granted) requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        /** Set on the activity intent when the notification asks for a new tab. */
        const val EXTRA_NEW_TAB = "com.terminal.extra.NEW_TAB"

        private const val KEY_TAB_COUNT = "tab-count"
        private const val KEY_SELECTED_TAB = "selected-tab"
    }
}
