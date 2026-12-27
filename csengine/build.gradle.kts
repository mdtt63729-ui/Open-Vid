import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    // Extensions resolve com.lagradost.api.R by this exact name, so it must not change.
    namespace = "com.lagradost.api"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

dependencies {
    // CloudStream 3 runtime: the real APIHolder / BasePlugin / MainAPI the .cs3 files link against.
    api("com.github.recloudstream.cloudstream:library:-SNAPSHOT")
    api("com.github.Blatzar:NiceHttp:0.4.18")
    api(libs.jsoup)
    api(libs.jackson.module.kotlin)

    implementation(libs.kotlinx.coroutines.android)
}
