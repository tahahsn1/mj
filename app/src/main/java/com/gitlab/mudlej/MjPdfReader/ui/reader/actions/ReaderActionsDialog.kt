// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.PopupMenu
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.divider.MaterialDivider

private const val COLOR_FALLBACK = 0
private const val TILE_ICON_SIZE_DP = 26
private const val TILE_HEIGHT_DP = 100
private const val TILE_CONTAINER_WIDTH_DP = 64
private const val TILE_CONTAINER_HEIGHT_DP = 52
private const val TILE_TOP_PADDING_DP = 6
private const val TILE_RIPPLE_RADIUS_DP = 18
private const val TILE_RIPPLE_ALPHA = 40
private const val MORE_BUTTON_HEIGHT_DP = 52
private const val TILE_CONTAINER_RADIUS_DP = 26
private const val TILE_VERTICAL_PADDING_DP = 10
private const val QUICK_TILE_VERTICAL_PADDING_DP = 14
private const val DISABLED_TILE_ALPHA = 0.38f
private const val TILE_LABEL_TOP_PADDING_DP = 6
private const val TILE_LABEL_HORIZONTAL_PADDING_DP = 3
private const val TILE_LABEL_TEXT_SP = 13f
private const val GRID_HORIZONTAL_PADDING_DP = 10
private const val CONTENT_TOP_PADDING_DP = 0
private const val CONTENT_BOTTOM_PADDING_DP = 12
private const val HEADER_START_PADDING_DP = 18
private const val SECTION_CARD_RADIUS_DP = 28
private const val SECTION_CARD_TOP_PADDING_DP = 6
private const val SECTION_CARD_BOTTOM_PADDING_DP = 4
private const val SECTION_CARD_SIDE_MARGIN_DP = 12
private const val SECTION_CARD_GAP_DP = 10
private const val SECTION_GRID_PADDING_DP = 2
private const val SHEET_TOP_GAP_DP = 12
private const val HEADER_END_PADDING_DP = 24
private const val HEADER_LINE_GAP_DP = 12
private const val HEADER_TOP_PADDING_DP = 10
private const val HEADER_BOTTOM_PADDING_DP = 2
private const val HEADER_TEXT_SP = 13f
private const val DIALOG_VERTICAL_INSET_DP = 16
private const val QUICK_TOP_PADDING_DP = 0
private const val QUICK_BOTTOM_PADDING_DP = 16
private const val MORE_BUTTON_HORIZONTAL_MARGIN_DP = 16
private const val MORE_BUTTON_TOP_MARGIN_DP = 6
private const val SCROLLBAR_WIDTH_DP = 8
private const val SCROLLBAR_END_INSET_DP = 4
private const val SCROLLBAR_VERTICAL_INSET_DP = 20
private const val SCROLLBAR_ALPHA = 140

