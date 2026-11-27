plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.lexiviewer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lexiviewer"
        minSdk = 21
        // 34 keeps the classic (non edge-to-edge) window layout on new Android versions.
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("personal") {
            // Personal sideload key, committed so every build can update the installed app.
            storeFile = file("lexiviewer.keystore")
            storePassword = "lexiviewer"
            keyAlias = "lexiviewer"
            keyPassword = "lexiviewer"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("personal")
        }
        debug {
            signingConfig = signingConfigs.getByName("personal")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
