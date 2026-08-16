// Root build file: declares which plugin versions the whole project uses.
plugins {
    kotlin("jvm") version "2.0.21" apply false
    kotlin("android") version "2.0.21" apply false
    // Compose compiler now ships with Kotlin itself (same version number).
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    // AGP = Android Gradle Plugin, the thing that knows how to build APKs.
    id("com.android.application") version "8.7.3" apply false
    // KSP = Kotlin Symbol Processing; Room uses it to generate database code.
    id("com.google.devtools.ksp") version "2.0.21-1.0.27" apply false
}
