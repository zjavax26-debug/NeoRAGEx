import org.gradle.api.GradleException
import java.io.File

plugins {
    id("com.android.application")
}

val releaseSigning = listOf(
    "ANDROID_KEYSTORE_PATH",
    "ANDROID_KEYSTORE_PASSWORD",
    "ANDROID_KEY_ALIAS",
    "ANDROID_KEY_PASSWORD"
).associateWith { System.getenv(it).orEmpty() }

val releaseBuildRequested = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true)
}
if (releaseBuildRequested) {
    val missing = releaseSigning.filterValues { it.isBlank() }.keys
    if (missing.isNotEmpty()) {
        throw GradleException(
            "Cannot build a release APK. Missing signing environment variables: " +
                missing.joinToString()
        )
    }
    if (!File(releaseSigning.getValue("ANDROID_KEYSTORE_PATH")).isFile) {
        throw GradleException("The configured Android release keystore file does not exist.")
    }
}

val ciBuildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.neoragex.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.neoragex.app"
        minSdk = 26
        targetSdk = 36
        // The release workflow number makes each published APK upgradeable
        // without manually editing versionCode for every build.
        versionCode = 1000 + ciBuildNumber
        versionName = "1.0.$ciBuildNumber"
    }

    signingConfigs {
        create("release") {
            storeFile = file(releaseSigning.getValue("ANDROID_KEYSTORE_PATH"))
            storePassword = releaseSigning.getValue("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = releaseSigning.getValue("ANDROID_KEY_ALIAS")
            keyPassword = releaseSigning.getValue("ANDROID_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
