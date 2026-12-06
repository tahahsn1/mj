// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.Arrays;

final class RectUnion {

    private static final int VALUES_PER_RECT = 4;

    private float[] rects = new float[8 * VALUES_PER_RECT];
    private int rectCount;
    private float[] pieces = new float[16 * VALUES_PER_RECT];
    private int pieceCount;
    private float[] rows = new float[16];
    private float[] spans = new float[16];
    private boolean piecesCurrent;

    void clear() {
        rectCount = 0;
        pieceCount = 0;
        piecesCurrent = false;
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
        int start = rectCount * VALUES_PER_RECT;
        if (start + VALUES_PER_RECT > rects.length) {
            rects = Arrays.copyOf(rects, rects.length * 2);
        }
        rects[start] = left;
        rects[start + 1] = top;
        rects[start + 2] = right;
        rects[start + 3] = bottom;
        rectCount++;
        piecesCurrent = false;
    }

    void drawOnPixels(Canvas canvas, Paint paint, float offsetX, float offsetY) {
        if (rectCount == 0) {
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
        if (piecesCurrent) {
            return pieces;
        }
        piecesCurrent = true;
        pieceCount = 0;
        if (rectCount == 1) {
            appendPiece(rects[0], rects[1], rects[2], rects[3]);
            return pieces;
        }
        int rowCount = sortedRows();
        for (int row = 0; row + 1 < rowCount; row++) {
            appendRowPieces(rows[row], rows[row + 1]);
        }
        return pieces;
    }

    private int sortedRows() {
        if (rows.length < rectCount * 2) {
            rows = new float[rectCount * 4];
        }
        for (int i = 0; i < rectCount; i++) {
            rows[i * 2] = rects[i * VALUES_PER_RECT + 1];
            rows[i * 2 + 1] = rects[i * VALUES_PER_RECT + 3];
        }
        Arrays.sort(rows, 0, rectCount * 2);
        int unique = 1;
        for (int i = 1; i < rectCount * 2; i++) {
            if (rows[i] != rows[unique - 1]) {
                rows[unique++] = rows[i];
            }
        }
        return unique;
    }

    private void appendRowPieces(float top, float bottom) {
        if (spans.length < rectCount * 2) {
            spans = new float[rectCount * 4];
        }
        int spanCount = 0;
        for (int i = 0; i < rectCount * VALUES_PER_RECT; i += VALUES_PER_RECT) {
            if (rects[i + 1] > top || rects[i + 3] < bottom) {
                continue;
            }
            int slot = spanCount * 2;
            while (slot > 0 && spans[slot - 2] > rects[i]) {
                spans[slot] = spans[slot - 2];
                spans[slot + 1] = spans[slot - 1];
                slot -= 2;
            }
            spans[slot] = rects[i];
            spans[slot + 1] = rects[i + 2];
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
