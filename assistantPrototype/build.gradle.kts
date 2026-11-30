plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("prorab.quality")
}

android {
    namespace = "ru.prorabprime.assistantprototype"
    compileSdk = 37

    defaultConfig {
        applicationId = "ru.prorabprime.assistantprototype"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.compose.mp.material3)
    implementation(libs.edge.litert.lm)
    implementation(libs.kotlinx.coroutines.core)
}
