plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.patchcart.android"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    defaultConfig {
        applicationId = "org.patchcart"
        minSdk = 28
        targetSdk = 35
        versionCode = 19
        versionName = "0.16.0-alpha"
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
