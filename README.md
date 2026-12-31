# NETSHIELD

NETSHIELD is an Android network-diagnostics prototype with a small Rust core. It measures basic Wi-Fi signal information and DNS lookup timing, then displays a simple connection-quality estimate.

## Current scope
- Android app (Kotlin, min SDK 24).
- Rust native library through JNI.
- Wi-Fi RSSI and DNS lookup diagnostics.
- GitHub Actions builds Android debug APKs for arm64-v8a, armeabi-v7a and x86_64.
- Rust unit tests run in CI.

## Important limitations
This version is **not a VPN** and does not route, encrypt, accelerate, or unblock device traffic. It cannot increase physical Wi-Fi signal strength. The quality score is a heuristic for diagnostics, not a network benchmark or guarantee.

## Build
Open the project in Android Studio with Android SDK 35 and NDK 27.0.12077973, or run the GitHub Actions workflow **Build NETSHIELD APK**. The workflow uploads `NETSHIELD-debug-apk` as an artifact.

For a local Rust check:
```sh
cd rust-core
cargo test
```

For Android native builds, install `cargo-ndk` and use:
```sh
cargo ndk -t arm64-v8a -o ../app/src/main/jniLibs build --release
```

## Permissions
The app requests internet access for DNS timing and Wi-Fi state access for diagnostics. Android may return unknown Wi-Fi details depending on OS version and permission/privacy settings.

The APK workflow installs only the Android SDK platform tools, Android 35 platform/build tools, and NDK 27.0.12077973 before compiling.
