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

package com.terminal.logging

import android.util.Log

/**
 * The app's only use of `android.util.Log`, so that every message has a module tag and the call
 * sites stay uniform. Tags are per module. Never log terminal output, typed text, clipboard text,
 * or environment values: they may be secrets.
 */
internal object Logger {
    const val APP = "terminal/App"
    const val PTY = "terminal/Pty"
    const val SESSION = "terminal/Session"
    const val GATE = "terminal/Gate"
    const val UI = "terminal/Ui"
    const val SETTINGS = "terminal/Settings"
    const val FONTS = "terminal/Fonts"
    const val SERVICE = "terminal/Service"

    fun d(tag: String, message: String) {
        Log.d(tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i(tag, message)
    }

    fun w(tag: String, message: String, error: Throwable? = null) {
        if (error == null) Log.w(tag, message) else Log.w(tag, message, error)
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        if (error == null) Log.e(tag, message) else Log.e(tag, message, error)
    }
}
