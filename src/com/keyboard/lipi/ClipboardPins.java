package com.keyboard.lipi;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/** Pinned clipboard storage format (v1.1.0): one Base64 UTF-8
 *  clip per line, most recent pin first. Pure, unit-tested.
 *  Pinned clips live only in Lipi's private preferences on the
 *  phone; unpinned history stays session-only in memory. */
public final class ClipboardPins {
    public static final int MAX_PINS = 30;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private ClipboardPins() {}

    public static List<String> parse(String data) {
        List<String> out = new ArrayList<String>();
        if (data == null || data.isEmpty()) return out;
        for (String line : data.split("\n")) {
            if (line.trim().isEmpty()) continue;
            try {
                String text = new String(
                    java.util.Base64.getDecoder().decode(line.trim()), UTF8);
                if (!text.isEmpty() && !out.contains(text)) out.add(text);
            } catch (IllegalArgumentException ignored) {
            }
            if (out.size() >= MAX_PINS) break;
        }
        return out;
    }

    public static String serialize(List<String> pins) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String pin : pins) {
            if (pin == null || pin.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(java.util.Base64.getEncoder()
                .encodeToString(pin.getBytes(UTF8)));
            if (++n >= MAX_PINS) break;
        }
        return sb.toString();
    }

    // ---- Self-copied clip guard (v1.2.0) ----
    /** ClipDescription extra key marking a clip Lipi itself set
     *  from its settings tap-to-copy rows. */
    public static final String SELF_CLIP_EXTRA =
        "com.keyboard.lipi.self_clip";
    /** Fallback token window if a phone strips clip extras. */
    public static final long SELF_CLIP_WINDOW_MS = 10L * 60L * 1000L;

    /** Stable hash token for a clip, so the guard never needs to
     *  store a second copy of the clip text. */
    public static String selfClipToken(String text) {
        if (text == null) return null;
        long h = 1125899906842597L;
        for (int i = 0; i < text.length(); i++) {
            h = 31L * h + text.charAt(i);
        }
        return text.length() + ":" + Long.toHexString(h);
    }

    /** True when this primary clip is the one Lipi's own settings
     *  just copied: either the clip carries Lipi's self marker, or
     *  its token matches the recent self-copy (extras stripped). */
    public static boolean isSelfClip(String text, boolean markedSelf,
            String selfToken, long selfAtMs, long nowMs) {
        if (text == null || text.isEmpty()) return false;
        if (markedSelf) return true;
        if (selfToken == null || selfAtMs <= 0L) return false;
        if (nowMs - selfAtMs < 0L
                || nowMs - selfAtMs > SELF_CLIP_WINDOW_MS) return false;
        return selfToken.equals(selfClipToken(text));
    }

    /** Whether a primary-clip change may enter session history:
     *  never from a private field, never Lipi's own settings copy,
     *  never empty or already listed. */
    public static boolean shouldCaptureClip(String text,
            boolean privateField, boolean markedSelf,
            String selfToken, long selfAtMs, long nowMs,
            java.util.List<String> sessionClips) {
        if (privateField || text == null || text.isEmpty()) return false;
        if (isSelfClip(text, markedSelf, selfToken, selfAtMs, nowMs)) {
            return false;
        }
        return sessionClips == null || !sessionClips.contains(text);
    }

    /** Pin (or move to front if already pinned). */
    public static List<String> pin(List<String> pins, String text) {
        List<String> out = new ArrayList<String>(pins);
        out.remove(text);
        out.add(0, text);
        while (out.size() > MAX_PINS) out.remove(out.size() - 1);
        return out;
    }

    public static List<String> unpin(List<String> pins, String text) {
        List<String> out = new ArrayList<String>(pins);
        out.remove(text);
        return out;
    }
}
