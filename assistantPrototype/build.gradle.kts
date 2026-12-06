plugins {
    id("com.android.library")
    alias(libs.plugins.kotlin.compose)
    id("prorab.quality")
    alias(libs.plugins.ksp)
}

android {
    namespace = "ru.prorabprime.assistantprototype"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(project(":core:testing"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.kotlinx.collections.immutable)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.mp.material3)
    implementation(libs.compose.mp.material.icons.core)
    implementation(libs.mlkit.genai.agent)
    implementation(libs.androidx.appfunctions.runtime)
    ksp(libs.androidx.appfunctions.compiler)
    implementation(libs.kotlinx.coroutines.core)
}
