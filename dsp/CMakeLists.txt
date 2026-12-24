cmake_minimum_required(VERSION 3.18)
project(patchcart_dsp LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(patchcart_dsp STATIC
    src/modules.cpp
    src/modules_v1.cpp
    src/modules_v2.cpp
    src/modules_v3.cpp
    src/modules_v4.cpp
    src/modules_v5.cpp
    src/modules_v6.cpp
    src/modules_v7.cpp
    src/modules_v8.cpp
    src/modules_v9.cpp
    src/modules_v10.cpp
    src/modules_v11.cpp
    src/wav_recorder.cpp
    src/takes.cpp
    src/live.cpp
    src/engine.cpp
)

target_include_directories(patchcart_dsp PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

if (MSVC)
    target_compile_options(patchcart_dsp PRIVATE /W4)
else()
    target_compile_options(patchcart_dsp PRIVATE -Wall -Wextra -O2 -fno-math-errno)
endif()

option(PATCHCART_BUILD_TESTS "Build native DSP test and benchmark binary" ON)
if (NOT ANDROID)
    find_package(Threads REQUIRED)
    target_link_libraries(patchcart_dsp PUBLIC Threads::Threads)
endif()

if (PATCHCART_BUILD_TESTS AND NOT ANDROID)
    enable_testing()
    add_executable(patchcart_dsp_test tests/test_dsp.cpp)
    target_link_libraries(patchcart_dsp_test PRIVATE patchcart_dsp)
    add_executable(patchcart_live_test tests/test_live.cpp)
    target_link_libraries(patchcart_live_test PRIVATE patchcart_dsp)
    add_test(NAME rack COMMAND patchcart_dsp_test)
    add_test(NAME live COMMAND patchcart_live_test)
endif()

if (NOT ANDROID)
    add_executable(patchcart_render ../cli/render.cpp)
    target_link_libraries(patchcart_render PRIVATE patchcart_dsp)
    option(PATCHCART_STATIC_CLI "Statically link the standalone Linux render worker" OFF)
    if (PATCHCART_STATIC_CLI AND CMAKE_SYSTEM_NAME STREQUAL "Linux")
        target_link_options(patchcart_render PRIVATE -static)
    endif()
endif()
