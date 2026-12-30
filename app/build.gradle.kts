plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// release.yml sets these. A build on your own computer is version 0.0.0, signed with its debug key.
val appVersion = providers.environmentVariable("APP_VERSION").orNull?.ifEmpty { null } ?: "0.0.0"
val signingFile = providers.environmentVariable("SIGNING_FILE").orNull
val signingPassword = providers.environmentVariable("SIGNING_PASSWORD").orNull

android {
    namespace = "com.riccardorestagno.lastdone"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.riccardorestagno.lastdone"
        minSdk = 31
        targetSdk = 37
        versionName = appVersion
        // 1.4.2 is 10402: a phone only installs an update with a higher number.
        versionCode = appVersion.split(".").map(String::toInt).let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }.coerceAtLeast(1)
    }

    signingConfigs {
        if (signingFile != null) create("release") {
            storeFile = file(signingFile)
            storePassword = signingPassword
            keyAlias = "last-done"
            keyPassword = signingPassword
        }
    }

    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

    lint {
        warningsAsErrors = true
        // These fail a build because something else was released, not because of a change here.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.compose.material3)
    implementation(libs.coroutines.android)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.ktx)
    implementation(libs.serialization.json)
    ksp(libs.room.compiler)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    debugImplementation(libs.compose.ui.test.manifest)
}
