package com.keyboard.lipi;

import java.util.ArrayList;
import java.util.List;

/**
 * Direct Bengali layout named "বাংলা" (v1.6, the user's reference
 * image), replacing the old জাতীয়/Jatiya layout.
 *
 * Keys, exactly as the reference:
 *   অ আ ই ঈ উ ঊ এ ঐ ও ঔ
 *   ক খ গ ঘ ঙ চ ছ জ ঝ ঞ
 *   ট ঠ ড ঢ ণ ত থ দ ধ ন
 *   প ফ ব ভ ম য র ল শ ষ
 *   স হ ড় ঢ় য় ৎ ◌্য ক্ষ ◌ঁ ⌫
 *
 * Behaviour: consonant + vowel key gives the kar (ক + আ = কা,
 * ক + ই = কি, ক + ও = কো, ক + ঔ = কৌ; অ after a consonant is the
 * inherent vowel, so nothing is added). A vowel at the start of a
 * word or after another vowel/sign is the independent form.
 * Conjuncts: long-press a consonant for its hasanta form (ক্) and
 * ফলা forms (ক্র ক্য ক্ব), then tap the next consonant
 * (ক্ + ত = ক্ত, ঙ্ + ক = ঙ্ক, প্ + র = প্র, ত্ + র = ত্র).
 * Long-press জ also offers জ্ঞ, long-press ক also ক্ষ, long-press অ
 * offers ঋ, long-press ঁ offers ং and ঃ, long-press য-ফলা offers
 * র-ফলা and ব-ফলা.
 *
 * Pure Java so the typing rules are unit-testable.
 */
public final class BanglaLayout {

    private BanglaLayout() {}

    public static final String[] VOWELS =
        {"অ", "আ", "ই", "ঈ", "উ", "ঊ", "এ", "ঐ", "ও", "ঔ"};
    public static final String[] ROW2 =
        {"ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ"};
    public static final String[] ROW3 =
        {"ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন"};
    public static final String[] ROW4 =
        {"প", "ফ", "ব", "ভ", "ম", "য", "র", "ল", "শ", "ষ"};
    /** Last row before backspace: স হ ড় ঢ় য় ৎ য-ফলা ক্ষ ঁ */
    public static final String[] ROW5 =
        {"স", "হ", "ড়", "ঢ়", "য়", "ৎ", "্য", "ক্ষ", "ঁ"};

    public static final String YA_PHALA = "্য";
    public static final String KHA = "ক্ষ";
    public static final String CHANDRABINDU = "ঁ";

    /** Display label: ফলা/ঁ keys get a dotted circle. */
    public static String label(String key) {
        if (key.equals(YA_PHALA)) return "◌্য";
        if (key.equals(CHANDRABINDU)) return "◌ঁ";
        return key;
    }

    public static boolean isVowelKey(String key) {
        for (String v : VOWELS) if (v.equals(key)) return true;
        return key.equals("ঋ");
    }

    /** Kar sign for an independent vowel (অ = inherent, no sign). */
    public static String karFor(String vowel) {
        if (vowel.equals("অ")) return "";
        if (vowel.equals("আ")) return "া";
        if (vowel.equals("ই")) return "ি";
        if (vowel.equals("ঈ")) return "ী";
        if (vowel.equals("উ")) return "ু";
        if (vowel.equals("ঊ")) return "ূ";
        if (vowel.equals("ঋ")) return "ৃ";
        if (vowel.equals("এ")) return "ে";
        if (vowel.equals("ঐ")) return "ৈ";
        if (vowel.equals("ও")) return "ো";
        if (vowel.equals("ঔ")) return "ৌ";
        return "";
    }

    public static boolean isKar(String s) {
        return s.length() == 1 && "ািীুূৃেৈোৌৗ".indexOf(s.charAt(0)) >= 0;
    }

    public static boolean isConsonant(char c) {
        return "কখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহ".indexOf(c) >= 0;
    }

    public static boolean isIndependentVowel(char c) {
        return "অআইঈউঊঋএঐওঔ".indexOf(c) >= 0;
    }

    /**
     * What a vowel key press inserts, given the character before the
     * cursor (0 if none). If the result starts with "\b" the caller
     * first deletes one character before the cursor (hasanta case:
     * ক্ + ই = কি, ক্ + অ = ক).
     */
    public static String vowelOutput(String vowel, char prev) {
        if (prev == '্') return "\b" + karFor(vowel);
        if (isConsonant(prev) || prev == '়') return karFor(vowel);
        return vowel;
    }

    /**
     * What a non-vowel key press inserts, given the character before
     * the cursor. য-ফলা at word start types য; after a consonant it
     * adds ্য. ক্ষ and ঁ insert as-is.
     */
    public static String keyOutput(String key, char prev) {
        if (key.equals(YA_PHALA)) {
            return (isConsonant(prev) || prev == '়' || prev == '্')
                ? YA_PHALA : "য";
        }
        return key;
    }

    /** Long-press alternates for a key (null/empty if none). */
    public static String[] longPressAlternates(String key) {
        if (key.equals("অ")) return new String[]{"ঋ"};
        if (key.equals(CHANDRABINDU)) return new String[]{"ং", "ঃ"};
        if (key.equals(YA_PHALA)) return new String[]{"্র", "্ব"};
        if (key.equals("ড়")) return new String[]{"ড"};
        if (key.equals("ঢ়")) return new String[]{"ঢ"};
        if (key.equals("য়")) return new String[]{"য"};
        if (key.length() == 1 && isConsonant(key.charAt(0))) {
            List<String> alts = new ArrayList<String>();
            alts.add(key + "্");          // hasanta: ক্ + ত = ক্ত
            alts.add(key + "্র");         // র-ফলা: প্র ত্র
            alts.add(key + YA_PHALA);     // য-ফলা
            alts.add(key + "্ব");         // ব-ফলা
            if (key.equals("ক")) alts.add(KHA);
            if (key.equals("জ")) alts.add("জ্ঞ");
            if (key.equals("হ")) alts.add("হ্ম");
            return alts.toArray(new String[alts.size()]);
        }
        return null;
    }

    /**
     * Grapheme-ish backspace length for the text before the cursor:
     * a kar/ঁ/ং sign alone, ড়/ঢ়/য় as one unit, or a consonant with
     * its whole hasanta chain (ক্ষ, ক্ত) as one unit.
     */
    public static int deleteLength(CharSequence before) {
        if (before == null || before.length() == 0) return 1;
        int len = before.length();
        char last = before.charAt(len - 1);
        if (Character.isLowSurrogate(last) && len >= 2
                && Character.isHighSurrogate(before.charAt(len - 2))) {
            return 2;
        }
        int delete = 1;
        int i = len - 1;
        if (last == '়' && len >= 2 && isConsonant(before.charAt(len - 2))) {
            delete = 2;
            i = len - 2;
        } else if (!isConsonant(last)) {
            return 1;
        }
        while (i >= 2) {
            if (before.charAt(i - 1) != '্') break;
            if (isConsonant(before.charAt(i - 2))) {
                delete += 2;
                i -= 2;
            } else if (i >= 3 && before.charAt(i - 2) == '়'
                    && isConsonant(before.charAt(i - 3))) {
                // Nukta consonant (ড়/ঢ়/য়) inside a conjunct chain.
                delete += 3;
                i -= 3;
            } else {
                break;
            }
        }
        return delete;
    }
}
