# MegaBridge (early development)

An Android MEGA client started from the official MEGA SDK Android example at SDK commit `6b382d59be1034037ff7db03b0f3b75633af1c05`. This is a work in progress, not a finished or verified app. No APK is included.

## Current source

The upstream example supplies account login and browsing of the cloud drive. This project adds source for creating folders, renaming nodes, moving nodes to the rubbish bin, and viewing account storage and transfer usage where the SDK reports it. Kotlin compilation against generated SDK bindings has passed; the app has not yet been exercised on a device. The inherited example does not yet support two-factor login or persistent sessions.

The example's application key is inherited for development only; check MEGA's developer requirements and use your own application identification when distributing an app. Passwords and link keys must never be logged. Backups are disabled in the example manifest.

## Still to implement

- Open MEGA file and folder links, both in the app and through Android's link handling. Browse public folders without logging in; support public links alongside an account without replacing its session.
- Guest downloads, image and video viewing, and a transfer queue with progress, cancellation, quota errors, and Android background execution.
- Bookmarks and history in app-private storage, with explicit export. Links can contain decryption keys: protect these records and warn when exporting them. Support clearing history and deleting bookmarks.
- Account-only actions such as generating and managing share links, with ownership and permissions checked against the SDK rather than inferred from login alone. Public link browsing stays read-only.
- The SDK's WebDAV and FTP servers, including Android foreground service lifecycle, stop controls and a default loopback-only listener. LAN access should be opt-in and explain its authentication and transport protections. Native servers must be evaluated before exposing them on a network.
- Guest quota status per IP when MEGA exposes it. The SDK's free-quota estimate concerns selected transfers and is a status, not a universal exact remaining-byte counter. Account mode should report the account's storage and transfer balances when available; distinguish unavailable or variable values from zero.
- MFA, persistence, uploads, downloads and other SDK/MEGAcmd features. This project does not yet provide full SDK or MEGAcmd feature parity.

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

The full native SDK and APK build has not yet been validated end-to-end. Android and native tools used for development in this workspace are staged temporarily under `/tmp`; a normal checkout needs the prerequisites above. A successful Kotlin compile alone does not establish that the added actions work on a device.

## Sources and license

The starting Android sample and SDK are from [MEGA SDK](https://github.com/meganz/sdk), distributed under the license in [MEGA-SDK-LICENSE](MEGA-SDK-LICENSE). The Java wrappers used by the sample expose common operations; the lower-level generated bindings include server APIs when built with libuv.
