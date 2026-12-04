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

// The terminal app. The emulation, input, gates, session and rendering come from the vtfx modules;
// this module owns the Android shell: the PTY, the tabs, the service, the settings and the UI.

plugins {
    id("vtfx.android-application")
}

// A release key is used only when the CI job provides one. The file itself is decoded from a
// GitHub secret into the runner's temporary directory, never in the repository.
val releaseKeystore: String? = providers.environmentVariable("TERMINAL_KEYSTORE_PATH").orNull

android {
    namespace = "com.terminal"

    // The NDK that AGP 9.4 uses by default; CI installs exactly this version.
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.terminal"
        versionCode = 1
        versionName = "1.0.0"

        // The PTY helper is built for the ABIs of current phones and emulators. The libraries need
        // API 29, so that is the app's minimum too (docs/AUDIT.md section 6).
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                // The helper is plain C and uses no C++ runtime.
                arguments += "-DANDROID_STL=none"
                cFlags += "-Wall"
            }
        }
    }

    externalNativeBuild {
        cmake {
            // Installed in CI together with the NDK (see .github/workflows/build.yml).
            version = "3.22.1"
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    signingConfigs {
        releaseKeystore?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = providers.environmentVariable("TERMINAL_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("TERMINAL_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("TERMINAL_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
}

// The app checks its return values by reading them; the library-wide checker is for the
// shared modules, whose callers include build systems with their own annotations.
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xreturn-value-checker=disable")
    }
}

dependencies {
    implementation(project(":vtfx-compose"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)

    testImplementation(libs.junit4)
    testImplementation(kotlin("test"))
}
