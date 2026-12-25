# InkTalk native Rime bridge. This file is released under the project MIT license.
cmake_minimum_required(VERSION 3.22)
project(inktalk_rime LANGUAGES C CXX)

if(NOT ANDROID)
  message(FATAL_ERROR "InkTalk's Rime bridge must be built with the Android NDK")
endif()

set(INKTALK_LIBRIME_COMMIT "33e78140250125871856cdc5b42ddc6a5fcd3cd4")
set(INKTALK_BOOST_VERSION "1.89.0")
set(INKTALK_BOOST_SHA256 "67acec02d0d118b5de9eb441f5fb707b3a1cdd884be00ca24b9a73c995511f74")
set(INKTALK_DEFAULT_VENDOR_DIR "${CMAKE_CURRENT_SOURCE_DIR}/vendor")
if(DEFINED ENV{INKTALK_LIBRIME_VENDOR_DIR} AND
   NOT "$ENV{INKTALK_LIBRIME_VENDOR_DIR}" STREQUAL "")
  set(INKTALK_DEFAULT_VENDOR_DIR "$ENV{INKTALK_LIBRIME_VENDOR_DIR}")
endif()
set(
  INKTALK_LIBRIME_VENDOR_DIR
  "${INKTALK_DEFAULT_VENDOR_DIR}"
  CACHE PATH
  "Directory populated by scripts/prepare_librime_sources.sh"
  FORCE)

set(LIBRIME_SOURCE "${INKTALK_LIBRIME_VENDOR_DIR}/librime")
set(BOOST_SOURCE "${INKTALK_LIBRIME_VENDOR_DIR}/boost-${INKTALK_BOOST_VERSION}")

function(inktalk_require_pin marker expected description)
  if(NOT EXISTS "${marker}")
    message(FATAL_ERROR
      "Missing ${description} source pin marker: ${marker}. "
      "Run scripts/prepare_librime_sources.sh before building.")
  endif()
  file(READ "${marker}" actual)
  string(STRIP "${actual}" actual)
  if(NOT actual STREQUAL expected)
    message(FATAL_ERROR
      "Unexpected ${description} source pin '${actual}'; expected '${expected}'.")
  endif()
endfunction()

inktalk_require_pin(
  "${LIBRIME_SOURCE}/.inktalk-source-pin"
  "librime ${INKTALK_LIBRIME_COMMIT}"
  "librime")
inktalk_require_pin(
  "${BOOST_SOURCE}/.inktalk-source-pin"
  "boost ${INKTALK_BOOST_VERSION} sha256 ${INKTALK_BOOST_SHA256}"
  "Boost")

foreach(required_file
    "${LIBRIME_SOURCE}/CMakeLists.txt"
    "${LIBRIME_SOURCE}/src/rime_api.h"
    "${BOOST_SOURCE}/CMakeLists.txt"
    "${BOOST_SOURCE}/LICENSE_1_0.txt")
  if(NOT EXISTS "${required_file}")
    message(FATAL_ERROR "Incomplete native dependency source: ${required_file}")
  endif()
endforeach()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
add_compile_options(
  "-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=app/src/main/cpp"
  "-ffile-prefix-map=${LIBRIME_SOURCE}=third_party/librime"
  "-ffile-prefix-map=${BOOST_SOURCE}=third_party/boost")

list(PREPEND CMAKE_MODULE_PATH "${CMAKE_CURRENT_SOURCE_DIR}/cmake")

# Boost is pinned separately because librime does not vendor it. Only the
# transitive subset needed by core librime is configured and built.
set(BOOST_INCLUDE_LIBRARIES
  algorithm
  crc
  dll
  interprocess
  range
  regex
  scope_exit
  signals2
  utility
  uuid)
add_subdirectory("${BOOST_SOURCE}" boost EXCLUDE_FROM_ALL)

