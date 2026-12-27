package com.keyboard.lipi;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persisted settings. Defaults encode the agreed design:
 * English layout first, Deep Green Premium theme; after that the last
 * used layout and chosen theme are remembered.
 */
public final class Prefs {

    public static final int LAYOUT_ENGLISH = 0;
    public static final int LAYOUT_GOOGLE = 1;
    public static final int LAYOUT_AVRO = 2;
    // v1.6: বাংলা direct layout replaces জাতীয়/Jatiya. Same stored
    // value (3), so a saved Jatiya layout migrates to বাংলা.
    public static final int LAYOUT_BANGLA = 3;

    // Layout names only, no intro/description lines anywhere.
    public static final String[] LAYOUT_NAMES = {
        "English", "Bengali Phonetic", "Avro অভ্র", "বাংলা"
    };
    public static final String[] LAYOUT_SPACE_LABELS = {
        "English", "Bengali Phonetic", "Avro অভ্র", "বাংলা"
    };

    // ---- Layout rendering plan (v1.7 regression guard) ----
    // v1.6 bug: buildKeyboard() used `layout != LAYOUT_ENGLISH` for
    // the বাংলা direct rows, so Bengali Phonetic and Avro অভ্র also
    // showed অ-আ-ক-খ keys (only the space label was right). These
    // pure helpers are the single source of truth, unit-tested for
    // every layout, and used by keyboard/symbols/emoji rendering.

    /** Only বাংলা shows direct Bengali letter rows. */
    public static boolean isBanglaDirect(int layout) {
        return layout == LAYOUT_BANGLA;
    }

    /** English, Bengali Phonetic and Avro অভ্র all type on QWERTY. */
    public static boolean usesQwerty(int layout) {
        return layout == LAYOUT_ENGLISH || layout == LAYOUT_GOOGLE
            || layout == LAYOUT_AVRO;
    }

    /** Number row digits: Bangla digits for the three Bengali
     *  layouts, English digits for English. */
    public static boolean symbolsUseBengali(int layout) {
        return layout != LAYOUT_ENGLISH;
    }

    // Symbols panels: Bengali Phonetic / Avro অভ্র
    // keep Bangla digits ১২৩ and the necessary signs । ৳ ং ঃ ঁ,
    // but Bengali letters (ক্ষ জ্ঞ ঋ ট, dotted ফলা signs) are
    // removed — those belong only in বাংলা. Freed space gets
    // useful English symbols. বাংলা keeps the full Bengali panel;
    // English stays clean English.
    public static final int SYMBOLS_ENGLISH = 0;
    public static final int SYMBOLS_PHONETIC = 1;
    public static final int SYMBOLS_BANGLA = 2;

    public static int symbolsKind(int layout) {
        if (layout == LAYOUT_BANGLA) return SYMBOLS_BANGLA;
        if (layout == LAYOUT_GOOGLE || layout == LAYOUT_AVRO) {
            return SYMBOLS_PHONETIC;
        }
        return SYMBOLS_ENGLISH;
    }

    /** Symbol panel rows, 10 keys each, space-separated. */
    public static String[] symbolRows(int layout) {
        switch (symbolsKind(layout)) {
            case SYMBOLS_BANGLA:
                return new String[]{
                    "১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯ ০",
                    "@ # ৳ _ & - + ( ) /",
                    "* \" ' : ; ! ? । ॥ ,",
                    "ং ঃ ঁ ৎ ক্ষ জ্ঞ ঋ ৢ ৣ ৳",
                    "◌্য ◌্র ◌্ব ◌্ম ◌ঁ ◌ং ◌ঃ ্‌ . %",
                };
            case SYMBOLS_PHONETIC:
                return new String[]{
                    "১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯ ০",
                    "@ # ৳ _ & - + ( ) /",
                    "* \" ' : ; ! ? । , %",
                    "ং ঃ ঁ $ ~ ` ^ = < >",
                    "[ ] { } \\ | € £ ° •",
                };
            default:
                return new String[]{
                    "1 2 3 4 5 6 7 8 9 0",
                    "@ # $ _ & - + ( ) /",
                    "* \" ' : ; ! ? ~ ` ,",
                    "% ^ = [ ] { } < > \\",
                    "| \u00A3 \u20AC \u00A5 \u00A9 \u00AE \u00B0"
                        + " \u2022 \u2026 \u00D7 \u00F7",
                };
        }
    }

