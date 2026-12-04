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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.vtfx.compose.TerminalSearchResult
import com.google.vtfx.compose.TerminalState
import com.terminal.R

/**
 * A compact search field. Each change searches; Enter and the down arrow go to the next match,
 * Shift+Enter and the up arrow to the previous one. Closing ends the search and restores the
 * terminal to following the output.
 */
@Composable
internal fun SearchRow(state: TerminalState, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Saved as the terminal state saves its search, so the field shows its text after recreation.
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        if (query.isNotEmpty()) state.search(query, ignoreCase = true)
    }
    val close = {
        state.clearSearch()
        onClose()
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                state.search(it, ignoreCase = true)
            },
            modifier = Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
            placeholder = { Text("Find in terminal") },
            trailingIcon = {
                val result = state.searchResult
                if (result != null) {
                    Text(
                        text = position(result),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { state.findNext() }),
        )
        IconButton(onClick = { state.findPrevious() }) {
            Icon(painterResource(R.drawable.ic_arrow_up), contentDescription = "Previous match")
        }
        IconButton(onClick = { state.findNext() }) {
            Icon(painterResource(R.drawable.ic_arrow_down), contentDescription = "Next match")
        }
        IconButton(onClick = close) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = "Close search")
        }
    }
}

/** The current match and the count, as "3/17" or "0/1000+" when capped. */
private fun position(result: TerminalSearchResult): String {
    val current = result.currentMatchIndex?.plus(1) ?: 0
    val count = if (result.isMatchCountCapped) "${result.matchCount}+" else "${result.matchCount}"
    return "$current/$count"
}