data class ReaderAction(
    @StringRes val titleRes: Int,
    val iconRes: Int,
    val visible: Boolean = true,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

data class ReaderMenuSection(
    @StringRes val titleRes: Int,
    val actions: List<ReaderAction>,
)

data class ReaderMenuContent(
    val sections: List<ReaderMenuSection>,
    val quickActions: List<ReaderAction>,
    val alwaysOpenFull: Boolean,
    val setAlwaysOpenFull: (Boolean) -> Unit,
)

private class TileStyle(
    val textColor: Int,
    val iconTint: ColorStateList,
    val rippleRes: Int,
    val density: Float,
    val verticalPaddingDp: Int = TILE_VERTICAL_PADDING_DP,
)

fun showReaderActionsDialog(activity: MainActivity, content: ReaderMenuContent): android.app.Dialog {
    val density = activity.resources.displayMetrics.density
    val textColor = MaterialColors.getColor(activity, R.attr.colorOnSurface, COLOR_FALLBACK)
    val rippleValue = TypedValue().also {
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
    }
    val style = TileStyle(textColor, ColorStateList.valueOf(textColor), rippleValue.resourceId, density)

    var dismiss: () -> Unit = {}

    val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    val scroll = androidx.core.widget.NestedScrollView(activity).apply { addView(column) }
    val sheet = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(com.google.android.material.bottomsheet.BottomSheetDragHandleView(activity))
        addView(scroll)
    }
    val bottomSheet = com.google.android.material.bottomsheet.BottomSheetDialog(activity)
    val headerColor = MaterialColors.getColor(activity, R.attr.colorPrimary, COLOR_FALLBACK)

    val quickActions = content.quickActions.filter { it.visible }
    var showingAll = quickActions.isEmpty()
    val columns = menuColumns(activity)

    fun showAllSections() {
        showingAll = true
        column.removeAllViews()
        column.setPadding(0, dpToPx(CONTENT_TOP_PADDING_DP, density), 0, dpToPx(CONTENT_BOTTOM_PADDING_DP, density))
        addSections(activity, column, content.sections, columns, style, headerColor) { dismiss() }
        scroll.scrollTo(0, 0)
        bottomSheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    fun showQuickActions() {
        column.removeAllViews()
        column.setPadding(0, dpToPx(QUICK_TOP_PADDING_DP, density), 0, dpToPx(QUICK_BOTTOM_PADDING_DP, density))
        val quickStyle = TileStyle(style.textColor, style.iconTint, style.rippleRes, density, QUICK_TILE_VERTICAL_PADDING_DP)
        column.addView(buildTileGrid(activity, quickActions, columns, quickStyle, columns) { dismiss() })
        column.addView(
            MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
                setText(R.string.menu_more)
                minimumHeight = dpToPx(MORE_BUTTON_HEIGHT_DP, density)
                setIconResource(R.drawable.ic_small_arrow_down)
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_END
                setOnClickListener { showAllSections() }
                setOnLongClickListener { button ->
                    showAlwaysOpenFullPopup(button, content.alwaysOpenFull) { turnedOn ->
                        content.setAlwaysOpenFull(turnedOn)
                        if (turnedOn) {
                            showAllSections()
                        }
                    }
                    true
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                val margin = dpToPx(MORE_BUTTON_HORIZONTAL_MARGIN_DP, density)
                marginStart = margin
                marginEnd = margin
                topMargin = dpToPx(MORE_BUTTON_TOP_MARGIN_DP, density)
            },
        )
    }

    bottomSheet.setContentView(sheet)
    bottomSheet.behavior.skipCollapsed = true
    val statusBarHeight = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
        ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
    bottomSheet.behavior.maxHeight =
        activity.window.decorView.height - statusBarHeight - dpToPx(SHEET_TOP_GAP_DP, density)
    bottomSheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    if (showingAll) showAllSections() else showQuickActions()
    dismiss = { bottomSheet.dismiss() }
    bottomSheet.show()
    return bottomSheet
}

private fun showScrollbarWhenScrollable(scroll: ScrollView, density: Float) {
    scroll.isVerticalScrollBarEnabled = true
    scroll.isScrollbarFadingEnabled = false
    scroll.scrollBarSize = dpToPx(SCROLLBAR_WIDTH_DP, density)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val color = MaterialColors.getColor(scroll, com.google.android.material.R.attr.colorOnSurfaceVariant)
        scroll.verticalScrollbarThumbDrawable = InsetDrawable(
            GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(color, SCROLLBAR_ALPHA))
                cornerRadius = dpToPx(SCROLLBAR_WIDTH_DP, density) / 2f
            },
            0, dpToPx(SCROLLBAR_VERTICAL_INSET_DP, density), dpToPx(SCROLLBAR_END_INSET_DP, density),
            dpToPx(SCROLLBAR_VERTICAL_INSET_DP, density),
        )
    }
}

private fun menuColumns(activity: MainActivity): Int = activity.resources.getInteger(R.integer.reader_menu_columns)

