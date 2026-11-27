package com.lexiviewer

import android.app.Activity
import android.content.Context
import android.content.res.Configuration

/** Applies the Light / Dark / System theme choice by setting the night mode before resources load. */
open class BaseActivity : Activity() {
    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
    }

    override fun attachBaseContext(base: Context) {
        val mode = Prefs(base).theme
        if (mode == THEME_SYSTEM) {
            super.attachBaseContext(base)
            return
        }
        val config = Configuration(base.resources.configuration)
        val night = if (mode == THEME_DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    val isDark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}
