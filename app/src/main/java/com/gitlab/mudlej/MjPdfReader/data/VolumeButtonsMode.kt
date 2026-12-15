// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.data

import androidx.annotation.StringRes
import com.gitlab.mudlej.MjPdfReader.R

const val volumeButtonsPreferenceKey = "volumeButtons"

enum class VolumeButtonsMode(@StringRes val labelRes: Int, @StringRes val briefRes: Int) {
    OFF(R.string.volume_buttons_off, R.string.volume_buttons_off_brief),
    TURN_PAGES(R.string.volume_buttons_turn_pages, R.string.volume_buttons_turn_pages_brief),
    SCROLL_BY_SCREEN(R.string.volume_buttons_scroll_by_screen, R.string.volume_buttons_scroll_by_screen_brief),
}

fun Preferences.getVolumeButtonsMode(): VolumeButtonsMode = when {
    !getTurnPageByVolumeButtons() -> VolumeButtonsMode.OFF
    getVolumeButtonsScrollByScreen() -> VolumeButtonsMode.SCROLL_BY_SCREEN
    else -> VolumeButtonsMode.TURN_PAGES
}

fun Preferences.setVolumeButtonsMode(mode: VolumeButtonsMode) {
    setTurnPageByVolumeButtons(mode != VolumeButtonsMode.OFF)
    setVolumeButtonsScrollByScreen(mode == VolumeButtonsMode.SCROLL_BY_SCREEN)
}
