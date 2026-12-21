package com.keyboard.lipi;

/**
 * Word composition with direct commit.
 *
 * v1.0 kept the current word only as an uncommitted composing region
 * (InputConnection.setComposingText) and rebuilt the whole keyboard view
 * on every keypress. On the user's phone the typed letter appeared for a
 * moment and then disappeared: the input restart discarded the composing
 * region before it was ever committed.
 *
 * This composer instead commits real text from the first letter and
 * replaces it in place as the word grows (delete the previous display,
 * commit the new display). Committed text survives input restarts, and
 * suggestions still work from the tracked roman word. Pure Java so the
 * edit sequences are unit-testable with a fake editor.
 */
public final class WordComposer {

    /** How the roman word currently looks in the editor. */
    public interface DisplayFn {
        String display(String roman);
    }

    /** Editor edits: delete N chars before the cursor, then insert text. */
    public interface Sink {
        void replaceBeforeCursor(int deleteCount, String insert);
    }

    private final StringBuilder roman = new StringBuilder();
    private String display = "";

    public String roman() { return roman.toString(); }
    public String display() { return display; }
    public boolean isEmpty() { return roman.length() == 0; }
    public boolean hasDisplay() { return !display.isEmpty(); }

    /** Append typed text (one letter, or an alternate like "t`"). */
    public void type(String text, DisplayFn fn, Sink sink) {
        roman.append(text);
        applyDisplay(fn.display(roman.toString()), sink);
    }

    /**
     * Move the editor from the current display to {@code next} editing
     * only the changed suffix: the common prefix stays untouched. For
     * English this makes each key a single 1-char insert with no delete
     * (v1.1 deleted and re-committed the whole word on every key, which
     * flickered and felt slow); phonetic words usually share a prefix
     * too, so the editor edit is the smallest possible.
     */
    private void applyDisplay(String next, Sink sink) {
        int prefix = 0;
        int max = Math.min(display.length(), next.length());
        while (prefix < max && display.charAt(prefix) == next.charAt(prefix)) {
            prefix++;
        }
        int delete = display.length() - prefix;
        String insert = next.substring(prefix);
        if (delete > 0 || !insert.isEmpty()) {
            sink.replaceBeforeCursor(delete, insert);
        }
        display = next;
    }

    /** Remove the last roman character; returns false if nothing to edit. */
    public boolean backspace(DisplayFn fn, Sink sink) {
        if (roman.length() == 0) return false;
        roman.deleteCharAt(roman.length() - 1);
        String next = roman.length() == 0 ? "" : fn.display(roman.toString());
        applyDisplay(next, sink);
        return true;
    }

    /**
     * Finish the word with the chosen candidate (replacing the display).
     * If the display already equals the candidate and no space is needed,
     * the text is already correct in the editor: leave it untouched.
     */
    public void commit(String candidate, boolean addSpace, Sink sink) {
        String insert = addSpace ? candidate + " " : candidate;
        if (!insert.equals(display)) {
            applyDisplay(insert, sink);
        }
        reset();
    }

    /**
     * Forget the word without touching the editor. The display text is
     * already committed, so it stays exactly as typed.
     */
    public void finish() {
        reset();
    }

    /**
     * Safety check before editing: the text immediately before the cursor
     * must still be our display. If the user tapped elsewhere or the
     * editor changed the text, forget the word instead of deleting
     * somebody else's characters. Returns true if still composing.
     */
    public boolean verifyBeforeCursor(CharSequence beforeCursor) {
        if (display.isEmpty()) return roman.length() > 0;
        if (beforeCursor == null
                || !beforeCursor.toString().endsWith(display)) {
            reset();
            return false;
        }
        return true;
    }

    private void reset() {
        roman.setLength(0);
        display = "";
    }
}
