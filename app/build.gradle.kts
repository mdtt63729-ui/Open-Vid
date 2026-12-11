import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
// Release signing: the CI workflow writes the keystore from the repository secrets and passes its path and
// passwords in these environment variables. Without them (a local build) the release APK is simply unsigned.
val keystorePath: String? = System.getenv("KEYSTORE_FILE")
val keystoreStorePassword: String? = System.getenv("KEY_STORE_PASSWORD")
val keystoreAlias: String? = System.getenv("KEY_ALIAS")
val keystoreKeyPassword: String? = System.getenv("KEY_PASSWORD")
val hasSigning: Boolean = !keystorePath.isNullOrBlank() && File(keystorePath).exists() &&
    !keystoreStorePassword.isNullOrBlank() && !keystoreAlias.isNullOrBlank() && !keystoreKeyPassword.isNullOrBlank()

android {
    namespace = "com.openvid"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.openvid"
        minSdk = 24
        targetSdk = 28   // per PRD; raise if you don't need it
        versionCode = 3
        versionName = "1.2"
    }
    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = File(keystorePath!!)
                storePassword = keystoreStorePassword
                keyAlias = keystoreAlias
                keyPassword = keystoreKeyPassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false; abortOnError = false }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    testImplementation("junit:junit:4.13.2")
}
