// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.input

import android.view.KeyEvent
import com.gitlab.mudlej.MjPdfReader.ui.reader.DocumentState
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.databinding.ActivityMainBinding

class VolumeKeyPager(
    private val binding: ActivityMainBinding,
    private val pdf: DocumentState,
    private val pref: Preferences,
) {

    fun handleKeyDown(keyCode: Int): Boolean {
        if (!pref.getTurnPageByVolumeButtons()) {
            return false
        }
        if (pref.getVolumeButtonsScrollByScreen() && !binding.pdfView.isPageSnap()) {
            return when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    scroll(-SCREEN_STEP_FRACTION)
                    true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    scroll(SCREEN_STEP_FRACTION)
                    true
                }
                else -> false
            }
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                binding.pdfView.jumpTo(binding.pdfView.getPageAfterRowStep(pdf.pageNumber, 1))
                true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                binding.pdfView.jumpTo(binding.pdfView.getPageAfterRowStep(pdf.pageNumber, -1))
                true
            }
            else -> false
        }
    }

    private fun scroll(fraction: Float) {
        val step = fraction * if (binding.pdfView.isSwipeVertical()) binding.pdfView.height else binding.pdfView.width
        if (binding.pdfView.isSwipeVertical()) {
            binding.pdfView.moveRelativeTo(0f, step)
        } else {
            binding.pdfView.moveRelativeTo(if (binding.pdfView.isHorizontalReadingDirectionRtl) -step else step, 0f)
        }
        binding.pdfView.loadPages()
    }

    private companion object {
        const val SCREEN_STEP_FRACTION = 0.9f
    }
}
