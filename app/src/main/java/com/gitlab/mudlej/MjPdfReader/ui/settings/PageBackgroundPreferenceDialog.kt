// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.Context
import android.content.DialogInterface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.PageBackgroundMode
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.ui.reader.controls.PdfThemeController
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

fun showPageBackgroundPreferenceDialog(
    context: Context,
    preferences: Preferences,
    onSaved: () -> Unit,
) {
    val view = LayoutInflater.from(context).inflate(R.layout.dialog_page_background, null)
    val modeGroup = view.findViewById<RadioGroup>(R.id.page_background_mode)
    val swatchRow = view.findViewById<LinearLayout>(R.id.page_background_swatches)
    val preview = view.findViewById<View>(R.id.page_background_preview)
    val hexLayout = view.findViewById<TextInputLayout>(R.id.page_background_hex_layout)
    val hexInput = view.findViewById<TextInputEditText>(R.id.page_background_hex)
    val moreColors = view.findViewById<TextView>(R.id.page_background_more_colors)
    val advancedSection = view.findViewById<View>(R.id.page_background_advanced)
    val followPdfButton = view.findViewById<View>(R.id.page_background_follow_pdf)
    val hueSlider = view.findViewById<Slider>(R.id.page_background_hue)
    val saturationSlider = view.findViewById<Slider>(R.id.page_background_saturation)
    val lightnessSlider = view.findViewById<Slider>(R.id.page_background_lightness)

    val outlineColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOutline)
    val selectedColor = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary)
    val previewDrawable = GradientDrawable().apply {
        cornerRadius = context.dp(8).toFloat()
        setStroke(context.dp(1), outlineColor)
    }
    preview.background = previewDrawable

    var updatingText = false
    val swatchViews = pageBackgroundSwatches.map { color ->
        View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
            contentDescription = formatHexColor(color)
            layoutParams = LinearLayout.LayoutParams(0, context.dp(32), 1f).apply {
                marginEnd = context.dp(8)
            }
        }
    }

    fun showColor(color: Int?) {
        previewDrawable.setColor(color ?: 0)
        swatchViews.forEachIndexed { index, swatch ->
            val selected = pageBackgroundSwatches[index] == color
            (swatch.background as GradientDrawable).setStroke(
                context.dp(if (selected) 3 else 1),
                if (selected) selectedColor else outlineColor,
            )
        }
    }

    var updatingSliders = false
    fun setSliders(color: Int) {
        val hsl = colorToHsl(color)
        updatingSliders = true
        hueSlider.value = hsl.hue.toFloat()
        saturationSlider.value = hsl.saturation.toFloat()
        lightnessSlider.value = hsl.lightness.toFloat()
        updatingSliders = false
    }

    fun setHexText(color: Int, syncSliders: Boolean = true) {
        updatingText = true
        hexInput.setText(formatHexColor(color))
        hexInput.setSelection(hexInput.text?.length ?: 0)
        updatingText = false
        hexLayout.error = null
        showColor(color)
        if (syncSliders) setSliders(color)
    }

    val modeButtons = mapOf(
        PageBackgroundMode.APP_THEME to R.id.page_background_follow_app,
        PageBackgroundMode.PDF_THEME to R.id.page_background_follow_pdf,
        PageBackgroundMode.CUSTOM to R.id.page_background_custom,
    )

    fun setMode(mode: PageBackgroundMode) {
        modeGroup.check(modeButtons.getValue(mode))
    }

    fun checkedMode(): PageBackgroundMode {
        return modeButtons.entries.first { it.value == modeGroup.checkedRadioButtonId }.key
    }

    fun setAdvancedExpanded(expand: Boolean) {
        advancedSection.visibility = if (expand) View.VISIBLE else View.GONE
        moreColors.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, if (expand) R.drawable.ic_small_arrow_up else R.drawable.ic_small_arrow_down, 0,
        )
    }

    swatchViews.forEachIndexed { index, swatch ->
        swatch.setOnClickListener {
            setHexText(pageBackgroundSwatches[index])
            setMode(PageBackgroundMode.CUSTOM)
        }
        swatchRow.addView(swatch)
    }
    hexInput.doAfterTextChanged { text ->
        if (updatingText) return@doAfterTextChanged
        hexLayout.error = null
        val color = parseHexColor(text?.toString().orEmpty())
        showColor(color)
        if (color != null) setSliders(color)
        setMode(PageBackgroundMode.CUSTOM)
    }

    val onSliderChange = Slider.OnChangeListener { _, _, fromUser ->
        if (!fromUser || updatingSliders) return@OnChangeListener
        val color = hslToColor(
            Hsl(hueSlider.value.toInt(), saturationSlider.value.toInt(), lightnessSlider.value.toInt())
        )
        setHexText(color, syncSliders = false)
        setMode(PageBackgroundMode.CUSTOM)
    }
    listOf(hueSlider, saturationSlider, lightnessSlider).forEach { it.addOnChangeListener(onSliderChange) }

    moreColors.setOnClickListener {
        setAdvancedExpanded(advancedSection.visibility != View.VISIBLE)
    }

    val savedMode = preferences.getPageBackgroundMode()
    val savedColor = preferences.getPageBackgroundColor()
    followPdfButton.visibility = if (
        savedMode == PageBackgroundMode.PDF_THEME || PdfThemeController.pageThemesDiffer(context, preferences)
    ) View.VISIBLE else View.GONE
    setMode(savedMode)
    setHexText(savedColor)
    setAdvancedExpanded(savedMode == PageBackgroundMode.CUSTOM && savedColor !in pageBackgroundSwatches)

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.page_background_title)
        .setView(view)
        .setPositiveButton(R.string.apply, null)
        .setNegativeButton(R.string.cancel, null)
        .setNeutralButton(R.string.reset, null)
        .create()

    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val color = parseHexColor(hexInput.text?.toString().orEmpty())
            val mode = checkedMode()
            if (mode == PageBackgroundMode.CUSTOM && color == null) {
                setAdvancedExpanded(true)
                hexLayout.error = context.getString(R.string.page_background_invalid)
                return@setOnClickListener
            }
            preferences.setPageBackground(mode, color ?: savedColor)
            onSaved()
            dialog.dismiss()
        }
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
            setHexText(Preferences.pageBackgroundColorDefault)
            setMode(PageBackgroundMode.valueOf(Preferences.pageBackgroundModeDefault))
        }
    }
    dialog.show()
}

private fun Context.dp(value: Int): Int {
    return (value * resources.displayMetrics.density).toInt()
}
