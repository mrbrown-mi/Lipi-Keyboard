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
