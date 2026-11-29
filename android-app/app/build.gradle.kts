plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {

    namespace = "com.acctnaveen.familyaccounting"

    compileSdk = 35

    defaultConfig {

        applicationId = "com.acctnaveen.familyaccounting"

        minSdk = 26

        targetSdk = 35

        versionCode = 1

        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.15"
    }
}

dependencies {

    implementation("androidx.core:core-ktx:1.15.0")

    implementation("androidx.activity:activity-compose:1.10.0")

    implementation(platform("androidx.compose:compose-bom:2025.01.00"))

    implementation("androidx.compose.ui:ui")

    implementation("androidx.compose.material3:material3")
}
