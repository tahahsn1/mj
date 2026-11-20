// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.annotation

import com.gitlab.mudlej.MjPdfReader.data.annotation.AnnotationEdit
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AnnotationPreviewTagTest {
    @Test
    fun recoloringAHighlightFromAnotherAppChangesThePagePreviewTag() {
        assertNotNull(AnnotationController.renderAffectingHash(AnnotationEdit.Recolor(3, "", -65536, 2)))
    }

    @Test
    fun deletingAHighlightFromAnotherAppChangesThePagePreviewTag() {
        assertNotNull(AnnotationController.renderAffectingHash(AnnotationEdit.Delete(3, "", 2)))
    }

    @Test
    fun twoDifferentRecolorsOfTheSameHighlightGiveDifferentTags() {
        assertNotEquals(
            AnnotationController.renderAffectingHash(AnnotationEdit.Recolor(3, "", -65536, 2)),
            AnnotationController.renderAffectingHash(AnnotationEdit.Recolor(3, "", -16711936, 2)),
        )
    }

    @Test
    fun editingAHighlightDrawnByTheAppKeepsThePagePreviewTag() {
        assertNull(AnnotationController.renderAffectingHash(AnnotationEdit.Recolor(3, "group-a", -65536)))
        assertNull(AnnotationController.renderAffectingHash(AnnotationEdit.Delete(3, "group-a")))
    }

    @Test
    fun switchingTheStyleOfAMarkDrawnByTheAppKeepsThePagePreviewTag() {
        assertNull(AnnotationController.renderAffectingHash(AnnotationEdit.SetStyle(3, "group-a", true)))
    }

    @Test
    fun settingANoteKeepsThePagePreviewTag() {
        assertNull(AnnotationController.renderAffectingHash(AnnotationEdit.SetNote(3, "", "note", null, 2)))
    }
}