# Build librime's pinned permissive dependencies in the same native graph.
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(YAML_CPP_BUILD_CONTRIB OFF CACHE BOOL "" FORCE)
set(YAML_CPP_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(YAML_CPP_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(YAML_CPP_INSTALL OFF CACHE BOOL "" FORCE)
add_subdirectory("${LIBRIME_SOURCE}/deps/yaml-cpp" yaml-cpp EXCLUDE_FROM_ALL)

set(LEVELDB_BUILD_BENCHMARKS OFF CACHE BOOL "" FORCE)
set(LEVELDB_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LEVELDB_INSTALL OFF CACHE BOOL "" FORCE)
add_subdirectory("${LIBRIME_SOURCE}/deps/leveldb" leveldb EXCLUDE_FROM_ALL)

set(ENABLE_TOOLS OFF CACHE BOOL "" FORCE)
set(ENABLE_NATIVE_CODE OFF CACHE BOOL "" FORCE)
add_subdirectory("${LIBRIME_SOURCE}/deps/marisa-trie" marisa EXCLUDE_FROM_ALL)

set(BUILD_DOCUMENTATION OFF CACHE BOOL "" FORCE)
set(BUILD_PYTHON OFF CACHE BOOL "" FORCE)
set(ENABLE_GTEST OFF CACHE BOOL "" FORCE)
set(ENABLE_BENCHMARK OFF CACHE BOOL "" FORCE)
set(ENABLE_DARTS OFF CACHE BOOL "" FORCE)
set(USE_SYSTEM_MARISA ON CACHE BOOL "" FORCE)
set(USE_SYSTEM_RAPIDJSON OFF CACHE BOOL "" FORCE)
set(USE_SYSTEM_TCLAP OFF CACHE BOOL "" FORCE)
set(LIBMARISA marisa)
add_subdirectory("${LIBRIME_SOURCE}/deps/opencc" opencc EXCLUDE_FROM_ALL)

# OpenCC generates one header in its binary tree, while librime includes
# OpenCC headers through an `opencc/` prefix.
set(INKTALK_GENERATED_INCLUDE_DIR "${CMAKE_CURRENT_BINARY_DIR}/generated/include")
file(GLOB OPENCC_HEADERS "${LIBRIME_SOURCE}/deps/opencc/src/*.hpp")
file(COPY ${OPENCC_HEADERS} DESTINATION "${INKTALK_GENERATED_INCLUDE_DIR}/opencc")
file(
  COPY "${CMAKE_CURRENT_BINARY_DIR}/opencc/src/opencc_config.h"
  DESTINATION "${INKTALK_GENERATED_INCLUDE_DIR}/opencc")

# Do not allow a caller's RIME_PLUGINS environment variable to merge optional
# plugins into InkTalk's permissive core build.
set(ENV{RIME_PLUGINS} "")
set(BUILD_DATA OFF CACHE BOOL "" FORCE)
set(BUILD_SAMPLE OFF CACHE BOOL "" FORCE)
set(BUILD_TEST OFF CACHE BOOL "" FORCE)
set(BUILD_STATIC ON CACHE BOOL "" FORCE)
set(BUILD_MERGED_PLUGINS OFF CACHE BOOL "" FORCE)
set(BUILD_SEPARATE_LIBS OFF CACHE BOOL "" FORCE)
set(ENABLE_EXTERNAL_PLUGINS OFF CACHE BOOL "" FORCE)
set(ENABLE_LOGGING OFF CACHE BOOL "" FORCE)
set(ENABLE_TIMESTAMP OFF CACHE BOOL "" FORCE)
add_subdirectory("${LIBRIME_SOURCE}" librime)

# OpenCC 1.2 still exposes std::iterator, which NDK r28 marks deprecated.
# Keep librime's other warnings-as-errors checks intact.
target_compile_options(rime-static PRIVATE -Wno-error=deprecated-declarations)

add_library(inktalk_rime SHARED inktalk_rime_jni.cpp)
target_include_directories(inktalk_rime PRIVATE "${LIBRIME_SOURCE}/src")
target_compile_options(inktalk_rime PRIVATE
  -ffunction-sections
  -fdata-sections
  -fvisibility=hidden
  -fvisibility-inlines-hidden)
target_link_options(inktalk_rime PRIVATE
  "LINKER:--gc-sections,--exclude-libs,ALL,--build-id=sha1"
  "LINKER:-z,max-page-size=16384")
target_link_libraries(inktalk_rime PRIVATE rime-static log)
