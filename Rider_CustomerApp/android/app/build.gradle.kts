import java.io.FileInputStream
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("kotlin-android")
    id("com.google.gms.google-services")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// Google Maps key for the manifest. Taken from, in order: the GOOGLE_MAPS_API_KEY build define (the same one the Dart code
// reads; --dart-define=... or --dart-define-from-file=config/maps.android.json), a Gradle property, or the
// GOOGLE_MAPS_API_KEY environment variable. Empty when none is set: the app then draws OpenStreetMap. Never commit a real key.
fun dartDefine(name: String): String? {
    val encoded = project.findProperty("dart-defines") as String? ?: return null
    return encoded.split(",")
        .filter { it.isNotBlank() }
        .map { String(Base64.getDecoder().decode(it)) }
        .firstOrNull { it.startsWith("$name=") }
        ?.substringAfter("=")
}

val googleMapsApiKey: String = dartDefine("GOOGLE_MAPS_API_KEY")
    ?: (project.findProperty("GOOGLE_MAPS_API_KEY") as String?)
    ?: System.getenv("GOOGLE_MAPS_API_KEY")
    ?: ""

// Release signing. The keystore and its passwords are read from android/key.properties (git-ignored, never committed):
//   storeFile=<path to the .jks, relative to android/app>  storePassword=...  keyAlias=...  keyPassword=...
// A Google Maps key restricted to this Android app checks the SHA-1 of THIS certificate, so a release build signed with the
// debug key shows a blank map. A release build without key.properties therefore stops with a clear message.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) FileInputStream(file).use { load(it) }
}
val hasReleaseKeystore = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProperties.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.heuristq.customer"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = JavaVersion.VERSION_17.toString()
    }

    defaultConfig {
        applicationId = "com.heuristq.customer"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = googleMapsApiKey
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

// Stop a release build that would otherwise be signed with nothing usable (and so show blank Google maps).
gradle.taskGraph.whenReady {
    val releaseTask = allTasks.any {
        it.project == project && it.name.contains("Release") &&
            (it.name.startsWith("assemble") || it.name.startsWith("bundle"))
    }
    if (releaseTask && !hasReleaseKeystore) {
        throw GradleException(
            "Release signing is not set up: create android/key.properties (see android/key.properties.example) " +
                "pointing at customer-release.jks. Google Maps keys restricted to the release SHA-1 do not work on a " +
                "debug-signed build."
        )
    }
}

flutter {
    source = "../.."
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
