package com.app.finnote.util

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import com.app.finnote.data.DataStore

/** Single entry point for FinNote's light/dark choice. Persisted in DataStore preferences. */
object ThemeManager {
    fun delegateFor(mode: String): Int = when (mode) {
        DataStore.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
        DataStore.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    fun apply(mode: String) {
        AppCompatDelegate.setDefaultNightMode(delegateFor(mode))
    }

    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
}
