// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.content.pm.ActivityInfo
import com.gitlab.mudlej.MjPdfReader.data.BackupManager
import com.gitlab.mudlej.MjPdfReader.data.BackupSetting
import com.gitlab.mudlej.MjPdfReader.data.Preferences
import com.gitlab.mudlej.MjPdfReader.support.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullscreenMemoryTest {

    private class FakeStore(var saved: FullscreenSettings = FullscreenSettings()) : FullscreenSettingsStore {
        override var enabled = true
        override fun load() = saved
        override fun save(settings: FullscreenSettings) {
            saved = settings
        }
        override fun clear() {
            saved = FullscreenSettings()
        }
    }

    private val store = FakeStore()
    private val session = FullscreenMemorySession()
    private val memory = FullscreenMemory(store, FullscreenMemoryEntry()) { session }

    private val locked = FullscreenSettings(zoomLock = true, horizontalLock = true)

    @Test
    fun leavingWithANonDefaultItemSavesTheWholeConfiguration() {
        memory.offerOnEntry(FullscreenSettings())
        val current = FullscreenSettings(zoomLock = true, rotationLock = RotationLock.LANDSCAPE, brightness = 0.25f)
        memory.onLeave(current)
        assertEquals(current, store.saved)
    }

    @Test
    fun leavingWithEverythingAtDefaultClearsAConfigurationSavedBeforeThisEntryWhenThereWasNone() {
        memory.offerOnEntry(FullscreenSettings())
        memory.onLeave(FullscreenSettings())
        assertTrue(store.saved.isDefault)
    }

    @Test
    fun theOfferNamesOnlySavedItemsThatDifferFromTheCurrentState() {
        store.saved = FullscreenSettings(zoomLock = true, horizontalLock = true, brightness = 0.4f)
        val offer = memory.offerOnEntry(FullscreenSettings(horizontalLock = true))
        assertEquals(listOf(FullscreenSetting.ZOOM_LOCK, FullscreenSetting.BRIGHTNESS), offer)
    }

    @Test
    fun noSavedConfigurationMeansNoOffer() {
        assertEquals(emptyList<FullscreenSetting>(), memory.offerOnEntry(FullscreenSettings()))
    }

    @Test
    fun aSavedConfigurationThatMatchesTheCurrentStateIsNotOffered() {
        store.saved = locked
        assertEquals(emptyList<FullscreenSetting>(), memory.offerOnEntry(locked))
    }

    @Test
    fun restoreReturnsTheSavedConfiguration() {
        store.saved = FullscreenSettings(zoomLock = true, rotationLock = RotationLock.PORTRAIT, brightness = 0.1f)
        memory.offerOnEntry(FullscreenSettings())
        assertEquals(store.saved, memory.restore())
    }

    @Test
    fun afterRestoreLeavingAtDefaultClearsTheSavedConfiguration() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.restore()
        memory.onLeave(FullscreenSettings())
        assertTrue(store.saved.isDefault)
    }

    @Test
    fun startFreshClearsTheSavedConfiguration() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.startFresh()
        assertTrue(store.saved.isDefault)
        memory.onLeave(FullscreenSettings())
        assertTrue(store.saved.isDefault)
    }

    @Test
    fun anUnansweredOfferKeepsTheSavedConfigurationOnADefaultExit() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.onLeave(FullscreenSettings())
        assertEquals(locked, store.saved)
    }

    @Test
    fun anUnansweredOfferIsReplacedWhenTheUserLeavesWithOtherSettings() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.onLeave(FullscreenSettings(brightness = 0.7f))
        assertEquals(FullscreenSettings(brightness = 0.7f), store.saved)
    }

    @Test
    fun hideForSessionSuppressesTheOfferWithoutClearing() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.hideForSession()
        memory.onLeave(FullscreenSettings())
        assertEquals(locked, store.saved)
        assertEquals(emptyList<FullscreenSetting>(), memory.offerOnEntry(FullscreenSettings()))
        memory.onLeave(FullscreenSettings())
        assertEquals(locked, store.saved)
    }

    @Test
    fun aNewSessionOffersAgainAfterHideForSession() {
        store.saved = locked
        memory.hideForSession()
        val freshProcess = FullscreenMemory(store, FullscreenMemoryEntry()) { FullscreenMemorySession() }
        assertEquals(
            listOf(FullscreenSetting.ZOOM_LOCK, FullscreenSetting.HORIZONTAL_LOCK),
            freshProcess.offerOnEntry(FullscreenSettings()),
        )
    }

    @Test
    fun aSnapshotWhileLeavingTheReaderSavesAndALaterDefaultExitClears() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.remember(FullscreenSettings(zoomLock = true))
        assertEquals(FullscreenSettings(zoomLock = true), store.saved)
        memory.onLeave(FullscreenSettings())
        assertTrue(store.saved.isDefault)
    }

    @Test
    fun aSnapshotAtDefaultWhileTheOfferIsUnansweredKeepsTheSavedConfiguration() {
        store.saved = locked
        memory.offerOnEntry(FullscreenSettings())
        memory.remember(FullscreenSettings())
        assertEquals(locked, store.saved)
    }

    @Test
    fun anEntryWithoutAnOfferKeepsTheSavedConfigurationOnADefaultExit() {
        store.saved = locked
        memory.onLeave(FullscreenSettings())
        assertEquals(locked, store.saved)
    }

    @Test
    fun turnedOffItSavesNothingOffersNothingAndClears() {
        store.saved = locked
        store.enabled = false
        assertEquals(emptyList<FullscreenSetting>(), memory.offerOnEntry(FullscreenSettings()))
        assertTrue(store.saved.isDefault)
        memory.onLeave(locked)
        assertTrue(store.saved.isDefault)
        memory.remember(locked)
        assertTrue(store.saved.isDefault)
    }

    @Test
    fun rememberedItemsAreTheNonDefaultOnes() {
        assertEquals(emptyList<FullscreenSetting>(), FullscreenSettings().remembered)
        assertEquals(
            listOf(FullscreenSetting.ROTATION_LOCK, FullscreenSetting.BRIGHTNESS),
            FullscreenSettings(rotationLock = RotationLock.LANDSCAPE, brightness = 0f).remembered,
        )
    }

    @Test
    fun onlyPortraitAndLandscapeAreRotationLocks() {
        assertEquals(RotationLock.PORTRAIT, RotationLock.of(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT))
        assertEquals(RotationLock.LANDSCAPE, RotationLock.of(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE))
        assertNull(RotationLock.of(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED))
        assertNull(RotationLock.of(ActivityInfo.SCREEN_ORIENTATION_USER))
    }

    @Test
    fun thePreferencesStoreRoundTripsAndClearsEveryKey() {
        val shared = InMemorySharedPreferences()
        val pref = Preferences(shared)
        val prefStore = PreferencesFullscreenSettingsStore(pref)
        assertTrue(prefStore.enabled)
        val settings = FullscreenSettings(zoomLock = true, horizontalLock = true, rotationLock = RotationLock.PORTRAIT, brightness = 0.3f)
        prefStore.save(settings)
        assertEquals(settings, prefStore.load())
        prefStore.save(FullscreenSettings(brightness = 0.3f))
        assertEquals(setOf(Preferences.savedFullscreenBrightnessKey), shared.all.keys)
        prefStore.clear()
        assertTrue(prefStore.load().isDefault)
        assertTrue(shared.all.isEmpty())
    }

    @Test
    fun turningTheSettingOffThroughPreferencesClearsTheSavedConfiguration() {
        val pref = Preferences(InMemorySharedPreferences())
        val prefStore = PreferencesFullscreenSettingsStore(pref)
        prefStore.save(locked)
        pref.setRememberFullscreenSettings(false)
        assertFalse(prefStore.enabled)
        assertTrue(prefStore.load().isDefault)
    }

    @Test
    fun anOutOfRangeSavedBrightnessIsIgnored() {
        val shared = InMemorySharedPreferences()
        shared.edit().putFloat(Preferences.savedFullscreenBrightnessKey, 3f).apply()
        assertNull(PreferencesFullscreenSettingsStore(Preferences(shared)).load().brightness)
    }

    @Test
    fun theSavedConfigurationIsDeviceLocalAndTheSwitchIsBackedUp() {
        val savedKeys = listOf(
            Preferences.savedFullscreenZoomLockKey,
            Preferences.savedFullscreenHorizontalLockKey,
            Preferences.savedFullscreenRotationLockKey,
            Preferences.savedFullscreenBrightnessKey,
        )
        savedKeys.forEach { key ->
            val kind = Preferences.backupSettingKinds.getValue(key)
            val value = if (kind == Preferences.kindString) RotationLock.PORTRAIT.name else "1"
            val (puts, skipped) = BackupManager.validateSettings(listOf(BackupSetting(key, kind, value)))
            assertEquals(key, 0, puts.size + skipped)
        }
        val switchKind = Preferences.backupSettingKinds.getValue(Preferences.rememberFullscreenSettingsKey)
        assertEquals(Preferences.kindBoolean, switchKind)
        val (puts, _) = BackupManager.validateSettings(
            listOf(BackupSetting(Preferences.rememberFullscreenSettingsKey, switchKind, "false")),
        )
        assertEquals(1, puts.size)
    }
}
