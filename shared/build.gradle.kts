import org.gradle.testing.jacoco.tasks.JacocoReport
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.api.tasks.testing.Test

plugins {
    jacoco
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    androidTarget {
        compilations.all {
            compilerOptions.configure {
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            }
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            // multiplatform-settings (Phase 9B): KMP-friendly key-value store
            // backed by SharedPreferences on Android.
            // The `coroutines` artifact provides Flow-based observable settings
            // that mirror DataStore's reactive surface.
            api(libs.multiplatform.settings)
            api(libs.multiplatform.settings.coroutines)
            // Ktor HTTP client (Phase 2)
            api(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.logging)
            // SQLDelight (Phase 3)
            api(libs.sqldelight.coroutines)
            // Koin (Phase 4)
            api(libs.koin.core)
            // KMP crypto — MD5 for Last.fm api_sig (Phase 9E.1.0)
            implementation(libs.kotlincrypto.hash.md5)
        }
        androidUnitTest.dependencies {
            implementation(kotlin("test-junit"))
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            api(libs.sqldelight.android.driver)
            // EncryptedSharedPreferences for AndroidSecureTokenStore (Phase 9B Stage 3).
            // Backed by Android Keystore AES-256-GCM. security: C4.
            implementation(libs.androidx.security.crypto)
        }
    }
}

sqldelight {
    databases {
        create("ParachordDb") {
            packageName.set("com.parachord.shared.db")
        }
    }
}

android {
    namespace = "com.parachord.shared"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

jacoco {
    toolVersion = "0.8.12"
}

// KMP's Android unit-test tasks need explicit agent attachment: this project
// does not apply the Java plugin that performs Jacoco's default wiring.
tasks.withType<Test>().configureEach {
    if (extensions.findByType<JacocoTaskExtension>() == null) {
        project.extensions.getByType<JacocoPluginExtension>().applyTo(this)
    }
}

tasks.register<JacocoReport>("sharedCoverageReport") {
    dependsOn("testDebugUnitTest")
    executionData(fileTree(layout.buildDirectory) { include("jacoco/*.exec") })
    sourceDirectories.setFrom(files("src/commonMain/kotlin", "src/androidMain/kotlin"))
    classDirectories.setFrom(fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) {
        exclude("**/db/ParachordDb*", "**/db/ParachordDbImpl*", "**/db/*Queries*", "**/BuildConfig.*")
    })
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    doLast {
        check(executionData.files.any { it.exists() }) { "Test execution data is missing" }
        check(classDirectories.files.isNotEmpty()) { "Compiled shared classes are missing" }
    }
}

// JacocoReport skips itself when execution data is absent; expose a lifecycle
// task that makes a missing report an actionable failure instead of a success.
tasks.register("testCoverage") {
    dependsOn("sharedCoverageReport")
    doLast {
        check(layout.buildDirectory.file("reports/jacoco/sharedCoverageReport/sharedCoverageReport.xml").get().asFile.exists()) {
            "Shared coverage report is missing"
        }
    }
}
