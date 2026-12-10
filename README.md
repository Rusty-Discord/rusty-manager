<p align="center">
  <img width="160px" src="assets/logo.png">
  <h1 align="center">Rusty Manager</h1>
  <p align="center">Install and update <a href="https://github.com/dariussbezy/Rusty">Rusty</a> on Android.</p>
</p>

Rusty Manager installs Rusty, a client mod for Discord, on your phone, keeps it up to date, and keeps itself up to date. It is Android only: on iOS, install each new Rusty IPA by hand.

## Download

Get `RustyManager.apk` from the [latest release](https://github.com/dariussbezy/rusty-manager/releases/latest) and install it. Android asks you to allow installs from this source once.

Requirements: Android 9 or newer on a 64-bit ARM phone (`arm64-v8a`), the only Android build Rusty releases. Patching needs about 1 GB of free storage.

## What it does

- **Install**: downloads the Discord build that Rusty's latest release checked (`discord.json` in that release), only the parts your phone needs, and checks each part's SHA-256. It then adds Rusty's loader (`libphoenix-android-arm64.so` from the same release), signs the result with Rusty's key and installs it.
- **Update Rusty**: when a new Rusty release or a newer checked Discord build appears, the manager shows **Update** and, in the background, sends a notification. Downloaded Discord parts are kept, so a loader-only update downloads only the loader.
- **Update itself**: on start the manager checks its own latest release and offers to install it.
- **Keep your login**: Rusty APKs are always signed with Rusty's public key (`crates/patcher/keys` in the Rusty repo), so a new version installs over the old one without signing you out. The manager also keeps the extra native libraries an existing install carries, as Rusty's own updater did.

If Discord is already installed under the same package name with another signature (the official Discord, or a Rusty patched with your own key), Android cannot update it in place. The manager tells you and offers to uninstall it first. Uninstalling signs you out of Discord.

By default Rusty installs as `com.discord`, which replaces Discord. In **Settings > Customization** you can pick another package name (for example `com.discord.phoenix`) to keep the official Discord next to Rusty, and another app name.

## How it works

The patching is Rusty's own patcher, the same Rust code as `rusty-patcher.exe` and the site's in-browser patcher, built for Android and shipped in the manager as `lib/arm64-v8a/librustypatcher.so`. The manager runs it as a separate process:

```
librustypatcher.so --merge --out rusty.apk --package com.discord --loader libphoenix.so [--lib name=path]... base.apk config.arm64_v8a.apk config.<dpi>.apk config.<lang>.apk
```

It produces one merged APK, which the manager installs through Android's package installer (or Shizuku, if you choose it in Settings).

The manager reads all versions from GitHub:

| What | Where |
| --- | --- |
| Rusty loader and checked Discord build | `dariussbezy/Rusty`, latest release: `libphoenix-android-arm64.so`, `discord.json` |
| Installed Rusty version | the `phoenix-version:` marker in the installed APK's loader (`lib/arm64-v8a/libplm.so`) |
| Manager updates | `dariussbezy/rusty-manager`, latest release: `RustyManager.apk` |

## Building

CI (`.github/workflows/build.yml`) checks out Rusty at its latest release (or the `rusty_ref` input), builds the patcher with `cargo ndk -t arm64-v8a build --release -p patcher --bin patcher`, copies it to `app/src/main/jniLibs/arm64-v8a/librustypatcher.so` and runs `./gradlew assembleRelease`. A manual run with **release** checked publishes `RustyManager.apk` as release `v<version>` (`version` in `gradle.properties`).

Locally you need JDK 17+, the Android SDK, and, for the patcher, Rust with the `aarch64-linux-android` target, `cargo-ndk` and the Android NDK:

```
git clone https://github.com/dariussbezy/Rusty
cd Rusty
cargo ndk -t arm64-v8a -P 28 build --release -p patcher --bin patcher
cp target/aarch64-linux-android/release/patcher ../rusty-manager/app/src/main/jniLibs/arm64-v8a/librustypatcher.so
cd ../rusty-manager
./gradlew assembleRelease
```

Without the patcher library the APK still builds, but installing Rusty fails with a message that says so.

### Signing

Updates of the manager only install over each other when every release is signed with the same key. Set these repository secrets once: `KEYSTORE` (the keystore, base64), `KEYSTORE_PASSWORD`, `KEYSTORE_ENTRY_ALIAS`, `KEYSTORE_ENTRY_PASSWORD`. Locally, put the keystore at `app/keystore.jks` and set the same variables. Without them, release builds use the debug key.

## Credits and license

Rusty Manager is a fork of [Valenced Manager](https://github.com/Valenced/valenced-manager) by the Valenced team, itself based on the work of rushii and the Vendetta/Bunny manager authors. Its installer, settings, UI and update checker come from there; the patching is replaced with Rusty's patcher.

This project is licensed under the Open Software License 3.0, like the project it is forked from. See [LICENSE](LICENSE). The bundled patcher is part of Rusty, licensed under the EUPL-1.2.
