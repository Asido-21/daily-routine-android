plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}
android {
    namespace = "com.asido21.dailyroutine"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.asido21.dailyroutine"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.0"
    }
    val signingPath = System.getenv("ROUTINE_KEYSTORE_PATH")
    if (!signingPath.isNullOrBlank()) {
        val signingPassword = requireNotNull(System.getenv("ROUTINE_KEYSTORE_PASSWORD")) {
            "ROUTINE_KEYSTORE_PASSWORD is required with ROUTINE_KEYSTORE_PATH"
        }
        signingConfigs.getByName("debug") {
            storeFile = file(signingPath)
            storeType = "PKCS12"
            storePassword = signingPassword
            keyAlias = "daily-routine"
            keyPassword = signingPassword
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}
kapt {
    arguments { arg("room.schemaLocation", "$projectDir/schemas") }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("com.batoulapps.adhan:adhan:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
