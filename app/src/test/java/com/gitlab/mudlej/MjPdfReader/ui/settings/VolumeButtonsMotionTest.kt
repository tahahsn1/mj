// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.settings

import com.gitlab.mudlej.MjPdfReader.data.VolumeButtonsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeButtonsMotionTest {

    @Test fun offNeverMovesThePage() {
        for (step in 0..80) {
            val value = step * VolumeButtonsMotion.presses(VolumeButtonsMode.OFF) / 80f
            assertEquals(0f, VolumeButtonsMotion.position(VolumeButtonsMode.OFF, value), EPSILON)
        }
    }

    @Test fun turnPagesMovesExactlyOnePagePerPress() {
        val mode = VolumeButtonsMode.TURN_PAGES
        for (press in 0..VolumeButtonsMotion.presses(mode)) {
            assertEquals(press.toFloat(), VolumeButtonsMotion.position(mode, press.toFloat()), EPSILON)
        }
    }

    @Test fun scrollByScreenMovesMoreThanAPageAndLessThanTwoPerPress() {
        val mode = VolumeButtonsMode.SCROLL_BY_SCREEN
        val step = VolumeButtonsMotion.position(mode, 1f) - VolumeButtonsMotion.position(mode, 0f)
        assertTrue("one press moves $step pages", step > 1f && step < 2f)
        assertTrue(
            "a press lands between two pages",
            VolumeButtonsMotion.position(mode, 1f) % 1f > 0.2f,
        )
    }

    @Test fun thePageRestsUntilTheButtonIsPressed() {
        listOf(VolumeButtonsMode.TURN_PAGES, VolumeButtonsMode.SCROLL_BY_SCREEN).forEach { mode ->
            val moving = (0..100).map { it / 100f }.filter {
                val position = VolumeButtonsMotion.position(mode, it)
                position > EPSILON && position < VolumeButtonsMotion.position(mode, 1f) - EPSILON
            }
            assertTrue("$mode rests before the press", moving.first() > 0.3f)
            assertEquals(
                "$mode starts moving while the button is down",
                VolumeButtonsMotion.Button.DOWN,
                VolumeButtonsMotion.pressed(mode, moving.first()),
            )
            assertEquals(VolumeButtonsMotion.Button.NONE, VolumeButtonsMotion.pressed(mode, 0.1f))
            assertEquals(VolumeButtonsMotion.Button.NONE, VolumeButtonsMotion.pressed(mode, 0.95f))
        }
    }

    @Test fun pagingModesPressOnlyTheLowerButton() {
        listOf(VolumeButtonsMode.TURN_PAGES, VolumeButtonsMode.SCROLL_BY_SCREEN).forEach { mode ->
            for (step in 0..400) {
                val value = step * VolumeButtonsMotion.presses(mode) / 400f
                assertTrue(VolumeButtonsMotion.pressed(mode, value) != VolumeButtonsMotion.Button.UP)
            }
        }
    }

    @Test fun offLowersTheVolumeTwiceThenRaisesItTwice() {
        val mode = VolumeButtonsMode.OFF
        val levels = (0..4).map { VolumeButtonsMotion.volume(it.toFloat()) }
        assertTrue("the volume falls twice: $levels", levels[0] > levels[1] && levels[1] > levels[2])
        assertTrue("the volume rises twice: $levels", levels[2] < levels[3] && levels[3] < levels[4])
        val pressed = (0..3).map { VolumeButtonsMotion.pressed(mode, it + PRESS_MIDDLE) }
        assertEquals(
            listOf(
                VolumeButtonsMotion.Button.DOWN,
                VolumeButtonsMotion.Button.DOWN,
                VolumeButtonsMotion.Button.UP,
                VolumeButtonsMotion.Button.UP,
            ),
            pressed,
        )
        levels.forEach { assertTrue("the level $it stays inside the bar", it > 0f && it < 1f) }
    }

    @Test fun everyModeLoopsWithoutAJump() {
        VolumeButtonsMode.entries.forEach { mode ->
            val cycle = VolumeButtonsMotion.presses(mode).toFloat()
            val end = VolumeButtonsMotion.position(mode, cycle)
            assertEquals("$mode ends on a whole page", end, Math.round(end).toFloat(), EPSILON)
            assertEquals(
                "$mode ends on a page that looks like the first",
                0,
                ReadingModeMotion.variant(Math.round(end)),
            )
            for (press in 1..VolumeButtonsMotion.presses(mode)) {
                assertEquals(
                    "$mode around press $press",
                    VolumeButtonsMotion.position(mode, press.toFloat()),
                    VolumeButtonsMotion.position(mode, press - 1e-4f),
                    1e-2f,
                )
            }
        }
        assertEquals(VolumeButtonsMotion.volume(0f), VolumeButtonsMotion.volume(4f), EPSILON)
    }

    @Test fun positionsNeverMoveBackward() {
        VolumeButtonsMode.entries.forEach { mode ->
            var previous = VolumeButtonsMotion.position(mode, 0f)
            for (step in 1..400) {
                val position = VolumeButtonsMotion.position(mode, step * VolumeButtonsMotion.presses(mode) / 400f)
                assertTrue("$mode moved back at step $step", position >= previous - EPSILON)
                previous = position
            }
        }
    }

    @Test fun everyPressTakesOneToTwoSeconds() {
        assertTrue(VolumeButtonsMotion.PRESS_MILLIS in 1_000L..2_000L)
    }

    private companion object {
        const val EPSILON = 1e-4f
        const val PRESS_MIDDLE = 0.5f
    }
}
