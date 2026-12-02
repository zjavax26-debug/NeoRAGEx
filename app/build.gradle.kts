plugins {
    id("com.android.application")
}

android {
    namespace = "com.neoragex.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.neoragex.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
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
