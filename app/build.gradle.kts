plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.projetfocus.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.projetfocus.app"
        minSdk = 26          // Android 8.0 et plus
        targetSdk = 35
        versionCode = 30
        versionName = "0.14.3"
    }

    // Clé de signature fixe pour les versions de test.
    // Sans elle, chaque fabrication sur GitHub aurait une clé différente
    // et il faudrait désinstaller l'appli avant chaque mise à jour.
    // Clé publique et sans valeur : elle ne doit JAMAIS servir pour une version officielle.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
