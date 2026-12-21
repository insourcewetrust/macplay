plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.declic"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.declic"
        minSdk = 26
        targetSdk = 35
        // Numéro de build CI : chaque nouvel APK est une mise à jour du précédent.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt() + 1
        versionName = "0.1.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }

    // Clé de signature fixe, versionnée : tous les APK ont la même signature,
    // donc une nouvelle version s'installe par-dessus l'ancienne sans désinstaller.
    signingConfigs {
        create("declic") {
            storeFile = file("declic.keystore")
            storePassword = "declic-sideload"
            keyAlias = "declic"
            keyPassword = "declic-sideload"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("declic")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("declic")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
