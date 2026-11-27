package com.example.data.model

enum class ThemeMode {
    DARK,
    LIGHT,
    HIGH_CONTRAST;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}
