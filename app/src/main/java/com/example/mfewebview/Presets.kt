package com.example.mfewebview

/**
 * A named base URL shown in the launcher dropdown.
 *
 * EDIT THIS LIST to match your team's environments. The [baseUrl] is what gets
 * pre-filled into the Base URL field when the preset is selected; the path/query
 * field is then appended to it.
 *
 * Notes:
 *  - From the Android emulator, the host machine's localhost is reachable at 10.0.2.2.
 *    So a Vite dev server on the laptop at localhost:5173 is http://10.0.2.2:5173 here.
 *  - From a physical device on the same Wi-Fi, use the laptop's LAN IP instead.
 */
data class Preset(val name: String, val baseUrl: String)

object Presets {
    val ALL: List<Preset> = listOf(
        Preset("Local (emulator)", "http://10.0.2.2:5173"),
        Preset("LAN device", "http://192.168.1.100:5173"),
        Preset("Vercel preview", "https://your-mfe.vercel.app"),
    )
}
