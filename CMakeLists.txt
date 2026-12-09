cmake_minimum_required(VERSION 3.5)

project(system_monitor VERSION 1.0 LANGUAGES C)

set(CMAKE_C_STANDARD 17)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY ${PROJECT_SOURCE_DIR})
add_compile_options(-Wall -Wextra)

find_package(PkgConfig REQUIRED)
pkg_check_modules(CJSON REQUIRED IMPORTED_TARGET libcjson)

add_executable(monitor
    src/main.c
    src/daemon.c
    src/config.c
    src/payload.c
    src/cpu_usage.c
    src/memory.c
    src/metrics.c
    src/network_interface.c
    src/system_time.c
    src/log_utils.c
    src/signal_utils.c
)

target_include_directories(monitor PRIVATE ${PROJECT_SOURCE_DIR}/include)
target_link_libraries(monitor PRIVATE PkgConfig::CJSON m)
