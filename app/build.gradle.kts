plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "tv.fuga.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "tv.fuga.launcher"
        minSdk = 29
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1.$versionCode"
    }

    // Clé de TEST publique : elle permet d'installer chaque version par-dessus la précédente.
    // La clé définitive ira dans les secrets GitHub, jamais dans le dépôt.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/test.keystore")
            storePassword = "android"
            keyAlias = "fugatest"
            keyPassword = "android"
        }
    }

    androidResources { noCompress += "bin" } // codes.bin est déjà compressé

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
