<div align="center">

<img src="docs/logo.png" width="128" alt="BladeMate app icon">

# BladeMate

**The companion app your OneBlade deserves.**
Fast, beautiful and private. Knows when your blade is done, remembers every shave and never asks for an account.

![Android 8+](https://img.shields.io/badge/Android-8%2B-C8EF36?style=flat-square&labelColor=14181A)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-C8EF36?style=flat-square&labelColor=14181A)
![License](https://img.shields.io/badge/License-MIT-C8EF36?style=flat-square&labelColor=14181A)
![No internet](https://img.shields.io/badge/Internet%20access-none-C8EF36?style=flat-square&labelColor=14181A)

[**Download APK**](../../releases/latest) · [Features](#features) · [Devices](#supported-devices) · [Privacy](#privacy) · [Deutsch](README.de.md)

</div>

---

## Why BladeMate?

| | |
|---|---|
| **Everything at a glance** | Battery, shaves left, blade life and your last shave on a single page. |
| **No account** | Install, pick your device, done. |
| **Works offline** | The app has no internet permission. Your data cannot leave your phone on its own. |
| **Small** | The download is about 3 MB. |
| **Works without Bluetooth too** | Log a shave with one tap, with the same history, Blade AI and reminders. |
| **Yours to shape** | Move and hide cards, pick widget shapes, colours and styles. |
| **Open source** | Read the code, change it, add your device or your language. |

## Features

### Blade AI
Estimates how long each blade will last, entirely on your phone. It learns from your shaving time, your ratings, the readings of a connected device and from when you replaced earlier blades. Rarely used blades age too, so it never goes past the recommended four months for blades and 24 months for shaving heads.

### Several blades, several devices
Use one blade for your face and another for your body, and pick the next one before you step into the shower. Own more than one device? Hold the middle icon in the navigation bar and it grows into a device menu.

### Recap after every shave
Duration, speed and motion with a short verdict. Speed and motion are measured live while the app is open and connected.

### Guided shave
Walks you through cheeks, jaw, chin, upper lip and edges, step by step, timed to your usual shave.

### History that stays readable
A monthly calendar shows when you shaved. Tap a day to open a shave or add a missing one. BladeMate finds your rhythm and predicts your next shave.

### Widgets that fit your phone
Five widgets in eight shapes, resizable from tiny to full width. They detect your system and adapt to One UI, Pixel, Nothing OS, HyperOS and ColorOS.

![BladeMate widgets in five system styles](docs/widgets_en.png)

### And more
- Quick settings tile to start or log a shave
- Mirror with light and zoom, plus photos to compare
- Reminders that follow your own rhythm, with buttons right in the notification
- Import of shaving data, backup and spreadsheet export
- Light and dark mode, colours that match your device
- English and German
- A short visual tour through the app

## Supported devices

| Device | Connects via Bluetooth | Status |
|---|---|---|
| OneBlade 360 Connected (QP45, QP46) | yes | identifiers documented for the QP4530 |
| OneBlade Pro 360 Connected (QP74, QP76) | yes | not tested yet |
| Shaver 7000, 8000, 9000, i9000 with Bluetooth | yes | not tested yet |
| OneBlade, OneBlade 360, OneBlade Pro, Intimate, First Shave | no | log shaves with one tap |
| Beard, body and hair trimmers, multigroomers | no | log shaves with one tap |

Bluetooth support is young. If something doesn't work with your model, please [open an issue](../../issues).

## Install

1. Download the APK from the [latest release](../../releases/latest)
2. Open it on your phone and allow installing from this source
3. Follow the setup, it takes less than a minute

Before connecting, close the official app. The device remembers only one phone at a time.

## Privacy

- No internet permission, no analytics, no ads, no account
- Shaves, photos and settings are stored only on your phone
- The camera is used only for the mirror, and pictures are taken only when you press the shutter
- Backups are created only when you ask for them, in a place you choose

## Build it yourself

```bash
git clone https://github.com/Ein-fachLukas/BladeMate.git
```

Open the folder in Android Studio, wait for the Gradle sync, connect a phone and press Run. Bluetooth and camera need a real device.

| Folder | Contents |
|---|---|
| `data/` | storage, device catalogue, Blade AI, import, habits, languages |
| `ble/` | Bluetooth identifiers and connection |
| `ui/` | interface in Jetpack Compose |
| `widget/` | widget renderer, providers, settings, quick settings tile |
| `remind/` | reminders |

Run the unit tests with `./gradlew test`.

## Contributing

Ideas, bug reports and pull requests are welcome.

- **Your device:** include the log from More → your device → Diagnostics. Remove Bluetooth addresses and serial numbers first.
- **Your language:** copy the table in `data/English.kt`, translate it and register it in `data/Lang.kt`.

## Legal

The original code is open source under the [MIT licence](LICENSE). It does not cover the device pictures and trademarks of Philips or the third-party parts listed below.

BladeMate is an independent project. It is not made by, affiliated with or endorsed by Philips. Philips and OneBlade are trademarks of Koninklijke Philips N.V. The device pictures (`device_*.webp`, `widget_preview_*.webp`, `docs/widgets*.png` and app screenshots) show Philips products, the rights belong to Philips.

Bluetooth identifiers from [philips_shaver](https://github.com/mtheli/philips_shaver) (MIT), Figtree typeface (OFL), Lucide icons (ISC), Haze (Apache 2.0). Licence texts for the first three are in [`lizenzen/`](lizenzen).

<sub>This app was built with AI.</sub>
