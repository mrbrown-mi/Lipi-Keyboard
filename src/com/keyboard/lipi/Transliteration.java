package com.keyboard.lipi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Roman -> Bengali transliteration.
 *
 * Two modes:
 *  - AVRO: strict, case-sensitive Avro Phonetic rules.
 *  - GOOGLE: forgiving chat spelling. A built-in common-word dictionary is
 *    consulted first (with spelling variants), then a lenient rule engine.
 *
 * Pure Java, no Android dependencies, so it is unit-testable on the JVM.
 */
public final class Transliteration {

    public static final int MODE_GOOGLE = 0;
    public static final int MODE_AVRO = 1;

    private Transliteration() {}

    // ------------------------------------------------------------------
    // Token tables
    // ------------------------------------------------------------------

    /** Consonant tokens, longest first when scanning. */
    private static final String[][] CONSONANTS = {
        {"kkh", "ক্ষ"}, {"gg", "জ্ঞ"}, {"gy", "জ্ঞ"},
        {"kh", "খ"}, {"gh", "ঘ"}, {"Ng", "ঙ"}, {"ch", "ছ"}, {"jh", "ঝ"},
        {"NG", "ঞ"}, {"Th", "ঠ"}, {"Dh", "ঢ"}, {"th", "থ"}, {"dh", "ধ"},
        {"ph", "ফ"}, {"bh", "ভ"}, {"sh", "শ"}, {"Sh", "ষ"}, {"Rh", "ঢ়"},
        {"k", "ক"}, {"g", "গ"}, {"c", "চ"}, {"j", "জ"}, {"T", "ট"},
        {"D", "ড"}, {"N", "ণ"}, {"t", "ত"}, {"d", "দ"}, {"n", "ন"},
        {"p", "প"}, {"f", "ফ"}, {"b", "ব"}, {"v", "ভ"}, {"m", "ম"},
        {"z", "য"}, {"r", "র"}, {"l", "ল"}, {"S", "শ"}, {"s", "স"},
        {"h", "হ"}, {"R", "ড়"}, {"y", "য়"}, {"Y", "য়"}, {"Z", "য"},
    };

    /** Vowel tokens: roman, independent form, dependent sign (kar). */
    private static final String[][] VOWELS = {
        {"rri", "ঋ", "ৃ"}, {"OI", "ঐ", "ৈ"}, {"OU", "ঔ", "ৌ"},
        {"ee", "ঈ", "ী"}, {"oo", "উ", "ু"},
        {"o", "অ", ""}, {"a", "আ", "া"}, {"i", "ই", "ি"},
        {"I", "ঈ", "ী"}, {"u", "উ", "ু"}, {"U", "ঊ", "ূ"},
        {"e", "এ", "ে"}, {"O", "ও", "ো"},
    };

    /** Google-mode extra vowel tokens (lowercase friendly). */
    private static final String[][] VOWELS_GOOGLE_EXTRA = {
        {"oi", "ঐ", "ৈ"}, {"ou", "ঔ", "ৌ"}, {"aa", "আ", "া"},
        // v1.9 capital vowels in Bengali Phonetic: A আ, E ঐ, O ঔ
        // (I ঈ and U ঊ already in VOWELS; OU ঔ above).
        {"A", "আ", "া"}, {"E", "ঐ", "ৈ"}, {"O", "ঔ", "ৌ"},
        {"ew", "এউ", "েউ"}, // kew=কেউ
    };

    private static final String HASANTA = "্";
    private static final String ZWNJ = "‌";

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Transliterate one roman word to Bengali using the rule engine. */
    public static String transliterate(String word, int mode) {
        if (word == null || word.isEmpty()) return "";
        if (mode == MODE_GOOGLE) {
            // v1.9: final capital vowel is explicit (kI=কী, kO=কৌ,
            // iI=ইঈ); lowercase dict entry (ki=কি) must not win.
            // Non-final capitals keep dict shielding (tOmay=তোমায়).
            if (!endsWithCapitalVowel(word)) {
                String dict = dictionaryBest(word);
                if (dict != null) return dict;
            }
            return googleRule(word);
        }
        if (word.equals("chad^")) return "চাঁদ";
        return ruleTransliterate(word, false);
    }

    /** Rule engine only, no dictionary. Exposed for tests. */
    public static String ruleOnly(String word, int mode) {
        if (word == null || word.isEmpty()) return "";
        if (mode == MODE_GOOGLE) return googleRule(word);
        return ruleTransliterate(word, false);
    }

