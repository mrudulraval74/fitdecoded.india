import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Secrets live in the gitignored local.properties, never in source control.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
// Release signing is optional: provide keystore.properties (gitignored) to sign release builds.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.fitdecoded.india"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fitdecoded.india"
        minSdk = 26
        targetSdk = 36
        versionCode = 75
        versionName = "1.11.19"
        buildConfigField("String", "GEMINI_API_KEY", "\"${localProps.getProperty("gemini.api.key", "")}\"")
        // Payments: real Google Play Billing; the owner console's "Test payments" switch turns on a dummy checkout.
        // Optional accounts + cloud sync (Supabase). The publishable key is meant for client apps.
        // Accounts/cloud sync are off unless explicitly enabled (needs Supabase email set up first).
        buildConfigField("boolean", "ACCOUNTS_ENABLED", localProps.getProperty("accounts.enabled", "true"))
        // Google Drive backup: off until each signing key's SHA-1 is registered as an Android OAuth client.
        buildConfigField("boolean", "DRIVE_BACKUP_ENABLED", localProps.getProperty("drive.backup.enabled", "false"))
        buildConfigField("String", "SUPABASE_URL", "\"${localProps.getProperty("supabase.url", "")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${localProps.getProperty("supabase.key", "")}\"")
        // OAuth "Web application" client ID from Google Cloud; empty hides "Continue with Google".
        // The button is also hidden until google.signin.enabled=true, even when the client ID is set.
        buildConfigField("boolean", "GOOGLE_SIGN_IN_ENABLED", localProps.getProperty("google.signin.enabled", "false"))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${localProps.getProperty("google.web.client.id", "")}\"")
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // Never ship a developer API key in a public build: AI goes through the ai-proxy server function, which holds the key.
            buildConfigField("String", "GEMINI_API_KEY", "\"\"")
        }
        // Same code and R8 shrinking as release, but installs next to the debug app (different id, debug-signed)
        // so the minified build can be smoke-tested on a device without touching real data.
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true // the simulated-phone tests in src/test/.../qa
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.biometric)
    implementation(libs.health.connect)
    implementation(libs.mlkit.text)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.translate)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.guava.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation(libs.billing)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.play.services.auth) // Google Drive backup (drive.appdata scope)
    implementation(libs.exifinterface)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Simulated phone: runs the real app, database and alarms in a unit test (src/test/java/com/fitdecoded/india/qa).
    testImplementation(libs.robolectric)
    testImplementation(libs.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// PrivacyPolicyCopyTest reads these files, so a policy edit must re-run the unit tests.
tasks.withType<Test>().configureEach {
    maxHeapSize = "2600m"
    inputs.file(rootProject.file("docs/PRIVACY_POLICY.md")).withPropertyName("privacyPolicyDocs")
    inputs.file(file("src/main/assets/privacy_policy.md")).withPropertyName("privacyPolicyApp")
}
