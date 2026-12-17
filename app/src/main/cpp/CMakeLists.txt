cmake_minimum_required(VERSION 3.22.1)
project(niko_inference LANGUAGES C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL OFF CACHE BOOL "" FORCE)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(GGML_CPU_ARM_ARCH "armv8-a" CACHE STRING "" FORCE)
endif()
include(FetchContent)
FetchContent_Declare(llama_cpp
    GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
    GIT_TAG a7a98e0fffed794396b3fbad4dcdbbc184963645
    GIT_PROGRESS TRUE)
FetchContent_MakeAvailable(llama_cpp)
add_library(niko_inference SHARED native_engine.cpp)
target_link_libraries(niko_inference PRIVATE llama log android)

# Vendored dependency-free Craft signature engine, offline build per ABI.
find_program(CARGO_EXECUTABLE cargo REQUIRED)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(CRAFT_TARGET aarch64-linux-android)
elseif(ANDROID_ABI STREQUAL "x86_64")
    set(CRAFT_TARGET x86_64-linux-android)
else()
    message(FATAL_ERROR "Unsupported Craft ABI")
endif()
set(CRAFT_SOURCE "${CMAKE_CURRENT_SOURCE_DIR}/../rust")
set(CRAFT_BUILD "${CMAKE_CURRENT_BINARY_DIR}/craft-rust")
set(CRAFT_ARCHIVE "${CRAFT_BUILD}/${CRAFT_TARGET}/release/libniko_craft_bridge.a")
file(GLOB_RECURSE CRAFT_INPUTS CONFIGURE_DEPENDS "${CRAFT_SOURCE}/*.rs")
add_custom_command(OUTPUT "${CRAFT_ARCHIVE}"
    COMMAND "${CARGO_EXECUTABLE}" build --offline --locked --release --manifest-path "${CRAFT_SOURCE}/Cargo.toml" --target "${CRAFT_TARGET}" --target-dir "${CRAFT_BUILD}"
    DEPENDS ${CRAFT_INPUTS} "${CRAFT_SOURCE}/Cargo.toml" "${CRAFT_SOURCE}/Cargo.lock" "${CRAFT_SOURCE}/craft-sniff/Cargo.toml" "${CRAFT_SOURCE}/craft-audio-resample/Cargo.toml" "${CRAFT_SOURCE}/craft-jpeg-probe/Cargo.toml" "${CRAFT_SOURCE}/craft-mesh/Cargo.toml"
    VERBATIM)
add_custom_target(craft_rust_build DEPENDS "${CRAFT_ARCHIVE}")
add_library(craft_rust STATIC IMPORTED)
set_target_properties(craft_rust PROPERTIES IMPORTED_LOCATION "${CRAFT_ARCHIVE}")
add_library(niko_craft SHARED craft_jni.cpp meshopt_adapter.cpp
    meshoptimizer/src/simplifier.cpp meshoptimizer/src/allocator.cpp meshoptimizer/src/vcacheoptimizer.cpp)
add_dependencies(niko_craft craft_rust_build)
target_link_libraries(niko_craft PRIVATE craft_rust log android dl m)

# Linker maps are qualification evidence, not distributed application assets.
target_link_options(niko_inference PRIVATE "-Wl,-Map,${CMAKE_CURRENT_BINARY_DIR}/niko_inference.map")
target_link_options(niko_craft PRIVATE "-Wl,-Map,${CMAKE_CURRENT_BINARY_DIR}/niko_craft.map")
