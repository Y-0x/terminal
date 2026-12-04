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

// The only code in the app that starts a process. The PTY is made in the parent with
// posix_openpt/grantpt/unlockpt, and a child is forked, put in a session of its own, given the
// slave as its controlling terminal and standard streams, and replaced with the shell with execve.
// Only async-signal-safe functions run between fork and exec; everything touchy, such as JNI
// string conversion, happens before the fork. The parent reads the child's exec error through a
// close-on-exec pipe, so a failed exec is reported instead of looking like a shell that exited.
//
// Why not forkpty(): the exact same sequence is implemented here, with an explicit error pipe and
// without tying the build to libutil. See docs/PTY.md.

#include <jni.h>

#include <android/log.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

#define LOG_TAG "TerminalPty"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#define CHILD_PATH_MAX 256
#define CLOSE_FDS_LIMIT 1024

static int apply_winsize(int fd, int columns, int rows, int width_pixels, int height_pixels) {
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_col = (unsigned short)columns;
    ws.ws_row = (unsigned short)rows;
    ws.ws_xpixel = (unsigned short)width_pixels;
    ws.ws_ypixel = (unsigned short)height_pixels;
    return ioctl(fd, TIOCSWINSZ, &ws);
}

/*
 * Converts a Java string array to a NULL-terminated array of char*. The caller releases the
 * elements with release_strings. Returns NULL on failure.
 */
static char **to_string_array(JNIEnv *env, jobjectArray array, jsize *out_count) {
    if (array == NULL) {
        *out_count = 0;
        return NULL;
    }
    jsize count = (*env)->GetArrayLength(env, array);
    char **result = (char **)calloc((size_t)count + 1, sizeof(char *));
    if (result == NULL) {
        LOGE("calloc failed for a string array of %d entries", (int)count);
        return NULL;
    }
    for (jsize i = 0; i < count; i++) {
        jstring item = (jstring)(*env)->GetObjectArrayElement(env, array, i);
        if (item == NULL) {
            result[i] = NULL;
            continue;
        }
        const char *chars = (*env)->GetStringUTFChars(env, item, NULL);
        if (chars == NULL) {
            LOGE("GetStringUTFChars failed at index %d", (int)i);
            (*env)->DeleteLocalRef(env, item);
            for (jsize j = 0; j < i; j++) {
                free(result[j]);
            }
            free(result);
            return NULL;
        }
        result[i] = strdup(chars);
        (*env)->ReleaseStringUTFChars(env, item, chars);
        (*env)->DeleteLocalRef(env, item);
        if (result[i] == NULL) {
            LOGE("strdup failed at index %d", (int)i);
            for (jsize j = 0; j < i; j++) {
                free(result[j]);
            }
            free(result);
            return NULL;
        }
    }
    result[count] = NULL;
    *out_count = count;
    return result;
}

static void release_string_array(char **array, jsize count) {
    if (array == NULL) {
        return;
    }
    for (jsize i = 0; i < count; i++) {
        free(array[i]);
    }
    free(array);
}

/*
 * Reports a failure from the child to the parent. write is async-signal-safe, which is all that a
 * forked child of a multi-threaded JVM may use.
 */
static void child_fail(int error_pipe, int error) {
    ssize_t unused = write(error_pipe, &error, sizeof(error));
    (void)unused;
    _exit(127);
}

/*
 * Java_com_terminal_pty_NativePty_create
 *
 * Returns int[]{masterFd, pid}, or NULL if no PTY or child could be made. The child has its own
 * session and controlling terminal, the shell's standard streams, the given environment and
 * working directory, and the given window size.
 */