private fun keepWithinMaxWidth(activity: MainActivity, dialog: AlertDialog, content: View, onHostResized: () -> Unit) {
    val window = dialog.window ?: return
    var maxWidth = activity.resources.getDimensionPixelSize(R.dimen.reader_menu_max_width)
    val naturalWidth = window.attributes.width
    val decor = window.decorView
    val host = activity.window.decorView
    var hostWidth = host.width
    val capBeforeDrawing = ViewTreeObserver.OnPreDrawListener {
        val cappedWidth = decor.width - (content.width - maxWidth)
        if (content.width > maxWidth && window.attributes.width != cappedWidth) {
            window.setLayout(cappedWidth, window.attributes.height)
            false
        } else {
            true
        }
    }
    val remeasureOnResize = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (host.width != hostWidth) {
            hostWidth = host.width
            maxWidth = activity.resources.getDimensionPixelSize(R.dimen.reader_menu_max_width)
            onHostResized()
            window.setLayout(naturalWidth, window.attributes.height)
        }
    }
    decor.viewTreeObserver.addOnPreDrawListener(capBeforeDrawing)
    host.addOnLayoutChangeListener(remeasureOnResize)
    dialog.setOnDismissListener {
        decor.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(capBeforeDrawing)
        host.removeOnLayoutChangeListener(remeasureOnResize)
    }
}

private fun showAlwaysOpenFullPopup(anchor: View, alwaysOpenFull: Boolean, onChanged: (Boolean) -> Unit) {
    PopupMenu(anchor.context, anchor).apply {
        menu.add(R.string.open_full_menu).apply {
            isCheckable = true
            isChecked = alwaysOpenFull
        }
        setOnMenuItemClickListener {
            onChanged(!alwaysOpenFull)
            true
        }
        show()
    }
}

private fun addSections(
    activity: MainActivity,
    column: LinearLayout,
    sections: List<ReaderMenuSection>,
    columns: Int,
    style: TileStyle,
    headerColor: Int,
    dismiss: () -> Unit,
) {
    sections.forEach { section ->
        val actions = section.actions.filter { it.visible }
        if (actions.isEmpty()) {
            return@forEach
        }
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(SECTION_CARD_RADIUS_DP, style.density).toFloat()
                setColor(
                    MaterialColors.getColor(
                        activity, com.google.android.material.R.attr.colorSurfaceContainerLowest, COLOR_FALLBACK,
                    )
                )
            }
            setPadding(0, dpToPx(SECTION_CARD_TOP_PADDING_DP, style.density), 0, dpToPx(SECTION_CARD_BOTTOM_PADDING_DP, style.density))
            addView(createSectionHeader(activity, section.titleRes, headerColor, style.density))
            addView(
                buildTileGrid(activity, actions, columns, style) { dismiss() }.apply {
                    val padding = dpToPx(SECTION_GRID_PADDING_DP, style.density)
                    setPadding(padding, 0, padding, 0)
                }
            )
        }
        column.addView(
            card,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                val side = dpToPx(SECTION_CARD_SIDE_MARGIN_DP, style.density)
                setMargins(side, 0, side, dpToPx(SECTION_CARD_GAP_DP, style.density))
            },
        )
    }
}

private fun createSectionHeader(activity: MainActivity, @StringRes titleRes: Int, color: Int, density: Float): View {
    val label = TextView(activity).apply {
        setText(titleRes)
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, HEADER_TEXT_SP)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    return LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(
            dpToPx(HEADER_START_PADDING_DP, density),
            dpToPx(HEADER_TOP_PADDING_DP, density),
            dpToPx(HEADER_END_PADDING_DP, density),
            dpToPx(HEADER_BOTTOM_PADDING_DP, density),
        )
        addView(label)
    }
}

private enum class TileTone { PLAIN, EMPHASIZED, MORE }

