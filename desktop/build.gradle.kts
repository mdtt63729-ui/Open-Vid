import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    jvmToolchain(17)
}

// JavaFX classifiers: pick the right native build for the host OS + CPU arch.
val fx = "21.0.2"
val fxOs = System.getProperty("os.name").lowercase()
val fxArch = System.getProperty("os.arch").lowercase()
val fxClassifier: String = when {
    fxOs.contains("win") -> "win"
    fxOs.contains("mac") || fxOs.contains("darwin") ->
        if (fxArch.contains("aarch64") || fxArch.contains("arm64")) "mac-aarch64" else "mac"
    else ->
        if (fxArch.contains("aarch64") || fxArch.contains("arm64")) "linux-aarch64" else "linux"
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.components.resources)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.swing)

    // JavaFX gives the desktop app a real in-window video surface (MP4 / H.264).
    implementation("org.openjfx:javafx-base:$fx:$fxClassifier")
    implementation("org.openjfx:javafx-graphics:$fx:$fxClassifier")
    implementation("org.openjfx:javafx-media:$fx:$fxClassifier")
    implementation("org.openjfx:javafx-controls:$fx:$fxClassifier")
    implementation("org.openjfx:javafx-swing:$fx:$fxClassifier")
}

compose.desktop {
    application {
        mainClass = "com.primebox.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "PrimeBox Pro"
            packageVersion = "1.0.0"
            description = "PrimeBox Pro for desktop"
            vendor = "PrimeBox"

            windows {
                menu = true
                shortcut = true
                // a stable, valid upgrade UUID so updates replace instead of duplicating
                upgradeUuid = "8f2c1d64-5b3a-4c7e-9a1f-2d6b8e4c0a71"
            }
            macOS {
                bundleID = "com.primebox.desktop"
            }
            linux {
                packageName = "primebox-pro"
            }
        }
    }
}
