plugins {
    id("com.android.application")
}
android {
    namespace = "com.kuuzeeai.avisador"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.kuuzeeai.avisador2"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "1.0"
    }
    signingConfigs {
        getByName("debug") {
            System.getenv("KEYSTORE_FILE")?.let {
                storeFile = file(it)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "avisador"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
}
