// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import com.gitlab.mudlej.MjPdfReader.R

internal const val appIconPreferenceKey = "appIcon"

internal enum class LauncherIcon(
    val aliasName: String,
    val iconRes: Int,
    val version: String?,
) {
    CURRENT("Launcher", R.mipmap.ic_launcher, null),
    VERSION_3_2("LauncherV32", R.mipmap.ic_launcher_v32, "3.2.0"),
    VERSION_3_0("LauncherV3", R.mipmap.ic_launcher_v3, "3.0"),
    VERSION_2("LauncherV2", R.mipmap.ic_launcher_v2, "2"),
    VERSION_1("LauncherV1", R.mipmap.ic_launcher_v1, "1"),
    ;

    val enabledByDefault: Boolean get() = this == CURRENT
}

internal object LauncherIcons {
    private const val aliasPackage = "com.gitlab.mudlej.MjPdfReader"

    val available: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    @Volatile
    var pending: LauncherIcon? = null

    fun current(context: Context): LauncherIcon {
        val packageManager = context.packageManager
        return selectedIcon { icon -> packageManager.getComponentEnabledSetting(component(context, icon)) }
    }

    fun select(context: Context, chosen: LauncherIcon) {
        val packageManager = context.packageManager
        componentStates(chosen).forEach { (icon, state) ->
            packageManager.setComponentEnabledSetting(component(context, icon), state, PackageManager.DONT_KILL_APP)
        }
    }

    fun switchClosesTask(activity: Activity, chosen: LauncherIcon): Boolean {
        val launcher = component(activity, LauncherIcon.CURRENT)
        val launchedFromCurrent = activity.getSystemService(ActivityManager::class.java).appTasks.any { task ->
            runCatching {
                val info = task.taskInfo
                val taskId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else @Suppress("DEPRECATION") info.id
                taskId == activity.taskId && info.baseIntent.component == launcher
            }.getOrDefault(false)
        }
        return switchClosesApp(current(activity), chosen, launchedFromCurrent)
    }

    fun selectWhenLeaving(application: Application) {
        val visits = AppVisits()
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = visits.started()

            override fun onActivityStopped(activity: Activity) {
                if (visits.stopped(activity.isChangingConfigurations)) {
                    pending?.let { icon ->
                        pending = null
                        select(activity.applicationContext, icon)
                    }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun component(context: Context, icon: LauncherIcon): ComponentName =
        ComponentName(context.packageName, "$aliasPackage.${icon.aliasName}")
}

internal class AppVisits {
    private var started = 0

    fun started() {
        started++
    }

    fun stopped(changingConfigurations: Boolean): Boolean {
        started = (started - 1).coerceAtLeast(0)
        return started == 0 && !changingConfigurations
    }
}

internal fun switchClosesApp(applied: LauncherIcon, chosen: LauncherIcon, launchedFromCurrent: Boolean): Boolean =
    launchedFromCurrent && applied.enabledByDefault && chosen != applied

internal fun selectedIcon(stateOf: (LauncherIcon) -> Int): LauncherIcon {
    val enabled = LauncherIcon.entries.filter { icon ->
        when (stateOf(icon)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.enabledByDefault
            else -> false
        }
    }
    return enabled.firstOrNull { !it.enabledByDefault } ?: LauncherIcon.CURRENT
}

internal fun componentStates(chosen: LauncherIcon): List<Pair<LauncherIcon, Int>> {
    val others = LauncherIcon.entries.filter { it != chosen }.map { icon ->
        icon to if (icon.enabledByDefault) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
    }
    val chosenState = if (chosen.enabledByDefault) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    } else {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }
    return listOf(chosen to chosenState) + others
}
