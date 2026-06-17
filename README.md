# MFE WebView Tester

A tiny native Android app whose only job is to load a chosen URL in a **full-screen
`WebView`**, so you can test a React + Vite micro-frontend (MFE) inside a real Android
WebView — the same engine the production shell app embeds it in. Desktop Chrome and
"responsive mode" are *not* the same engine and miss WebView-specific behavior (cleartext,
cookies, viewport, hardware back, etc.).

## What it does

- **Launcher screen**: pick an environment from a dropdown, tweak the base URL and a
  path/query string, watch the **Final URL** preview update live, then tap **Load**.
- **WebView screen**: your MFE rendered in immersive full screen (no status/nav bars).
  - Hardware **back** walks the page history, then returns to the launcher.
  - Cookies + `localStorage` persist across launches.
  - Off-host links and `target="_blank"` open in the system browser.
  - Cleartext HTTP is enabled, so plain `http://` dev servers load (the #1 white-screen fix).

## Configure environments

Edit the list in
[`app/src/main/java/com/example/mfewebview/Presets.kt`](app/src/main/java/com/example/mfewebview/Presets.kt):

```kotlin
val ALL: List<Preset> = listOf(
    Preset("Local (emulator)", "http://10.0.2.2:5173"),
    Preset("LAN device", "http://192.168.1.100:5173"),
    Preset("Vercel preview", "https://your-mfe.vercel.app"),
)
```

> **Emulator → laptop localhost:** from the Android emulator, your laptop's `localhost` is
> reachable at `10.0.2.2`. So a Vite dev server at `localhost:5173` is `http://10.0.2.2:5173`.
> From a *physical* device on the same Wi-Fi, use the laptop's LAN IP instead.

## Run it

**Android Studio (recommended):**
1. `npm run dev` your MFE (note the port, e.g. 5173).
2. Open this folder in Android Studio (it'll sync Gradle and download the SDK/JDK as needed).
3. Start an emulator (API 24+) and press **Run**.
4. Pick **Local (emulator)**, optionally add a path/query, tap **Load**.

**Command line** (needs a JDK 17+ and the Android SDK):
```bash
./gradlew assembleDebug      # or gradlew.bat on Windows
```

## Tech

Kotlin · plain Views + XML · `minSdk 24` / `compileSdk 36` · AndroidX (appcompat, webkit).
