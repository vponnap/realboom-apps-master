import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
    // Reads android/app/google-services.json — requires an entry matching this
    // app's own applicationId (com.pasupukunkuma.pasupu_kunkuma_matrimony)
    // in the gateway-2a04c Firebase project, which that file has.
    id("com.google.gms.google-services")
}

// The release signing key. CI (the "Matrimony Android" Jenkins job) writes android/key.properties and the keystore; a developer
// machine without them still builds, signed with the debug key, so `flutter run --release` keeps working.
val releaseKeyProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val hasReleaseKey = releaseKeyProperties.getProperty("storeFile") != null

android {
    namespace = "com.pasupukunkuma.pasupu_kunkuma_matrimony"
    // flutter.compileSdkVersion resolves to 36 on this Flutter version, but
    // flutter_secure_storage/permission_handler_android require 37 — pinned
    // explicitly per Flutter's own build-log recommendation. Higher compileSdk
    // is backward compatible and doesn't affect minSdk/targetSdk.
    compileSdk = 37
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // flutter_local_notifications requires this — version pinned to match
        // what that plugin's own android/build.gradle declares.
        isCoreLibraryDesugaringEnabled = true
    }

    defaultConfig {
        // TODO: Specify your own unique Application ID (https://developer.android.com/studio/build/application-id.html).
        applicationId = "com.pasupukunkuma.pasupu_kunkuma_matrimony"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                keyAlias = releaseKeyProperties.getProperty("keyAlias")
                keyPassword = releaseKeyProperties.getProperty("keyPassword")
                // Relative to this (app) folder.
                storeFile = file(releaseKeyProperties.getProperty("storeFile"))
                storePassword = releaseKeyProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            // Signed with the release key when key.properties exists; otherwise with the debug key, so a local
            // `flutter run --release` still works. A build meant for users must have the release key (the Jenkins job
            // checks the signer and fails on the debug one).
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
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
