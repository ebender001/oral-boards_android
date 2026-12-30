import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Parse/Back4App credentials live in local.properties (not committed). See
// local.properties.template for the keys.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localProperty(name: String): String = localProperties.getProperty(name, "")

android {
    namespace = "dev.benderapps.oralboardsai"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.benderapps.oralboardsai"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "PARSE_APP_ID", "\"${localProperty("PARSE_APP_ID")}\"")
        buildConfigField("String", "PARSE_CLIENT_KEY", "\"${localProperty("PARSE_CLIENT_KEY")}\"")
        buildConfigField("String", "PARSE_SERVER_URL", "\"${localProperty("PARSE_SERVER_URL")}\"")

        // ElevenLabs voice for the individual voice server's female examiner. A
        // voice ID, not an API key. Blank means no voice choice for individuals.
        buildConfigField("String", "FEMALE_VOICE_ID", "\"${localProperty("ELEVENLABS_VOICE_ID_FEMALE").trim()}\"")

        // The program (institutional) backend, used after program sign-in.
        buildConfigField("String", "INSTITUTION_APP_ID", "\"${localProperty("INSTITUTION_APP_ID")}\"")
        buildConfigField("String", "INSTITUTION_CLIENT_KEY", "\"${localProperty("INSTITUTION_CLIENT_KEY")}\"")
        buildConfigField("String", "INSTITUTION_SERVER_URL", "\"https://parseapi.back4app.com\"")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.play.billing.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}