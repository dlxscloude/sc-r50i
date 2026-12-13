# sc-r50i

Lightweight, Unix-philosophy Android hardware manager for the **Anker Soundcore R50i (Model A3949)**. Strictly a dedicated hardware control utility—no media player, no background services, no bloat.

<p align="center"><img src="docs/screenshot-1.png" width="280" /> <img src="docs/screenshot-2.png" width="280" /></p>

## Architecture

- **`rust-core/` (`r50i_core` via UniFFI):** Pure, stateless packet codec (`bytes -> R50iState`, `command -> bytes`) implementing Soundcore's `0x08 0xee` / `0x09 0xff` RFCOMM protocol with wrapping checksums and 8-band DRC calculation. Compiled as `cdylib` (`opt-level = "z"`, `lto = true`, `codegen-units = 1`, `strip = true`, `panic = "abort"`).
- **`app/.../bluetooth/` (`SoundcoreBluetoothManager`):** Event-driven Classic Bluetooth RFCOMM bridge on `Dispatchers.IO`. Discovers bonded R50i earbuds, prefers the Soundcore vendor RFCOMM service (`0cf12d31-fac3-4553-bd80-d6832e7*`) with automatic 1.8s handshake fallback to standard SPP (`00001101-0000-1000-8000-00805F9B34FB`), connects on `ON_RESUME`, and closes the socket cleanly on `ON_PAUSE` for zero background battery/RAM drain.
- **`app/.../ui/` (Jetpack Compose):** Single-screen dashboard with adaptive light/dark palette (`#EDF2F4` / `#161D23`), inline Canvas/ImageVector icons, L/R battery telemetry, Find My Earbuds ring triggers, interactive 8-band Canvas EQ curve + sliders (presets + local JSON custom presets), touch gesture remapping (`1x Tap`, `2x Tap`, `Hold 2s`), and Gaming Mode / Prompt Tones switches.

## Footprint

- `libr50i_core.so`: `224 KB` (`armeabi-v7a`), `300 KB` (`arm64-v8a`)
- Release APKs (R8 + resource shrinking enabled):
  - `app-armeabi-v7a-release.apk`: `1.5 MB`
  - `app-arm64-v8a-release.apk`: `1.6 MB`
  - `app-universal-release.apk`: `2.0 MB`

## Build

Prerequisites:
- Rust toolchain with `armv7-linux-androideabi` and `aarch64-linux-android` targets + `cargo-ndk`
- JDK 17 + Android SDK Platform 35 + NDK 27+

```bash
# 1. Test Rust core, cross-compile native .so libraries, and generate UniFFI Kotlin bindings
./scripts/build-rust.sh

# 2. Run Android unit tests and assemble debug + release APKs
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Protocol & Permissions

- **Min SDK:** 26 | **Target SDK:** 35
- **Permissions:** `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (`neverForLocation`), and legacy `BLUETOOTH` / `BLUETOOTH_ADMIN` (`maxSdkVersion="30"`).
- **Commands:** `0x01 0x01` (state request/response), `0x02 0x83` (8-band EQ + DRC), `0x01 0x87` (gaming mode), `0x01 0x83` (prompt tones), `0x04 0x81` (touch remapping), `0x10 0x89` (find earbud).

## Disclaimer
This is an independent, unofficial open-source project and is not affiliated with, endorsed by, or sponsored by Anker Innovations or Soundcore. "Anker" and "Soundcore" are trademarks of their respective owners.

## License
This project is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
