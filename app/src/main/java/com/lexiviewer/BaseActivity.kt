package com.lexiviewer

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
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
        if (isBlack) setTheme(R.style.AppTheme_Black)
        super.onCreate(savedInstanceState)
    }

    val isDark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val isBlack: Boolean
        get() = themeMode == THEME_BLACK || (themeMode == THEME_SYSTEM_BLACK && isDark)

    /** A colour from the current theme, e.g. R.attr.appSurface. */
    fun themeColor(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}