JNIEXPORT jintArray JNICALL
Java_com_terminal_pty_NativePty_create(JNIEnv *env, jobject thiz, jstring executable,
                                       jobjectArray argv, jobjectArray environment, jstring directory,
                                       jint columns, jint rows, jint width_pixels,
                                       jint height_pixels) {
    (void)thiz;
    if (executable == NULL || directory == NULL) {
        LOGE("create: null executable or directory");
        return NULL;
    }
    if (columns <= 0 || rows <= 0) {
        LOGE("create: invalid size %dx%d", (int)columns, (int)rows);
        return NULL;
    }

    jsize argv_count = 0;
    jsize env_count = 0;
    char **argv_strings = to_string_array(env, argv, &argv_count);
    char **env_strings = to_string_array(env, environment, &env_count);
    if (argv_strings == NULL || env_strings == NULL) {
        release_string_array(argv_strings, argv_count);
        release_string_array(env_strings, env_count);
        LOGE("create: could not copy argv or environment");
        return NULL;
    }

    const char *executable_chars = (*env)->GetStringUTFChars(env, executable, NULL);
    const char *directory_chars = (*env)->GetStringUTFChars(env, directory, NULL);
    if (executable_chars == NULL || directory_chars == NULL) {
        LOGE("create: could not read the executable path or directory");
        if (executable_chars != NULL) {
            (*env)->ReleaseStringUTFChars(env, executable, executable_chars);
        }
        if (directory_chars != NULL) {
            (*env)->ReleaseStringUTFChars(env, directory, directory_chars);
        }
        release_string_array(argv_strings, argv_count);
        release_string_array(env_strings, env_count);
        return NULL;
    }

    int master = posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (master < 0) {
        LOGE("posix_openpt failed: %s", strerror(errno));
        goto fail_strings;
    }
    if (grantpt(master) != 0) {
        LOGE("grantpt failed: %s", strerror(errno));
        close(master);
        goto fail_strings;
    }
    if (unlockpt(master) != 0) {
        LOGE("unlockpt failed: %s", strerror(errno));
        close(master);
        goto fail_strings;
    }
    char slave_path[CHILD_PATH_MAX];
    if (ptsname_r(master, slave_path, sizeof(slave_path)) != 0) {
        LOGE("ptsname_r failed: %s", strerror(errno));
        close(master);
        goto fail_strings;
    }
    if (apply_winsize(master, columns, rows, width_pixels, height_pixels) != 0) {
        LOGW("TIOCSWINSZ on the master failed: %s", strerror(errno));
    }

    int error_pipe[2];
    if (pipe(error_pipe) != 0) {
        LOGE("pipe failed: %s", strerror(errno));
        close(master);
        goto fail_strings;
    }
    // pipe2 is not declared for Android unless _GNU_SOURCE is set, so set the flag explicitly.
    if (fcntl(error_pipe[0], F_SETFD, FD_CLOEXEC) != 0 ||
        fcntl(error_pipe[1], F_SETFD, FD_CLOEXEC) != 0) {
        LOGE("FD_CLOEXEC on the error pipe failed: %s", strerror(errno));
        close(error_pipe[0]);
        close(error_pipe[1]);
        close(master);
        goto fail_strings;
    }

    pid_t pid = fork();
    if (pid < 0) {
        LOGE("fork failed: %s", strerror(errno));
        close(master);
        close(error_pipe[0]);
        close(error_pipe[1]);
        goto fail_strings;
    }

    if (pid == 0) {
        // The child. Nothing here may call into the JVM or allocate memory.
        close(master);
        close(error_pipe[0]);

        if (setsid() < 0) {
            child_fail(error_pipe[1], errno);
        }
        int slave = open(slave_path, O_RDWR);
        if (slave < 0) {
            child_fail(error_pipe[1], errno);
        }
        // The first terminal opened after setsid becomes the controlling terminal.
        if (ioctl(slave, TIOCSCTTY, 0) != 0) {
            child_fail(error_pipe[1], errno);
        }
        if (dup2(slave, STDIN_FILENO) < 0 || dup2(slave, STDOUT_FILENO) < 0 ||
            dup2(slave, STDERR_FILENO) < 0) {
            child_fail(error_pipe[1], errno);
        }
        if (slave > STDERR_FILENO) {
            close(slave);
        }
        if (apply_winsize(STDIN_FILENO, columns, rows, width_pixels, height_pixels) != 0) {
            // The parent set the same size on the master; a failure here is not fatal.
        }

        // The JVM ignores SIGPIPE and may block signals; the shell needs the defaults.
        struct sigaction default_action;
        memset(&default_action, 0, sizeof(default_action));
        default_action.sa_handler = SIG_DFL;
        sigemptyset(&default_action.sa_mask);
        sigaction(SIGPIPE, &default_action, NULL);
        sigset_t empty;
        sigemptyset(&empty);
        sigprocmask(SIG_SETMASK, &empty, NULL);

        if (directory_chars[0] != '\0') {
            if (chdir(directory_chars) != 0) {
                // The app's directory is usually there; a failure leaves the child in /.
            }
        }

        // Do not leak the app's descriptors into the shell. The error pipe is the only one kept
        // until exec, and it is close-on-exec.
        for (int fd = 3; fd < CLOSE_FDS_LIMIT; fd++) {
            if (fd != error_pipe[1]) {
                close(fd);
            }
        }

        if (execve(executable_chars, argv_strings, env_strings) != 0) {
            child_fail(error_pipe[1], errno);
        }
        _exit(127);
    }

    // The parent.
    close(error_pipe[1]);
    int child_error = 0;
    ssize_t read_count;
    do {
        read_count = read(error_pipe[0], &child_error, sizeof(child_error));
    } while (read_count < 0 && errno == EINTR);
    close(error_pipe[0]);

    if (read_count > 0) {
        LOGE("the child failed before exec: %s", strerror(child_error));
        close(master);
        int status = 0;
        while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {
        }
        goto fail_strings;
    }

    (*env)->ReleaseStringUTFChars(env, executable, executable_chars);
    (*env)->ReleaseStringUTFChars(env, directory, directory_chars);
    release_string_array(argv_strings, argv_count);
    release_string_array(env_strings, env_count);

    jintArray result = (*env)->NewIntArray(env, 2);
    if (result == NULL) {
        LOGE("NewIntArray failed");
        close(master);
        int status = 0;
        while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {
        }
        return NULL;
    }
    jint values[2] = {(jint)master, (jint)pid};
    (*env)->SetIntArrayRegion(env, result, 0, 2, values);
    LOGI("opened pty master=%d pid=%d size=%dx%d", master, (int)pid, (int)columns, (int)rows);
    return result;

fail_strings:
    (*env)->ReleaseStringUTFChars(env, executable, executable_chars);
    (*env)->ReleaseStringUTFChars(env, directory, directory_chars);
    release_string_array(argv_strings, argv_count);
    release_string_array(env_strings, env_count);
    return NULL;
}

