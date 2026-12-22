import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun loadKoanotoSigningProps(): Map<String, String> {
    val envPath = System.getenv("KOANOTO_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    val envPass = System.getenv("KOANOTO_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    val envAlias = System.getenv("KOANOTO_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val envKeyPass = System.getenv("KOANOTO_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    if (envPath != null && envPass != null && envAlias != null && envKeyPass != null && File(envPath).isFile) {
        return mapOf(
            "path" to envPath,
            "storePassword" to envPass,
            "keyAlias" to envAlias,
            "keyPassword" to envKeyPass,
        )
    }
    val localEnvFile = File(System.getProperty("user.home"), ".config/koanoto/keystore.env")
    if (localEnvFile.isFile) {
        val props = Properties().apply { localEnvFile.inputStream().use(::load) }
        val p = props.getProperty("KOANOTO_KEYSTORE_PATH")
        val sp = props.getProperty("KOANOTO_KEYSTORE_PASSWORD")
        val al = props.getProperty("KOANOTO_KEY_ALIAS")
        val kp = props.getProperty("KOANOTO_KEY_PASSWORD")
        if (!p.isNullOrBlank() && !sp.isNullOrBlank() && !al.isNullOrBlank() && !kp.isNullOrBlank() && File(p).isFile) {
            return mapOf("path" to p, "storePassword" to sp, "keyAlias" to al, "keyPassword" to kp)
        }
    }
    return emptyMap()
}

val koanotoSigning = loadKoanotoSigningProps()

android {
    namespace = "com.koanoto.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.koanoto.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "0.9.10"
    }

    signingConfigs {
        if (koanotoSigning.isNotEmpty()) {
            create("koanoto") {
                storeFile = File(koanotoSigning.getValue("path"))
                storePassword = koanotoSigning.getValue("storePassword")
                keyAlias = koanotoSigning.getValue("keyAlias")
                keyPassword = koanotoSigning.getValue("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            if (koanotoSigning.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("koanoto")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (koanotoSigning.isNotEmpty()) {
                signingConfigs.getByName("koanoto")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    applicationVariants.all {
        val variant = this
        outputs
            .map { it as com.android.build.gradle.internal.api.BaseVariantOutputImpl }
            .forEach { output ->
                val suffix = if (variant.buildType.name == "debug") "-debug" else ""
                output.outputFileName = "koanoto-v${variant.versionName}${suffix}.apk"
            }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
