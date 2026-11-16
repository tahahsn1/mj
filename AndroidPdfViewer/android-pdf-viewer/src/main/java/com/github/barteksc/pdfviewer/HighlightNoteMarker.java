// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import com.shockwave.pdfium.PdfDocument;
import java.util.List;

final class HighlightNoteMarker {
    private static final float DAY_SHADE = 0.55f;

    private HighlightNoteMarker() {}

    static boolean groupHasNote(List<PdfDocument.HighlightAnnotation> members) {
        for (PdfDocument.HighlightAnnotation member : members) {
            String note = member.getNote();
            if (note != null && !note.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    static int underlineColor(int highlightColor, boolean nightMode) {
        if (nightMode) {
            return 0xFF000000 | (highlightColor & 0x00FFFFFF);
        }
        int red = (int) (((highlightColor >> 16) & 0xFF) * DAY_SHADE);
        int green = (int) (((highlightColor >> 8) & 0xFF) * DAY_SHADE);
        int blue = (int) ((highlightColor & 0xFF) * DAY_SHADE);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }
}
