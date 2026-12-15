# MegaBridge (early development)

An Android MEGA client started from the official MEGA SDK Android example at SDK commit `6b382d59be1034037ff7db03b0f3b75633af1c05`. This is a work in progress, not a finished or verified app.

## Features

- Sign in to a free or paid account, browse its cloud drive, create folders, rename and move owned files to the rubbish bin, and create share links for owned nodes.
- Open modern and legacy MEGA file and folder links without an account. Public folders are browsed in a separate read-only session; when signed in, the account authorization is passed to the public-folder session so MEGA can apply account transfer benefits.
- Preview supported images and videos through the SDK's loopback streaming server, and download individual files with Android's save picker. Downloads use temporary app storage and require enough free space for the file; leave the app open during a transfer.
- Save bookmarks and link history in app-private storage, clear history, and export both as JSON. Exports contain link keys and should be treated like the links themselves.
- Serve account-owned folders over SDK WebDAV or FTP. Servers default to local-only access and run with a foreground notification. LAN mode listens on all interfaces and exposes unencrypted, unauthenticated access; use it only on a trusted network. FTP uses port 2121 and passive ports 20000–20019; WebDAV uses port 8080.
- Show account storage and transfer usage when reported by MEGA and request a per-file free-transfer estimate where supported. MEGA does not expose a fixed remaining byte count for all guest/IP quotas.

This is an early development build. Device playback formats depend on Android's media support. The app does not yet include full SDK or MEGAcmd feature parity, persistent account sessions, MFA login, background-resilient downloads, whole-folder download, or import of exported bookmarks. The server and public-link flows need device and network testing.

The example's application key is inherited for development only; check MEGA's developer requirements and use your own application identification when distributing an app. Passwords and link keys must never be logged. Backups are disabled in the manifest.

## Building the native SDK and app

The native build needs several gigabytes of free disk space. Install JDK 21, Android SDK with platform 36, NDK 27.1.12297006 or newer, CMake, SWIG, autotools (including `autoconf-archive`), and the dependencies described in the [upstream Android example](https://github.com/meganz/sdk/tree/6b382d59be1034037ff7db03b0f3b75633af1c05/examples/android/ExampleApp). Clone [vcpkg](https://github.com/microsoft/vcpkg) separately and set these environment variables to your own installation paths:

```sh
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
export NDK_ROOT=/path/to/android-sdk/ndk/27.1.12297006
export VCPKG_ROOT=/path/to/vcpkg
./scripts/build-mega-sdk.sh
./gradlew assembleDebug
```

Set `BUILD_ARCHS=arm64-v8a` before running the native build to limit it to that ABI; otherwise the upstream script builds multiple architectures. The script checks out the pinned SDK into `.deps/sdk`, adjusts its Android triplets to avoid incompatible host Clang module scanning in ZenLib and MediaInfo, invokes its Android build, and copies generated Java bindings and shared libraries into ignored build inputs. The SDK enables libuv by default on Android, which its HTTP/WebDAV and FTP APIs need. All generated bindings and libraries must come from the same SDK revision.

The [Android build workflow](.github/workflows/android.yml) prepares the Android SDK, NDK, vcpkg, and native bindings, then builds an ARM64 debug APK and uploads it as an Actions artifact. It runs on pushes, pull requests, or manually. This is a debug build of the incomplete app, not a signed release.

The Android workflow builds a debug APK; successful compilation does not establish that the new functionality works on a device. Debug APKs produced by different GitHub-hosted runners may use different signing keys, requiring the previous debug build to be uninstalled before installation.

## Sources and license

The starting Android sample and SDK are from [MEGA SDK](https://github.com/meganz/sdk), distributed under the license in [MEGA-SDK-LICENSE](MEGA-SDK-LICENSE). The Java wrappers used by the sample expose common operations; the lower-level generated bindings include server APIs when built with libuv.
