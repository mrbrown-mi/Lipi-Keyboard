package com.keyboard.lipi;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * User-defined offline text shortcuts (snippets).
 * Example: trigger "salam" -> "আসসালামু আলাইকুম", "addr" -> home address.
 * Stored as Base64(trigger)\tBase64(expansion), one per line.
 * Pure Java, unit-tested.
 */
public final class TextShortcuts {
    public static final int MAX_SHORTCUTS = 60;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static final class Entry {
        public final String trigger;
        public final String expansion;

        public Entry(String trigger, String expansion) {
            this.trigger = trigger;
            this.expansion = expansion;
        }

        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Entry)) return false;
            Entry other = (Entry) o;
            return trigger.equals(other.trigger)
                && expansion.equals(other.expansion);
        }

        @Override public int hashCode() {
            return 31 * trigger.hashCode() + expansion.hashCode();
        }
    }

    private TextShortcuts() {}

    public static String normalizeTrigger(String trigger) {
        if (trigger == null) return "";
        return trigger.trim().toLowerCase().replaceAll("\\s+", "");
    }

    public static List<Entry> parse(String data) {
        List<Entry> out = new ArrayList<Entry>();
        if (data == null || data.isEmpty()) return out;
        for (String line : data.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            int tab = trimmed.indexOf('\t');
            if (tab <= 0) continue;
            try {
                String t = normalizeTrigger(new String(
                    Base64.getDecoder().decode(trimmed.substring(0, tab)), UTF8));
                String e = new String(
                    Base64.getDecoder().decode(trimmed.substring(tab + 1)), UTF8).trim();
                if (!t.isEmpty() && !e.isEmpty() && find(out, t) == null) {
                    out.add(new Entry(t, e));
                }
            } catch (IllegalArgumentException ignored) {
            }
            if (out.size() >= MAX_SHORTCUTS) break;
        }
        return out;
    }

    public static String serialize(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Entry entry : entries) {
            if (entry == null) continue;
            String t = normalizeTrigger(entry.trigger);
            String e = entry.expansion == null ? "" : entry.expansion.trim();
            if (t.isEmpty() || e.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(Base64.getEncoder().encodeToString(t.getBytes(UTF8)))
                .append('\t')
                .append(Base64.getEncoder().encodeToString(e.getBytes(UTF8)));
            if (++n >= MAX_SHORTCUTS) break;
        }
        return sb.toString();
    }

    /** Add or update a shortcut (most recently added/edited goes first). */
    public static List<Entry> put(List<Entry> entries, String trigger, String expansion) {
        String t = normalizeTrigger(trigger);
        String e = expansion == null ? "" : expansion.trim();
        List<Entry> out = new ArrayList<Entry>();
        if (t.isEmpty() || e.isEmpty()) {
            out.addAll(entries);
            return out;
        }
        out.add(new Entry(t, e));
        for (Entry cur : entries) {
            if (!cur.trigger.equals(t)) out.add(cur);
            if (out.size() >= MAX_SHORTCUTS) break;
        }
        return out;
    }

    public static List<Entry> remove(List<Entry> entries, String trigger) {
        String t = normalizeTrigger(trigger);
        List<Entry> out = new ArrayList<Entry>();
        for (Entry cur : entries) {
            if (!cur.trigger.equals(t)) out.add(cur);
        }
        return out;
    }

    /** Exact expansion for a typed word, or null if none. */
    public static String find(List<Entry> entries, String typed) {
        if (entries == null || entries.isEmpty() || typed == null) return null;
        String t = normalizeTrigger(typed);
        if (t.isEmpty()) return null;
        for (Entry cur : entries) {
            if (cur.trigger.equals(t)) return cur.expansion;
        }
        return null;
    }
}
