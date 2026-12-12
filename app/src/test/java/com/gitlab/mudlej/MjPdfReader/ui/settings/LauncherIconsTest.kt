// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.support.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconsTest {

    private fun apply(chosen: LauncherIcon, states: MutableMap<LauncherIcon, Int>) {
        componentStates(chosen).forEach { (icon, state) -> states[icon] = state }
    }

    @Test fun freshInstallShowsTheCurrentIcon() {
        assertEquals(LauncherIcon.CURRENT, selectedIcon { COMPONENT_ENABLED_STATE_DEFAULT })
    }

    @Test fun everyIconCanBeChosenAndReadBack() {
        LauncherIcon.entries.forEach { chosen ->
            val states = LauncherIcon.entries.associateWith { COMPONENT_ENABLED_STATE_DEFAULT }.toMutableMap()
            apply(chosen, states)
            assertEquals(chosen, selectedIcon { states.getValue(it) })
        }
    }

    @Test fun exactlyOneLauncherEntryIsEnabledAfterEveryChoice() {
        val states = LauncherIcon.entries.associateWith { COMPONENT_ENABLED_STATE_DEFAULT }.toMutableMap()
        listOf(LauncherIcon.VERSION_1, LauncherIcon.VERSION_3_2, LauncherIcon.CURRENT, LauncherIcon.VERSION_2).forEach { chosen ->
            apply(chosen, states)
            val enabled = LauncherIcon.entries.filter { icon ->
                val state = states.getValue(icon)
                state == COMPONENT_ENABLED_STATE_ENABLED || (state == COMPONENT_ENABLED_STATE_DEFAULT && icon.enabledByDefault)
            }
            assertEquals(listOf(chosen), enabled)
        }
    }

    @Test fun choosingTheCurrentIconRestoresTheManifestDefaults() {
        assertTrue(componentStates(LauncherIcon.CURRENT).all { it.second == COMPONENT_ENABLED_STATE_DEFAULT })
    }

    @Test fun theChosenEntryIsEnabledBeforeAnyOtherIsDisabled() {
        val states = componentStates(LauncherIcon.VERSION_3_0)
        assertEquals(LauncherIcon.VERSION_3_0 to COMPONENT_ENABLED_STATE_ENABLED, states.first())
        assertEquals(LauncherIcon.CURRENT to COMPONENT_ENABLED_STATE_DISABLED, states.first { it.first == LauncherIcon.CURRENT })
    }

    @Test fun anOldIconWinsWhenAnInterruptedSwitchLeftTwoEntriesEnabled() {
        val selected = selectedIcon { icon ->
            if (icon == LauncherIcon.VERSION_2) COMPONENT_ENABLED_STATE_ENABLED else COMPONENT_ENABLED_STATE_DEFAULT
        }
        assertEquals(LauncherIcon.VERSION_2, selected)
    }

    @Test fun everyIconHasItsOwnLauncherEntry() {
        val aliases = LauncherIcon.entries.map { it.aliasName }
        assertEquals(aliases.size, aliases.toSet().size)
    }

    @Test fun theSettingIsListedOnlyWhereLauncherIconsCanChange() {
        val preferences = Preferences(InMemorySharedPreferences())
        val withIcons = SettingsEntryProvider(preferences, launcherIconsAvailable = true).entries()
        val withoutIcons = SettingsEntryProvider(preferences, launcherIconsAvailable = false).entries()
        assertTrue(withIcons.any { it.titleRes == R.string.app_icon_title })
        assertFalse(withoutIcons.any { it.titleRes == R.string.app_icon_title })
    }

    @Test fun onlyLeavingTheCurrentIconClosesTheApp() {
        assertTrue(switchClosesApp(LauncherIcon.CURRENT, LauncherIcon.VERSION_2, launchedFromCurrent = true))
        assertFalse(switchClosesApp(LauncherIcon.CURRENT, LauncherIcon.CURRENT, launchedFromCurrent = true))
        assertFalse(switchClosesApp(LauncherIcon.VERSION_2, LauncherIcon.VERSION_3_0, launchedFromCurrent = true))
        assertFalse(switchClosesApp(LauncherIcon.VERSION_2, LauncherIcon.CURRENT, launchedFromCurrent = true))
    }

    @Test fun aWindowOpenedAnotherWayStaysOpen() {
        assertFalse(switchClosesApp(LauncherIcon.CURRENT, LauncherIcon.VERSION_2, launchedFromCurrent = false))
    }

    @Test fun theAppIsLeftWhenItsLastActivityStops() {
        val visits = AppVisits()
        visits.started()
        visits.started()
        assertFalse(visits.stopped(changingConfigurations = false))
        assertTrue(visits.stopped(changingConfigurations = false))
    }

    @Test fun aRotationIsNotLeavingTheApp() {
        val visits = AppVisits()
        visits.started()
        assertFalse(visits.stopped(changingConfigurations = true))
        visits.started()
        assertTrue(visits.stopped(changingConfigurations = false))
    }
}
