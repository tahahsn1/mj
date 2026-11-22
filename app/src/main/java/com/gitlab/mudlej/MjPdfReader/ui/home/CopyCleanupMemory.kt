// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import android.content.SharedPreferences

internal class CopyCleanupMemory(private val sharedPreferences: SharedPreferences) {
    fun keptHashes(): Set<String> = sharedPreferences.getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun keep(hashes: Collection<String>) {
        sharedPreferences.edit().putStringSet(KEY, keptHashes() + hashes).apply()
    }

    private companion object {
        const val KEY = "copyCleanupDeclinedHashes"
    }
}
