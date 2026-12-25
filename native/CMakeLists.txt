cmake_minimum_required(VERSION 3.20)
project(fcitx5imex LANGUAGES C CXX)

find_package(JNI REQUIRED)
find_package(Threads REQUIRED)
find_package(PkgConfig REQUIRED)
pkg_check_modules(XCB REQUIRED IMPORTED_TARGET xcb)
pkg_check_modules(WAYLAND REQUIRED IMPORTED_TARGET wayland-client)
pkg_check_modules(PROTOCOLS REQUIRED wayland-protocols)
pkg_get_variable(PROTOCOL_DIR wayland-protocols pkgdatadir)
find_program(SCANNER wayland-scanner REQUIRED)
set(XML "${PROTOCOL_DIR}/unstable/text-input/text-input-unstable-v3.xml")
add_custom_command(OUTPUT text-input-v3.h text-input-v3.c
    COMMAND ${SCANNER} client-header ${XML} text-input-v3.h
    COMMAND ${SCANNER} private-code ${XML} text-input-v3.c
    DEPENDS ${XML} VERBATIM)

add_library(fcitx5imex SHARED src/jni.cpp src/x11.cpp src/wayland.cpp text-input-v3.c text-input-v3.h)
target_compile_features(fcitx5imex PRIVATE cxx_std_17)
target_include_directories(fcitx5imex PRIVATE ${JNI_INCLUDE_DIRS} ${CMAKE_CURRENT_BINARY_DIR})
target_link_libraries(fcitx5imex PRIVATE Threads::Threads PkgConfig::XCB PkgConfig::WAYLAND)
