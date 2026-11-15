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

    defaultConfig {
        applicationId = "com.ticketreminder"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Release signing config is added in Task 11; for now the unsigned
            // release falls back to debug signing so it stays installable.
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
        compose = true
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged manifest (incl. ui-test-manifest's
            // ComponentActivity) so createComposeRule() can resolve its activity.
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