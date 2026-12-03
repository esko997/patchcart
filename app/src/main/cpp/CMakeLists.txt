cmake_minimum_required(VERSION 3.18)
project(patchcart_android LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(PATCHCART_BUILD_TESTS OFF CACHE BOOL "" FORCE)
add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../../../../dsp ${CMAKE_CURRENT_BINARY_DIR}/dsp)

add_library(patchcart_jni SHARED
    audio_host.cpp
)

# Mandatory Google Play 16 KB ELF page-size alignment for Android 15+/16+ devices
target_link_options(patchcart_jni PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(patchcart_jni PRIVATE
    patchcart_dsp
    aaudio
    android
    log
    dl
)
