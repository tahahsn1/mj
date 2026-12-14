// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.suite.home

import android.content.Context
import android.content.res.Configuration
import android.text.TextPaint
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.databinding.ItemHomeChipRowBinding
import com.gitlab.mudlej.MjPdfReader.suite.core.DurationCategory
import com.gitlab.mudlej.MjPdfReader.suite.core.TestDuration
import com.gitlab.mudlej.MjPdfReader.suite.core.TestId
import com.gitlab.mudlej.MjPdfReader.ui.home.chipLabelAvailableWidth
import com.gitlab.mudlej.MjPdfReader.ui.home.fitChipLabel
import com.google.android.material.chip.Chip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@TestDuration(DurationCategory.SHORT)
class ChipLabelFitTest {

    @Test
    @TestId("HOME-107")
    fun labelsFitAtDoubleFontScale() {
        val result = withChipRow(fontScale = 2.0f) { binding ->
            val chips = chipsOf(binding)
            chips.forEach { chip -> fitChipLabel(chip, chip.textSize) }
            chips.map { chip ->
                val available = chipLabelAvailableWidth(chip)
                val shown = measure(chip.paint, chip.text.toString())
                Triple(chip.text.toString(), available, shown)
            }
        }

        result.forEach { (label, available, shown) ->
            assertTrue("available width for $label must be positive, was $available", available > 0)
            assertTrue("$label at 200% font scale must fit $available, measured $shown", shown <= available + 0.5f)
        }
    }

    @Test
    @TestId("HOME-108")
    fun normalFontKeepsFullSize() {
        val result = withChipRow(fontScale = 1.0f) { binding ->
            val chip = binding.chipAllFiles
            val before = chip.textSize
            fitChipLabel(chip, before)
            before to chip.textSize
        }

        assertEquals("the All Files chip keeps its text size at 100% font scale", result.first, result.second, 0.01f)
    }

    private fun <T> withChipRow(fontScale: Float, block: (ItemHomeChipRowBinding) -> T): T {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val base = instrumentation.targetContext
        val configuration = Configuration(base.resources.configuration)
        configuration.fontScale = fontScale
        val context = ContextThemeWrapper(base.createConfigurationContext(configuration), R.style.Theme_App_Home)
        var result: T? = null
        instrumentation.runOnMainSync {
            val binding = ItemHomeChipRowBinding.inflate(LayoutInflater.from(context))
            val root = binding.root
            val width = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                360f,
                context.resources.displayMetrics,
            ).toInt()
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            result = block(binding)
        }
        return requireNotNull(result)
    }

    private fun chipsOf(binding: ItemHomeChipRowBinding): List<Chip> = listOf(
        binding.chipAllFiles,
        binding.chipToRead,
        binding.chipReading,
        binding.chipOnHold,
        binding.chipCompleted,
        binding.chipAbandoned,
    )

    private fun measure(paint: TextPaint, label: String): Float = TextPaint(paint).measureText(label)
}
