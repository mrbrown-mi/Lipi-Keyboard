package com.keyboard.lipi;

import java.util.HashSet;
import java.util.Set;

/**
 * Pure-Java per-key touch state machine (v1.7).
 *
 * Root cause of the user's missed letters: the key listener only
 * handled ACTION_DOWN. With two-thumb fast typing the second finger
 * lands while the first is still down, and Android delivers that as
 * ACTION_POINTER_DOWN on the second key — which the old listener
 * ignored, so the letter never typed and he had to press again.
 *
 * This tracker treats every pointer down as a press (character keys
 * fire on touch down, each finger exactly once), and only lets
 * space/globe act on lift when that pointer neither long-pressed
 * nor swiped. Action values match android.view.MotionEvent so the
 * IME can pass getActionMasked() straight through, and unit tests
 * can simulate rapid multi-touch sequences without Android.
 */
public final class KeyTouchLogic {

    // MotionEvent action values (masked).
    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int ACTION_MOVE = 2;
    public static final int ACTION_CANCEL = 3;
    public static final int ACTION_POINTER_DOWN = 5;
    public static final int ACTION_POINTER_UP = 6;

    // Decisions returned to the IME.
    public static final int NONE = 0;
    /** Fire the key now (touch down). */
    public static final int PRESS = 1;
    /** Fire the key now (lift: space/globe only). */
    public static final int RELEASE_ACT = 2;
    /** Pointer finished; do not fire. */
    public static final int RELEASE = 3;

    private final boolean waitForUp;
    private final Set<Integer> active = new HashSet<Integer>();
    private boolean longFired = false;
    private boolean swiped = false;

    public KeyTouchLogic(boolean waitForUp) {
        this.waitForUp = waitForUp;
    }

    public int activeCount() { return active.size(); }
    public boolean isLongFired() { return longFired; }

    public void markLongFired() { longFired = true; }
    public void markSwiped() { swiped = true; }

    /**
     * Feed one masked motion action for one pointer.
     * Every distinct pointer down on a character key is a PRESS,
     * even while another finger is still down on this or another
     * key, and even for the same letter twice in quick succession.
     */
    public int onEvent(int maskedAction, int pointerId) {
        switch (maskedAction) {
            case ACTION_DOWN:
            case ACTION_POINTER_DOWN:
                if (!active.add(pointerId)) return NONE; // duplicate
                return waitForUp ? NONE : PRESS;
            case ACTION_UP:
            case ACTION_POINTER_UP: {
                boolean wasActive = active.remove(pointerId);
                if (!wasActive && maskedAction == ACTION_POINTER_UP) {
                    return NONE;
                }
                boolean act = waitForUp && !longFired && !swiped;
                if (active.isEmpty()) {
                    longFired = false;
                    swiped = false;
                }
                return act ? RELEASE_ACT : RELEASE;
            }
            case ACTION_CANCEL:
                active.clear();
                longFired = false;
                swiped = false;
                return RELEASE;
            default:
                return NONE;
        }
    }
}
