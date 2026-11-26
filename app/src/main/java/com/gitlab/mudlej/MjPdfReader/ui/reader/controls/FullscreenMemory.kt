// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import android.content.pm.ActivityInfo
import com.gitlab.mudlej.MjPdfReader.data.Preferences

internal enum class RotationLock(val orientation: Int) {
    PORTRAIT(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

    companion object {
        fun of(orientation: Int): RotationLock? = entries.firstOrNull { it.orientation == orientation }

        fun named(name: String?): RotationLock? = entries.firstOrNull { it.name == name }
    }
}

internal enum class FullscreenSetting { ZOOM_LOCK, HORIZONTAL_LOCK, ROTATION_LOCK, BRIGHTNESS }

internal data class FullscreenSettings(
    val zoomLock: Boolean = false,
    val horizontalLock: Boolean = false,
    val rotationLock: RotationLock? = null,
    val brightness: Float? = null,
) {
    val isDefault: Boolean
        get() = this == FullscreenSettings()

    val remembered: List<FullscreenSetting>
        get() = FullscreenSetting.entries.filter { valueOf(it) != FullscreenSettings().valueOf(it) }

    fun changesFrom(current: FullscreenSettings): List<FullscreenSetting> =
        remembered.filter { valueOf(it) != current.valueOf(it) }

    private fun valueOf(setting: FullscreenSetting): Any? = when (setting) {
        FullscreenSetting.ZOOM_LOCK -> zoomLock
        FullscreenSetting.HORIZONTAL_LOCK -> horizontalLock
        FullscreenSetting.ROTATION_LOCK -> rotationLock
        FullscreenSetting.BRIGHTNESS -> brightness
    }
}

internal interface FullscreenSettingsStore {
    val enabled: Boolean
    fun load(): FullscreenSettings
    fun save(settings: FullscreenSettings)
    fun clear()
}

internal class PreferencesFullscreenSettingsStore(private val pref: Preferences) : FullscreenSettingsStore {
    override val enabled: Boolean
        get() = pref.getRememberFullscreenSettings()

    override fun load() = FullscreenSettings(
        zoomLock = pref.getSavedFullscreenZoomLock(),
        horizontalLock = pref.getSavedFullscreenHorizontalLock(),
        rotationLock = RotationLock.named(pref.getSavedFullscreenRotationLock()),
        brightness = pref.getSavedFullscreenBrightness()?.takeIf { it in 0f..1f },
    )

    override fun save(settings: FullscreenSettings) = pref.setSavedFullscreenSettings(
        zoomLock = settings.zoomLock,
        horizontalLock = settings.horizontalLock,
        rotationLock = settings.rotationLock?.name,
        brightness = settings.brightness,
    )

    override fun clear() = pref.clearSavedFullscreenSettings()
}

internal class FullscreenMemorySession {
    var hidden = false
        private set

    fun hide() {
        hidden = true
    }

    companion object {
        var current = FullscreenMemorySession()
    }
}

class FullscreenMemoryEntry {
    internal var keepsSavedOnDefaultExit = true
}

internal class FullscreenMemory(
    private val store: FullscreenSettingsStore,
    private val entry: FullscreenMemoryEntry,
    private val session: () -> FullscreenMemorySession = { FullscreenMemorySession.current },
) {

    fun offerOnEntry(current: FullscreenSettings): List<FullscreenSetting> {
        if (!store.enabled) {
            store.clear()
            entry.keepsSavedOnDefaultExit = false
            return emptyList()
        }
        val saved = store.load()
        entry.keepsSavedOnDefaultExit = !saved.isDefault
        if (saved.isDefault || session().hidden) {
            return emptyList()
        }
        return saved.changesFrom(current)
    }

    fun restore(): FullscreenSettings {
        entry.keepsSavedOnDefaultExit = false
        return if (store.enabled) store.load() else FullscreenSettings()
    }

    fun startFresh() {
        entry.keepsSavedOnDefaultExit = false
        store.clear()
    }

    fun hideForSession() {
        session().hide()
    }

    fun remember(current: FullscreenSettings) {
        when {
            !store.enabled -> store.clear()
            !current.isDefault -> {
                store.save(current)
                entry.keepsSavedOnDefaultExit = false
            }
            !entry.keepsSavedOnDefaultExit -> store.clear()
        }
    }

    fun onLeave(current: FullscreenSettings) {
        remember(current)
        entry.keepsSavedOnDefaultExit = true
    }
}
