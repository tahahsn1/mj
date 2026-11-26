// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.navigation

import android.content.Context
import android.widget.LinearLayout

internal class StackingButtonRow(context: Context) : LinearLayout(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        orientation = HORIZONTAL
        super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightMeasureSpec)
        val bounded = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
        if (bounded && measuredWidth > MeasureSpec.getSize(widthMeasureSpec)) {
            orientation = VERTICAL
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
