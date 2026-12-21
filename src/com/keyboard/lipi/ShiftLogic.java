package com.keyboard.lipi;

/**
 * Pure-Java auto-capital logic (v1.4). Extracted so the
 * type-K-then-delete regression is unit-testable: v1.3 set the
 * shift state after backspace but never refreshed the key labels,
 * so the keyboard stayed lowercase at sentence start.
 */
public final class ShiftLogic {

    private ShiftLogic() {}

    /** True when text before the cursor ends a sentence (or is empty). */
    public static boolean isSentenceStart(CharSequence before) {
        if (before == null || before.length() == 0) return true;
        String s = before.toString();
        return s.endsWith(". ") || s.endsWith("! ") || s.endsWith("? ")
            || s.endsWith("। ") || s.endsWith("\n");
    }

    /**
     * Shift state after an edit (type/space/backspace/enter).
     * shiftState: 0 off, 1 one-shot capital, 2 caps lock.
     * Caps lock and a manual shift-off are respected.
     */
    public static int afterEdit(int shiftState, CharSequence before,
            boolean autoCapOn, boolean manualShiftOff, boolean privateField) {
        if (shiftState != 0) return shiftState; // one-shot / caps lock
        if (!autoCapOn || manualShiftOff || privateField) return shiftState;
        return isSentenceStart(before) ? 1 : 0;
    }
}
