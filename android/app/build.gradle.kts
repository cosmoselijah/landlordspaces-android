plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

// Release signing comes from environment variables (set by CI from repository secrets).
// Without them the release build is signed with the debug key so it can still be installed for testing.
val ksPath: String? = System.getenv("LS_KEYSTORE")

android {
    namespace = "com.landlordspaces.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.landlordspaces.app"
        minSdk = 26
        targetSdk = 36 // v3.40.0: Android 16, which Google Play asks for in every new upload
        versionCode = 119
        versionName = "3.40.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Google Navigation SDK key: from the MAPS_API_KEY repository secret at build time, never stored in the code.
        val mapsKey = System.getenv("MAPS_API_KEY") ?: ""
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey
        buildConfigField("boolean", "GOOGLE_NAV", if (mapsKey.isNotBlank()) "true" else "false")
        // v3.30.5: the in-app updater is only in the website APK. The Play Store bundle is built with -PplayStore=true and leaves it out.
        buildConfigField("boolean", "SELF_UPDATE", if (project.hasProperty("playStore")) "false" else "true")
    }
    // the install permission is added only to the website APK
    if (!project.hasProperty("playStore")) sourceSets.getByName("release").manifest.srcFile("src/selfupdate/AndroidManifest.xml")

    signingConfigs {
        create("release") {
            if (ksPath != null) {
                storeFile = file(ksPath)
                storePassword = System.getenv("LS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LS_KEY_ALIAS")
                keyPassword = System.getenv("LS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // v3.40.0: Google Play asks for optimised code (at least 25%) from 15 February 2027. Unused code and pictures are left out of the release.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (ksPath != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    sourceSets.getByName("androidTest").assets.srcDir("src/test/resources") // the same sample answers in both kinds of test
    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true // needed by the Google Navigation SDK
    }
    // Release lint is a separate quality report; it must never stop the APK from being built.
    lint { checkReleaseBuilds = false; abortOnError = false }
    // Design check pictures (test only, never in the app): Robolectric renders the screens on the build machine.
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.maxHeapSize = "3g"; it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } } } }
    packaging { jniLibs.useLegacyPackaging = true // v3.39.1: the map engine is packed small in the download; phones unpack it when they install
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES") }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The Navigation SDK carries its own map; a second copy of the Maps SDK is not allowed.
configurations.all { exclude(group = "com.google.android.gms", module = "play-services-maps") }

dependencies {
    implementation("com.google.android.libraries.navigation:navigation:7.9.1")
    implementation("org.maplibre.gl:android-sdk-opengl:13.6.1") // v3.38.0: the neighbourhood map, drawn natively. OpenGL ES runs on every phone the app supports
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.browser:browser:1.8.0") // v3.17.1: Google / Facebook sign-in in a Chrome Custom Tab
    // Foldables: hinge position and posture (Galaxy Z Fold and others)
    implementation("androidx.window:window:1.3.0")
    implementation("androidx.work:work-runtime:2.9.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // Push notifications (Firebase Cloud Messaging). Only messaging: no analytics or ads SDKs.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.zxing:core:3.5.3") // v3.30.24: reads the QR code in a chosen photo or PDF, on the phone
    implementation("com.google.android.gms:play-services-location:21.3.0") // Fused Location Provider: readings only while the app is open
}
