// Written by Mudlej. License is GPLv3.
package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.gitlab.mudlej.MjPdfReader.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDragHandleView
import com.google.android.material.color.MaterialColors

private const val COLUMNS = 2
private const val TILE_HEIGHT_DP = 60
private const val TILE_RADIUS_DP = 22
private const val TILE_GAP_DP = 4
private const val SIDE_PADDING_DP = 16
private const val RIPPLE_ALPHA = 40

fun showHomeFilterSheet(activity: AppCompatActivity, current: ListFilter, onSelected: (ListFilter) -> Unit) {
    val density = activity.resources.displayMetrics.density
    fun dp(value: Int) = (value * density + 0.5f).toInt()
    val options = listOf(
        ListFilter.ALL to R.string.home_chip_all_files,
        ListFilter.TO_READ to R.string.home_chip_to_read,
        ListFilter.READING to R.string.home_chip_reading,
        ListFilter.ON_HOLD to R.string.home_chip_on_hold,
        ListFilter.COMPLETED to R.string.home_chip_completed,
        ListFilter.ABANDONED to R.string.home_chip_abandoned,
    )
    val sheet = BottomSheetDialog(activity)
    val column = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, 0, 0, dp(24))
        addView(BottomSheetDragHandleView(activity))
        addView(
            TextView(activity).apply {
                setText(R.string.home_filter_title)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
                setPadding(dp(SIDE_PADDING_DP + TILE_GAP_DP + 4), 0, dp(SIDE_PADDING_DP), dp(14))
            }
        )
    }
    options.chunked(COLUMNS).forEach { rowOptions ->
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(SIDE_PADDING_DP), 0, dp(SIDE_PADDING_DP), 0)
        }
        rowOptions.forEach { (filter, labelRes) ->
            val selected = filter == current
            val container = MaterialColors.getColor(
                column,
                if (selected) com.google.android.material.R.attr.colorPrimaryContainer
                else com.google.android.material.R.attr.colorSurfaceContainerHighest,
            )
            val content = MaterialColors.getColor(
                column,
                if (selected) com.google.android.material.R.attr.colorOnPrimaryContainer
                else com.google.android.material.R.attr.colorOnSurface,
            )
            val shape = GradientDrawable().apply {
                cornerRadius = dp(TILE_RADIUS_DP).toFloat()
                setColor(container)
            }
            val tile = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), 0, dp(16), 0)
                background = RippleDrawable(
                    ColorStateList.valueOf(ColorUtils.setAlphaComponent(content, RIPPLE_ALPHA)), shape, shape,
                )
                isClickable = true
                isFocusable = true
                isSelected = selected
                addView(
                    TextView(activity).apply {
                        setText(labelRes)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(content)
                        maxLines = 1
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                if (selected) {
                    addView(
                        ImageView(activity).apply {
                            setImageResource(R.drawable.ic_filter_check)
                            imageTintList = ColorStateList.valueOf(content)
                        },
                        LinearLayout.LayoutParams(dp(22), dp(22)),
                    )
                }
                setOnClickListener {
                    sheet.dismiss()
                    onSelected(filter)
                }
            }
            row.addView(
                tile,
                LinearLayout.LayoutParams(0, dp(TILE_HEIGHT_DP), 1f).apply {
                    setMargins(dp(TILE_GAP_DP), dp(TILE_GAP_DP), dp(TILE_GAP_DP), dp(TILE_GAP_DP))
                },
            )
        }
        column.addView(row)
    }
    sheet.setContentView(column)
    sheet.behavior.skipCollapsed = true
    sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    sheet.show()
}
