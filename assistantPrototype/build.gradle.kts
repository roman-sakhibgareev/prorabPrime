import java.util.Properties

plugins {
    id("com.android.library")
    alias(libs.plugins.kotlin.compose)
    id("prorab.quality")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val modelServerKey = "prorab.assistant.modelServerUrl"
val modelServerUrl = providers.gradleProperty(modelServerKey).orNull
    ?: localProperties.getProperty(modelServerKey).orEmpty()

android {
    namespace = "ru.prorabprime.assistantprototype"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val escapedModelServerUrl = modelServerUrl.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "MODEL_SERVER_URL", "\"$escapedModelServerUrl\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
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
    implementation(libs.edge.litert.lm)
    implementation(libs.kotlinx.coroutines.core)
}
