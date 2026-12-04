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

import android.os.ParcelFileDescriptor
import com.terminal.logging.Logger
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * One running shell with a PTY master. Owns the reader, writer, and wait threads and the file
 * descriptor; [close] is safe to call from the main thread because the teardown threads do the
 * blocking work.
 *
 * Input from the terminal is queued rather than written on the caller's thread: vtfx requires
 * `HostConnection.write` not to block, and a full PTY buffer must not stall the UI or the parser.
 * Bytes that cannot be queued are dropped and counted, never silently written later out of order.
 */
internal class PtyProcess
private constructor(
    private val master: ParcelFileDescriptor,
    val pid: Int,
    private val onOutput: (ByteArray, Int) -> Unit,
    private val onExit: (ExitStatus) -> Unit,
) {
    private val closed = AtomicBoolean(false)
    private val queue = LinkedBlockingQueue<ByteArray>(WRITE_QUEUE_CAPACITY)
    private val bytesIn = AtomicLong()
    private val bytesOut = AtomicLong()
    private val dropped = AtomicLong()
    private var lastLoggedIn = 0L
    private var lastLoggedOut = 0L

    private val input = FileInputStream(master.fileDescriptor)
    private val output = FileOutputStream(master.fileDescriptor)

    private val reader = Thread({ readLoop() }, "terminal-pty-read").apply { isDaemon = true }
    private val writer = Thread({ writeLoop() }, "terminal-pty-write").apply { isDaemon = true }
    private val waiter = Thread({ waitLoop() }, "terminal-pty-wait").apply { isDaemon = true }

    val isClosed: Boolean
        get() = closed.get()

    init {
        Logger.i(Logger.PTY, "started pid=$pid")
        reader.start()
        writer.start()
        waiter.start()
    }

    /** Queues [bytes] for the shell without blocking. */
    fun write(bytes: ByteArray) {
        if (bytes.isEmpty() || closed.get()) return
        if (!queue.offer(bytes.copyOf())) {
            val lost = dropped.addAndGet(bytes.size.toLong())
            Logger.w(
                Logger.PTY,
                "input queue full for pid=$pid; dropped bytes, total dropped=$lost",
            )
        }
    }

    /** Tells the kernel the new window size; it delivers SIGWINCH. */
    fun resize(columns: Int, rows: Int, widthPixels: Int, heightPixels: Int) {
        if (closed.get()) return
        val result = NativePty.resize(master.fd, columns, rows, widthPixels, heightPixels)
        if (result == 0) {
            Logger.d(
                Logger.PTY,
                "resize pid=$pid to ${columns}x$rows, ${widthPixels}x$heightPixels px",
            )
        } else {
            Logger.w(Logger.PTY, "resize pid=$pid failed: errno=${-result}")
        }
    }

    /** Ends the shell and the threads. Returns immediately. */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        Logger.i(
            Logger.PTY,
            "closing pid=$pid, bytesIn=${bytesIn.get()}, bytesOut=${bytesOut.get()}, " +
                "dropped=${dropped.get()}",
        )
        try {
            master.close()
        } catch (error: IOException) {
            Logger.w(Logger.PTY, "closing the master fd of pid=$pid failed", error)
        }
        signal(SIGHUP)
        queue.clear()
        writer.interrupt()
        // A shell that ignores SIGHUP gets 500 ms, then SIGKILL. The waiter then observes the exit.
        Thread(
                {
                    val interrupted =
                        try {
                            Thread.sleep(GRACE_MILLIS)
                            false
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            true
                        }
                    if (!interrupted && waiter.isAlive) {
                        Logger.w(Logger.PTY, "pid=$pid still alive after $GRACE_MILLIS ms; SIGKILL")
                        signal(SIGKILL)
                    }
                },
                "terminal-pty-kill",
            )
            .apply { isDaemon = true }
            .start()
    }

    private fun signal(number: Int) {
        val result = NativePty.signal(pid, number)
        if (result != 0) {
            Logger.d(Logger.PTY, "signal $number to pid=$pid returned errno=${-result}")
        }
    }

    private fun readLoop() {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        try {
            while (!closed.get()) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val total = bytesIn.addAndGet(count.toLong())
                if (total - lastLoggedIn >= LOG_EVERY_BYTES) {
                    lastLoggedIn = total
                    Logger.d(Logger.PTY, "pid=$pid output total=$total bytes")
                }
                try {
                    onOutput(buffer, count)
                } catch (error: Throwable) {
                    Logger.e(Logger.PTY, "the session rejected output of pid=$pid", error)
                }
            }
        } catch (error: IOException) {
            if (!closed.get()) {
                Logger.w(Logger.PTY, "reading from pid=$pid ended with an IOException", error)
            }
        } finally {
            Logger.i(Logger.PTY, "output ended for pid=$pid, bytesIn=${bytesIn.get()}")
        }
    }

    private fun writeLoop() {
        try {
            while (true) {
                if (closed.get() && queue.isEmpty()) break
                val bytes = queue.poll(POLL_MILLIS, TimeUnit.MILLISECONDS) ?: continue
                output.write(bytes)
                output.flush()
                val total = bytesOut.addAndGet(bytes.size.toLong())
                if (total - lastLoggedOut >= LOG_EVERY_BYTES) {
                    lastLoggedOut = total
                    Logger.d(Logger.PTY, "pid=$pid input total=$total bytes")
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (error: IOException) {
            if (!closed.get()) {
                Logger.w(Logger.PTY, "writing to pid=$pid ended with an IOException", error)
            }
        } finally {
            Logger.i(Logger.PTY, "input ended for pid=$pid, bytesOut=${bytesOut.get()}")
        }
    }

    private fun waitLoop() {
        val raw = NativePty.waitForExit(pid)
        val status = ExitStatus.fromWaitStatus(raw)
        if (closed.get()) {
            Logger.i(Logger.PTY, "pid=$pid ended after the app closed it: ${status.description}")
        } else {
            Logger.i(
                Logger.PTY,
                "pid=$pid exited: ${status.description}, bytesIn=${bytesIn.get()}, " +
                    "bytesOut=${bytesOut.get()}, dropped=${dropped.get()}",
            )
        }
        try {
            onExit(status)
        } catch (error: Throwable) {
            Logger.e(Logger.PTY, "the exit handler of pid=$pid failed", error)
        }
    }

    companion object {
        private const val READ_BUFFER_SIZE = 64 * 1024
        private const val WRITE_QUEUE_CAPACITY = 256
        private const val LOG_EVERY_BYTES = 64L * 1024
        private const val POLL_MILLIS = 100L
        private const val GRACE_MILLIS = 500L
        private const val SIGHUP = 1
        private const val SIGKILL = 9

        /**
         * Starts [executable] in a new PTY. [onOutput] is called on the reader thread with a buffer
         * that is valid only during the call; [onExit] is called once on the wait thread.
         */
        fun open(
            executable: String,
            argv: List<String>,
            environment: Map<String, String>,
            directory: String,
            columns: Int,
            rows: Int,
            widthPixels: Int,
            heightPixels: Int,
            onOutput: (ByteArray, Int) -> Unit,
            onExit: (ExitStatus) -> Unit,
        ): PtyProcess {
            require(columns > 0 && rows > 0) { "invalid PTY size: ${columns}x$rows" }
            if (!NativePty.isAvailable) {
                throw IOException("the native PTY library is not available in this build")
            }
            val result =
                try {
                    NativePty.create(
                        executable,
                        argv.toTypedArray(),
                        PtyEnvironment.toArray(environment),
                        directory,
                        columns,
                        rows,
                        widthPixels,
                        heightPixels,
                    )
                } catch (error: Throwable) {
                    throw IOException("the native PTY helper failed", error)
                }
            if (result == null || result.size != 2 || result[0] < 0 || result[1] <= 0) {
                throw IOException("no PTY could be opened for $executable")
            }
            val master =
                try {
                    ParcelFileDescriptor.adoptFd(result[0])
                } catch (error: Throwable) {
                    try {
                        ParcelFileDescriptor.adoptFd(result[0]).close()
                    } catch (closeError: Throwable) {
                        Logger.w(Logger.PTY, "closing an unused PTY fd failed", closeError)
                    }
                    throw IOException("the PTY master could not be adopted", error)
                }
            Logger.i(
                Logger.PTY,
                "opened $executable pid=${result[1]} ${columns}x$rows from $directory",
            )
            return PtyProcess(master, result[1], onOutput, onExit)
        }
    }
}
