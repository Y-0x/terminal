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

package com.terminal.pty

/**
 * What a child did, decoded from the raw `waitpid` status: [exitCode] for a normal exit, or
 * [signal] for a process killed by a signal. Both are null if `waitpid` itself failed.
 */
internal data class ExitStatus(val exitCode: Int?, val signal: Int?) {
    val isSuccess: Boolean
        get() = exitCode == 0

    val description: String
        get() =
            when {
                exitCode != null -> "exit code $exitCode"
                signal != null -> "killed by signal $signal"
                else -> "unknown status"
            }

    companion object {
        /** Decodes the status of `waitpid`: low 7 bits are the signal, bits 8..15 the exit code. */
        fun fromWaitStatus(status: Int): ExitStatus {
            if (status < 0) return ExitStatus(null, null)
            val signal = status and 0x7f
            return if (signal == 0) {
                ExitStatus((status shr 8) and 0xff, null)
            } else {
                ExitStatus(null, signal)
            }
        }
    }
}
