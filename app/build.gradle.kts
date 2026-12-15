plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    compileSdk = 36

    namespace = "nz.mega.android.bindingsample"

    defaultConfig {
        applicationId = "app.megabridge.android"
        minSdk = 28
        targetSdk = 36
        versionCode = 4
        versionName = "0.3.1"
    }

    sourceSets.getByName("main") {
        java.srcDirs("../.deps/sdk/bindings/java/nz/mega/sdk")
        java.exclude("**/MegaApiSwing.java")
        jniLibs.setSrcDirs(listOf("src/main/jniLibs"))
    }

    val ciStorePath = System.getenv("ANDROID_SIGNING_KEYSTORE")
    val ciStorePassword = System.getenv("ANDROID_SIGNING_KEYSTORE_PASSWORD")
    val ciKeyAlias = System.getenv("ANDROID_SIGNING_KEY_ALIAS")
    val ciKeyPassword = System.getenv("ANDROID_SIGNING_KEY_PASSWORD")
    val hasCiSigning = !ciStorePath.isNullOrBlank() &&
        !ciStorePassword.isNullOrBlank() &&
        !ciKeyAlias.isNullOrBlank() &&
        !ciKeyPassword.isNullOrBlank() &&
        file(ciStorePath).exists()

    signingConfigs {
        if (hasCiSigning) {
            create("persistent") {
                storeFile = file(ciStorePath)
                storePassword = ciStorePassword
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasCiSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        release {
            if (hasCiSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    implementation(libs.appcompat)
    implementation(libs.exifinterface)
    implementation(libs.jetbrains.annotations)

    // Compose BOM
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.activity)

    // ViewModel
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)

    // Navigation Compose
    implementation(libs.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    // Debug tooling
    debugImplementation(libs.compose.ui.tooling)
}
