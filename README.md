# NETSHIELD

NETSHIELD is an Android network-diagnostics and privacy-helper prototype with a small Rust core.

## Features
- Wi-Fi signal reading when Android makes the value available.
- System DNS lookup timing.
- TCP connection latency measurement.
- A bounded HTTPS download test (up to 512 KiB) with an approximate Mbps result.
- Shortcuts to Android Private DNS and Data Saver settings.
- A heuristic connection estimate calculated by Rust through JNI, with a Kotlin fallback.
- Network checks run off the UI thread with connection/read timeouts.
- GitHub Actions builds debug APKs for arm64-v8a, armeabi-v7a and x86_64.

## Privacy and limitations
The download test transfers up to 512 KiB from Cloudflare's public speed-test endpoint when the user runs a check. It is not a continuous background test. Android settings shortcuts open system settings; NETSHIELD does not silently change device-wide DNS or data-saving policies.

NETSHIELD does not create invisible or disguised traffic. It does not hide destination IP addresses or connection metadata from a network provider, and it does not implement a VPN, proxy, packet tunnel, firewall, or censorship-bypass transport. Those capabilities require a separately designed and audited network transport and, for a remote exit, a server. This app cannot boost physical Wi-Fi signal or guarantee faster internet.

The score is a rough diagnostic heuristic, not a network benchmark or guarantee. A single small download test may differ from actual browsing or large downloads.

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
The app requests Internet access for DNS and speed diagnostics and Wi-Fi state access for signal information. It does not request location, contacts, files, or accessibility permissions. Android may hide Wi-Fi details depending on OS version and privacy settings.
