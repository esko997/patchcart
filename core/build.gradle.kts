import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    linuxX64()

    sourceSets {
        commonMain.dependencies {
            api("org.cartridgeui:cartridge-ui:0.1.0")
            api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation("junit:junit:4.13.2")
        }
    }
}

val renderCatalog = layout.buildDirectory.file("render-catalog.json")
tasks.named<Test>("jvmTest") {
    useJUnit()
    outputs.file(renderCatalog)
    systemProperty("patchcart.catalog", renderCatalog.get().asFile.absolutePath)
}
