plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ir.mrsh.sobh"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.mrsh.sobh"
        minSdk = 28
        targetSdk = 35
        versionCode = 10
        versionName = "1.4.5"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
