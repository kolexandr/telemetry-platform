cmake_minimum_required(VERSION 3.21)

project(telemetry_agent VERSION 1.0.0 LANGUAGES C)

set(CMAKE_C_STANDARD 17)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS ON)
if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE RelWithDebInfo)
endif()
add_compile_options(-Wall -Wextra -Wformat=2 -Wshadow)

include(GNUInstallDirs)

set(AGENT_CONFIG_DIR "/etc/telemetry-agent" CACHE PATH "Directory of agent.conf")
set(SYSTEMD_UNIT_DIR "${CMAKE_INSTALL_PREFIX}/lib/systemd/system" CACHE PATH "Directory for the systemd unit")

find_package(PkgConfig REQUIRED)
pkg_check_modules(CJSON REQUIRED IMPORTED_TARGET libcjson)
pkg_check_modules(CURL REQUIRED IMPORTED_TARGET libcurl)

add_library(agent_core STATIC
    src/adaptive.c
    src/config.c
    src/cpu_usage.c
    src/http_client.c
    src/log_utils.c
    src/memory_info.c
    src/network_interface.c
    src/payload.c
    src/sample_buffer.c
    src/sampler.c
    src/signal_utils.c
    src/uploader.c
    src/uuid.c
)
target_include_directories(agent_core PUBLIC ${PROJECT_SOURCE_DIR}/include)
target_compile_definitions(agent_core PUBLIC
    AGENT_VERSION="${PROJECT_VERSION}"
    AGENT_CONFIG_DIR="${AGENT_CONFIG_DIR}")
target_link_libraries(agent_core PUBLIC PkgConfig::CJSON PkgConfig::CURL m)

add_executable(telemetry-agent src/main.c)
target_link_libraries(telemetry-agent PRIVATE agent_core)

configure_file(packaging/telemetry-agent.service.in telemetry-agent.service @ONLY)

install(TARGETS telemetry-agent RUNTIME DESTINATION ${CMAKE_INSTALL_BINDIR})
install(FILES ${PROJECT_BINARY_DIR}/telemetry-agent.service DESTINATION ${SYSTEMD_UNIT_DIR})
install(FILES packaging/agent.conf.example DESTINATION ${AGENT_CONFIG_DIR})
install(CODE "
    set(conf \"\$ENV{DESTDIR}${AGENT_CONFIG_DIR}/agent.conf\")
    if(NOT EXISTS \"\${conf}\")
        file(COPY_FILE \"${PROJECT_SOURCE_DIR}/packaging/agent.conf.example\" \"\${conf}\")
        file(CHMOD \"\${conf}\" PERMISSIONS OWNER_READ OWNER_WRITE)
        message(STATUS \"Created \${conf}: set server_url and api_key\")
    endif()
")

include(CTest)
if(BUILD_TESTING)
    add_executable(agent_tests tests/test_agent.c)
    target_link_libraries(agent_tests PRIVATE agent_core)
    add_test(NAME agent_tests COMMAND agent_tests)
endif()
