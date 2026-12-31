# NETSHIELD

NETSHIELD is an Android network-diagnostics and privacy-helper prototype with a small Rust core.

## Features
- Wi-Fi signal reading when Android makes the value available.
- System DNS lookup timing.
- A separate encrypted DNS-over-HTTPS (DoH) test against Cloudflare.
- Shortcut to Android's Private DNS settings (Android 9+).
- A heuristic connection estimate calculated by Rust through JNI, with a Kotlin fallback.
- Bounded DNS/HTTPS timeouts; network checks run off the UI thread.
- GitHub Actions builds debug APKs for arm64-v8a, armeabi-v7a and x86_64.

## Privacy and limitations
The DoH check is only a test request for `example.com`. It does **not** change DNS for the whole phone or other apps. To configure device-wide encrypted DNS, use Android's Private DNS settings and choose a trusted provider. The provider you choose can still see DNS queries.

NETSHIELD does not create invisible or disguised traffic. It does not hide destination IP addresses or connection metadata from a network provider, and it does not implement a VPN, proxy, packet tunnel, firewall, or censorship-bypass transport. Those capabilities require a separately designed and audited network transport and, for a remote exit, a server. This app cannot boost physical Wi-Fi signal or guarantee faster internet.

The diagnostic score is a rough indicator based on Wi-Fi RSSI availability and one DNS lookup. It is not a speed test, throughput measurement, or guarantee.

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
The app requests Internet access for DNS/DoH diagnostics and Wi-Fi state access for signal information. It does not request location, contacts, files, or accessibility permissions. Android may hide Wi-Fi details depending on OS version and privacy settings.
