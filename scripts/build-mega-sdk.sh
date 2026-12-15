#!/usr/bin/env bash
set -euo pipefail

# The sample's generated JNI bindings and native library must come from the same commit.
readonly sdk_commit=6b382d59be1034037ff7db03b0f3b75633af1c05
readonly project_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly sdk_dir="$project_dir/.deps/sdk"

: "${NDK_ROOT:?Set NDK_ROOT to Android NDK 27.1.12297006 or newer}"
: "${VCPKG_ROOT:?Set VCPKG_ROOT to a vcpkg checkout}"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
command -v cmake >/dev/null
command -v swig >/dev/null

mkdir -p "$project_dir/.deps"
if [[ ! -d "$sdk_dir/.git" ]]; then
    git init "$sdk_dir"
    git -C "$sdk_dir" remote add origin https://github.com/meganz/sdk.git
    git -C "$sdk_dir" fetch --depth 1 origin "$sdk_commit"
    git -C "$sdk_dir" checkout --detach "$sdk_commit"
fi
if [[ "$(git -C "$sdk_dir" rev-parse HEAD)" != "$sdk_commit" ]]; then
    printf '%s\n' "SDK checkout is not at $sdk_commit: $sdk_dir" >&2
    exit 1
fi

# Android NDK Clang and the runner's clang-scan-deps may be different builds.
# ZenLib and MediaInfo use precompiled headers but do not use C++ modules;
# avoid scanning those ports with an incompatible host clang-scan-deps.
for triplet in "$sdk_dir"/cmake/vcpkg_overlay_triplets/*-android-mega.cmake; do
    if ! grep -q 'MEGABRIDGE_DISABLE_MEDIA_MODULE_SCAN' "$triplet"; then
        cat >> "$triplet" <<'CMAKE'

# MEGABRIDGE_DISABLE_MEDIA_MODULE_SCAN
if(PORT STREQUAL "libzen" OR PORT STREQUAL "libmediainfo")
    list(APPEND VCPKG_CMAKE_CONFIGURE_OPTIONS -DCMAKE_CXX_SCAN_FOR_MODULES=OFF)
endif()
CMAKE
    fi
done

# The upstream Android build uses the Android default, which enables libuv.
(
    cd "$sdk_dir/examples/android/ExampleApp/app/src/main/jni"
    bash cmake.sh
)
readonly sample_main="$sdk_dir/examples/android/ExampleApp/app/src/main"
mkdir -p "$project_dir/app/src/main/java/nz/mega/sdk" "$project_dir/app/src/main/jniLibs"
cp "$sample_main"/java/nz/mega/sdk/*.java "$project_dir/app/src/main/java/nz/mega/sdk/"
cp -R "$sample_main"/jniLibs/. "$project_dir/app/src/main/jniLibs/"
printf '%s\n' 'MEGA SDK bindings and libraries are ready.'
