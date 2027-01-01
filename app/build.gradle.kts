import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase push (the daily reminder's wake-up call) needs app/google-services.json from the Firebase
// console. Without it the app still builds and reminders use only the phone's own alarm.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
} else {
    logger.warn("WordPower: app/google-services.json is missing, so this build has no Firebase push. See store/push-setup.md.")
}

// Release signing reads keystore.properties (kept out of version control).
val keyProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "org.navgurukul.wordpower"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.navgurukul.wordpower"
        minSdk = 26
        targetSdk = 36
        // CI passes -PversionCode=<one more than Play has seen> (see .github/workflows/play-internal.yml).
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 9
        versionName = "1.2.16"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Where the word lists are downloaded from: the published "levels" tab of the word sheet (see wordbank/README.md).
        // Empty = use only the lists built into the app. Override with -PcontentUrl=... or in gradle.properties.
        val contentUrl = (project.findProperty("contentUrl") as String?).orEmpty()
        buildConfigField("String", "CONTENT_URL", "\"$contentUrl\"")
    }
    signingConfigs {
        if (keyProps.isNotEmpty()) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    // NavGurukul's own voice and its engine: a Play module, downloaded only when no other app of ours on the phone has
    // it (docs/shared-voice.md).
    dynamicFeatures += ":voice"
    // Robolectric runs the app's screens as plain unit tests, with no emulator (LaunchSmokeTest).
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // Every screen and the learning logic live in :shared (Kotlin Multiplatform, also built for iPhone).
    implementation(project(":shared"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-analytics")
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    // Play services pull in androidx.fragment 1.1.0, which Play Console flags as outdated; use a current one.
    implementation("androidx.fragment:fragment:1.8.9")
    // Brings the module :voice from Play when it is needed.
    implementation("com.google.android.play:feature-delivery:2.1.0")

    testImplementation("junit:junit:4.13.2")
    // Robolectric runs the app's first screen as a plain unit test, with no emulator (LaunchSmokeTest).
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    // Compose tests under Robolectric: screens at a given size and day, with no emulator.
    testImplementation("androidx.compose.ui:ui-test-junit4:1.11.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.11.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.11.2")
}
