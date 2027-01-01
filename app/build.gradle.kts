import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val releaseKeystoreProps = Properties().apply {
    val externalProps = rootProject.file("../keystore/keystore.properties")
    val localProps = rootProject.file("keystore.properties")
    val propsFile = when {
        externalProps.exists() -> externalProps
        localProps.exists() -> localProps
        else -> null
    }
    if (propsFile != null) {
        FileInputStream(propsFile).use { load(it) }
    }
}

val resolvedStorePath = System.getenv("FOLIO_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?: releaseKeystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val resolvedStorePassword = System.getenv("FOLIO_KEYSTORE_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: releaseKeystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val resolvedKeyAlias = System.getenv("FOLIO_KEY_ALIAS")
    ?.takeIf { it.isNotBlank() }
    ?: releaseKeystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val resolvedKeyPassword = System.getenv("FOLIO_KEY_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: releaseKeystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
val resolvedStoreFile = resolvedStorePath?.let { path ->
    val candidate = file(path)
    if (candidate.exists()) candidate else rootProject.file(path).takeIf { it.exists() }
}
val hasFormalReleaseSigning = resolvedStoreFile != null &&
    !resolvedStorePassword.isNullOrBlank() &&
    !resolvedKeyAlias.isNullOrBlank() &&
    !resolvedKeyPassword.isNullOrBlank()

android {
    namespace = "com.folio.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.folio.android"
        minSdk = 28
        targetSdk = 36
        versionCode = 22
        versionName = "0.8.4"
    }

    signingConfigs {
        if (hasFormalReleaseSigning) {
            create("release") {
                storeFile = resolvedStoreFile
                storePassword = resolvedStorePassword
                keyAlias = resolvedKeyAlias
                keyPassword = resolvedKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasFormalReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    composeCompiler {
        stabilityConfigurationFiles.add(
            rootProject.layout.projectDirectory.file("compose_stability.conf"),
        )
    }

    packaging {
        jniLibs {
            // Android 16 (API 36) 16 KB page-size requirement: keep .so uncompressed & aligned.
            useLegacyPackaging = false
        }
        dex {
            // Compress DEX entries inside APK to minimize download size (~4-7 MB).
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:timeline"))
    implementation(project(":feature:media"))
    implementation(project(":feature:composer"))
    implementation(project(":feature:discovery"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.coroutines.android)
}
