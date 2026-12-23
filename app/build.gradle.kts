import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
val ksPath = System.getenv("PATCHCART_KEYSTORE_PATH") ?: keystoreProps.getProperty("storeFile")
val ksPass = System.getenv("PATCHCART_KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
val ksAlias = System.getenv("PATCHCART_KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias")
val ksKeyPass = System.getenv("PATCHCART_KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword")
val hasReleaseSigning = !ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() && !ksAlias.isNullOrBlank() && !ksKeyPass.isNullOrBlank()

android {
    namespace = "org.patchcart.android"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    defaultConfig {
        applicationId = "org.patchcart"
        manifestPlaceholders["displayName"] = "PatchCart"
        minSdk = 28
        targetSdk = 36
        versionCode = 35
        versionName = "1.2.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++20", "-O2", "-fno-math-errno")
                arguments += listOf("-DANDROID_STL=c++_static", "-DPATCHCART_BUILD_TESTS=OFF")
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(ksPath!!)
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = ksKeyPass
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = true
        }
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // Release-optimized, non-debuggable APK build for friend/sideload testing before Play upload key setup
        create("beta") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }

        // Keep the preview and its autosave, patches, and takes separate from the installed app.
        if (project.hasProperty("livePreview")) {
            for (variant in listOf("debug", "beta")) {
                getByName(variant) {
                    applicationIdSuffix = ".live"
                    manifestPlaceholders["displayName"] = "PatchCart Live"
                    versionNameSuffix = "-live"
                    signingConfig = signingConfigs.getByName("debug")
                }
            }
        }
    }

    packaging {
        jniLibs {
            // Mandatory for Android 15+/16+ 16 KB page-size alignment: store uncompressed & 16 KB aligned
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("org.cartridgeui:cartridge-ui:0.1.0")
    implementation(project(":core"))
}
