// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import com.gitlab.mudlej.MjPdfReader.R
import com.google.android.material.color.MaterialColors

internal class PageToneColors private constructor(val accent: Int, val onAccent: Int) {

    companion object {
        fun of(context: Context, darkPages: Boolean): PageToneColors {
            val pageTone = Configuration(context.resources.configuration).apply {
                val night = if (darkPages) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            }
            val themed = ContextThemeWrapper(context, R.style.Theme_App).apply { applyOverrideConfiguration(pageTone) }
            return PageToneColors(
                MaterialColors.getColor(themed, androidx.appcompat.R.attr.colorPrimary, 0),
                MaterialColors.getColor(themed, com.google.android.material.R.attr.colorOnPrimary, 0),
            )
        }
    }
}