    // ---- Symbols two pages (v1.9.2, User report: half first,
    // other half after tapping the =\< key, like Gboard) ----
    // Page 1 = inventory rows 1-3 (digits + common signs);
    // page 2 repeats the digit row (Gboard does this) then
    // inventory rows 4-5. Union of both pages is exactly the
    // v1.9.1 inventory: no character lost, digits duplicated.
    // 3 symbol rows + bottom row = same height as the QWERTY
    // letter keyboard (the old panel was 5 rows + bottom).
    public static String[] symbolPageRows(int layout, int page) {
        String[] all = symbolRows(layout);
        if (page <= 0) {
            return new String[]{all[0], all[1], all[2]};
        }
        return new String[]{all[0], all[3], all[4]};
    }

    /** Page-toggle key in the symbols bottom row: =\< goes to
     *  page 2, ?123 / ?১২৩ goes back to page 1. */
    public static String symbolsToggleLabel(int layout, int page) {
        return page <= 0 ? "=\\<" : symbolsKeyLabel(layout);
    }

    /** Symbol row height so the panel matches the letter
     *  keyboard height: QWERTY boards are 4 rows of 50dp;
     *  বাংলা is 5 rows of 44dp + 50dp bottom = 270dp, so its
     *  3 symbol rows stretch to (270-50)/3 = 73dp. */
    public static int symbolRowHeightDp(int layout) {
        return layout == LAYOUT_BANGLA ? 73 : 50;
    }

    /** Tick shown at the left of the current layout in the
     *  long-press-spacebar layout list (v1.9.2); blank (same
     *  width slot) for the others. Clean names only. */
    public static String layoutListTick(int rowLayout,
            int currentLayout) {
        return rowLayout == currentLayout ? "\u2713" : "";
    }

    /** Return-to-letters key in symbols/emoji panels. QWERTY
     *  layouts (English, Bengali Phonetic, Avro অভ্র) return to
     *  ABC; only বাংলা returns to অ-ক (v1.8). */
    public static String returnKeyLabel(int layout) {
        return layout == LAYOUT_BANGLA ? "অ-ক" : "ABC";
    }

    // ---- IME subtypes (v1.9.1) ----
    // The 4 Lipi layouts are registered as Android IME subtypes
    // (res/xml/method.xml) so the system "Change keyboard"
    // dialog — like Gboard's, the user's screenshot — lists
    // them together with Gboard/other keyboards. subtypeId is
    // stable across updates so Android keeps enabled subtypes
    // enabled; imeSubtypeExtraValue carries the layout key.
    public static final int[] SUBTYPE_IDS = {1, 2, 3, 4};
    public static final String[] SUBTYPE_EXTRA_VALUES = {
        "layout=english", "layout=bengali_phonetic",
        "layout=avro", "layout=bangla"
    };
    public static final String[] SUBTYPE_LOCALES = {
        "en_US", "bn_BD", "bn_BD", "bn_BD"
    };

