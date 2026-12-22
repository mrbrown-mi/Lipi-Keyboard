package com.keyboard.lipi;

import java.util.HashMap;
import java.util.Map;

/** Long-press alternates for number/symbol keys (v1.1.0),
 *  like Gboard: fractions on digits, dash variants, Greek/math,
 *  arrows, currency. Pure, unit-tested. No Bengali letters are
 *  offered, so the phonetic-symbols rule (digits + । ৳ ং ঃ ঁ
 *  only) is preserved. */
public final class SymbolAlternates {
    private static final Map<String, String[]> MAP =
        new HashMap<String, String[]>();
    static {
        MAP.put("1", new String[]{"\u00BD","\u2153","\u00BC","\u2155","\u2159","\u2150","\u00B9","\u2081"});
        MAP.put("2", new String[]{"\u00BD","\u2154","\u00B2","\u2082"});
        MAP.put("3", new String[]{"\u2153","\u00BE","\u2157","\u00B3","\u2083"});
        MAP.put("4", new String[]{"\u00BC","\u00BE","\u2158","\u2074","\u2084"});
        MAP.put("5", new String[]{"\u2155","\u2158","\u215A","\u2075","\u2085"});
        MAP.put("6", new String[]{"\u2159","\u215A","\u2076","\u2086"});
        MAP.put("7", new String[]{"\u2150","\u2077","\u2087"});
        MAP.put("8", new String[]{"\u215B","\u2078","\u2088"});
        MAP.put("9", new String[]{"\u2151","\u2079","\u2089"});
        MAP.put("0", new String[]{"\u2070","\u2080","\u00D8","\u2205"});
        // Bengali digits: same fractions, English digit too.
        String[] bn = {"\u09E7","\u09E8","\u09E9","\u09EA","\u09EB",
            "\u09EC","\u09ED","\u09EE","\u09EF","\u09E6"};
        String[] en = {"1","2","3","4","5","6","7","8","9","0"};
        for (int i = 0; i < bn.length; i++) {
            String[] base = MAP.get(en[i]);
            String[] merged = new String[base.length + 1];
            merged[0] = en[i];
            System.arraycopy(base, 0, merged, 1, base.length);
            MAP.put(bn[i], merged);
        }
        MAP.put("-", new String[]{"\u2014","\u2013","_","\u2212","\u2022"});
        MAP.put("_", new String[]{"\u2014","\u2013","-"});
        MAP.put("=", new String[]{"\u2260","\u2248","\u221E","\u2264","\u2265","\u00B1"});
        MAP.put("+", new String[]{"\u00B1","\u2213"});
        MAP.put("*", new String[]{"\u00D7","\u2022","\u2605","\u2020"});
        MAP.put("/", new String[]{"\u00F7","\u2044","\\"});
        MAP.put("%", new String[]{"\u2030","\u00F7"});
        MAP.put("$", new String[]{"\u20AC","\u00A3","\u00A5","\u20B9","\u09F3","\u00A2"});
        MAP.put("\u09F3", new String[]{"$","\u20AC","\u00A3","\u20B9"});
        MAP.put("\u20AC", new String[]{"$","\u00A3","\u00A5"});
        MAP.put("\u00A3", new String[]{"$","\u20AC","\u00A5"});
        MAP.put("\u00A5", new String[]{"$","\u20AC","\u00A3"});
        MAP.put("^", new String[]{"\u03C0","\u03A0","\u03A9","\u00B5","\u221A","\u0394","\u00B0"});
        MAP.put("~", new String[]{"\u2248","\u221E","\u00AC"});
        MAP.put("|", new String[]{"\u2190","\u2191","\u2193","\u2192","\u00A6"});
        MAP.put("<", new String[]{"\u2264","\u00AB","\u2039","\u2190"});
        MAP.put(">", new String[]{"\u2265","\u00BB","\u203A","\u2192"});
        MAP.put("(", new String[]{"[","{","<"});
        MAP.put(")", new String[]{"]","}",">"});
        MAP.put("[", new String[]{"(","{"});
        MAP.put("]", new String[]{")","}"});
        MAP.put("{", new String[]{"(","["});
        MAP.put("}", new String[]{")","]"});
        MAP.put("!", new String[]{"\u00A1","\u203C","\u2049"});
        MAP.put("?", new String[]{"\u00BF","\u2048","\u2049"});
        MAP.put(".", new String[]{"\u2026","\u00B7"});
        MAP.put(",", new String[]{";",":","\u201A"});
        MAP.put(":", new String[]{";","\u00F7"});
        MAP.put(";", new String[]{":",","});
        MAP.put("'", new String[]{"\u2018","\u2019","\u2032","`"});
        MAP.put("\"", new String[]{"\u201C","\u201D","\u00AB","\u00BB"});
        MAP.put("`", new String[]{"'","\u2018","\u00B4"});
        MAP.put("#", new String[]{"\u2116","\u00A7"});
        MAP.put("@", new String[]{"\u00A9","\u00AE"});
        MAP.put("&", new String[]{"\u00A7","\u00B6"});
        MAP.put("\\", new String[]{"/","|"});
        MAP.put("\u00B0", new String[]{"\u2103","\u2109","\u03C0"});
        MAP.put("\u2022", new String[]{"\u00B7","\u2605","\u25CF"});
        MAP.put("\u2026", new String[]{".","\u00B7"});
        MAP.put("\u00D7", new String[]{"*","\u2715","\u2716"});
        MAP.put("\u00F7", new String[]{"/","%"});
        MAP.put("\u00A9", new String[]{"\u00AE","\u2122"});
        MAP.put("\u00AE", new String[]{"\u00A9","\u2122"});
    }

    private SymbolAlternates() {}

    public static String[] forSymbol(String symbol) {
        if (symbol == null) return null;
        return MAP.get(symbol);
    }
}
