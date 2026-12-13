// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.annotation

import android.os.Build
import com.gitlab.mudlej.MjPdfReader.core.io.computeHash
import com.gitlab.mudlej.MjPdfReader.core.io.computeTailHash
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

internal class FileDestinationWriter(
    private val target: File,
    private val movesOldAside: Boolean = Build.VERSION.SDK_INT == Build.VERSION_CODES.S,
    private val rename: (File, File) -> Boolean = { from, destination -> from.renameTo(destination) },
) {
    fun write(
        hash: String,
        tailHash: String,
        sizeBytes: Long,
        verificationFails: () -> Boolean = { false },
        writeBytes: (OutputStream) -> Unit,
    ): Boolean {
        val parent = target.parentFile ?: return false
        val sibling = File(parent, "${target.name}$SAVING_SUFFIX")
        val wrote = runCatching {
            FileOutputStream(sibling).use { output ->
                writeBytes(output)
                output.fd.sync()
            }
            true
        }.getOrDefault(false)
        if (!wrote || verificationFails() || sibling.length() != sizeBytes ||
            computeHash(sibling) != hash || computeTailHash(sibling) != tailHash
        ) {
            sibling.delete()
            return false
        }
        val replaced = if (movesOldAside) replaceInSteps(sibling) else rename(sibling, target)
        if (!replaced) {
            sibling.delete()
            return false
        }
        return true
    }

    private fun replaceInSteps(sibling: File): Boolean = synchronized(replaceLock) {
        val aside = asideOf(target) ?: return false
        if (!target.exists()) {
            if (!rename(sibling, target)) {
                return false
            }
            aside.delete()
            return true
        }
        aside.delete()
        if (!rename(target, aside)) {
            return false
        }
        if (!rename(sibling, target)) {
            rename(aside, target)
            return false
        }
        aside.delete()
        true
    }

    companion object {
        private const val SAVING_SUFFIX = ".saving"
        private const val ASIDE_SUFFIX = ".saving.old"
        private val replaceLock = Any()

        private fun asideOf(target: File): File? =
            target.parentFile?.let { File(it, "${target.name}$ASIDE_SUFFIX") }

        fun isReadableAfterRestore(file: File): Boolean {
            if (file.canRead()) {
                return true
            }
            restoreInterruptedReplace(file)
            return file.canRead()
        }

        fun restoreInterruptedReplace(target: File): Boolean = synchronized(replaceLock) {
            val aside = asideOf(target) ?: return false
            if (target.exists() || !aside.isFile || !aside.renameTo(target)) {
                return false
            }
            File(aside.parentFile, "${target.name}$SAVING_SUFFIX").delete()
            true
        }
    }
}
