// This file tells Gradle (the build orchestrator) what the project is made of.
pluginManagement {
    repositories {
        google()            // Google's package server (Android build plugins)
        mavenCentral()      // the main Java/Kotlin package server
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Tino"

// Modules. ":parser" is pure Kotlin (no Android) so its tests run fast on the PC.
// ":app" is the Android app itself; it reuses the parser.
include(":parser")
include(":app")
