// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayPanelPlacementTest {

    @Test
    fun withoutASearchBarAtTheTopThePanelKeepsItsUsualMargin() {
        assertEquals(
            "no search bar at the top means the panel stays where it always was",
            70,
            OverlayPanelPlacement.topMargin(baseTopMargin = 70, cutoutClearance = 0, searchBarBottomInParent = 0, gap = 44),
        )
    }

    @Test
    fun aSearchBarAtTheTopPushesThePanelBelowItSoExitFullscreenStaysReachable() {
        assertEquals(
            "the panel must start one gap below the bar that ends at 192 px",
            192 + 44,
            OverlayPanelPlacement.topMargin(baseTopMargin = 70, cutoutClearance = 0, searchBarBottomInParent = 192, gap = 44),
        )
    }

    @Test
    fun aDeeperCutoutClearanceStillWins() {
        assertEquals(
            "a cutout reaching further down than the bar decides the margin",
            300,
            OverlayPanelPlacement.topMargin(baseTopMargin = 70, cutoutClearance = 300, searchBarBottomInParent = 192, gap = 44),
        )
    }

    @Test
    fun aBarThatEndsAboveTheUsualMarginDoesNotMoveThePanelUp() {
        assertEquals(
            "the panel never moves above its usual margin",
            70,
            OverlayPanelPlacement.topMargin(baseTopMargin = 70, cutoutClearance = 0, searchBarBottomInParent = 10, gap = 44),
        )
    }

    @Test
    fun aCutoutInsideAnEdgeToEdgeParentIsClearedByItsFullDepth() {
        assertEquals(
            "a parent starting at the window top must clear the whole 118 px cutout plus the gap",
            118 + 22,
            OverlayPanelPlacement.cutoutClearance(cutoutBottomInWindow = 118, parentTopInWindow = 0, gap = 22),
        )
    }

    @Test
    fun aParentAlreadyPushedBelowTheCutoutOnlyAddsTheGap() {
        assertEquals(
            "a parent that starts below the cutout must not clear it a second time",
            22,
            OverlayPanelPlacement.cutoutClearance(cutoutBottomInWindow = 118, parentTopInWindow = 118, gap = 22),
        )
    }

    @Test
    fun bottomControlsKeepTheirBaseGapWithNothingBelowThem() {
        assertEquals(
            "no scroll handle or prompt at the bottom means the base gap",
            66,
            OverlayPanelPlacement.bottomClearance(base = 66, gap = 22, obstacleTops = emptyList(), parentBottom = 1080),
        )
    }

    @Test
    fun bottomControlsClearTheHighestObstacle() {
        assertEquals(
            "controls must end a gap above the restore prompt, which starts higher than the scroll handle",
            1080 - 705 + 22,
            OverlayPanelPlacement.bottomClearance(base = 66, gap = 22, obstacleTops = listOf(855, 705), parentBottom = 1080),
        )
    }

    @Test
    fun anObstacleBelowTheBaseGapChangesNothing() {
        assertEquals(
            "an obstacle lower than the base gap must not pull the controls down",
            66,
            OverlayPanelPlacement.bottomClearance(base = 66, gap = 22, obstacleTops = listOf(1070), parentBottom = 1080),
        )
    }

    @Test
    fun wideLandscapeKeepsTheControlsCenteredBesideThePanel() {
        assertEquals(
            "a wide landscape screen must clear the panel on both sides so the controls stay centered",
            OverlayPanelPlacement.SideClearance(500, 500),
            OverlayPanelPlacement.sideClearance(2400, 1080, 60, 480, 20, 800),
        )
    }

    @Test
    fun narrowLandscapeMovesTheControlsBesideThePanel() {
        assertEquals(
            "a narrow landscape screen must clear only the panel's side",
            OverlayPanelPlacement.SideClearance(450, 0),
            OverlayPanelPlacement.sideClearance(1280, 720, 100, 430, 20, 640),
        )
        assertEquals(
            "a panel on the right must be cleared on the right",
            OverlayPanelPlacement.SideClearance(0, 450),
            OverlayPanelPlacement.sideClearance(1280, 720, 850, 1180, 20, 640),
        )
    }

    @Test
    fun portraitAndTightScreensKeepTheFullWidth() {
        assertEquals(
            "a portrait screen must keep the controls at full width",
            OverlayPanelPlacement.SideClearance(0, 0),
            OverlayPanelPlacement.sideClearance(1080, 2400, 60, 480, 20, 800),
        )
        assertEquals(
            "a landscape screen with no room beside the panel must keep the controls at full width",
            OverlayPanelPlacement.SideClearance(0, 0),
            OverlayPanelPlacement.sideClearance(900, 720, 100, 430, 20, 640),
        )
    }

    @Test
    fun promptMovesToTheCenterOfTheClearedSideAndStaysOnScreen() {
        assertEquals(
            "a prompt must move to the middle of the space beside the panel",
            225,
            OverlayPanelPlacement.centerShift(OverlayPanelPlacement.SideClearance(450, 0), 1280, 800, 15),
        )
        assertEquals(
            "a wide prompt must stay a gap away from the screen edge",
            -25,
            OverlayPanelPlacement.centerShift(OverlayPanelPlacement.SideClearance(0, 450), 1280, 1200, 15),
        )
        assertEquals(
            "equal clearance on both sides must leave the prompt centered",
            0,
            OverlayPanelPlacement.centerShift(OverlayPanelPlacement.SideClearance(500, 500), 2400, 1100, 20),
        )
    }
}
