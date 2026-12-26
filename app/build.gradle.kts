import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.ticketreminder"
    compileSdk = 36

    // Release signing credentials live in keystore.properties at the repo root
    // (gitignored; generated via tools/make-keystore.ps1). When the file is
    // absent â€” CI, fresh clones â€” the release build falls back to the debug
    // signing config so it still produces an installable APK.
    val keystoreProperties = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val keystorePresent = keystoreProperties.getProperty("storeFile") != null

    val localProps = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val railRadarApiKey = (
        localProps.getProperty("RAILRADAR_API_KEY")
            ?: providers.gradleProperty("RAILRADAR_API_KEY").orNull
            ?: System.getenv("RAILRADAR_API_KEY")
            ?: ""
        ).trim()

    defaultConfig {
        applicationId = "com.ticketreminder"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.2.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GITHUB_REPO", "\"harig26ram/ticket-reminder\"")
        // Only APKs built with -PtestUpdates=true opt in to previews by default.
        buildConfigField("boolean", "TEST_UPDATES", providers.gradleProperty("testUpdates").orNull.toBoolean().toString())
        buildConfigField("String", "RAILRADAR_API_KEY", "\"${railRadarApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        create("release") {
            if (keystorePresent) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // A distributed APK cannot protect a developer's local API key.
            buildConfigField("String", "RAILRADAR_API_KEY", "\"\"")
            // Signed with keystore.properties when present, else debug signing
            // so the build stays reproducible on machines without the keystore.
            signingConfig = if (keystorePresent) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        aidl = true
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged manifest + resources so
            // createComposeRule() can resolve its activity (debug only —
            // see the testReleaseUnitTest filter below).
            isIncludeAndroidResources = true
        }
    }

    lint {
        // local.properties (gitignored, machine-local) holds sdk.dir as a
        // Windows drive path. AGP 8.13's PropertyEscape check false-positives
        // on every Windows path value, including both documented escape forms.
        disable += "PropertyEscape"
    }
}

kotlin {
    jvmToolchain(21)
}

room {
    // Committed schemas/ dir: migration tests (later tasks) read these.
    schemaDirectory("$projectDir/schemas")
}

// Compose UI tests (createComposeRule) launch androidx.activity.ComponentActivity.
// Robolectric builds each variant's activity registry from that variant's
// apk-for-local-test.ap_, which AGP packages from the MAIN merged manifest —
// ComponentActivity is declared there only in debug (via
// debugImplementation ui-test-manifest). In release the launch fails with
// "Unable to resolve activity for Intent ... ComponentActivity", so these
// classes run against the debug variant only. Pure-logic tests still run in
// both variants.
tasks.withType<Test>().configureEach {
    if (name == "testReleaseUnitTest") {
        filter {
            excludeTestsMatching("com.ticketreminder.ui.OnboardingScreenTest")
            excludeTestsMatching("com.ticketreminder.ui.GlassAppearanceTest")
            excludeTestsMatching("com.ticketreminder.ui.JourneyReminderTest")
            excludeTestsMatching("com.ticketreminder.ui.reminders.ReminderCalendarTest")
            excludeTestsMatching("com.ticketreminder.ui.BookingFlowTest")
            excludeTestsMatching("com.ticketreminder.ui.RoutesScreenBannerTest")
            excludeTestsMatching("com.ticketreminder.ui.SettingsScreenTest")
            excludeTestsMatching("com.ticketreminder.ui.detail.TripDetailScreenTest")
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Room data layer (Task 3).
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    // WorkManager for scheduling fallback (Task 5).
    implementation(libs.androidx.work.runtime.ktx)

    // OkHttp for network (Task 10).
    implementation(libs.okhttp)

    // Preferences for SharedPreferences (Task 9+).
    implementation("androidx.preference:preference-ktx:1.2.1")

    // Glance for app widgets (Task 8).
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // MapLibre GL for live tracking maps (OpenFreeMap tiles).
    implementation(libs.maplibre.android)

    // Google Play Services Location for GPS tracking.
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Bundle Latin OCR so a ticket never needs to be sent to a recognition service.
    implementation(libs.mlkit.text)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
    // WorkManager testing support
    testImplementation("androidx.work:work-testing:2.12.0")
    // MockWebServer for network tests (Task 10).
    testImplementation(libs.mockwebserver)

    // Compose UI test
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.8.2")
    androidTestImplementation("androidx.compose.ui:ui-test-manifest:1.8.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Robolectric-hosted Compose UI tests (unit test source set).
    // Compose test artifacts must match the Compose BOM version, so they are
    // pulled through the BOM platform rather than pinned.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
