import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

// کلید امضا بیرون از مخزن است: signing.properties محلی، یا متغیرهای CI
val signing = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    System.getenv("GHABZ_KEYSTORE")?.takeIf { it.isNotBlank() }?.let { setProperty("storeFile", it) }
    System.getenv("GHABZ_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }?.let { setProperty("password", it) }
}
val canSign = signing.containsKey("storeFile") && signing.containsKey("password")

android {
    namespace = "ir.ghabz.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "ir.ghabz.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.0"
        resourceConfigurations += listOf("fa", "en")
    }
    signingConfigs {
        if (canSign) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("password")
            keyAlias = "ghabz"
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (canSign) signingConfig = signingConfigs.getByName("release")
        }
        debug { applicationIdSuffix = ".debug" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    lint { disable += setOf("HardcodedText"); abortOnError = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = 2; it.maxHeapSize = "2g"; it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
