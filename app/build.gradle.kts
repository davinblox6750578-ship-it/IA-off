import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.nexus.offlineai"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.nexus.offlineai"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.mediapipe:tasks-genai:0.10.24")
    implementation("com.google.mediapipe:tasks-vision:latest.release")
}
val genIcon = tasks.register("genIcon") {
    doLast {
        val out = project.file("src/main/res/mipmap-xxxhdpi/ic_launcher.png")
        out.parentFile.mkdirs()
        val src = project.file("ic_launcher.png")
        if (src.exists()) {
            src.copyTo(out, overwrite = true)
        } else {
            out.writeBytes(Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="))
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(genIcon) }
