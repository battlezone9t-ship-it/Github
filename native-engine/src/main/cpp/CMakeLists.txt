cmake_minimum_required(VERSION 3.22.1)
project("blackbox_native" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    blackbox_native
    SHARED
    native_engine.cpp
)

target_include_directories(
    blackbox_native
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

find_library(log-lib log)

target_link_libraries(
    blackbox_native
    ${log-lib}
)

# Support 16 KB ELF alignment required on Android 15/16+ (API 35+) 64-bit devices
if(CMAKE_SIZEOF_VOID_P EQUAL 8)
    target_link_options(
        blackbox_native
        PRIVATE
        "-Wl,-z,max-page-size=16384"
    )
endif()