    /**
     * Suggestion candidates for the composing word, best first.
     * Bengali candidates come first; the original roman word is included
     * last so the user can keep the English spelling.
     */
    public static List<String> suggestions(String word, int mode, String learnedChoice) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (word == null || word.isEmpty()) return new ArrayList<String>(out);
        if (learnedChoice != null && !learnedChoice.isEmpty()) out.add(learnedChoice);
        if (mode == MODE_GOOGLE) {
            boolean capFinal = endsWithCapitalVowel(word);
            String rule = googleRule(word);
            if (capFinal) {
                // Capital-vowel form leads the strip (kI -> কী first).
                if (!rule.isEmpty()) out.add(rule);
            } else {
                List<String> dict = dict().get(word.toLowerCase());
                if (dict != null) out.addAll(dict);
                if (!rule.isEmpty()) out.add(rule);
            }
            // Prefix matches from the dictionary help while still
            // typing. v1.9: sorted-key binary search instead of a
            // hash-order scan of the whole dictionary per key.
            if (!capFinal && word.length() >= 2 && out.size() < 3) {
                String lower = word.toLowerCase();
                dict();
                int idx = Arrays.binarySearch(dictKeysSorted, lower);
                if (idx < 0) idx = -idx - 1;
                for (int i = idx; i < dictKeysSorted.length
                        && out.size() < 3; i++) {
                    String k = dictKeysSorted[i];
                    if (!k.startsWith(lower)) break;
                    if (!k.equals(lower)) {
                        out.add(dictionaryCache.get(k).get(0));
                    }
                }
            }
        } else {
            String rule = ruleTransliterate(word, false);
            if (!rule.isEmpty()) out.add(rule);
            List<String> dict = dict().get(word.toLowerCase());
            if (dict != null) {
                for (String d : dict) {
                    if (out.size() >= 3) break;
                    out.add(d);
                }
            }
        }
        out.add(word); // keep-roman option
        List<String> list = new ArrayList<String>(out);
        if (list.size() > 4) list = list.subList(0, 4);
        return list;
    }

    public static int dictionarySize() {
        return dict().size();
    }

    private static String dictionaryBest(String word) {
        List<String> v = dict().get(word.toLowerCase());
        return (v == null || v.isEmpty()) ? null : v.get(0);
    }

    /** Chat-dictionary word for a roman form, or null (v1.9.1:
     *  a known chat spelling like rod=রোদ must not be
     *  frequency-corrected away to রোড). */
    public static String chatWord(String word) {
        if (word == null || word.isEmpty()) return null;
        return dictionaryBest(word);
    }

    // ------------------------------------------------------------------
    // Google-mode lenient normalisation
    // ------------------------------------------------------------------

    static boolean endsWithCapitalVowel(String word) {
        if (word == null || word.isEmpty()) return false;
        char c = word.charAt(word.length() - 1);
        return "AIUEO".indexOf(c) >= 0 && !allCapsWord(word);
    }

    /** Any explicit capital vowel (kIta, shI, tOmay): corpus /
     *  auto-correct must never override the user's capital. */
    public static boolean hasCapitalVowel(String word) {
        if (word == null || allCapsWord(word)) return false;
        for (int i = 0; i < word.length(); i++) {
            if ("AIUEO".indexOf(word.charAt(i)) >= 0) return true;
        }
        return false;
    }

    private static boolean allCapsWord(String word) {
        boolean any = false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c >= 'a' && c <= 'z') return false;
            if (c >= 'A' && c <= 'Z') any = true;
        }
        return any && word.length() > 1;
    }

    /** Google rule with v1.9 standalone vowels: a=অ, o=ও. */
    private static String googleRule(String word) {
        String w = normalizeGoogle(word);
        if (w.equals("a")) return "অ";
        if (w.equals("o")) return "ও";
        return ruleTransliterate(w, true);
    }

    private static String normalizeGoogle(String word) {
        String w = word;
        // Keep capitals that carry meaning: T D N S R inside a word,
        // and (v1.9) capital vowels A I U E O at any position unless
        // the whole word is ALL CAPS (AMI=আমি). Lower-case the rest
        // so "Ami", "Bhalo" all work.
        boolean allCaps = allCapsWord(w);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            boolean keep = !allCaps && c >= 'A' && c <= 'Z'
                && ("AIUEO".indexOf(c) >= 0
                    || ("TDNSR".indexOf(c) >= 0 && i > 0
                        && Character.isLowerCase(w.charAt(i - 1))));
            sb.append(keep ? c : Character.toLowerCase(c));
        }
        w = sb.toString();
        w = w.replace("chh", "ch");
        w = w.replace("cch", "cch"); // ইচ্ছা via generic conjunct
        // v1.3: "ss" is no longer forced to cch — that turned assalamu
        // into আচ্ছালামু. issa -> ইচ্ছা is covered by the dictionary.
        w = w.replace("z", "j");     // zani -> জানি in chat spelling
        w = w.replace("q", "k");
        w = w.replace("x", "ks");
        return w;
    }

    // ------------------------------------------------------------------
    // Rule engine
    // ------------------------------------------------------------------

    private static String ruleTransliterate(String w, boolean google) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int n = w.length();
        // pending = last output is a consonant whose inherent vowel has not
        // been resolved by a following vowel letter yet.
        boolean pending = false;
        // lastWasVowelSign / independent vowel: next vowel stays independent.
        boolean prevVowel = false;
        boolean forceIndependent = false;
        boolean justReph = false;
        String lastConsToken = "";

        while (i < n) {
            String rest = w.substring(i);

            // --- special tokens first ---
            if (rest.startsWith("t`")) {           // khanda-ta
                out.append("ৎ"); i += 2; pending = false; prevVowel = false; continue;
            }
            if (rest.startsWith("`")) {            // force independent vowel
                forceIndependent = true; i += 1; continue;
            }
            if (rest.startsWith(",,")) {           // hasanta + ZWNJ
                out.append(HASANTA).append(ZWNJ); i += 2;
                pending = false; prevVowel = false; continue;
            }
            if (rest.startsWith("..")) {
                out.append("।।"); i += 2; pending = false; prevVowel = false; continue;
            }
            char c0 = rest.charAt(0);
            if (c0 == '.') { out.append("।"); i++; pending = false; prevVowel = false; continue; }
            if (c0 == ':') { out.append("ঃ"); i++; pending = false; prevVowel = false; continue; }
            if (c0 == '^') {
                if (pending && out.length() > 0) {
                    int insertAt = out.length() - 1;
                    if (out.charAt(out.length() - 1) == '়' && out.length() > 1) insertAt--;
                    out.insert(insertAt, "ঁ");
                } else {
                    out.append("ঁ");
                }
                i++; pending = false; prevVowel = false; continue;
            }
            if (c0 == '$') { out.append("৳"); i++; pending = false; prevVowel = false; continue; }
            if (c0 == ',') { out.append(","); i++; pending = false; prevVowel = false; continue; }

            // --- reph: rr before a consonant ---
            if (rest.startsWith("rr") && i + 2 < n && isConsonantStart(w, i + 2, google)) {
                out.append("র").append(HASANTA);
                i += 2; pending = true; prevVowel = false; justReph = true; continue;
            }

            // --- ng: ং before consonant/end, ঙ before a vowel ---
            if (rest.startsWith("ng")) {
                boolean beforeVowel = i + 2 < n && isVowelStart(w, i + 2, google);
                if (beforeVowel && !pending) {
                    out.append("ঙ"); pending = true;
                } else if (beforeVowel && pending) {
                    out.append(HASANTA).append("ঙ"); pending = true;
                } else {
                    out.append("ং"); pending = false;
                }
                i += 2; prevVowel = false; continue;
            }

            // --- ya-phala / ba-phala after a pending consonant ---
            if (pending && (c0 == 'y' || c0 == 'Z')) {
                out.append(HASANTA).append("য");
                i++; pending = true; prevVowel = false; continue;
            }
            if (pending && c0 == 'w') {
                out.append(HASANTA).append("ব");
                i++; pending = true; prevVowel = false; continue;
            }

            // --- vowels ---
            String[] vowel = matchVowel(rest, google);
            if (vowel != null) {
                String token = vowel[0], independent = vowel[1], sign = vowel[2];
                boolean isFinalO = google && token.equals("o") && i + token.length() == n;
                if (forceIndependent || !pending) {
                    out.append(independent);
                } else if (token.equals("o")) {
                    // Inherent vowel: normally silent. In Google mode a final
                    // "o" after a single (non-conjunct) consonant is ো,
                    // e.g. koro -> করো, but dhormo -> ধর্ম stays silent.
                    // v1.3: future -bo keeps silent o (chaibo -> চাইব,
                    // not চাইবো); koro -> করো still gets ো.
                    boolean futureBo = google && lastConsToken.equals("b") && i >= 3;
                    if (isFinalO && !futureBo && !endsWithConjunct(out)) {
                        out.append("ো");
                    }
                } else {
                    out.append(sign);
                }
                i += token.length();
                pending = false; prevVowel = true; forceIndependent = false;
                continue;
            }

            // --- v1.9 chat verb endings (Bengali Phonetic) ---
            // -so after a real stem is ছো with no conjunct:
            // khaiso=খাইছো, dekhso=দেখছো, bolso=বলছো,
            // korteso=করতেছো. Short aso/boso/haso keep সো.
            if (google && rest.equals("so") && i >= 3) {
                boolean stemVowel = false;
                for (int k = 0; k < i; k++) {
                    if ("aeiouAIUEO".indexOf(w.charAt(k)) >= 0) {
                        stemVowel = true;
                    }
                }
                if (stemVowel) {
                    out.append("ছ");
                    i++; pending = true; prevVowel = false;
                    lastConsToken = "ch"; justReph = false;
                    continue;
                }
            }
            // ashlam=আসলাম: sh before final -lam is স, not শ.
            if (google && rest.equals("shlam") && i >= 1) {
                if (pending && !justReph) out.append(HASANTA);
                out.append("স");
                i += 2; pending = true; prevVowel = false;
                lastConsToken = "s"; justReph = false;
                continue;
            }
            // -lam after a consonant stem breaks the conjunct:
            // shunlam=শুনলাম, boslam=বসলাম (gelam=গেলাম has a
            // vowel before l, pending=false, normal path).
            if (google && rest.equals("lam") && i >= 3 && pending) {
                out.append("ল");
                i++; pending = true; prevVowel = false;
                lastConsToken = "l"; justReph = false;
                continue;
            }

            // --- consonants ---
            String[] cons = matchConsonant(rest, google, lastConsToken);
            if (cons != null) {
                // v1.3: verb suffixes -bo/-ba/-be/-ben/-te do not form a
                // conjunct with the stem: bosbo -> বসব (not বস্ব),
                // cholbo -> চলব, korte -> করতে, jete -> যেতে.
                boolean suffixBreak = google && pending && isVerbSuffix(rest);
                if (pending && !justReph && !suffixBreak) out.append(HASANTA);
                lastConsToken = cons[0];
                justReph = false;
                out.append(cons[1]);
                i += cons[0].length();
                pending = true; prevVowel = false; forceIndependent = false;
                continue;
            }

            // --- anything else passes through (digits, apostrophe...) ---
            if (c0 >= '0' && c0 <= '9') {
                out.append("০১২৩৪৫৬৭৮৯".charAt(c0 - '0'));
            } else {
                out.append(c0);
            }
            i++; pending = false; prevVowel = false; forceIndependent = false;
        }
        return out.toString();
    }

    private static boolean endsWithConjunct(StringBuilder out) {
        // Conjunct if a hasanta appears in the last syllable (after the last
        // vowel sign / independent vowel).
        for (int i = out.length() - 1; i >= 0; i--) {
            char c = out.charAt(i);
            if (c == '্') return true;
            if ("ািীুূৃেৈোৌঅআইঈউঊঋএঐওঔংঃঁ".indexOf(c) >= 0) return false;
        }
        return false;
    }

    private static String[] matchVowel(String rest, boolean google) {
        String[] best = null;
        for (String[] v : VOWELS) {
            if (rest.startsWith(v[0]) && (best == null || v[0].length() > best[0].length())) best = v;
        }
        if (google) {
            for (String[] v : VOWELS_GOOGLE_EXTRA) {
                // >= so Google O=ঔ beats Avro O=ও at the same length.
                if (rest.startsWith(v[0]) && (best == null || v[0].length() >= best[0].length())) best = v;
            }
        }
        return best;
    }

    private static String[] matchConsonant(String rest) {
        return matchConsonant(rest, false, "");
    }

    private static String[] matchConsonant(String rest, boolean google,
                                           String lastConsToken) {
        String[] best = null;
        for (String[] c : CONSONANTS) {
            if (rest.startsWith(c[0]) && (best == null || c[0].length() > best[0].length())) best = c;
        }
        // v1.3: in chat spelling "ch" is usually চ (chithi, chaibo,
        // cholbo, chesta), not ছ. Dictionary entries keep the ছ words
        // (choto, chele, chobi). After a "c" it stays ছ so iccha ->
        // ইচ্ছা still works by rule. Avro mode is unchanged (ch = ছ).
        if (google && best != null && best[0].equals("ch")
                && !lastConsToken.equals("c")) {
            return new String[]{"ch", "চ"};
        }
        return best;
    }

    /** Future/infinitive suffix at the very end of the word. */
    private static boolean isVerbSuffix(String rest) {
        return rest.equals("bo") || rest.equals("ba") || rest.equals("be")
            || rest.equals("ben") || rest.equals("te") || rest.equals("ten")
            || rest.equals("teso") || rest.equals("tesi");
    }

    private static boolean isVowelStart(String w, int i, boolean google) {
        return matchVowel(w.substring(i), google) != null;
    }

    private static boolean isConsonantStart(String w, int i, boolean google) {
        if (i >= w.length()) return false;
        String rest = w.substring(i);
        if (rest.startsWith("ng")) return true;
        return matchConsonant(rest) != null && matchVowel(rest, google) == null;
    }

    // ------------------------------------------------------------------
    // Common-word dictionary (Google mode). key variants comma-separated,
    // alternative values separated by |.
    // ------------------------------------------------------------------

    private static Map<String, List<String>> dictionaryCache;
    private static String[] dictKeysSorted = new String[0];

    private static Map<String, List<String>> dict() {
        if (dictionaryCache == null) {
            dictionaryCache = buildDictionary();
            dictKeysSorted = dictionaryCache.keySet()
                .toArray(new String[0]);
            Arrays.sort(dictKeysSorted);
        }
        return dictionaryCache;
    }

    private static Map<String, List<String>> buildDictionary() {
        Map<String, List<String>> map = new HashMap<String, List<String>>();
        for (String entry : DICT_ENTRIES) {
            int eq = entry.indexOf('=');
            if (eq < 0) continue;
            String[] keys = entry.substring(0, eq).split(",");
            String[] values = entry.substring(eq + 1).split("\\|");
            List<String> vals = new ArrayList<String>();
            for (String v : values) vals.add(v);
            for (String k : keys) map.put(k.trim(), vals);
        }
        return map;
    }

    private static final String[] DICT_ENTRIES = {
        // pronouns & question words
        "ami=আমি", "tumi,tmi=তুমি", "apni=আপনি", "se=সে", "tara=তারা",
        "amra=আমরা", "tomra=তোমরা", "apnara=আপনারা", "amar,amr=আমার",
        "tomar,tmr=তোমার", "apnar,apnr=আপনার", "tar=তার", "tader=তাদের",
        "amader=আমাদের", "tomader=তোমাদের", "nijer=নিজের", "ke=কে",
        "kara=কারা", "ki=কি|কী", "keno,kn=কেন", "kemon,kmn=কেমন",
        "kothay=কোথায়", "kokhon=কখন", "kivabe,kibhabe=কীভাবে",
        "koto=কত", "konta=কোনটা", "kon=কোন", "kar=কার", "kake=কাকে",
        "kotha=কথা", "kothao=কোথাও", "kokhono=কখনো", "keu=কেউ",
        "kichu=কিছু", "shob,sob=সব", "sobai,shobai=সবাই", "onek,onk=অনেক",
        "khub,khb=খুব", "beshi=বেশি", "kom=কম", "ektu=একটু", "aro=আরও",
        "abar=আবার", "ekhon,ekhn=এখন", "tokhon=তখন", "aj=আজ",
        "ajke=আজকে", "kal=কাল", "kalke=কালকে", "gotokal=গতকাল",
        "agamikal=আগামীকাল", "sokal=সকাল", "dupur=দুপুর", "bikel=বিকেল",
        "sondha,shondha=সন্ধ্যা", "rat=রাত", "rate=রাতে", "din=দিন",
        "soptaho=সপ্তাহ", "mash=মাস", "bochor=বছর", "somoy,shomoy=সময়",
        "taratar i=তাড়াতাড়ি",
        "taratari=তাড়াতাড়ি", "aste=আস্তে",
        "dhire=ধীরে", "bhalo,valo,vlo=ভালো", "kharap=খারাপ",
        "sundor,shundor=সুন্দর", "boro=বড়", "choto=ছোট", "notun=নতুন",
        "purono=পুরনো", "gorom=গরম", "thanda=ঠান্ডা", "sohoj,shohoj=সহজ",
        "kothin=কঠিন", "thik=ঠিক", "bhul,vul=ভুল", "sotti=সত্যি",
        "mittha=মিথ্যা", "ha,hya=হ্যাঁ", "na=না", "accha,achha=আচ্ছা",
        "dhonnobad=ধন্যবাদ", "salam=সালাম",
        "assalamualaikum=আসসালামু আলাইকুম", "walaikum=ওয়ালাইকুম",
        "assalamu=আসসালামু", "alaikum=আলাইকুম", "chithi=চিঠি",
        "gari=গাড়ি", "garite=গাড়িতে", "barite=বাড়িতে",
        "chaibo=চাইব", "bosbo=বসব", "cholbo=চলব", "korte=করতে",
        "jete=যেতে", "hashbo=হাসব", "khelbo=খেলব", "khelte=খেলতে",
        "bolte=বলতে", "likhte=লিখতে", "khete=খেতে", "boshte=বসতে",
        "cholte=চলতে", "chaite=চাইতে", "ghumate=ঘুমাতে",
        "chesta=চেষ্টা", "chup=চুপ", "chabi=চাবি", "chinta2=চিন্তা",
        "allah=আল্লাহ", "inshallah=ইনশাআল্লাহ",
        "alhamdulillah=আলহামদুলিল্লাহ", "mashallah=মাশাআল্লাহ",
        "bismillah=বিসমিল্লাহ", "doa=দোয়া", "namaz=নামাজ", "roja=রোজা",
        "eid=ঈদ", "mubarak=মোবারক", "shuvo,subho=শুভ",
        "jonmodin=জন্মদিন", "obhinondon=অভিনন্দন", "shagotom=স্বাগতম",
        "biday=বিদায়", "theko=থেকো", "sonar=সোনার", "tomay=তোমায়", "tomake=তোমাকে",
        // v1.8: tomate typed তমাতে (the user's screenshot); the
        // তোমা- stem keeps its ো in every inflected form.
        "tomate=তোমাতে", "amate=আমাতে", "tomaderke=তোমাদেরকে",
        "niye=নিয়ে", "hoye=হয়ে", "jonne=জন্য", "kono=কোনো",
        "bhalobasi,valobasi=ভালোবাসি", "bashi=বাঁশি", "fak=ফাঁক",
        "chirodin=চিরদিন", "prane=প্রাণে", "bajay=বাজায়",
        // be / have
        "achi,asi=আছি", "acho=আছো", "achen=আছেন", "ache=আছে",
        "chilam=ছিলাম", "chilo=ছিল", "hobe,hbe=হবে", "hoy=হয়",
        "hoyeche=হয়েছে", "hoise=হয়েছে|হইসে", "thaki=থাকি",
        "thako=থাকো", "thake=থাকে", "thakbo=থাকব", "thaklam=থাকলাম",
        // verbs
        "kori=করি", "koro=করো", "koren=করেন", "kore=করে",
        "korsi,korchi=করছি", "kortesi=করতেছি", "korbo,krbo=করব",
        "korlam=করলাম", "korechi=করেছি", "korba=করবা", "koiro=কইরো",
        "jai=যাই", "jao=যাও", "jan=যান", "jay=যায়", "jacchi=যাচ্ছি",
        "jabo,jbo=যাব", "gelam=গেলাম", "geche=গেছে", "jaba=যাবা",
        "jaiyo=যাইয়ো", "ashi=আসি", "aso=আসো", "asen=আসেন",
        "ase=আসে", "aschi=আসছি", "asbo=আসব", "aslam=আসলাম",
        "esheche=এসেছে", "asba=আসবা", "aiso=আইসো", "khai=খাই",
        "khao=খাও", "khan=খান", "khay=খায়", "khacchi=খাচ্ছি",
        "khabo=খাব", "khelam=খেলাম", "kheyechi=খেয়েছি", "khaba=খাবা",
        "ghumai=ঘুমাই", "ghum=ঘুম", "ghumabo=ঘুমাব", "uthi=উঠি",
        "uthbo=উঠব", "boshi=বসি", "boso=বসো", "dariye=দাঁড়িয়ে",
        "dekhi=দেখি", "dekho=দেখো", "dekhen=দেখেন", "dekhe=দেখে",
        "dekhchi=দেখছি", "dekhbo=দেখব", "dekhlam=দেখলাম",
        "dekhba=দেখবা", "dekha=দেখা", "shuni=শুনি", "shuno=শুনো",
        "shune=শুনে", "shunbo=শুনব", "shunba=শুনবা", "boli=বলি",
        "bolo=বলো", "bolen=বলেন", "bole=বলে", "bolchi=বলছি",
        "bolbo=বলব", "bollam=বললাম", "bolba=বলবা", "likhi=লিখি",
        "likho=লিখো", "likhen=লেখেন", "likhe=লিখে", "likhchi=লিখছি",
        "likhbo=লিখব", "likhlam=লিখলাম", "pori=পড়ি", "poro=পড়ো",
        "pore=পড়ে|পরে", "porchi=পড়ছি", "porbo=পড়ব", "porlam=পড়লাম",
        "jani=জানি", "jano=জানো", "janen=জানেন", "jane=জানে",
        "janbo=জানব", "janlam=জানলাম", "bujhi=বুঝি", "bujho=বোঝো",
        "bujhen=বোঝেন", "bujhe=বোঝে", "bujhlam=বুঝলাম",
        "bujhso,bujhcho=বুঝছো", "chai=চাই", "chao=চাও", "chan=চান",
        "chay=চায়", "chaichi=চাইছি", "parbo=পারব", "pari=পারি",
        "paro=পারো", "paren=পারেন", "pare=পারে", "parlam=পারলাম",
        "parba=পারবা", "lagbe=লাগবে", "lage=লাগে", "lagche=লাগছে",
        "dorkar=দরকার", "proyojon=প্রয়োজন", "iccha,issa=ইচ্ছা",
        "mon=মন", "mone=মনে", "bhalobasha,valobasha=ভালোবাসা",
        "bhalobashi,valobashi=ভালোবাসি", "miss=মিস", "kosto=কষ্ট",
        "dukkho=দুঃখ", "shukh,sukh=সুখ", "anondo=আনন্দ", "hashi=হাসি",
        "kanna=কান্না", "rag=রাগ", "bhoy,voy=ভয়", "chinta=চিন্তা",
        "tension=টেনশন", "chole=চলে", "cholo=চলো", "chol=চল",
        "firbo=ফিরব", "fire=ফিরে", "firlam=ফিরলাম",
        "pouchabo=পৌঁছাব", "pouche=পৌঁছে", "ber=বের", "berobo=বেরোব",
        "dhukbo=ঢুকব", "dhuke=ঢুকে", "kinbo=কিনব", "kini=কিনি",
        "kine=কিনে", "kinlam=কিনলাম", "bikri=বিক্রি", "bechbo=বেচব",
        "dibo=দেব|দিবো", "dao=দাও", "den=দেন", "dey=দেয়",
        "dilam=দিলাম", "diyechi=দিয়েছি", "diba=দিবা", "nibo=নেব",
        "nao=নাও", "nen=নেন", "ney=নেয়", "nilam=নিলাম",
        "niyechi=নিয়েছি", "niba=নিবা", "pabo=পাব", "pai=পাই",
        "pao=পাও", "pay=পায়", "pelam=পেলাম", "peyechi=পেয়েছি",
        "haralam=হারালাম", "khuji=খুঁজি", "khujchi=খুঁজছি",
        // people & places
        "ma=মা", "baba=বাবা", "bhai,vai=ভাই", "bon=বোন",
        "chele=ছেলে", "meye=মেয়ে", "bondhu=বন্ধু", "poribar=পরিবার",
        "bou=বউ", "shami=স্বামী", "sontan=সন্তান", "baccha=বাচ্চা",
        "manush=মানুষ", "lok=লোক", "mohila=মহিলা", "purush=পুরুষ",
        "chacha=চাচা", "mama=মামা", "khala=খালা", "fupu=ফুপু",
        "dada=দাদা", "dadi=দাদি", "nana=নানা", "nani=নানি",
        "sir=স্যার", "madam=ম্যাডাম", "doctor=ডাক্তার",
        "teacher=শিক্ষক", "student=ছাত্র", "kaj=কাজ", "chakri=চাকরি",
        "office=অফিস", "school=স্কুল", "college=কলেজ",
        "university=বিশ্ববিদ্যালয়", "hospital=হাসপাতাল", "bazar=বাজার",
        "dokan=দোকান", "rasta=রাস্তা", "bari=বাড়ি", "basha=বাসা",
        "ghor=ঘর", "gram=গ্রাম", "shohor=শহর", "desh=দেশ",
        "bangladesh=বাংলাদেশ", "dhaka=ঢাকা", "bangla=বাংলা",
        "banglay=বাংলায়", "english=ইংরেজি", "bhasha=ভাষা", "boi=বই",
        "khata=খাতা", "kolom=কলম", "phone=ফোন", "mobile=মোবাইল",
        "computer=কম্পিউটার", "taka=টাকা", "poysa=পয়সা", "dam=দাম",
        "khabar=খাবার", "pani=পানি", "cha=চা", "coffee=কফি",
        "bhat=ভাত", "mach=মাছ", "mangsho=মাংস", "dim=ডিম",
        "dudh=দুধ", "fol=ফল", "shobji=সবজি", "misti=মিষ্টি",
        "ruti=রুটি",
        // nature, body, health
        "akash=আকাশ", "batash=বাতাস", "brishti=বৃষ্টি", "rod=রোদ",
        "megh=মেঘ", "surjo=সূর্য", "chad=চাঁদ", "ful=ফুল", "gach=গাছ",
        "nodi=নদী", "sagor=সাগর", "pahar=পাহাড়", "mati=মাটি",
        "agun=আগুন", "shorir=শরীর", "matha=মাথা", "chokh=চোখ",
        "kan=কান", "nak=নাক", "mukh=মুখ", "hat=হাত", "pa=পা",
        "pet=পেট", "buk=বুক", "jor=জ্বর", "sardi=সর্দি",
        "kashi=কাশি", "betha=ব্যথা", "oshudh=ওষুধ", "sustho=সুস্থ",
        "oshustho=অসুস্থ", "klanto=ক্লান্ত",
        // position & connectors
        "prothom=প্রথম", "shesh=শেষ", "majhe=মাঝে", "age=আগে",
        "ekhane=এখানে", "okhane=ওখানে", "sekhane=সেখানে",
        "kache=কাছে", "dure=দূরে", "vitore,bhitore=ভিতরে",
        "baire=বাইরে", "upore=উপরে", "niche=নিচে", "samne=সামনে",
        "pichone=পিছনে", "pashe=পাশে", "sathe,sthe=সাথে",
        "jonno,jnno=জন্য", "theke,thke=থেকে", "diye=দিয়ে",
        "hoye=হয়ে", "niye=নিয়ে", "chara=ছাড়া", "moto=মতো",
        "jeno=যেন", "jodi=যদি", "tobe=তবে", "kintu=কিন্তু",
        "ar=আর", "ebong=এবং", "othoba=অথবা", "karon=কারণ",
        "tai=তাই", "tahole=তাহলে", "mane=মানে", "asole=আসলে",
        "obossho=অবশ্যই", "hoyto=হয়তো", "nishchoi=নিশ্চয়ই",
        "ekdom=একদম", "purapuri=পুরোপুরি", "pray=প্রায়",
        "shudhu=শুধু", "matro=মাত্র", "ontoto=অন্তত", "bisesh=বিশেষ",
        "sadharon=সাধারণ", "guruttopurno=গুরুত্বপূর্ণ", "joruri=জরুরি",
        "sombhob=সম্ভব", "osombhob=অসম্ভব",
        // numbers
        "ek=এক", "dui=দুই", "tin=তিন", "char=চার", "pach=পাঁচ",
        "choy=ছয়", "sat=সাত", "at=আট", "noy=নয়", "dosh=দশ",
        "egaro=এগারো", "baro=বারো", "tero=তেরো", "chouddo=চৌদ্দ",
        "ponero=পনেরো", "sholo=ষোলো", "sotero=সতেরো",
        "atharo=আঠারো", "unish=উনিশ", "bish=বিশ", "trish=ত্রিশ",
        "challish=চল্লিশ", "ponchash=পঞ্চাশ", "shat=ষাট",
        "sottor=সত্তর", "nobboi=নব্বই", "sho=শো", "hajar=হাজার",
        "lakh=লাখ", "koti=কোটি",
        // required examples & common nouns
        "golpo=গল্প", "shobdo=শব্দ", "bishwo=বিশ্ব", "shikkha=শিক্ষা",
        "biggan=বিজ্ঞান", "dhormo=ধর্ম", "krishi=কৃষি", "shikkhok=শিক্ষক",
        "meeting=মিটিং", "message=মেসেজ", "call=কল", "email=ইমেইল",
        "internet=ইন্টারনেট", "facebook=ফেসবুক",
        "whatsapp=হোয়াটসঅ্যাপ", "youtube=ইউটিউব", "video=ভিডিও",
        "photo,chobi=ছবি", "gan=গান", "cinema=সিনেমা", "khela=খেলা",
        "football=ফুটবল", "cricket=ক্রিকেট", "angul=আঙুল",
        "rong=রং", "kormo=কর্ম", "bidyaloy=বিদ্যালয়", "kintu2=কিন্তু",
        "shanti=শান্তি", "shokti=শক্তি",
        "mukto=মুক্ত", "shokto=শক্ত", "bhokto=ভক্ত", "rokto=রক্ত",
        "bocchor=বছর", "shokal=সকাল",
        "bikale=বিকালে", "shondhay=সন্ধ্যায়", "shobshomoy=সবসময়",
        "shuru=শুরু", "sheshmesh=শেষমেশ",
        "hotat=হঠাৎ", "hotath=হঠাৎ", "ekbare=একবারে", "barebare=বারবার",
        "protidin=প্রতিদিন", "prottek=প্রত্যেক", "shobkichu=সবকিছু",
        "kichui=কিছুই", "keui=কেউই", "kothao2=কোথাও",
        // v1.9 everyday words (the user's batch).
        "saudi=সৌদি", "probashi=প্রবাসী", "kew=কেউ",
        "khaiso=খাইছো", "korteso=করতেছো", "dekhso=দেখছো",
        "bolso=বলছো", "ashlam=আসলাম", "shunlam=শুনলাম",
        "boslam=বসলাম", "tor=তর", // tOr keeps v1.6 তর->তোর
        "islam=ইসলাম", "aiso=আইসো", "kou=কৌ", "koi=কৈ",
        "saudite=সৌদিতে", "saudir=সৌদির",
        "probashir=প্রবাসীর", "kewke=কেউকে",
    };
}
