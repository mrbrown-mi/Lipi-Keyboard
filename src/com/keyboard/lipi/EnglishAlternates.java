package com.keyboard.lipi;

/** English long-press styled letters (v1.1.1), like Gboard:
 *  long-press a -> à á â ä æ ã å ā. Primary variants first
 *  (they sit on the popup's bottom row, nearest the finger).
 *  Top-row letters (q w e r t y u i o p) return null: their
 *  long-press stays the number (q=1 .. p=0, v1.9.1). Pure,
 *  unit-tested. Bengali Phonetic / Avro অভ্র do not use this. */
public final class EnglishAlternates {

    private EnglishAlternates() {}

    public static boolean isTopRow(char c) {
        return "qwertyuiop".indexOf(Character.toLowerCase(c)) >= 0;
    }

    /** Styled variants for a letter, or null if none / top row.
     *  upper=true gives capital variants (À Á Â Ä Æ ...). */
    public static String[] forLetter(char c, boolean upper) {
        String variants;
        switch (Character.toLowerCase(c)) {
            case 'a': variants = "àáâäæãåā"; break;
            case 's': variants = "ßśšşŝș"; break;
            case 'd': variants = "đðď"; break;
            case 'f': variants = "ƒ"; break;
            case 'g': variants = "ğĝġģ"; break;
            case 'h': variants = "ĥḥ"; break;
            case 'j': variants = "ĵ"; break;
            case 'k': variants = "ķ"; break;
            case 'l': variants = "łĺľļḷ"; break;
            case 'z': variants = "źżž"; break;
            case 'x': variants = "ẋ"; break;
            case 'c': variants = "çćčĉċ"; break;
            case 'v': variants = "ṽ"; break;
            case 'b': variants = "ḅ"; break;
            case 'n': variants = "ñńňņṇ"; break;
            case 'm': variants = "ṃṁ"; break;
            default: return null; // top row keeps number long-press
        }
        String[] out = new String[variants.length()];
        for (int i = 0; i < variants.length(); i++) {
            char v = variants.charAt(i);
            if (upper) v = upperVariant(v);
            out[i] = String.valueOf(v);
        }
        return out;
    }

    private static char upperVariant(char v) {
        if (v == 'ß') return 'ẞ';
        if (v == 'ƒ') return 'Ƒ';
        return Character.toUpperCase(v);
    }
}