/*
 * Java_com_terminal_pty_NativePty_resize
 *
 * Sets the window size. The kernel sends SIGWINCH to the foreground process group.
 */
JNIEXPORT jint JNICALL
Java_com_terminal_pty_NativePty_resize(JNIEnv *env, jobject thiz, jint fd, jint columns, jint rows,
                                       jint width_pixels, jint height_pixels) {
    (void)env;
    (void)thiz;
    if (fd < 0 || columns <= 0 || rows <= 0) {
        return -EINVAL;
    }
    if (apply_winsize(fd, columns, rows, width_pixels, height_pixels) != 0) {
        int error = errno;
        LOGW("TIOCSWINSZ failed for fd %d: %s", (int)fd, strerror(error));
        return -error;
    }
    return 0;
}

/*
 * Java_com_terminal_pty_NativePty_signal
 *
 * Sends a signal to the process group of the child, or to the child itself if the group is gone.
 * Returns 0 on success, or the negative errno.
 */
JNIEXPORT jint JNICALL
Java_com_terminal_pty_NativePty_signal(JNIEnv *env, jobject thiz, jint pid, jint signal_number) {
    (void)env;
    (void)thiz;
    if (pid <= 0) {
        return -EINVAL;
    }
    if (kill(-pid, signal_number) == 0) {
        return 0;
    }
    int group_error = errno;
    if (kill(pid, signal_number) == 0) {
        return 0;
    }
    int error = errno;
    LOGW("kill(%d, %d) failed: group error %d (%s), process error %d (%s)", (int)pid,
         (int)signal_number, group_error, strerror(group_error), error, strerror(error));
    return -error;
}

/*
 * Java_com_terminal_pty_NativePty_waitForExit
 *
 * Blocks until the child exits, and returns the raw waitpid status, or -1 on failure.
 */
JNIEXPORT jint JNICALL
Java_com_terminal_pty_NativePty_waitForExit(JNIEnv *env, jobject thiz, jint pid) {
    (void)env;
    (void)thiz;
    if (pid <= 0) {
        return -1;
    }
    int status = 0;
    pid_t result;
    do {
        result = waitpid((pid_t)pid, &status, 0);
    } while (result < 0 && errno == EINTR);
    if (result < 0) {
        LOGE("waitpid(%d) failed: %s", (int)pid, strerror(errno));
        return -1;
    }
    return (jint)status;
}
