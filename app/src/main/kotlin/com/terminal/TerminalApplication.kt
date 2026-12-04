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

import android.app.Application
import com.terminal.logging.Logger
import com.terminal.session.SessionManager
import com.terminal.settings.TerminalSettings

/**
 * Holds the state that must outlive the activity: the shells and the appearance settings. On a
 * configuration change this object stays, so tabs and scrollback survive rotation; on process death
 * it is recreated and the activity asks `SessionManager.restore` for fresh tabs.
 */
class TerminalApplication : Application() {
    internal lateinit var settings: TerminalSettings
        private set

    internal lateinit var sessions: SessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        Logger.i(Logger.APP, "terminal starting: sdk=${android.os.Build.VERSION.SDK_INT}")
        settings = TerminalSettings(this)
        sessions = SessionManager(this)
    }
}
