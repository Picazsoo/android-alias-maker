plugins {
    id("com.android.application")
}

android {
    namespace = "com.aliasmaker.stubapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aliasmaker.stub.template"
        minSdk = 26
        targetSdk = 28
        versionCode = 1
        versionName = "1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
