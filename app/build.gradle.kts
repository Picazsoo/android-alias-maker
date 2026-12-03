plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aliasmaker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aliasmaker"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }
    sourceSets["main"].assets.directories.add("build/stubAssets")
}

val copyStub by tasks.registering(Copy::class) {
    dependsOn(":stub:assembleRelease")
    from(project(":stub").layout.buildDirectory.file("outputs/apk/release/stub-release-unsigned.apk"))
    rename { "stub-template.apk" }
    into(layout.buildDirectory.dir("stubAssets"))
}
tasks.named("preBuild") { dependsOn(copyStub) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("com.android.tools.build:apksig:9.4.1")
}