    /** Map a system subtype back to a Lipi layout, or -1. */
    public static int layoutForSubtype(int subtypeId,
            String extraValue) {
        for (int i = 0; i < SUBTYPE_IDS.length; i++) {
            if (subtypeId == SUBTYPE_IDS[i]) return i;
        }
        if (extraValue != null) {
            for (int i = 0; i < SUBTYPE_EXTRA_VALUES.length; i++) {
                if (extraValue.contains(SUBTYPE_EXTRA_VALUES[i])) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Long-press digit for a top-row key index (q..p), v1.9.1:
     *  English 1..0, Bengali layouts Bangla digits ১..০. */
    public static String topRowDigit(int layout, int index) {
        if (index < 0 || index > 9) return null;
        String digits = layout == LAYOUT_ENGLISH
            ? "1234567890" : "১২৩৪৫৬৭৮৯০";
        return String.valueOf(digits.charAt(index));
    }

    /** v1.9 toolbox back-button label: ABC for QWERTY layouts,
     *  অ-ক for বাংলা (returns to বাংলা keys). */
    public static String toolboxBackLabel(int layout) {
        return "← " + returnKeyLabel(layout);
    }

    /** Symbols key label on the bottom row. */
    public static String symbolsKeyLabel(int layout) {
        return layout == LAYOUT_ENGLISH ? "123" : "?১২৩";
    }

    private static final String FILE = "lipi_settings";
    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // Pure default logic, unit-tested without Android.
    public static int defaultLayout() { return LAYOUT_ENGLISH; }
    public static int defaultTheme() { return Themes.DEEP_GREEN; }

    public int layout() {
        int v = sp.getInt("layout", defaultLayout());
        return (v >= 0 && v < LAYOUT_NAMES.length) ? v : defaultLayout();
    }
    public void setLayout(int layout) { sp.edit().putInt("layout", layout).apply(); }

    public int theme() { int v = sp.getInt("theme", defaultTheme());
        return (v >= 0 && v < Themes.NAMES.length) ? v : defaultTheme(); }
    public void setTheme(int theme) { sp.edit().putInt("theme", theme).apply(); }

    public boolean sound() { return sp.getBoolean("sound", false); }
    public void setSound(boolean v) { sp.edit().putBoolean("sound", v).apply(); }

    public boolean vibration() { return sp.getBoolean("vibration", true); }
    public void setVibration(boolean v) { sp.edit().putBoolean("vibration", v).apply(); }

    public boolean autoCap() { return sp.getBoolean("autocap", true); }
    public void setAutoCap(boolean v) { sp.edit().putBoolean("autocap", v).apply(); }

    public boolean doubleSpacePeriod() { return sp.getBoolean("double_space", true); }
    public void setDoubleSpacePeriod(boolean v) { sp.edit().putBoolean("double_space", v).apply(); }

    public boolean keyPopup() { return sp.getBoolean("key_popup", true); }
    public void setKeyPopup(boolean v) { sp.edit().putBoolean("key_popup", v).apply(); }

    public boolean numberRow() { return sp.getBoolean("number_row", false); }
    public void setNumberRow(boolean v) { sp.edit().putBoolean("number_row", v).apply(); }

    /** Learned suggestion choice for a roman word (never from password fields). */
    public String learned(String roman) {
        return sp.getString("learn_" + roman.toLowerCase(), null);
    }
    public void learn(String roman, String chosen) {
        sp.edit().putString("learn_" + roman.toLowerCase(), chosen).apply();
    }

    /** All learned roman -> Bengali choices (Dictionary page). */
    public java.util.Map<String, String> learnedWords() {
        java.util.TreeMap<String, String> out =
            new java.util.TreeMap<String, String>();
        for (java.util.Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith("learn_")
                    && e.getValue() instanceof String) {
                out.put(e.getKey().substring(6), (String) e.getValue());
            }
        }
        return out;
    }
    public void removeLearnedWord(String roman) {
        if (roman == null) return;
        sp.edit().remove("learn_" + roman.toLowerCase()).apply();
    }
    public void clearLearnedWords() {
        android.content.SharedPreferences.Editor ed = sp.edit();
        for (String key : sp.getAll().keySet()) {
            if (key.startsWith("learn_")) ed.remove(key);
        }
        ed.remove("en_learned");
        ed.apply();
    }

    /** Learned English words (v1.8), space-separated, phone-only,
     *  never learned from password/email/URL fields. */
    public String learnedEnglish() {
        return sp.getString("en_learned", "");
    }
    public java.util.List<String> learnedEnglishList() {
        java.util.List<String> out = new java.util.ArrayList<String>();
        String raw = learnedEnglish();
        if (raw == null || raw.isEmpty()) return out;
        for (String w : raw.split(" ")) {
            if (!w.isEmpty() && !out.contains(w)) out.add(w);
        }
        return out;
    }
    public void removeLearnedEnglish(String word) {
        if (word == null) return;
        String target = word.toLowerCase();
        java.util.List<String> list = learnedEnglishList();
        if (!list.remove(target)) return;
        StringBuilder sb = new StringBuilder();
        for (String e : list) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(e);
        }
        sp.edit().putString("en_learned", sb.toString()).apply();
    }
    public void learnEnglish(String word) {
        if (word == null) return;
        String w = word.toLowerCase();
        if (w.length() < 2 || !w.matches("[a-z']+")) return;
        java.util.LinkedHashSet<String> set =
            new java.util.LinkedHashSet<String>();
        set.add(w);
        for (String e : learnedEnglish().split(" ")) {
            if (!e.isEmpty()) set.add(e);
            if (set.size() >= 500) break;
        }
        StringBuilder sb = new StringBuilder();
        for (String e : set) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(e);
        }
        sp.edit().putString("en_learned", sb.toString()).apply();
    }
    public void clearPersonalPairs() {
        sp.edit().remove("personal_pairs").apply();
    }
    public void clearRecentEmoji() {
        sp.edit().remove("recent_emoji").apply();
    }

    // ---- UX & customization preferences ----
    public static final int HEIGHT_COMPACT = 0;
    public static final int HEIGHT_NORMAL = 1;
    public static final int HEIGHT_TALL = 2;
    public static final String[] HEIGHT_NAMES = {"Compact", "Normal", "Tall"};

    public static float heightScale(int level) {
        if (level == HEIGHT_COMPACT) return 0.88f;
        if (level == HEIGHT_TALL) return 1.12f;
        return 1.0f;
    }

