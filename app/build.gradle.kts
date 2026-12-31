import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing is loaded from the personal keystore properties file kept outside the repo.
// Paths/secrets stay in that file; nothing sensitive is stored in this project.
val signingPropsFile = rootProject.file("../Resource/Key Store/signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}

// Tasks that actually sign/package a release APK (not lint/testReleaseUnitTest, which work fine
// without the personal keystore).
val SIGNING_TASK_RE = Regex("""^(assemble|bundle|package|install|sign).*Release""")

android {
    namespace = "com.magd.malarm"
    // Phase 2: compile against SDK 36 (installed locally); targetSdk stays 35 until the
    // Android 16 behaviour pass is verified on devices.
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.magd.malarm"
        minSdk = 23
        targetSdk = 35
        versionCode = 6
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        // Release signing requires the personal keystore properties file kept outside the repo.
        // Fail fast and loudly when it is missing or incomplete (audit A4): a debug-signed
        // "release" APK must never be produced silently.
        val required = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        if (signingPropsFile.exists()) {
            val missing = required.filter { signingProps.getProperty(it)?.trim().isNullOrEmpty() }
            if (missing.isNotEmpty() || signingProps.isEmpty()) {
                throw GradleException(
                    "Release signing is misconfigured: ../Resource/Key Store/signing.properties " +
                        "is missing or incomplete (absent keys: ${missing.joinToString(", ")}). " +
                        "A release build cannot be signed with the debug key."
                )
            }
            create("release") {
                val rawStore = signingProps.getProperty("storeFile").trim()
                val direct = File(rawStore)
                storeFile = when {
                    direct.isAbsolute -> direct
                    File(signingPropsFile.parentFile, rawStore).exists() -> File(signingPropsFile.parentFile, rawStore)
                    else -> rootProject.file(rawStore)
                }
                if (!storeFile!!.isFile) {
                    throw GradleException(
                        "Release signing storeFile does not exist or is not a file: $rawStore"
                    )
                }
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ""
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Only attach a real release signing config when the properties file exists; the
            // hard failure for missing signing lives in the task-graph guard below so that debug
            // builds and unit tests keep working without the personal keystore present.
            if (signingPropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Fail a Release packaging/signing task loudly when the personal keystore config is absent
    // (audit A4) instead of silently producing a debug-signed "release" APK.
    gradle.taskGraph.whenReady {
        val needsReleaseSigning = allTasks.any { task ->
            SIGNING_TASK_RE.matches(task.name)
        }
        if (needsReleaseSigning && !signingPropsFile.exists()) {
            throw GradleException(
                "Release signing config not found: expected ../Resource/Key Store/signing.properties. " +
                    "A release build cannot be signed with the debug key."
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.code.gson:gson:2.11.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")

    // Phase 2: instrumented smoke tests (device/emulator only, run via connectedAndroidTest).
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
