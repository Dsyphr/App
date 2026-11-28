plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)

    // Provided at runtime by the Android app (onnxruntime-android) or by the
    // JVM test runtime below. Keep ORT types out of the public API.
    compileOnly(libs.onnxruntime.jvm)

    testImplementation(libs.onnxruntime.jvm)
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    maxHeapSize = "2g"
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
    // Point this at a directory containing indic_en/ and en_indic/ model
    // bundles to enable the ONNX engine parity tests.
    environment("IT2_MODEL_DIR", System.getenv("IT2_MODEL_DIR") ?: "")
}