    public int keyboardHeight() {
        int v = sp.getInt("kb_height", HEIGHT_NORMAL);
        return (v >= HEIGHT_COMPACT && v <= HEIGHT_TALL) ? v : HEIGHT_NORMAL;
    }
    public void setKeyboardHeight(int v) {
        sp.edit().putInt("kb_height", v).apply();
    }

    public static final int ONE_HAND_OFF = 0;
    public static final int ONE_HAND_LEFT = 1;
    public static final int ONE_HAND_RIGHT = 2;
    public static final String[] ONE_HAND_NAMES = {"Off", "Left", "Right"};

    public int oneHanded() {
        int v = sp.getInt("one_handed", ONE_HAND_OFF);
        return (v >= ONE_HAND_OFF && v <= ONE_HAND_RIGHT) ? v : ONE_HAND_OFF;
    }
    public void setOneHanded(int v) {
        sp.edit().putInt("one_handed", v).apply();
    }

    /** Key hints default OFF (v1.2.0): the keyboard keeps its
     *  familiar clean look until the user turns hints on. */
    public static boolean defaultKeyHints() { return false; }
    public boolean showKeyHints() {
        return sp.getBoolean("key_hints", defaultKeyHints());
    }
    public void setShowKeyHints(boolean v) { sp.edit().putBoolean("key_hints", v).apply(); }

    /** User-defined offline text shortcuts (snippets). */
    public java.util.List<TextShortcuts.Entry> textShortcuts() {
        return TextShortcuts.parse(sp.getString("text_shortcuts", ""));
    }
    public void setTextShortcuts(java.util.List<TextShortcuts.Entry> list) {
        sp.edit().putString("text_shortcuts",
            TextShortcuts.serialize(list)).apply();
    }
    public void clearTextShortcuts() {
        sp.edit().remove("text_shortcuts").apply();
    }

    public boolean smartSuggestions() { return sp.getBoolean("smart_suggestions", true); }
    public void setSmartSuggestions(boolean v) { sp.edit().putBoolean("smart_suggestions", v).apply(); }

    public boolean nextWord() { return sp.getBoolean("next_word", true); }
    public void setNextWord(boolean v) { sp.edit().putBoolean("next_word", v).apply(); }

    /** Bengali Phonetic auto-correct (v1.6, default ON): tor types
     *  তোর, literal তর stays in the strip to tap back. */
    public boolean autoCorrect() { return sp.getBoolean("auto_correct", true); }
    public void setAutoCorrect(boolean v) { sp.edit().putBoolean("auto_correct", v).apply(); }

    /** Personal next-word pairs, learned on this phone only. Never
     *  written from password/private fields. */
    public String personalPairs() { return sp.getString("personal_pairs", ""); }
    public void setPersonalPairs(String data) {
        sp.edit().putString("personal_pairs", data).apply();
    }

    /** Pinned clipboard clips (v1.1.0): saved only in Lipi's
     *  private storage on this phone, delete anytime. Unpinned
     *  clipboard history stays session-only in memory. */
    public java.util.List<String> pinnedClips() {
        return ClipboardPins.parse(sp.getString("pinned_clips", ""));
    }
    public void setPinnedClips(java.util.List<String> pins) {
        sp.edit().putString("pinned_clips",
            ClipboardPins.serialize(pins)).apply();
    }
    public void clearPinnedClips() {
        sp.edit().remove("pinned_clips").apply();
    }

    /** Self-copied clip guard (v1.2.0): when Lipi's own settings
     *  tap-to-copy (recent emoji, pinned clip, source URL) puts
     *  text on the system clipboard, only a hash token + time are
     *  stored here so the IME never captures that copy into its
     *  session clipboard history. The clip text itself is not
     *  duplicated into preferences. */
    public void markSelfCopiedClip(String token, long atMs) {
        sp.edit().putString("self_clip_token", token)
            .putLong("self_clip_at", atMs).apply();
    }
    public String selfCopiedClipToken() {
        return sp.getString("self_clip_token", null);
    }
    public long selfCopiedClipAt() {
        return sp.getLong("self_clip_at", 0L);
    }
    public void clearSelfCopiedClip() {
        sp.edit().remove("self_clip_token")
            .remove("self_clip_at").apply();
    }

    /** Recent emoji, most recent first, stored as a space-separated string. */
    public String recentEmoji() { return sp.getString("recent_emoji", ""); }
    public void addRecentEmoji(String emoji) {
        String cur = recentEmoji();
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
        set.add(emoji);
        if (!cur.isEmpty()) {
            for (String e : cur.split(" ")) {
                if (!e.isEmpty()) set.add(e);
                if (set.size() >= 32) break;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String e : set) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(e);
        }
        sp.edit().putString("recent_emoji", sb.toString()).apply();
    }
}
