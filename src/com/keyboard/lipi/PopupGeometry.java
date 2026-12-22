package com.keyboard.lipi;

/** Long-press alternates popup geometry (v1.1.1). Pure,
 *  unit-tested. The popup is ALWAYS above the pressed key.
 *
 *  It is rendered as an overlay INSIDE the keyboard root
 *  view, positioned in root coordinates. The previous
 *  PopupWindow attempt passed screen coordinates to
 *  showAtLocation(), whose offsets are relative to the IME
 *  window — the large screen Y was clamped to the bottom
 *  of the keyboard window, so on the phone the popup
 *  rendered below the key over the spacebar row (user
 *  screenshots 2026-12-22: J, +, \u09a5, &, #).
 *
 *  Grid: alternates are listed primary-first; the first
 *  chunk sits on the BOTTOM row (nearest the finger/key),
 *  later chunks on rows above \u2014 like Gboard long-press a:
 *  top row \u00e6 \u00e3 \u00e5 \u0101, bottom row \u00e0 \u00e1 \u00e2 \u00e4. */
public final class PopupGeometry {

    private PopupGeometry() {}

    public static int columns(int count) {
        if (count <= 6) return Math.max(1, count);
        if (count <= 8) return 4;
        if (count <= 10) return 5;
        return 6;
    }

    /** Top-row keys sit directly under the toolbar strip,
     *  so only the strip height is available above them. */
    public static boolean isTopRow(int keyTop, int toolbarH) {
        return keyTop <= toolbarH + toolbarH / 4;
    }

    /** Columns for a popup. Top-row alternates go in ONE
     *  full-height row: a 2-row grid there was squeezed into
     *  the toolbar strip and its fractions clipped half-
     *  height on the phone (user screenshot 2026-12-22,
     *  long-press 1). Every other row keeps the grid. */
    public static int columnsFor(int count, int keyTop,
            int toolbarH) {
        if (isTopRow(keyTop, toolbarH)) {
            return Math.max(1, count);
        }
        return columns(count);
    }

    public static int rows(int count, int cols) {
        return (count + cols - 1) / cols;
    }

    /** Fit + place the popup inside the keyboard root.
     *  All inputs/outputs are ROOT coordinates (pixels).
     *  Returns {x, y, popupW, popupH, cellW, cellH}.
     *
     *  Guarantees (for any key with room above it, which is
     *  every letter/symbol row: the toolbar strip sits above
     *  the top row):
     *    y >= 0                         (inside the root)
     *    y + popupH <= keyTop - gap     (bottom edge strictly
     *                                    above the key top \u2014
     *                                    never below the key,
     *                                    never over the spacebar)
     *    margin <= x, x + popupW <= rootW - margin
     *  Cells shrink when needed (a 2-row popup over the
     *  a-row) instead of the popup flipping below. Top-row
     *  popups use columnsFor() single-row layout, so their
     *  one row keeps the full strip height, never clipped. */
    public static int[] fitInRoot(int keyCenterX, int keyTop,
            int count, int cols, int cellW, int cellH, int pad,
            int rootW, int margin, int gap) {
        int rowCount = rows(count, cols);
        int maxW = Math.max(1, rootW - margin * 2);
        if (cols * cellW + pad * 2 > maxW) {
            cellW = Math.max(1, (maxW - pad * 2) / cols);
        }
        int availH = keyTop - gap;
        if (rowCount * cellH + pad * 2 > availH) {
            cellH = Math.max(1, (availH - pad * 2) / rowCount);
        }
        int popupW = cols * cellW + pad * 2;
        int popupH = rowCount * cellH + pad * 2;
        int x = keyCenterX - popupW / 2;
        int maxX = Math.max(margin, rootW - popupW - margin);
        x = Math.max(margin, Math.min(x, maxX));
        int y = keyTop - gap - popupH;
        if (y < 0) y = 0;
        return new int[]{x, y, popupW, popupH, cellW, cellH};
    }

    /** Alternate index for a visual grid cell (row 0 = top).
     *  The last chunk (top row) may be short; columns past
     *  its end clamp to its last alternate. */
    public static int indexForCell(int row, int col,
            int count, int cols) {
        int rowCount = rows(count, cols);
        row = Math.max(0, Math.min(row, rowCount - 1));
        col = Math.max(0, Math.min(col, cols - 1));
        int chunk = rowCount - 1 - row; // bottom row = chunk 0
        int chunkStart = chunk * cols;
        int chunkSize = Math.min(cols, count - chunkStart);
        col = Math.min(col, chunkSize - 1);
        return chunkStart + col;
    }

    /** Visual {row, col} for an alternate index. */
    public static int[] cellForIndex(int index,
            int count, int cols) {
        int rowCount = rows(count, cols);
        int chunk = index / cols;
        return new int[]{rowCount - 1 - chunk, index % cols};
    }

    /** Alternate under a finger at root (fingerX, fingerY),
     *  popup top-left at root (popupX, popupY) \u2014 the same
     *  coordinates the overlay is drawn at, so slide mapping
     *  matches the visual cells exactly. Positions outside
     *  the popup clamp to the nearest cell, so sliding
     *  sideways along the key row (finger below the popup)
     *  still picks the bottom-row alternate in that column,
     *  and sliding up picks the row above. */
    public static int indexAt(int fingerX, int fingerY,
            int popupX, int popupY, int count, int cols,
            int cellW, int cellH, int pad) {
        int col = (fingerX - popupX - pad) / Math.max(1, cellW);
        if (fingerX - popupX - pad < 0) col = -1;
        int row = (fingerY - popupY - pad) / Math.max(1, cellH);
        if (fingerY - popupY - pad < 0) row = -1;
        return indexForCell(row, col, count, cols);
    }
}
