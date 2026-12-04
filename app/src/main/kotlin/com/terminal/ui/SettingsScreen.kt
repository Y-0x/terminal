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

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.terminal.R
import com.terminal.logging.Logger
import com.terminal.settings.TerminalScheme
import com.terminal.settings.TerminalSchemes
import com.terminal.settings.TerminalSettings
import com.terminal.settings.ThemeMode
import kotlin.math.roundToInt

/**
 * Appearance, font, and about. Changes apply immediately and are saved by [TerminalSettings]; the
 * font import is the only action that starts a picker, because only the app may read a user file
 * and hand it to vtfx for sanitizing.
 */
@Composable
internal fun SettingsScreen(
    settings: TerminalSettings,
    onBack: () -> Unit,
    onPickFont: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember(context) { packageVersion(context) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        SettingsTopBar(onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { AppearanceCard(settings) }
            item { FontCard(settings, onPickFont) }
            item { SessionsCard() }
            item { AboutCard(version) }
        }
    }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
            }
            Text(
                "Settings",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AppearanceCard(settings: TerminalSettings) {
    SettingsCard(title = "Appearance") {
        Text("Theme", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mode in ThemeMode.entries) {
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { settings.updateThemeMode(mode) },
                    label = { Text(mode.label()) },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Terminal colors", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        for (scheme in TerminalSchemes.all) {
            SchemeRow(
                scheme = scheme,
                selected = settings.scheme.id == scheme.id,
                onClick = { settings.setScheme(scheme) },
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Font size", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(12.dp))
            Text(
                "${settings.fontSize.roundToInt()} sp",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontFamily = FontFamily.Monospace,
            )
        }
        FontSizeSlider(settings)
    }
}

@Composable
private fun FontSizeSlider(settings: TerminalSettings) {
    var value by remember(settings.fontSize) { mutableFloatStateOf(settings.fontSize) }
    Slider(
        value = value,
        onValueChange = { value = it },
        onValueChangeFinished = { settings.updateFontSize(value) },
        valueRange = TerminalSettings.MIN_FONT_SIZE..TerminalSettings.MAX_FONT_SIZE,
        steps = 23,
    )
}

@Composable
private fun SchemeRow(scheme: TerminalScheme, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SchemeSwatch(scheme)
        Spacer(Modifier.width(12.dp))
        Text(
            scheme.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** A miniature terminal: the scheme's background with four of its ANSI colors. */
@Composable
private fun SchemeSwatch(scheme: TerminalScheme) {
    val colors = scheme.colors
    Box(
        Modifier.size(width = 46.dp, height = 30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.background)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (index in listOf(1, 2, 3, 4)) {
                Box(Modifier.size(4.dp).clip(CircleShape).background(colors.palette[index]))
            }
        }
    }
}

@Composable
private fun FontCard(settings: TerminalSettings, onPickFont: () -> Unit) {
    SettingsCard(title = "Font") {
        val fontText =
            when {
                !settings.fontsLoaded -> "Loading imported fonts…"
                settings.fonts.isEmpty() -> "System monospace"
                settings.fonts.size == 1 -> "1 imported family"
                else -> "${settings.fonts.size} imported families"
            }
        Text(fontText, style = MaterialTheme.typography.bodyLarge)
        Text(
            "Font files are sanitized by vtfx and checked again before the terminal draws them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        settings.fontMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPickFont) { Text("Import font…") }
            OutlinedButton(
                onClick = { settings.resetFonts() },
                enabled = settings.fonts.isNotEmpty(),
            ) {
                Text("Reset")
            }
        }
        if (settings.fontMessage != null) {
            TextButton(onClick = { settings.clearFontMessage() }) { Text("Dismiss message") }
        }
    }
}

@Composable
private fun SessionsCard() {
    SettingsCard(title = "Sessions") {
        Text(
            "Each tab runs /system/bin/sh in a PTY as the app's user. It has the app's permissions, " +
                "not root, and cannot see other apps' data.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Open tabs are kept alive by a foreground service, so a tab keeps running while you " +
                "are in another app. A shell does not survive the Android process being killed; " +
                "tabs reopen at a fresh prompt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutCard(version: String) {
    SettingsCard(title = "About") {
        Text(
            "terminal $version",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Terminal emulation, input, font sanitizing, and the security gates come from vtfx " +
                "(google/vtfx), Copyright 2026 Google LLC, Apache License 2.0.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "This app: Copyright 2026 The terminal Authors, Apache License 2.0. Not affiliated " +
                "with Google.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text(
            "Source: github.com/google/vtfx\nLicense: apache.org/licenses/LICENSE-2.0",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private fun ThemeMode.label(): String =
    when (this) {
        ThemeMode.System -> "System"
        ThemeMode.Light -> "Light"
        ThemeMode.Dark -> "Dark"
    }

private fun packageVersion(context: Context): String =
    try {
        val info = packageInfo(context.packageManager, context.packageName)
        info.versionName ?: "1.0.0"
    } catch (error: PackageManager.NameNotFoundException) {
        Logger.w(Logger.SETTINGS, "could not read the package version", error)
        "1.0.0"
    }

private fun packageInfo(manager: PackageManager, packageName: String): PackageInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION") manager.getPackageInfo(packageName, 0)
    }
