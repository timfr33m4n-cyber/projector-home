plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// GitHub sets GITHUB_RUN_NUMBER, so every build gets a higher version and installs over the last one.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.projectorhome.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.projectorhome.launcher"
        minSdk = 21
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.1.$buildNumber"
    }

    // A fixed key so new builds can be installed over old ones without uninstalling.
    signingConfigs {
        create("release") {
            storeFile = file("projectorhome.jks")
            storePassword = "projectorhome"
            keyAlias = "projectorhome"
            keyPassword = "projectorhome"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
