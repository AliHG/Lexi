package com.lexiviewer

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.TypedValue

/**
 * Applies the theme choice: the night mode is set before resources load, and the Black (AMOLED)
 * theme is applied on top of the dark one.
 */
open class BaseActivity : Activity() {
    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        const val THEME_BLACK = 3
        const val THEME_SYSTEM_BLACK = 4 // follow the system, pure black when dark

        val THEME_NAMES = arrayOf("System default", "Light", "Dark", "Black (AMOLED)", "System, black when dark")
    }

    private var themeMode = THEME_SYSTEM

    override fun attachBaseContext(base: Context) {
        themeMode = Prefs(base).theme
        val night = when (themeMode) {
            THEME_LIGHT -> Configuration.UI_MODE_NIGHT_NO
            THEME_DARK, THEME_BLACK -> Configuration.UI_MODE_NIGHT_YES
            else -> null
        }
        if (night == null) {
            super.attachBaseContext(base)
            return
        }
        val config = Configuration(base.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Overlays on the manifest theme, before the window reads it: wallpaper colours, then black.
        if (usesWallpaperColors) theme.applyStyle(R.style.Overlay_Dynamic, true)
        if (isBlack) theme.applyStyle(R.style.Overlay_Black, true)
        super.onCreate(savedInstanceState)
    }

    val usesWallpaperColors: Boolean
        get() = Build.VERSION.SDK_INT >= 31 && Prefs(this).wallpaperColors

    val isDark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val isBlack: Boolean
        get() = themeMode == THEME_BLACK || (themeMode == THEME_SYSTEM_BLACK && isDark)

    /** CSS variables matching the current theme, so pages follow light/dark/black and wallpaper colours. */
    fun pageColorsCss(): String {
        fun hex(attr: Int) = String.format("#%06X", themeColor(attr) and 0xFFFFFF)
        val vars = linkedMapOf(
            "primary" to hex(R.attr.appPrimary),
            "on-primary" to hex(R.attr.appOnPrimary),
            "primary-container" to hex(R.attr.appPrimaryContainer),
            "on-primary-container" to hex(R.attr.appOnPrimaryContainer),
            "surface" to hex(R.attr.appSurface),
            "surface-container" to hex(R.attr.appSurfaceContainer),
            "surface-container-high" to hex(R.attr.appSurfaceContainerHigh),
            "on-surface" to hex(R.attr.appOnSurface),
            "on-surface-variant" to hex(R.attr.appOnSurfaceVariant),
            "outline" to hex(R.attr.appOutline),
            "outline-variant" to hex(R.attr.appOutlineVariant),
            "link" to hex(R.attr.appPrimary),
            "field" to if (isDark) hex(R.attr.appSurfaceContainer) else "#FFFFFF",
        )
        return ":root{" + vars.entries.joinToString("") { "--${it.key}:${it.value} !important;" } + "}"
    }

    /** A colour from the current theme, e.g. R.attr.appSurface. */
    fun themeColor(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}
