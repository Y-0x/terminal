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

package com.terminal.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.terminal.MainActivity
import com.terminal.R
import com.terminal.logging.Logger

/**
 * A foreground service with one job: keeping the process, and therefore the PTYs of open tabs,
 * alive while the activity is not visible. It has no state of its own; the tabs live in
 * `SessionManager`.
 *
 * Android 14 and later require a foreground service type. A terminal session is not one of the
 * enumerated types, so it declares `specialUse` with a subtype that says what it is.
 */
class TerminalService : Service() {
    override fun onCreate() {
        super.onCreate()
        createChannel()
        Logger.i(Logger.SERVICE, "service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Logger.i(Logger.SERVICE, "stop requested")
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent == null) {
            // A restart without state cannot know about tabs; the shells are gone with the old
            // process, so showing an ongoing notification would be wrong.
            Logger.w(Logger.SERVICE, "restarted without state; stopping")
            stopSelf()
            return START_NOT_STICKY
        }
        val count = intent.getIntExtra(EXTRA_COUNT, 1).coerceAtLeast(1)
        val notification = buildNotification(count)
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        Logger.i(Logger.SERVICE, "foreground with $count session(s)")
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Logger.i(Logger.SERVICE, "service destroyed")
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun buildNotification(count: Int): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                REQUEST_OPEN,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .setAction(ACTION_OPEN),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val newTab =
            PendingIntent.getActivity(
                this,
                REQUEST_NEW_TAB,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(MainActivity.EXTRA_NEW_TAB, true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val sessions = if (count == 1) "1 active session" else "$count active sessions"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_terminal_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(sessions)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_add, getString(R.string.action_new_tab), newTab)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel =
            NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                )
                .apply {
                    description = getString(R.string.notification_channel_description)
                    setShowBadge(false)
                }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "terminal-sessions"
        private const val NOTIFICATION_ID = 1001
        private const val REQUEST_OPEN = 10
        private const val REQUEST_NEW_TAB = 11
        private const val ACTION_START = "com.terminal.action.START"
        private const val ACTION_STOP = "com.terminal.action.STOP"
        private const val ACTION_OPEN = "com.terminal.action.OPEN"
        private const val EXTRA_COUNT = "com.terminal.extra.COUNT"

        /** Starts or updates the foreground notification for [count] sessions. */
        fun start(context: Context, count: Int) {
            val intent =
                Intent(context, TerminalService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_COUNT, count)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: RuntimeException) {
                // The process may be in the background without the exemption to start a service;
                // the shells still run while the activity is alive.
                Logger.e(Logger.SERVICE, "could not start the foreground service", error)
            }
        }

        /** Stops the service when the last tab closes. */
        fun stop(context: Context) {
            Logger.d(Logger.SERVICE, "stopping the foreground service")
            context.stopService(Intent(context, TerminalService::class.java))
        }
    }
}
