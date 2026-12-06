![Warsmash-Mobile-MOBA](docs/images/banner.png)

<h1 align="center">Warsmash-Mobile-MOBA</h1>

<p align="center">
  <b>Play classic DotA and custom hero-arena (AoS) maps on Android with modern touch MOBA controls — open-source and powered by your own copy of W3.</b>
</p>

<p align="center">
  <img alt="Platform: Android 8.0+ and Windows" src="https://img.shields.io/badge/platform-Android%208.0%2B%20%7C%20Windows-3DDC84?logo=android&logoColor=white">
  <img alt="Base Version: 0.5.132" src="https://img.shields.io/badge/base-v0.5.132-blue">
  <img alt="Licence: AGPL-3.0" src="https://img.shields.io/badge/licence-AGPL--3.0-orange">
  <img alt="Focus: Mobile DotA & AoS Controls" src="https://img.shields.io/badge/focus-Mobile%20MOBA%20Controls-8a2be2">
  <img alt="Game data: not included" src="https://img.shields.io/badge/game%20data-not%20included-critical">
</p>

> [!IMPORTANT]
> **No copyrighted game files are included here.** The app only contains the open-source engine and launcher.
> Maps, models, textures, sounds, and text are loaded on your device from **your own copy of W3** (1.27 MPQ, 1.31+ CASC, or extracted files).
> Please do not share or request copyrighted game data in issues or discussions. This project is independent and not affiliated with Blizzard Entertainment.

---

## Why this fork?

