import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val storePropsFile = rootProject.file("store.properties")
val storeProps = Properties().apply {
    if (storePropsFile.isFile) {
        storePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "app.local.xdownloader"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "app.local.xdownloader"
        minSdk = 33
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.2"

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            buildConfigField("String", "INFO_NOTE", "\"\"")
        }
        create("special") {
            dimension = "edition"
            buildConfigField("String", "INFO_NOTE", "\"This build is just for my friend\"")
        }
    }

    signingConfigs {
        if (storePropsFile.isFile) {
            create("release") {
                storeFile = rootProject.file(storeProps.getProperty("storeFile"))
                storePassword = storeProps.getProperty("storePassword")
                keyAlias = storeProps.getProperty("keyAlias")
                keyPassword = storeProps.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "META-INF/*.txt"
            excludes += "META-INF/*.version"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.okhttp)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons.symbol)
}
