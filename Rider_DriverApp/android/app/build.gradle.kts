import java.io.FileInputStream
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

/**
 * The Google Maps key for the manifest. One define feeds both the app and this file:
 *   flutter build apk --release --dart-define-from-file=config/maps.android.json
 * (or --dart-define=GOOGLE_MAPS_API_KEY=<key>; Flutter passes every define to Gradle as the base64 "dart-defines"
 * property). A Gradle property or the GOOGLE_MAPS_API_KEY environment variable also fills the manifest. With no key the
 * manifest value is empty and the app keeps using OpenStreetMap. Never commit a real key.
 */
fun googleMapsKey(): String {
    val defines = (project.findProperty("dart-defines") as String?)
        ?.split(",")
        ?.filter { it.isNotBlank() }
        ?.associate { entry ->
            val decoded = String(Base64.getDecoder().decode(entry))
            val at = decoded.indexOf('=')
            if (at < 0) decoded to "" else decoded.substring(0, at) to decoded.substring(at + 1)
        }
        ?: emptyMap()
    return defines["GOOGLE_MAPS_API_KEY"]
        ?: (project.findProperty("GOOGLE_MAPS_API_KEY") as String?)
        ?: System.getenv("GOOGLE_MAPS_API_KEY")
        ?: ""
}

/**
 * Release signing. The keystore and its passwords are read from android/key.properties (git-ignored, never committed):
 *   storeFile=<path to the .jks, relative to android/app>  storePassword=...  keyAlias=...  keyPassword=...
 * A Google Maps key restricted to this Android app checks the SHA-1 of THIS certificate, so a release build signed with
 * the debug key shows a blank map. A release build without key.properties therefore stops with a clear message.
 */
val keystoreProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) FileInputStream(file).use { load(it) }
}
val hasReleaseKeystore = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProperties.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.heuristq"
    compileSdk = 36
    ndkVersion = flutter.ndkVersion

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.heuristq"
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = googleMapsKey()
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
                "pointing at driver-release.jks. Google Maps keys restricted to the release SHA-1 do not work on a " +
                "debug-signed build."
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