Traditional W3 ports play like a desktop RTS squeezed onto a touchscreen. **Warsmash-Mobile-MOBA** (a fork of [`nikoltu/W3AndroidEngine`](https://github.com/nikoltu/W3AndroidEngine), built on [`Retera/WarsmashModEngine`](https://github.com/Retera/WarsmashModEngine)) focuses on making **DotA and custom hero-arena maps feel natural on phones and tablets**:

- **Touch-first MOBA HUD** — virtual movement stick, attack & target lock, drag-to-aim skills, courier wheel, and tap-to-level `+` badges.
- **Smart Item Shop & Build Trees** — works with both **DotA** unit-sold shops and **custom AoS maps** (like *Bleach vs One Piece*) that use `(shop)` / `- <gold>` recipes, `or` alternatives, and paid upgrade steps.
- **Custom Map & Mobile Performance Work** — supports Building-patron hero selection (`Circle of Power`), 1.27 MPQ detection, FPS cap options (`Off / 30 / 60 / 120`), batched HUD rendering, faster visibility/pathfinding/collision lookups, and bug fixes for custom map timers, abilities, and freezes.

*(Upstream engine features like LAN multiplayer, save/load, and single-player campaigns still live underneath, while our development focus stays on mobile MOBA playability and custom map compatibility.)*

## Contents

- [Screenshots](#screenshots)
- [Mobile MOBA controls](#mobile-moba-controls)
- [Quick start on Android](#quick-start-on-android)
- [Feature overview](#feature-overview)
- [Building & running tests](#building--running-tests)
- [Contributing](#contributing)
- [Credits & licence](#credits--licence)

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/dota/Screenshot_2026-12-04-20-12-00-941_com.etheller.warsmash.android.jpg" alt="DotA — Base and skill level-up HUD"><br><sub>DotA — Hero spawn and skill level-up HUD</sub></td>
    <td width="50%"><img src="docs/images/screenshots/dota/Screenshot_2026-12-04-20-13-47-156_com.etheller.warsmash.android.jpg" alt="DotA — Touch ability aiming and cancel"><br><sub>DotA — Drag-to-aim ability targeting &amp; cancel</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/dota/Screenshot_2026-12-04-20-12-22-287_com.etheller.warsmash.android.jpg" alt="DotA — Item shop build tree"><br><sub>DotA — Shop build tree with away/secret-shop indicator</sub></td>
    <td width="50%"><img src="docs/images/screenshots/BleachVsOnePiece/Screenshot_2026-12-04-20-18-57-427_com.etheller.warsmash.android.jpg" alt="Bleach vs One Piece — Multi-tier recipe build tree"><br><sub>Bleach vs One Piece — Multi-tier custom shop recipe tree</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/dota/Screenshot_2026-12-04-20-13-17-993_com.etheller.warsmash.android.jpg" alt="DotA — Lane creep wave and target lock"><br><sub>DotA — River skirmish &amp; unit target lock</sub></td>
    <td width="50%"><img src="docs/images/screenshots/dota/Screenshot_2026-12-04-20-14-56-659_com.etheller.warsmash.android.jpg" alt="DotA — Courier command wheel"><br><sub>DotA — Courier quick-action wheel</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/BleachVsOnePiece/Screenshot_2026-12-04-20-17-33-184_com.etheller.warsmash.android.jpg" alt="Bleach vs One Piece — Hero arena"><br><sub>Bleach vs One Piece — Hero arena &amp; team scoreboard</sub></td>
    <td width="50%"><img src="docs/images/screenshots/BleachVsOnePiece/Screenshot_2026-12-04-20-18-37-236_com.etheller.warsmash.android.jpg" alt="Bleach vs One Piece — Spell effects and cooldowns"><br><sub>Bleach vs One Piece — Combat abilities &amp; cooldown sweep</sub></td>
  </tr>
</table>

<p align="center"><sub>Captured on Android using the player's own W3 data and custom maps; base art © Blizzard Entertainment, custom map assets © their respective creators.</sub></p>

## Mobile MOBA controls

When **Mobile Controls** and **MOBA mode** are enabled in Options, the desktop RTS console steps aside for a mobile HUD built around one hero:

| Control | How it works |
|---|---|
| **Move stick** (bottom-left) | Drag to steer your hero smoothly in any direction. |
| **Attack button** (bottom-right) | Tap to basic-attack nearby targets; tap a unit in the world to target-lock. |
| **Last Hit button** | Attacks the lowest-health enemy creep inside your attack range, so creep gold is not lost to the attack button preferring a nearby hero. |
| **Skill buttons & aim** | Tap to quick-cast, or hold and drag to aim ground/directional spells and release to fire (drag over **X** to cancel). |
| **Skill upgrades (`+`)** | When you level up, tap the **`+`** badge on a skill icon to learn or upgrade it without opening another menu. |
| **6-slot item bar & ground pickup** | Tap items to use them, long-press to drag/drop/give, or tap the floating pickup button when standing near items on the ground. |
| **Courier & TP controls** | Quick-switch to your courier or trigger courier actions (deliver, return, speed burst) and Town Portal right from the right-hand cluster. |
| **Item Shop (`$` button)** | Browse nearby base shops and away/secret shops in one overlay, see interactive component trees with owned checkmarks, **Follow** items on a side tracker, and tap **Buy next** to purchase missing parts in order. |
| **Camera look & minimap** | Swipe the upper-right area of the screen to peek around the map, or tap the top-left minimap. |
| **Layout editor** | Tap the tiles button on the left to drag every control where you want it; **Reset** puts them back and **Done** saves the layout for this profile. |

## Quick start on Android

### What you need
- **Android 8.0+** phone or tablet (`arm64-v8a`, `armeabi-v7a`, or `x86_64`).
- **Your own W3 files:** a **1.27 MPQ** install folder, a **1.31+ CASC** install, or extracted data (for 1.31+ CASC you can prepare files with [W3-Android-prep-tool](https://github.com/nikoltu/W3-Android-prep-tool)).
- **Custom maps** (such as DotA or anime AoS maps) placed in your Maps folder.

### Setup steps
1. Install the APK from [Releases](../../releases) or [build it yourself](#building--running-tests).
2. Copy your W3 game folder onto your device (if placed in `Android/data/com.veigar890.warsmash.moba/files/data`, the app finds it automatically).
3. Launch the app and pick your game data folder when prompted (granting **All files access** if stored outside the app folder).
4. In **Options**, make sure **Mobile Controls** is turned on, pick your preferred **FPS Limit** (`Off`, `30`, `60`, or `120`), open **Custom Game**, and jump into a match!

> **Tip:** To re-pick your game data folder later, long-press the app icon on your Android home screen and choose **Game data**.

## Feature overview

| Area | Status | Notes |
|---|---|---|
| Mobile MOBA HUD & touch controls | Working | Virtual stick, attack lock, drag-to-aim skills, `+` upgrades, courier wheel |
| Item shop & build trees | Working | Supports DotA unit shops plus custom `(shop)` / `- <gold>` recipes and paid combines |
| Game data loading | Working | 1.27 MPQ archives, 1.31+ CASC installs, and extracted folders/ZIPs |
| Custom AoS & hero maps | Improving | Supports building-patron hero picks (`Circle of Power`) and custom map ability fixes |
| Performance & FPS cap | Working | Selectable FPS limit (`Off`, `30`, `60`, `120`) and mobile CPU/GPU optimizations |
| LAN multiplayer & Save/Load | Working | Inherited from upstream `W3AndroidEngine` (no online Battle.net/server planned) |
| Desktop PC build (Windows) | Working | Helpful for testing maps and debugging locally |

## Building & running tests

**Requirements:** JDK 17 and Android SDK (Platform 36). Gradle wrapper (`gradlew`) is included.

**Build & install on Android:**

```bash
./gradlew android:assembleDebug
./gradlew android:installDebug
```

**Run core engine & UI unit tests:**

```bash
./gradlew core:test
```

<details>
<summary>Windows desktop launch &amp; repository layout (for developers)</summary>

1. Copy `core/assets/warsmash.ini` to `core/assets/warsmash.local.ini` and point `[DataSources]` at your local W3 folder.
2. Run:

```bash
./gradlew desktop:runGame -Pargs="-window -ini warsmash.local.ini"
```

```
core/                   shared game simulation, JASS2 interpreter, renderer, launcher, mobile MOBA UI & shop
android/                Android launcher activities, options/settings screens, AndroidManifest & resources
desktop/                Windows desktop runner (LWJGL) for quick testing
shared/ & server/       networking & LAN support
jassparser/ fdfparser/  ANTLR grammars for JASS2 scripts and FDF interfaces
resources/              engine-side scripts and UI assets
docs/images/            README banner and screenshots
```

</details>

## Contributing

This project is open source and community-driven — if you enjoy playing DotA or classic custom maps on Android, contributions are always welcome!

- **Found a bug or crash on a map?** Open an issue with the **map name & version**, your **device model**, and what happened right before the crash or freeze.
- **Want to hack on mobile UI or map compatibility?** Most MOBA HUD and shop logic lives under `core/src/com/etheller/warsmash/viewer5/handlers/w3x/ui/` (`MeleeUIMobile`, `MeleeUIMoba`, `MeleeUIMobileShop`), with JUnit tests in `core/test/`.

## Credits & licence

- **[nikoltu](https://github.com/nikoltu)** — [W3AndroidEngine](https://github.com/nikoltu/W3AndroidEngine) (Android port, launcher, LAN support).
- **[Retera](https://github.com/Retera)** and contributors — [WarsmashModEngine](https://github.com/Retera/WarsmashModEngine) (the original open-source W3 engine).
- **Libraries:** [libGDX](https://libgdx.com/) (`gdx-freetype`), LWJGL 2, ANTLR 4, Gson, Guava, Apache Commons Compress/IO, and FFmpeg (JavaCPP), [Lua](https://www.lua.org/) 5.3.6, [Eris](https://github.com/fnuecke/eris), and [musl](https://musl.libc.org/).

Licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**, matching upstream; see [`LICENSE`](LICENSE). Third-party libraries retain their respective licences.

> W3 game assets, maps, audio, and text remain the property of Blizzard Entertainment, Inc. and respective custom map authors, and are **not** included in this repository or covered by AGPL-3.0.
