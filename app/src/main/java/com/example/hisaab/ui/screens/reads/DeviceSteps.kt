package com.example.hisaab.ui.screens.reads

data class DeviceSteps(val title: String, val steps: List<String>)

/** Phone-specific steps for letting Android keep reading in the background. Menu names differ, so these are examples. */
fun deviceStepsFor(manufacturer: String): DeviceSteps = when (manufacturer.lowercase()) {
    "samsung" -> DeviceSteps(
        "Samsung",
        listOf("Settings, then Battery", "Background usage limits", "Never auto sleeping apps", "Tap + and add Hisaab"),
    )
    "xiaomi", "redmi", "poco" -> DeviceSteps(
        "Xiaomi",
        listOf("Settings, Apps, Manage apps, Hisaab", "Turn on Autostart", "Battery saver: No restrictions"),
    )
    "oppo", "realme", "oneplus" -> DeviceSteps(
        manufacturer.replaceFirstChar { it.uppercase() },
        listOf("Settings, then Battery", "App battery management, then Hisaab", "Allow background activity"),
    )
    "vivo", "iqoo" -> DeviceSteps(
        "Vivo",
        listOf("Settings, then Battery", "Background power consumption", "Hisaab: Allow"),
    )
    "huawei", "honor" -> DeviceSteps(
        manufacturer.replaceFirstChar { it.uppercase() },
        listOf("Settings, Apps, App launch", "Hisaab: turn off Manage automatically", "Turn on all three switches"),
    )
    else -> DeviceSteps(
        "On most phones",
        listOf("Settings, Apps, Hisaab", "Battery", "Unrestricted, or Don't optimise"),
    )
}
