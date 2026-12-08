plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.inkcredible.manager"
    compileSdk = 35
    defaultConfig { applicationId = "com.inkcredible.manager"; minSdk = 26; targetSdk = 35; versionCode = 4; versionName = "0.4.0" }
    defaultConfig {
        val firebase = mapOf("google_app_id" to "INKCREDIBLE_FIREBASE_APP_ID", "gcm_defaultSenderId" to "INKCREDIBLE_FIREBASE_SENDER_ID", "google_api_key" to "INKCREDIBLE_FIREBASE_API_KEY", "project_id" to "INKCREDIBLE_FIREBASE_PROJECT_ID")
        if(firebase.values.all { !System.getenv(it).isNullOrBlank() }) firebase.forEach { (resource, variable) -> resValue("string",resource,System.getenv(variable)) }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.firebase:firebase-messaging:24.1.2")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
