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

val semanticVersionPattern = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)([-+].*)?$")

fun computeVersionCode(versionName: String): Int {
    val clean = versionName.trim().removePrefix("v").removePrefix("V")
    val match = requireNotNull(semanticVersionPattern.matchEntire(clean)) {
        "Version must use semantic version syntax: $versionName"
    }
    val (major, minor, patch) = match.destructured
    val minorNumber = minor.toInt()
    val patchNumber = patch.toInt()
    require(minorNumber in 0..99 && patchNumber in 0..99) {
        "Minor and patch versions must be between 0 and 99: $versionName"
    }
    val prerelease = clean.substringBefore('+').substringAfter('-', "").ifBlank { null }
    val base = Math.addExact(
        Math.addExact(Math.multiplyExact(major.toInt(), 10_000_000), minorNumber * 100_000),
        patchNumber * 1_000
    )
    val stage = if (prerelease == null) {
        999
    } else {
        val preMatch = Regex("""(?i)(alpha|beta|rc)[.-]?(\d+)?""").find(prerelease)
        val channel = when (preMatch?.groupValues?.get(1)?.lowercase()) {
            "alpha" -> 1
            "beta" -> 2
            "rc" -> 3
            else -> 0
        }
        val sequence = preMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
        channel * 100 + sequence.coerceIn(0, 99)
    }
    return Math.addExact(base, stage).coerceIn(1, 2_100_000_000)
}

fun normalizeVersionName(versionName: String): String =
    versionName.trim().removePrefix("v").removePrefix("V").also(::computeVersionCode)

val appVersionName = normalizeVersionName(
    project.findProperty("appVerName")?.toString() ?: "1.0.0"
)
val appVersionCode = project.findProperty("appVerCode")
    ?.toString()
    ?.toIntOrNull()
    ?: computeVersionCode(appVersionName)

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
        versionCode = appVersionCode
        versionName = appVersionName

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
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
    implementation(libs.okhttp)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons.symbol)
}
