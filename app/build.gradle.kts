plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.tinolabs.tino"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.tinolabs.tino"
        minSdk = 26        // Android 8.0+
        targetSdk = 35
        versionCode = 20260816   // date-based: always increases
        versionName = "1.0.0"
    }

    // Release signing, in priority order:
    //  1) TINO_* environment variables (the GitHub Actions release workflow)
    //  2) keystore.properties on this machine (never committed)
    //  3) debug signing, so local release builds work before the keystore exists
    val envKeystore: String? = System.getenv("TINO_KEYSTORE_PATH")
    val ksProps = org.jetbrains.kotlin.konan.properties.Properties()
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { ksProps.load(it) }
    val haveSigning = envKeystore != null || ksProps.isNotEmpty()
    signingConfigs {
        if (haveSigning) create("release") {
            storeFile = if (envKeystore != null) file(envKeystore)
            else rootProject.file(ksProps.getProperty("storeFile"))
            storePassword = System.getenv("TINO_KEYSTORE_PASSWORD") ?: ksProps.getProperty("storePassword")
            keyAlias = System.getenv("TINO_KEY_ALIAS") ?: ksProps.getProperty("keyAlias")
            keyPassword = System.getenv("TINO_KEY_PASSWORD") ?: ksProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (haveSigning) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // The SMS parser proven in Phase 2 — same code, reused as-is.
    implementation(project(":parser"))

    // Jetpack Compose (UI toolkit). The BOM pins compatible versions of all parts.
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core") // Refresh icon
    // Extended set for the Insights icon; R8 strips everything unused in release.
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Room: the on-phone SQLite database with compile-time checked queries.
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
}
