// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.data

import com.gitlab.mudlej.MjPdfReader.support.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeButtonsModeTest {

    @Test fun aFreshInstallLeavesTheVolumeButtonsAlone() {
        assertEquals(VolumeButtonsMode.OFF, Preferences(InMemorySharedPreferences()).getVolumeButtonsMode())
    }

    @Test fun theStoredSwitchesOfEarlierVersionsKeepTheirMeaning() {
        val stored = mapOf(
            (false to false) to VolumeButtonsMode.OFF,
            (false to true) to VolumeButtonsMode.OFF,
            (true to false) to VolumeButtonsMode.TURN_PAGES,
            (true to true) to VolumeButtonsMode.SCROLL_BY_SCREEN,
        )
        for ((switches, mode) in stored) {
            val preferences = Preferences(InMemorySharedPreferences(mapOf(
                Preferences.turnPageByVolumeButtonsKey to switches.first,
                Preferences.volumeButtonsScrollByScreenKey to switches.second,
            )))

            assertEquals("$switches", mode, preferences.getVolumeButtonsMode())
        }
    }

    @Test fun everyModeReplacesBothStoredSwitchesAndRoundTrips() {
        val expected = mapOf(
            VolumeButtonsMode.OFF to (false to false),
            VolumeButtonsMode.TURN_PAGES to (true to false),
            VolumeButtonsMode.SCROLL_BY_SCREEN to (true to true),
        )
        for (mode in VolumeButtonsMode.entries) {
            for (start in listOf(false to true, true to true, true to false)) {
                val preferences = Preferences(InMemorySharedPreferences(mapOf(
                    Preferences.turnPageByVolumeButtonsKey to start.first,
                    Preferences.volumeButtonsScrollByScreenKey to start.second,
                )))

                preferences.setVolumeButtonsMode(mode)

                assertEquals(mode, preferences.getVolumeButtonsMode())
                assertEquals(
                    "$mode from $start",
                    expected.getValue(mode),
                    preferences.getTurnPageByVolumeButtons() to preferences.getVolumeButtonsScrollByScreen(),
                )
            }
        }
    }
}
