// Desktop Linux (Bazzite / Steam Deck / x86_64) frontend: Kotlin/Native + SDL3 over shared :core and C++ DSP engine.
// Needs desktop/deps (SDL3 headers + libSDL3.so.0); run desktop/tools/build-sdl3.sh or build in CI.

plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

val sdlVersion = "3.2.18"
val deps = layout.projectDirectory.dir("deps")
val sdlInclude = deps.dir("SDL3-$sdlVersion/include")
val dspDir = rootProject.layout.projectDirectory.dir("dsp")
val nativeOut = layout.buildDirectory.dir("native")

// Compile C++ DSP + SDL3 C bridge with Kotlin/Native's own clang++ and glibc-2.19/GCC-8.3 sysroot so the AppImage
// runs cleanly on Bazzite, SteamOS, Ubuntu, Arch, etc. with zero glibc/GLIBCXX version mismatches!
val konanDeps = File(System.getProperty("user.home"), ".konan/dependencies")
val buildDesktopNative by tasks.registering(Exec::class) {
    val cxxFiles = listOf(
        dspDir.file("src/engine.cpp").asFile,
        dspDir.file("src/modules.cpp").asFile,
        dspDir.file("src/modules_ext.cpp").asFile,
        dspDir.file("src/modules_v2.cpp").asFile,
        dspDir.file("src/modules_v3.cpp").asFile,
        dspDir.file("src/modules_v4.cpp").asFile,
        dspDir.file("src/wav_recorder.cpp").asFile,
        layout.projectDirectory.file("native/desktop_bridge.cpp").asFile,
    )
    val includeDirs = listOf(
        dspDir.dir("include").asFile,
        sdlInclude.asFile,
        layout.projectDirectory.dir("native").asFile,
    )
    inputs.files(
        cxxFiles,
        dspDir.dir("include").asFileTree,
        layout.projectDirectory.file("native/desktop_bridge.h"),
    )
    outputs.dir(nativeOut)
    doFirst { nativeOut.get().asFile.mkdirs() }

    val out = nativeOut.get().asFile
    val script = buildString {
        append("set -e\n")
        append("K='${konanDeps.absolutePath}'\n")
        append("CC=$(ls -d \"\$K\"/llvm-*/bin/clang | head -1)\n")
        append("CXX=$(dirname \"\$CC\")/clang++\n")
        append("AR=$(dirname \"\$CC\")/llvm-ar\n")
        append("SR=$(ls -d \"\$K\"/x86_64-unknown-linux-gnu-gcc-*-glibc-*/x86_64-unknown-linux-gnu/sysroot | head -1)\n")
        append("GT=$(dirname \"$(dirname \"\$SR\")\")\n")
        append("[ -x \"\$CXX\" ] && [ -d \"\$SR\" ] || { echo 'Kotlin/Native toolchain not downloaded yet; run :core:compileKotlinLinuxX64 first' >&2; exit 1; }\n")
        val includes = includeDirs.joinToString(" ", postfix = " ") { "-I'$it'" }
        for (src in cxxFiles) {
            append("\"\$CXX\" --target=x86_64-unknown-linux-gnu --sysroot=\"\$SR\" --gcc-toolchain=\"\$GT\" -std=c++17 -O2 -fPIC -DNDEBUG=1 -w ")
            append(includes)
            append("-c '${src}' -o '${out}/${src.nameWithoutExtension}.o'\n")
        }
        append("rm -f '${out}/libpatchcart_desktop.a'\n")
        append("if [ -x \"\$AR\" ]; then \"\$AR\" rcs '${out}/libpatchcart_desktop.a' '${out}'/*.o; else ar rcs '${out}/libpatchcart_desktop.a' '${out}'/*.o; fi\n")
    }
    commandLine("bash", "-s")
    standardInput = script.byteInputStream()
}

kotlin {
    linuxX64 {
        compilations.getByName("main").cinterops {
            create("sdl3") {
                definitionFile.set(file("src/nativeInterop/cinterop/sdl3.def"))
                includeDirs(sdlInclude)
            }
            create("pcnative") {
                definitionFile.set(file("src/nativeInterop/cinterop/pcnative.def"))
                includeDirs(layout.projectDirectory.dir("native"))
                extraOpts("-libraryPath", nativeOut.get().asFile.absolutePath)
            }
        }
        binaries.executable {
            baseName = "patchcart"
            entryPoint = "org.patchcart.desktop.main"
            linkerOpts(
                "-L${deps.dir("lib").asFile}",
                "-lSDL3",
                "-lstdc++",
                "-lm",
                "-lpthread",
                "--allow-shlib-undefined",
                "-rpath=\$ORIGIN/lib",
            )
        }
    }
    sourceSets {
        val linuxX64Main by getting {
            dependencies {
                implementation(project(":core"))
            }
        }
    }
}

tasks.matching { it.name == "cinteropPcnativeLinuxX64" }.configureEach {
    dependsOn(buildDesktopNative)
    inputs.files(buildDesktopNative)
}
