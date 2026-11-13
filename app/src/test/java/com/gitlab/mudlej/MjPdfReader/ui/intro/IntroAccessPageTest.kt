// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.intro

import com.gitlab.mudlej.MjPdfReader.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroAccessPageTest {
    @Test
    fun theAccessPageShowsTheButtonWithoutAccess() {
        val state = IntroAccessPage.state(hasAccess = false)

        assertTrue("Without access the user must be offered the access action", state.buttonVisible)
        assertFalse("Without access the page must not claim access is allowed", state.stateVisible)
    }

    @Test
    fun theAccessPageShowsTheGrantedStateWithAccess() {
        val state = IntroAccessPage.state(hasAccess = true)

        assertFalse("Granted access must hide the redundant access action", state.buttonVisible)
        assertTrue("Granted access must be acknowledged on the page", state.stateVisible)
    }

    @Test
    fun theAccessPageIsThirdInTheSixPageIntro() {
        val pages = introPages()

        assertEquals("The intro must keep all six pages in order for first run and replay", listOf(
            R.string.intro_welcome_title,
            R.string.intro_library_title,
            R.string.intro_access_title,
            R.string.intro_reading_title,
            R.string.intro_annotate_title,
            R.string.intro_custom_title,
        ), pages.map { it.titleRes })
        assertEquals("The rebind index must identify the third page", 2, IntroAccessPage.INDEX)
        val action = pages[IntroAccessPage.INDEX].action
        assertEquals("The access page offers the Allow access label", R.string.intro_access_allow, action?.buttonLabelRes)
        assertEquals("The access page confirms Access allowed", R.string.intro_access_allowed, action?.grantedLabelRes)
        assertEquals("Only the access page offers a permission action", listOf(IntroAccessPage.INDEX),
            pages.indices.filter { pages[it].action != null })
    }
}
