import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    // firebase (applied conditionally below so CI can build without a project)
    id("com.google.gms.google-services") apply false
}

fun secret(name: String, default: String = ""): String {
    System.getenv(name)?.takeIf { it.isNotBlank() }?.let { return it }
    providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }?.let { return it }
    val local = rootProject.file("local.properties")
    if (local.isFile) {
        val props = Properties()
        local.inputStream().use { props.load(it) }
        props.getProperty(name)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return default
}

val releaseKeystorePath = secret("RELEASE_KEYSTORE_PATH")

// The chat/auth backend is being moved off Firebase.  FCM still needs a
// Firebase project, but compilation and the translation modules must not.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "io.github.dsyphr"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.dsyphr"
        minSdk = 26
        targetSdk = 36
        versionCode = secret("VERSION_CODE", "10011").toIntOrNull() ?: 10011
        versionName = secret("VERSION_NAME", "1.0.11")
        buildConfigField("boolean", "DEMO_SCREENSHOTS", "false")

        buildConfigField(
            "String",
            "GOOGLE_WEB_CLIENT_ID",
            "\"" + secret("GOOGLE_WEB_CLIENT_ID", "") + "\"",
        )
        buildConfigField(
            "String",
            "SUPABASE_URL",
            "\"" + secret("SUPABASE_URL", "https://svqrtnsbkmhynbnohzya.supabase.co") + "\"",
        )
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"" + secret(
                "SUPABASE_PUBLISHABLE_KEY",
                secret("SUPABASE_ANON_KEY", "sb_publishable_c_AlnYNOfB59We0LFty7cw_DD1PUoLb"),
            ) + "\"",
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            // The translation models are 200M-parameter int8 graphs; 32-bit
            // processes are not supported for the on-device engine.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (releaseKeystorePath.isNotBlank()) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = secret("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = secret("RELEASE_KEY_ALIAS")
                keyPassword = secret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        create("demo") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("release")
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "DEMO_SCREENSHOTS", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.kotlinx.coroutines.play.services)
    implementation("com.google.firebase:firebase-messaging")

    // Supabase backend
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.supabase.functions)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.client.websockets)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Native Google account picker (Credential Manager) + Supabase ID token
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.androidx.security.crypto)

    implementation(project(":translation-android"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.foundation.layout)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
