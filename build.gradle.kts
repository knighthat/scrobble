/*
 * Copyright (C) 2026 KnightHat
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

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // What JitPack builds, every target this machine can build is published
    `maven-publish`
}

group = "me.knighthat"
// A release is a git tag, and JitPack gives its name here. Anything else is not a release.
version = System.getenv("VERSION") ?: "1.0.0-SNAPSHOT"

// The tests on the real services run with the others, and skip what has no account in the
// environment. This runs only them.
tasks.register<Test>("liveTest") {
    group = "verification"
    description = "Runs the tests on the real services, with accounts from the environment"
    val jvmTest = tasks.named<Test>("jvmTest")
    testClassesDirs = files(jvmTest.map { it.testClassesDirs })
    classpath = files(jvmTest.map { it.classpath })
    useJUnit()
    filter.includeTestsMatching("*LiveTest")
    // Every run asks the services again
    outputs.upToDateWhen { false }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}

// The license goes with everything that is published, in the jars and in the POMs
tasks.withType<Jar>().configureEach {
    from(layout.projectDirectory.file("LICENSE")) { into("META-INF") }
}
publishing.publications.withType<MavenPublication>().configureEach {
    pom {
        name = "scrobble"
        description = "Scrobbles to ListenBrainz and Last.fm from Kotlin Multiplatform"
        url = "https://github.com/knighthat/scrobble"
        licenses {
            license {
                name = "The Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "knighthat"
                name = "KnightHat"
                url = "https://github.com/knighthat"
            }
        }
        scm {
            url = "https://github.com/knighthat/scrobble"
            connection = "scm:git:https://github.com/knighthat/scrobble.git"
        }
    }
}

kotlin {
    android {
        namespace = "me.knighthat.scrobble"
        // Kept in the apps that use the library, when they shrink
        optimization {
            consumerKeepRules.publish = true
            consumerKeepRules.file("consumer-rules.pro")
        }
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions.jvmTarget = JvmTarget.JVM_17

        withHostTest {}
    }
    // Desktop, and anything else on a JVM
    jvm {
        compilerOptions.jvmTarget = JvmTarget.JVM_17
    }
    // Apple. JitPack builds on Linux, where Apple targets publish metadata pointing at jars that are
    // never built, so consumers get 404s. Only JitPack leaves them out. Anyone building this as a
    // submodule, on a Mac or not, still gets them.
    if (System.getenv("JITPACK") != "true") {
        iosArm64()
        iosSimulatorArm64()
        iosX64()
        macosArm64()
        tvosArm64()
        tvosSimulatorArm64()
        watchosArm64()
        watchosDeviceArm64()
        watchosSimulatorArm64()
    }
    // Linux and Windows without a JVM
    linuxX64()
    linuxArm64()
    mingwX64()
    js {
        browser()
        nodejs()
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        nodejs()
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            // The native targets without a storage of their system, they keep files
            group("fileNative") {
                withLinux()
                withMingw()
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            // A client can be handed over
            api(libs.ktor.client.core)
            api(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        // What a client made by the library sends with
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.startup)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.cio)
        }
        appleMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        linuxMain.dependencies {
            implementation(libs.ktor.client.curl)
        }
        mingwMain.dependencies {
            implementation(libs.ktor.client.winhttp)
        }
        named("fileNativeMain") {
            dependencies {
                implementation(libs.kotlinx.io.core)
            }
        }
        named("fileNativeTest") {
            dependencies {
                implementation(libs.kotlinx.io.core)
            }
        }
        webMain.dependencies {
            implementation(libs.ktor.client.js)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
