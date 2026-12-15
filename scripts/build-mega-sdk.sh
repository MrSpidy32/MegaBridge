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
command -v python3 >/dev/null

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

# FileStorage uses FSACCESS_CLASS (AndroidFileSystemAccess on Android) without the
# LinuxFileSystemAccess fallback that MegaClient/createFSA use when JNI FileWrapper
# is absent, causing FileService initialization and all HTTP/WebDAV streaming to fail.
# Also normalize Range header matching and trailing-slash folder links in MegaHTTPServer.
python3 - "$sdk_dir" <<'PY'
from pathlib import Path
import sys

sdk = Path(sys.argv[1])

fs_path = sdk / "src/file_service/file_storage.cpp"
fs_text = fs_path.read_text()
if "MEGABRIDGE_ANDROID_FS_FALLBACK" not in fs_text:
    old_ctor = """FileStorage::FileStorage(const UserStoragePath& userStoragePath):
    mFilesystem(std::make_unique<FSACCESS_CLASS>()),"""
    new_ctor = """// MEGABRIDGE_ANDROID_FS_FALLBACK
static FileSystemAccessPtr createStorageFilesystem()
{
    FileSystemAccessPtr fs = std::make_unique<FSACCESS_CLASS>();
#ifdef __ANDROID__
    if (!AndroidFileSystemAccess::isFileWrapperActive(fs.get()))
    {
        fs = std::make_unique<LinuxFileSystemAccess>();
    }
#endif
    return fs;
}

FileStorage::FileStorage(const UserStoragePath& userStoragePath):
    mFilesystem(createStorageFilesystem()),"""
    assert old_ctor in fs_text, "Missing FileStorage constructor pattern"
    fs_text = fs_text.replace(old_ctor, new_ctor, 1)

    old_empty = "    FSACCESS_CLASS::emptydirlocal(oldUserStorageDirectory);"
    new_empty = """#ifdef __ANDROID__
    if (AndroidFileSystemAccess::isFileWrapperActive(mFilesystem.get()))
    {
        AndroidFileSystemAccess::emptydirlocal(oldUserStorageDirectory);
    }
    else
    {
        LinuxFileSystemAccess::emptydirlocal(oldUserStorageDirectory);
    }
#else
    FSACCESS_CLASS::emptydirlocal(oldUserStorageDirectory);
#endif"""
    assert old_empty in fs_text, "Missing FileStorage emptydirlocal pattern"
    fs_text = fs_text.replace(old_empty, new_empty, 1)
    fs_path.write_text(fs_text)

impl_path = sdk / "src/megaapi_impl.cpp"
impl_text = impl_path.read_text()
if "MEGABRIDGE_HTTP_FIXES" not in impl_text:
    old_range_hdr = """    if (Utils::startswith(at, "Range"))"""
    new_range_hdr = """    // MEGABRIDGE_HTTP_FIXES
    if (httpctx->lastheader == "range")"""
    assert old_range_hdr in impl_text, "Missing HTTP Range header check"
    impl_text = impl_text.replace(old_range_hdr, new_range_hdr, 1)

    old_range_val = """        if (Utils::startswith(at, "bytes=") && ((index = value.find_first_of('-')) != string::npos))"""
    new_range_val = """        if (Utils::startswith(value.c_str(), "bytes=") && ((index = value.find_first_of('-')) != string::npos))"""
    assert old_range_val in impl_text, "Missing HTTP Range value check"
    impl_text = impl_text.replace(old_range_val, new_range_val, 1)

    old_link = """        else
        {
            web << "<a href=\\"./" << webdavurlescape(node->getName()) << "/"
                << webdavurlescape(child->getName());
        }"""
    new_link = """        else if (httpctx->path == "/")
        {
            char* rootHandle = node->getBase64Handle();
            web << "<a href=\\"/" << rootHandle << "/" << webdavurlescape(node->getName()) << "/"
                << webdavurlescape(child->getName());
            delete[] rootHandle;
        }
        else if (!httpctx->path.empty() && httpctx->path.back() == '/')
        {
            web << "<a href=\\"./" << webdavurlescape(child->getName());
        }
        else
        {
            web << "<a href=\\"./" << webdavurlescape(node->getName()) << "/"
                << webdavurlescape(child->getName());
        }"""
    assert old_link in impl_text, "Missing getResponseForNode link pattern"
    impl_text = impl_text.replace(old_link, new_link, 1)
    impl_path.write_text(impl_text)
PY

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
