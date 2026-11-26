// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import org.junit.Assert.assertEquals
import org.junit.Test

class FullscreenMemoryPromptTest {

    @Test
    fun englishNamesAreJoinedWithoutDirectionMarks() {
        assertEquals(
            "Restore Zoom Lock, Brightness?",
            restorePrompt("Restore %1\$s?", listOf("Zoom Lock", "Brightness"), ", ", rtl = false),
        )
    }

    @Test
    fun arabicNamesInAnArabicPromptNeedNoMarks() {
        assertEquals(
            "استعادة قفل التكبير، السطوع؟",
            restorePrompt("استعادة %1\$s؟", listOf("قفل التكبير", "السطوع"), "، ", rtl = true),
        )
    }

    @Test
    fun aLatinNameInsideAnArabicPromptIsIsolatedSoTheQuestionMarkStaysAtTheEnd() {
        assertEquals(
            "استعادة ‪Zoom Lock‬‏؟",
            restorePrompt("استعادة %1\$s؟", listOf("Zoom Lock"), "، ", rtl = true),
        )
    }

    @Test
    fun anArabicNameInsideAnEnglishPromptIsEmbeddedRightToLeft() {
        assertEquals(
            "Restore \u202Bالسطوع\u202C\u200E?",
            restorePrompt("Restore %1\$s?", listOf("السطوع"), ", ", rtl = false),
        )
    }
}
