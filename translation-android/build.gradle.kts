plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.dsyphr.translation.android"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":translation-core"))
    api(libs.onnxruntime.android)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
}

// Optional offline build: bundle both INT8 model directions into the APK.
// Pass -PbundleModels=true and point -Pit2ModelsDir (or IT2_MODEL_DIR) at a
// directory containing indic-en/ and en-indic/ (or the underscore variants).
val bundleModels = providers.gradleProperty("bundleModels").orNull?.toBoolean() == true
val it2ModelsDir = providers.gradleProperty("it2ModelsDir").orNull
    ?: System.getenv("IT2_MODEL_DIR")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("it2-models").absolutePath
val bundledIt2Assets = layout.buildDirectory.dir("generated/bundledIt2")

val syncBundledModels = tasks.register<Sync>("syncBundledModels") {
    into(bundledIt2Assets)
    listOf(
        "indic-en" to "indic-en",
        "indic_en" to "indic-en",
        "en-indic" to "en-indic",
        "en_indic" to "en-indic",
    ).forEach { (sourceName, assetName) ->
        from(file(it2ModelsDir).resolve(sourceName)) {
            include("**/*.onnx", "**/*.onnx.data")
            into("it2/$assetName")
        }
    }
}

if (bundleModels) {
    require(file(it2ModelsDir).isDirectory) {
        "bundleModels=true but it2ModelsDir does not exist: $it2ModelsDir"
    }
    android.sourceSets.getByName("main").assets.srcDir(bundledIt2Assets.get().asFile)
    tasks.named("preBuild").configure { dependsOn(syncBundledModels) }
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
        dependsOn(syncBundledModels)
    }
}
