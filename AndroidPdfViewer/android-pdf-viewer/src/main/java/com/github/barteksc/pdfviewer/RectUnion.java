// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.Arrays;

final class RectUnion {

    private static final int VALUES_PER_RECT = 4;

    private float[] added = new float[8 * VALUES_PER_RECT];
    private int addedCount;
    private float[] pieces = new float[16 * VALUES_PER_RECT];
    private int pieceCount;
    private float[] rows = new float[16];
    private float[] spans = new float[16];
    private boolean split;

    void clear() {
        addedCount = 0;
        pieceCount = 0;
        split = false;
    }

    boolean isEmpty() {
        return addedCount == 0;
    }

    void addOnPixels(RectF rect, float offsetX, float offsetY) {
        float left = Math.round(rect.left + offsetX);
        float top = Math.round(rect.top + offsetY);
        float right = Math.round(rect.right + offsetX);
        float bottom = Math.round(rect.bottom + offsetY);
        if (right <= left && rect.right > rect.left) {
            right = left + 1f;
        }
        if (bottom <= top && rect.bottom > rect.top) {
            bottom = top + 1f;
        }
        add(left, top, right, bottom);
    }

    void add(float left, float top, float right, float bottom) {
        if (!(right > left) || !(bottom > top)) {
            return;
        }
        int start = addedCount * VALUES_PER_RECT;
        if (start + VALUES_PER_RECT > added.length) {
            added = Arrays.copyOf(added, added.length * 2);
        }
        added[start] = left;
        added[start + 1] = top;
        added[start + 2] = right;
        added[start + 3] = bottom;
        addedCount++;
        split = false;
    }

    void drawOnPixels(Canvas canvas, Paint paint, float offsetX, float offsetY) {
        if (addedCount == 0) {
            return;
        }
        int saved = canvas.save();
        canvas.translate(-offsetX, -offsetY);
        float[] values = pieces();
        for (int i = 0; i < pieceCount * VALUES_PER_RECT; i += VALUES_PER_RECT) {
            canvas.drawRect(values[i], values[i + 1], values[i + 2], values[i + 3], paint);
        }
        canvas.restoreToCount(saved);
    }

    int pieceCount() {
        pieces();
        return pieceCount;
    }

    float[] pieces() {
        if (split) {
            return pieces;
        }
        split = true;
        pieceCount = 0;
        if (addedCount == 1) {
            appendPiece(added[0], added[1], added[2], added[3]);
            return pieces;
        }
        int rowCount = sortedRows();
        for (int row = 0; row + 1 < rowCount; row++) {
            appendRowPieces(rows[row], rows[row + 1]);
        }
        return pieces;
    }

    private int sortedRows() {
        if (rows.length < addedCount * 2) {
            rows = new float[addedCount * 4];
        }
        for (int i = 0; i < addedCount; i++) {
            rows[i * 2] = added[i * VALUES_PER_RECT + 1];
            rows[i * 2 + 1] = added[i * VALUES_PER_RECT + 3];
        }
        Arrays.sort(rows, 0, addedCount * 2);
        int unique = 1;
        for (int i = 1; i < addedCount * 2; i++) {
            if (rows[i] != rows[unique - 1]) {
                rows[unique++] = rows[i];
            }
        }
        return unique;
    }

    private void appendRowPieces(float top, float bottom) {
        if (spans.length < addedCount * 2) {
            spans = new float[addedCount * 4];
        }
        int spanCount = 0;
        for (int i = 0; i < addedCount * VALUES_PER_RECT; i += VALUES_PER_RECT) {
            if (added[i + 1] > top || added[i + 3] < bottom) {
                continue;
            }
            int slot = spanCount * 2;
            while (slot > 0 && spans[slot - 2] > added[i]) {
                spans[slot] = spans[slot - 2];
                spans[slot + 1] = spans[slot - 1];
                slot -= 2;
            }
            spans[slot] = added[i];
            spans[slot + 1] = added[i + 2];
            spanCount++;
        }
        if (spanCount == 0) {
            return;
        }
        float left = spans[0];
        float right = spans[1];
        for (int i = 2; i < spanCount * 2; i += 2) {
            if (spans[i] <= right) {
                right = Math.max(right, spans[i + 1]);
            } else {
                appendPiece(left, top, right, bottom);
                left = spans[i];
                right = spans[i + 1];
            }
        }
        appendPiece(left, top, right, bottom);
    }

    private void appendPiece(float left, float top, float right, float bottom) {
        int start = pieceCount * VALUES_PER_RECT;
        if (start + VALUES_PER_RECT > pieces.length) {
            pieces = Arrays.copyOf(pieces, pieces.length * 2);
        }
        pieces[start] = left;
        pieces[start + 1] = top;
        pieces[start + 2] = right;
        pieces[start + 3] = bottom;
        pieceCount++;
    }
}