private fun buildTileGrid(
    activity: MainActivity,
    actions: List<ReaderAction>,
    columns: Int,
    style: TileStyle,
    emphasizedCount: Int = 0,
    trailing: View? = null,
    dismiss: () -> Unit,
): LinearLayout {
    val grid = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dpToPx(GRID_HORIZONTAL_PADDING_DP, style.density)
        setPadding(padding, 0, padding, 0)
    }
    val tiles = actions.mapIndexed { index, action ->
        buildActionTile(activity, action, style, if (index < emphasizedCount) TileTone.EMPHASIZED else TileTone.PLAIN, dismiss)
    } + listOfNotNull(trailing)
    tiles.chunked(columns).forEach { rowTiles ->
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        rowTiles.forEach { row.addView(it) }
        repeat(columns - rowTiles.size) {
            row.addView(Space(activity), LinearLayout.LayoutParams(0, 0, 1f))
        }
        grid.addView(row)
    }
    return grid
}

private fun buildActionTile(
    activity: MainActivity,
    action: ReaderAction,
    style: TileStyle,
    tone: TileTone,
    dismiss: () -> Unit,
): View {
    val containerAttr = when (tone) {
        TileTone.EMPHASIZED -> com.google.android.material.R.attr.colorPrimaryContainer
        TileTone.MORE -> R.attr.colorPrimary
        TileTone.PLAIN -> com.google.android.material.R.attr.colorSurfaceContainerHighest
    }
    val iconAttr = when (tone) {
        TileTone.EMPHASIZED -> com.google.android.material.R.attr.colorOnPrimaryContainer
        TileTone.MORE -> com.google.android.material.R.attr.colorOnPrimary
        TileTone.PLAIN -> com.google.android.material.R.attr.colorOnSurface
    }
    val iconColor = MaterialColors.getColor(activity, iconAttr, COLOR_FALLBACK)
    val iconView = ImageView(activity).apply {
        setImageDrawable(AppCompatResources.getDrawable(activity, action.iconRes))
        imageTintList = ColorStateList.valueOf(iconColor)
    }
    val iconContainer = android.widget.FrameLayout(activity).apply {
        background = GradientDrawable().apply {
            cornerRadius = dpToPx(TILE_CONTAINER_HEIGHT_DP, style.density) / 2f
            setColor(MaterialColors.getColor(activity, containerAttr, COLOR_FALLBACK))
        }
        addView(
            iconView,
            android.widget.FrameLayout.LayoutParams(
                dpToPx(TILE_ICON_SIZE_DP, style.density), dpToPx(TILE_ICON_SIZE_DP, style.density), Gravity.CENTER,
            ),
        )
    }
    val label = activity.getString(action.titleRes)
    val labelView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER_HORIZONTAL
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(style.textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TILE_LABEL_TEXT_SP)
        setLineSpacing(0f, 0.92f)
        val horizontalPadding = dpToPx(TILE_LABEL_HORIZONTAL_PADDING_DP, style.density)
        setPadding(horizontalPadding, dpToPx(TILE_LABEL_TOP_PADDING_DP, style.density), horizontalPadding, 0)
    }
    val rippleMask = GradientDrawable().apply {
        cornerRadius = dpToPx(TILE_RIPPLE_RADIUS_DP, style.density).toFloat()
        setColor(android.graphics.Color.WHITE)
    }
    return LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(0, dpToPx(TILE_HEIGHT_DP, style.density), 1f)
        setPadding(0, dpToPx(TILE_TOP_PADDING_DP, style.density), 0, 0)
        contentDescription = label
        addView(
            iconContainer,
            LinearLayout.LayoutParams(
                dpToPx(TILE_CONTAINER_WIDTH_DP, style.density), dpToPx(TILE_CONTAINER_HEIGHT_DP, style.density),
            ),
        )
        addView(labelView)
        if (action.enabled) {
            background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(ColorUtils.setAlphaComponent(style.textColor, TILE_RIPPLE_ALPHA)), null, rippleMask,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dismiss()
                action.onClick()
            }
        } else {
            alpha = DISABLED_TILE_ALPHA
            isClickable = false
            isFocusable = false
        }
    }
}

private fun dpToPx(dp: Int, density: Float): Int {
    return (dp * density + 0.5f).toInt()
}
