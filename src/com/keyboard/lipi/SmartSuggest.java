package com.keyboard.lipi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Lipi's own smart-suggestion engine (v1.3). Pure Java, unit-testable.
 *
 * Data (loaded once on a background thread, never on the key path):
 *  - words.txt: Bengali word list from MinhasKamal/BengaliDictionary
 *    (GPL-3.0), cleaned and de-duplicated.
 *  - phonetic.txt: top ~40k roman phonetic forms with frequency from
 *    the same GPL repo, cleaned and merged case-insensitively.
 *  - bigrams.txt: next-word predictions derived from Bengali Wikipedia
 *    (CC BY-SA 4.0); raw articles are not shipped, only word pairs.
 *
 * Queries are binary searches / bounded scans so a keypress never
 * waits on this class.
 */
public final class SmartSuggest {

    // Everyday seed words: the GPL list is formal-leaning and lacks
    // common chat words (তোমাকে, ভালোবাসি, আসসালামু...). Seeds are
    // available instantly, before the big data finishes loading.
    private static final String[] SEED_WORDS = {
        "আসসালামু", "আলাইকুম", "ওয়ালাইকুম", "ধন্যবাদ", "আপনাকে",
        "তোমাকে", "আমাকে", "তাকে", "আমাদের", "তোমাদের", "আপনাদের",
        "ভালোবাসা", "ভালোবাসি", "ভালোবাসার", "ভালো", "সুন্দরী",
        "সুন্দর", "চিঠি", "গাড়ি", "বাড়ি", "আমি", "তুমি", "আপনি",
        "কেমন", "আছো", "আছেন", "আছি", "কোথায়", "কি", "কেন",
        "কখন", "আজকে", "কালকে", "এখন", "পরে", "আগে", "খুব",
        "অনেক", "একটু", "ঠিক", "আছে", "হবে", "করব", "যাব",
        "আসব", "খাব", "দেখা", "কথা", "বলো", "শোনো", "জানি",
        "বুঝি", "চাই", "পারি", "লাগবে", "দাও", "নাও", "চলো",
        "বসো", "খাও", "ঘুম", "কাজ", "টাকা", "বাজার", "স্কুল",
        "বন্ধু", "ভাই", "বোন", "আব্বা", "আম্মা", "মা", "বাবা",
        "ছেলে", "মেয়ে", "মানুষ", "দেশ", "বাংলাদেশ", "ঢাকা",
        "বাংলা", "ইনশাআল্লাহ", "আল্লাহ", "হাফেজ", "শুভ", "সকাল",
        "রাত্রি", "জন্মদিন", "মিস", "কষ্ট", "খুশি", "দুঃখ",
        // v1.5: the user's anthem line + chandrabindu everyday words
        // (GPL list lacks তোমায়/তোমার/চিরদিন/বাজায়).
        "আমার", "সোনার", "তোমায়", "তোমার", "চিরদিন", "আকাশ",
        "বাতাস", "প্রাণে", "বাজায়", "বাঁশি", "ফাঁক", "চাঁদ",
        "বসব", "চলব", "চাইব", "করতে", "যেতে", "হাসব", "খেলব",
        // v1.6: everyday possessive for auto-correct (tor -> তোর;
        // literal তর is a rare formal dictionary word).
        "তোর",
        // v1.8 corpus audit: everyday inflected forms the GPL list
        // lacks (tomate typed তমাতে; নিয়ে/দিয়ে/জন্য/হয়/কোনো/যে
        // were not dictionary words at all, so spell-check and
        // auto-correct could never offer them).
        "তোমাতে", "আমাতে", "তোমাদেরকে", "নিয়ে", "দিয়ে", "হয়ে",
        "হয়", "জন্য", "কোনো", "যে", "হয়েছে", "একটি", "সব",
        "নয়", "যায়", "দেওয়া", "পর্যন্ত", "সরকার", "নতুন",
        "হচ্ছে", "আরও", "করে", "হবে", "আমরা", "তবে", "রাজ্য",
        "হলো", "ছিল", "থেকে", "বলে", "করা", "করার", "পারে",
        "পরে", "আছে", "ছিলাম", "গেছে", "এসেছে", "দেখা", "হবে",
        "কেমন", "কোথায়", "কখন", "কেন", "কী", "কি", "এই",
        "ওই", "সেই", "যা", "তা", "এটা", "ওটা", "সেটা",
        "করতে", "যেতে", "খেতে", "দিতে", "নিতে", "হতে", "বলতে",
        "শুনতে", "দেখতে", "পড়তে", "লিখতে", "ঘুমাতে", "বসতে",
        // v1.9 everyday words.
        "সৌদি", "প্রবাসী", "কেউ", "কৌ", "কৈ", "আইসো", "ইসলাম", "খাইছো", "করতেছো", "দেখছো",
        "বলছো", "আসলাম", "শুনলাম", "বসলাম",
    };

    private String[] words = seedWords();            // sorted Bengali words

    private static String[] seedWords() {
        String[] seed = SEED_WORDS.clone();
        Arrays.sort(seed);
        return seed;
    }
    private static final java.util.Set<String> SEED_SET =
        new java.util.HashSet<String>(Arrays.asList(SEED_WORDS));

    private String[] phoneticRoman = new String[0];  // sorted roman forms
    private int[] phoneticFreq = new int[0];
    private final Map<String, String[]> bigrams = new HashMap<String, String[]>();
    // v1.8 corpus spell map: roman form -> Bengali word, generated
    // at build time by inverting the corpus romanisation over the
    // dictionary + Wikipedia vocabulary (tools/build_romanmap.py).
    // HashMap lookup only; never blocks a keypress.
    private final Map<String, String> romanMap =
        new HashMap<String, String>();
    // v1.9.1 word-frequency score: bigrams.txt prev words are in
    // Wikipedia unigram-frequency order (build_data.py), so rank
    // gives a Zipf-like score 30000/rank. Everyday seed words get
    // a floor in wordScore(). Built at load; hash lookup per key.
    private final Map<String, Integer> rankScore =
        new HashMap<String, Integer>();
    private final Map<String, List<String>> nearCache =
        new HashMap<String, List<String>>();
    private volatile boolean loaded = false;

    public boolean isLoaded() { return loaded; }
    public int wordCount() { return words.length; }
    public int phoneticCount() { return phoneticRoman.length; }
    public int bigramCount() { return bigrams.size(); }
    public int romanMapCount() { return romanMap.size(); }

    /** Corpus-decoded Bengali word for a roman form, or null. */
    public String corpusWord(String roman) {
        if (roman == null || romanMap.isEmpty()) return null;
        return romanMap.get(roman.toLowerCase());
    }

    public void load(InputStream wordsIn, InputStream phoneticIn,
                     InputStream bigramsIn) throws IOException {
        load(wordsIn, phoneticIn, bigramsIn, null);
    }

    public void load(InputStream wordsIn, InputStream phoneticIn,
                     InputStream bigramsIn, InputStream romanMapIn)
            throws IOException {
        // Bigrams first: their vocabulary (real Wikipedia words,
        // incl. inflected forms like নিয়ে/দিয়ে/হয়েছে that the
        // GPL list lacks) joins the dictionary, so isWord and
        // corrections recognise everyday spellings (v1.8 audit).
        List<String> bigramLines = readLines(bigramsIn);
        java.util.Set<String> vocab =
            new java.util.HashSet<String>(readLines(wordsIn));
        for (String seed : SEED_WORDS) vocab.add(seed);
        for (String line : bigramLines) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            vocab.add(line.substring(0, tab));
            for (String next : line.substring(tab + 1).split(" ")) {
                if (!next.isEmpty()) vocab.add(next);
            }
        }
        List<String> w = new ArrayList<String>(vocab);
        Collections.sort(w);
        words = w.toArray(new String[w.size()]);

        List<String> lines = readLines(phoneticIn);
        List<String[]> pairs = new ArrayList<String[]>();
        for (String line : lines) {
            int tab = line.indexOf('\t');
            if (tab > 0) pairs.add(new String[]{line.substring(0, tab),
                line.substring(tab + 1)});
        }
        Collections.sort(pairs, new Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) {
                return a[0].compareTo(b[0]);
            }
        });
        phoneticRoman = new String[pairs.size()];
        phoneticFreq = new int[pairs.size()];
        for (int i = 0; i < pairs.size(); i++) {
            phoneticRoman[i] = pairs.get(i)[0];
            try {
                phoneticFreq[i] = Integer.parseInt(pairs.get(i)[1].trim());
            } catch (NumberFormatException e) {
                phoneticFreq[i] = 1;
            }
        }

        int rank = 0;
        for (String line : bigramLines) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            rank++;
            String prev = line.substring(0, tab);
            int score = 30000 / rank;
            if (score > 1) rankScore.put(prev, score);
            String[] next = line.substring(tab + 1).split(" ");
            if (next.length > 0) bigrams.put(prev, next);
        }
        synchronized (nearCache) { nearCache.clear(); }
        if (romanMapIn != null) {
            for (String line : readLines(romanMapIn)) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    romanMap.put(line.substring(0, tab),
                                 line.substring(tab + 1));
                }
            }
        }
        loaded = true;
    }

    private static List<String> readLines(InputStream in) throws IOException {
        List<String> out = new ArrayList<String>();
        BufferedReader br = new BufferedReader(
            new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty()) out.add(line);
        }
        br.close();
        return out;
    }

    // ---------------------------------------------------------------
    // Dictionary queries
    // ---------------------------------------------------------------

    /** Everyday seed word (instant, pre-load, high confidence). */
    public boolean isSeed(String bn) {
        return bn != null && SEED_SET.contains(bn);
    }

    public boolean isWord(String bn) {
        if (bn == null || bn.isEmpty()) return false;
        return Arrays.binarySearch(words, bn) >= 0;
    }

    private static int lowerBound(String[] arr, String key) {
        int i = Arrays.binarySearch(arr, key);
        return i >= 0 ? i : -i - 1;
    }

    /** Dictionary words starting with the Bengali prefix (বাংলা direct layout and
     *  phonetic completion). Bounded scan. */
    public List<String> prefixWords(String bnPrefix, int limit) {
        List<String> out = new ArrayList<String>();
        if (bnPrefix == null || bnPrefix.isEmpty()) return out;
        int i = lowerBound(words, bnPrefix);
        int scanned = 0;
        // Collect a bounded window, then rank everyday seed words
        // and shorter completions first (v1.8: alphabetical order
        // offered ভালোবাসতেন before ভালোবাসা).
        while (i < words.length && out.size() < 60 && scanned < 2000
                && words[i].startsWith(bnPrefix)) {
            if (!words[i].equals(bnPrefix)) out.add(words[i]);
            i++;
            scanned++;
        }
        Collections.sort(out, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                int sa = SEED_SET.contains(a) ? 0 : 1;
                int sb = SEED_SET.contains(b) ? 0 : 1;
                if (sa != sb) return sa - sb;
                if (a.length() != b.length()) {
                    return a.length() - b.length();
                }
                return a.compareTo(b);
            }
        });
        return out.size() > limit ? out.subList(0, limit) : out;
    }

    /** Roman phonetic completions ranked by frequency, e.g. typing
     *  "bha" offers bhalo. Returns roman forms; caller transliterates. */
    public List<String> phoneticCompletions(String romanPrefix, int limit) {
        List<String> out = new ArrayList<String>();
        if (!loaded || romanPrefix == null || romanPrefix.length() < 2) return out;
        String prefix = romanPrefix.toLowerCase();
        int i = lowerBound(phoneticRoman, prefix);
        // v1.9 bounded top-k by frequency: no boxed index list and
        // no sorting thousands of matches on the key path.
        String[] best = new String[limit];
        int[] bestFreq = new int[limit];
        int bestCount = 0;
        int scanned = 0;
        while (i < phoneticRoman.length && scanned < 6000
                && phoneticRoman[i].startsWith(prefix)) {
            String w = phoneticRoman[i];
            int freq = phoneticFreq[i];
            i++;
            scanned++;
            if (w.length() <= prefix.length()) continue;
            if (bestCount < limit) {
                best[bestCount] = w;
                bestFreq[bestCount] = freq;
                bestCount++;
            } else if (limit > 0) {
                int worst = 0;
                for (int k = 1; k < limit; k++) {
                    if (bestFreq[k] < bestFreq[worst]) worst = k;
                }
                if (freq > bestFreq[worst]) {
                    best[worst] = w;
                    bestFreq[worst] = freq;
                }
            }
        }
        for (int a = 1; a < bestCount; a++) {
            String w = best[a];
            int f = bestFreq[a];
            int b = a - 1;
            while (b >= 0 && bestFreq[b] < f) {
                best[b + 1] = best[b];
                bestFreq[b + 1] = bestFreq[b];
                b--;
            }
            best[b + 1] = w;
            bestFreq[b + 1] = f;
        }
        for (int a = 0; a < bestCount; a++) out.add(best[a]);
        return out;
    }

    public int phoneticFrequency(String roman) {
        if (!loaded || roman == null) return 0;
        int i = Arrays.binarySearch(phoneticRoman, roman.toLowerCase());
        return i >= 0 ? phoneticFreq[i] : 0;
    }

    // ---------------------------------------------------------------
    // Near-miss correction: common Bengali spelling confusions,
    // checked against the dictionary so only real words are offered.
    // ---------------------------------------------------------------

    private static final String[][] CONFUSIONS = {
        {"শ", "স"}, {"স", "শ"}, {"ষ", "শ"}, {"শ", "ষ"},
        {"ন", "ণ"}, {"ণ", "ন"}, {"জ", "য"}, {"য", "জ"},
        {"ি", "ী"}, {"ী", "ি"}, {"ু", "ূ"}, {"ূ", "ু"},
        {"চ", "ছ"}, {"ছ", "চ"}, {"ট", "ত"}, {"ত", "ট"},
        {"ড", "দ"}, {"দ", "ড"}, {"র", "ড়"}, {"ড়", "র"},
        {"ে", "ৈ"}, {"ৈ", "ে"}, {"ো", "ৌ"}, {"ৌ", "ো"}, {"ং", "ঙ"}, {"ঙ", "ং"},
        {"অ", "ও"}, {"ও", "অ"}, {"আ", "অ"}, {"এ", "ই"}, {"ই", "এ"},
    };

    // Vowel signs that chat spelling often drops: ভালবাসা for
    // ভালোবাসা, তমাকে for তোমাকে. v1.3 could not insert these, so
    // its spell-check offered nothing for the user's sentence.
    private static final String[] SIGNS = {
        "ো", "ে", "া", "ি", "ী", "ু", "ূ", "ৈ", "ৌ", "ং", "ঃ"
    };

    private static boolean isConsonant(char c) {
        return c >= 'ক' && c <= 'হ';
    }

    /**
     * v1.9 cheap seed-only corrections for the pre-commit
     * auto-correct path: chandrabindu / sign insertions and
     * confusion swaps checked against the seed hash set only.
     * No variant sorting, no prefix scans — safe before a letter
     * commits. Priority: ঁ, then ো, then other signs, then swaps
     * (বাঁশি, তোর, সুন্দরী).
     */
    public List<String> seedCorrections(String bn) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (bn == null || bn.isEmpty()) return new ArrayList<String>(out);
        // Scan the ~150 seed words with a length filter instead
        // of generating hundreds of variants (v1.9 pre-commit).
        // Priority: ঁ insertion, ো insertion, other sign, swap.
        for (int pass = 0; pass < 4; pass++) {
            for (String seed : SEED_WORDS) {
                if (seed.equals(bn)) continue;
                if (pass < 3) {
                    if (seed.length() != bn.length() + 1) continue;
                    String sign = insertedSign(bn, seed);
                    if (sign == null) continue;
                    boolean match = pass == 0 && sign.equals("ঁ")
                        || pass == 1 && sign.equals("ো")
                        || pass == 2 && !"ঁো".contains(sign)
                            && "ািীুূৃেৈৌংঃ".contains(sign);
                    if (match) out.add(seed);
                } else {
                    if (seed.length() != bn.length()) continue;
                    int diff = 0;
                    for (int i = 0; i < bn.length(); i++) {
                        if (bn.charAt(i) != seed.charAt(i)) diff++;
                        if (diff > 1) break;
                    }
                    if (diff == 1) out.add(seed);
                }
            }
        }
        return new ArrayList<String>(out);
    }

    private static String insertedSign(String literal, String cand) {
        if (cand.length() != literal.length() + 1) return null;
        int i = 0;
        while (i < literal.length()
                && literal.charAt(i) == cand.charAt(i)) i++;
        if (!literal.substring(i).equals(cand.substring(i + 1))) {
            return null;
        }
        return cand.substring(i, i + 1);
    }

    // ---------------------------------------------------------------
    // v1.9.1 frequency-weighted correction (User report: sonar typed
    // সনার with সোনার only second in the strip; "not just sonar,
    // other word types too"). Before this, auto-correct only ever
    // fired for seed words / corpus-map forms, and frequency was
    // never compared: a rare-but-dictionary literal (কম্পানি,
    // ভুমিকা, নারি) always beat the common correction (কোম্পানি,
    // ভূমিকা, নারী) in the field.
    // ---------------------------------------------------------------

    /** Everyday seed floor: chat-common even if Wikipedia-rare. */
    public static final int SEED_SCORE = 50;
    /** Auto-type gate: correction score and ratio over literal. */
    public static final int FREQ_MIN_SCORE = 15;
    public static final int FREQ_MIN_RATIO = 8;

    /**
     * Frequency score of a Bengali word: 0 = not a dictionary
     * word, 1 = dictionary word with no frequency evidence,
     * higher = more common (Wikipedia unigram rank, seed floor).
     */
    public int wordScore(String bn) {
        if (bn == null || !isWord(bn)) return 0;
        int score = 1;
        Integer ranked = rankScore.get(bn);
        if (ranked != null && ranked > score) score = ranked;
        if (SEED_SET.contains(bn) && SEED_SCORE > score) {
            score = SEED_SCORE;
        }
        return score;
    }

    /**
     * Bounded one-edit corrections eligible for auto-typing,
     * best score first: dropped ো (only when the roman spelling
     * contains o/O, so kar never becomes কারো) or ঁ insertion,
     * and common confusion swaps (শ/স, ন/ণ, ি/ী, চ/ছ, ড়/র,
     * ট/ত, জ/য, ে/ৈ, ো/ৌ...). Other sign insertions are NOT
     * eligible: they invent a vowel the roman never had
     * (sokal -> সকালে, ek -> একা, mon -> মান) and stay
     * strip-only via corrections(). Sign deletions are not
     * eligible either (kara=কারা must not become করা).
     * Cost: ~2 checks per character plus one per confusion
     * occurrence, each a binary search + hash lookup; results
     * cached (cleared on load and when the cache grows past
     * 512 entries), so the pre-commit path stays cheap.
     */
    public List<String> nearCorrections(String roman, String bn) {
        List<String> empty = new ArrayList<String>();
        if (bn == null || bn.isEmpty()) return empty;
        String key = (roman == null ? "" : roman.toLowerCase())
            + "\t" + bn;
        List<String> cached;
        synchronized (nearCache) { cached = nearCache.get(key); }
        if (cached != null) return cached;
        LinkedHashSet<String> found = new LinkedHashSet<String>();
        boolean romanHasO = roman != null
            && (roman.indexOf('o') >= 0 || roman.indexOf('O') >= 0);
        for (int i = 0; i < bn.length(); i++) {
            char c = bn.charAt(i);
            if (isConsonant(c)) {
                char next = i + 1 < bn.length() ? bn.charAt(i + 1) : 0;
                if (romanHasO && !(next >= 'া' && next <= 'ৌ')
                        && next != '্') {
                    String cand = bn.substring(0, i + 1) + "ো"
                        + bn.substring(i + 1);
                    if (isWord(cand)) found.add(cand);
                }
                int at = i + 1;
                if (at < bn.length() && bn.charAt(at) >= 'া'
                        && bn.charAt(at) <= 'ৌ') at++;
                if (at >= bn.length() || bn.charAt(at) != 'ঁ') {
                    String cand = bn.substring(0, at) + "ঁ"
                        + bn.substring(at);
                    if (isWord(cand)) found.add(cand);
                }
            } else if (c >= 'অ' && c <= 'ঔ') {
                String cand = bn.substring(0, i + 1) + "ঁ"
                    + bn.substring(i + 1);
                if (isWord(cand)) found.add(cand);
            }
        }
        for (String[] pair : CONFUSIONS) {
            int from = 0;
            while (true) {
                int at = bn.indexOf(pair[0], from);
                if (at < 0) break;
                String cand = bn.substring(0, at) + pair[1]
                    + bn.substring(at + pair[0].length());
                if (isWord(cand)) found.add(cand);
                from = at + pair[0].length();
            }
        }
        found.remove(bn);
        List<String> out = new ArrayList<String>(found);
        Collections.sort(out, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                int sa = wordScore(a), sb = wordScore(b);
                return sa != sb ? sb - sa : a.compareTo(b);
            }
        });
        if (out.size() > 8) out = out.subList(0, 8);
        synchronized (nearCache) {
            if (nearCache.size() > 512) nearCache.clear();
            nearCache.put(key, out);
        }
        return out;
    }

    /**
     * The common correction to auto-type over a rare/wrong
     * literal, or null: best near correction must be genuinely
     * common (score >= 15) and at least 8x the literal's score.
     * Names stay untouched because their corrections are rare
     * too (mohammad মহাম্মাদ -> মোহাম্মাদ scores 3; ali আলি 20
     * vs আলী 84 is only ~4x; rani/kali/asha similar).
     */
    public String frequencyCorrection(String roman, String bn) {
        if (bn == null || isSeed(bn)) return null;
        List<String> near = nearCorrections(roman, bn);
        if (near.isEmpty()) return null;
        String best = near.get(0);
        int bestScore = wordScore(best);
        int literalScore = Math.max(1, wordScore(bn));
        if (bestScore >= FREQ_MIN_SCORE
                && bestScore >= FREQ_MIN_RATIO * literalScore) {
            return best;
        }
        return null;
    }

    /**
     * Dictionary-checked corrections and completions of a typed
     * Bengali form: confusion swaps, missing/extra vowel signs,
     * hasanta variants, and prefix completions of corrected forms
     * (ভালবা -> ভালোবা -> ভালোবাসা). Exact words rank before
     * completions.
     */
    public List<String> corrections(String bn, int limit) {
        if (bn == null || bn.isEmpty()) return new ArrayList<String>();
        // Variant -> priority (lower first). v1.5: chandrabindu and
        // o-kar insertions rank first — they are what chat spelling
        // drops (বাশি -> বাঁশি, ফাক -> ফাঁক, তমায় -> তোমায়,
        // ভালবাসা -> ভালোবাসা) — then other signs, confusions,
        // deletions. Seed everyday words win ties.
        java.util.Map<String, Integer> variants =
            new java.util.LinkedHashMap<String, Integer>();
        // Chandrabindu after a consonant cluster: ঁ goes AFTER the
        // vowel sign (বাঁশি = ব + া + ঁ), which the old sign
        // insertion skipped because a sign already followed.
        for (int i = 0; i < bn.length(); i++) {
            char c = bn.charAt(i);
            int at = -1;
            if (isConsonant(c)) {
                at = i + 1;
                if (at < bn.length() && bn.charAt(at) >= 'া'
                        && bn.charAt(at) <= 'ৌ') at++;
            } else if (c >= 'অ' && c <= 'ঔ') {
                at = i + 1;
            }
            if (at > 0 && (at >= bn.length()
                    || "ঁংঃ".indexOf(bn.charAt(at)) < 0)) {
                putVariant(variants,
                    bn.substring(0, at) + "ঁ" + bn.substring(at), 0);
            }
        }
        // Insert a missing vowel sign after each consonant.
        for (int i = 0; i < bn.length(); i++) {
            if (!isConsonant(bn.charAt(i))) continue;
            if (i + 1 < bn.length()) {
                char next = bn.charAt(i + 1);
                if (next >= 'া' && next <= 'ৌ' || next == '্') continue;
            }
            for (String sign : SIGNS) {
                putVariant(variants, bn.substring(0, i + 1) + sign
                    + bn.substring(i + 1), sign.equals("ো") ? 1 : 2);
            }
        }
        for (String[] pair : CONFUSIONS) {
            int from = 0;
            while (true) {
                int at = bn.indexOf(pair[0], from);
                if (at < 0) break;
                putVariant(variants, bn.substring(0, at) + pair[1]
                    + bn.substring(at + pair[0].length()), 3);
                from = at + pair[0].length();
            }
        }
        // Remove an extra vowel sign / hasanta.
        for (int i = 0; i < bn.length(); i++) {
            char c = bn.charAt(i);
            if (c >= 'া' && c <= 'ৌ' || c == '্') {
                putVariant(variants,
                    bn.substring(0, i) + bn.substring(i + 1), 4);
            }
        }
        variants.remove(bn);
        List<String> ordered = new ArrayList<String>(variants.keySet());
        Collections.sort(ordered, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                int pa = variants.get(a) - (SEED_SET.contains(a) ? 10 : 0);
                int pb = variants.get(b) - (SEED_SET.contains(b) ? 10 : 0);
                return pa != pb ? pa - pb : a.compareTo(b);
            }
        });
        List<String> exactList = new ArrayList<String>();
        LinkedHashSet<String> completions = new LinkedHashSet<String>();
        for (String variant : ordered) {
            if (isWord(variant)) exactList.add(variant);
        }
        // v1.9.1: exact corrections rank by frequency weighted
        // by edit type (সনার -> সোনার before সিনার; নারি ->
        // নারী before নাড়ি). Dropped ঁ/ো insertions weigh most,
        // deletions least: plain frequency let common short
        // deletion forms (বনা -> বন, আলি -> আল) push the real
        // correction (বোনা, আলী) out of the strip.
        Collections.sort(exactList, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                int sa = weightedScore(a, variants.get(a));
                int sb = weightedScore(b, variants.get(b));
                if (sa != sb) return sb - sa;
                int pa = variants.get(a), pb = variants.get(b);
                return pa != pb ? pa - pb : a.compareTo(b);
            }
        });
        LinkedHashSet<String> exact =
            new LinkedHashSet<String>(exactList);
        if (exact.size() < limit) {
            // Collect a window, then rank seed/short completions
            // first so ভালোবাসা beats ভালোবাসতেন (v1.8).
            int tried = 0;
            for (String variant : ordered) {
                // v1.9: bound prefix-completion work per key.
                if (completions.size() >= 12 || tried >= 8) break;
                if (variant.length() < 3) continue;
                tried++;
                completions.addAll(prefixWords(variant, 3));
            }
            List<String> ranked =
                new ArrayList<String>(completions);
            Collections.sort(ranked, new Comparator<String>() {
                @Override public int compare(String a, String b) {
                    int sa = SEED_SET.contains(a) ? 0 : 1;
                    int sb = SEED_SET.contains(b) ? 0 : 1;
                    if (sa != sb) return sa - sb;
                    if (a.length() != b.length()) {
                        return a.length() - b.length();
                    }
                    return a.compareTo(b);
                }
            });
            completions = new LinkedHashSet<String>(ranked);
        }
        LinkedHashSet<String> out = new LinkedHashSet<String>(exact);
        out.addAll(completions);
        List<String> result = new ArrayList<String>(out);
        return result.size() > limit ? result.subList(0, limit) : result;
    }

    /** Frequency score weighted by correction edit type. */
    private int weightedScore(String bn, int priority) {
        int score = wordScore(bn);
        if (priority <= 1) return score * 4;       // ঁ / ো dropped
        if (priority <= 3) return score * 2;       // sign / swap
        return score / 4;                          // deletion
    }

    private static void putVariant(java.util.Map<String, Integer> map,
                                   String variant, int priority) {
        Integer old = map.get(variant);
        if (old == null || priority < old) map.put(variant, priority);
    }

    // ---------------------------------------------------------------
    // Next-word prediction: personal pairs first (learned on-device),
    // then chat seed phrases (v1.1.0 pack), then Wikipedia bigrams that formal text rarely contains.
    // ---------------------------------------------------------------

    private static final Map<String, String[]> SEED_NEXT =
        new HashMap<String, String[]>();
    static {
        SEED_NEXT.put("আসসালামু", new String[]{"আলাইকুম"});
        SEED_NEXT.put("কেমন", new String[]{"আছো", "আছেন", "আছিস"});
        SEED_NEXT.put("ধন্যবাদ", new String[]{"আপনাকে", "তোমাকে"});
        SEED_NEXT.put("শুভ", new String[]{"সকাল", "রাত্রি", "জন্মদিন"});
        SEED_NEXT.put("আমি", new String[]{"ভালো", "আছি", "তোমাকে"});
        SEED_NEXT.put("তুমি", new String[]{"কেমন", "কোথায়", "কি"});
        SEED_NEXT.put("আপনি", new String[]{"কেমন", "কোথায়", "কি"});
        SEED_NEXT.put("আল্লাহ", new String[]{"হাফেজ", "ভরসা"});
        SEED_NEXT.put("ইনশাআল্লাহ", new String[]{"হবে", "দেখা"});
        SEED_NEXT.put("ভালো", new String[]{"আছি", "থেকো", "লাগছে"});
        SEED_NEXT.put("আজকে", new String[]{"কি", "আমি", "খুব"});
        SEED_NEXT.put("কালকে", new String[]{"আসব", "যাব", "দেখা"});
        // v1.1.0 chat seed pack (hand-written): 91 starting
        // words / 280 suggestions. Existing seeds above keep
        // priority; pack words extend them, and all seeds rank
        // above formal Wikipedia bigrams. Personal pairs win.
        mergeSeed("ওয়ালাইকুম", new String[]{"আসসালাম"});
        mergeSeed("শুভ", new String[]{"সকাল", "দুপুর", "বিকাল", "সন্ধ্যা", "রাত্রি", "জন্মদিন"});
        mergeSeed("ঈদ", new String[]{"মোবারক"});
        mergeSeed("জন্মদিনের", new String[]{"শুভেচ্ছা"});
        mergeSeed("অনেক", new String[]{"ধন্যবাদ", "ভালো", "কাজ", "সময়"});
        mergeSeed("মাফ", new String[]{"করবেন", "করো"});
        mergeSeed("দুঃখিত", new String[]{"আমি"});
        mergeSeed("অভিনন্দন", new String[]{"জানাই", "তোমাকে", "আপনাকে"});
        mergeSeed("আল্লাহ", new String[]{"হাফেজ", "ভরসা", "রহমত"});
        mergeSeed("ইনশাআল্লাহ", new String[]{"হবে", "দেখা", "আসবো", "যাবো"});
        mergeSeed("মাশাআল্লাহ", new String[]{"খুব", "সুন্দর"});
        mergeSeed("আলহামদুলিল্লাহ", new String[]{"ভালো", "আছি"});
        mergeSeed("সে", new String[]{"কেমন", "কোথায়", "আসবে", "বলেছে"});
        mergeSeed("তারা", new String[]{"কোথায়", "কেমন", "আসবে"});
        mergeSeed("এটা", new String[]{"কী", "কি", "কার", "কোথায়"});
        mergeSeed("ওটা", new String[]{"কী", "কোথায়"});
        mergeSeed("কখন", new String[]{"আসবে", "আসবেন", "যাবে", "হবে"});
        mergeSeed("কেন", new String[]{"আসোনি", "এমন", "হলো"});
        mergeSeed("কার", new String[]{"সাথে", "জন্য", "বাসা"});
        mergeSeed("কোথায়", new String[]{"আছো", "আছেন", "যাচ্ছো", "যাবেন"});
        mergeSeed("কী", new String[]{"করছো", "করছেন", "হয়েছে", "খবর"});
        mergeSeed("কি", new String[]{"করছো", "খবর", "হয়েছে"});
        mergeSeed("খবর", new String[]{"কি", "কী", "ভালো"});
        mergeSeed("আমি", new String[]{"ভালো", "আছি", "এখন", "বাসায়", "কাজে", "যাচ্ছি", "আসছি"});
        mergeSeed("এখন", new String[]{"কোথায়", "কি", "ঘুমাবো", "কাজে", "বাসায়"});
        mergeSeed("পরে", new String[]{"কথা", "দেখা", "ফোন", "আসবো"});
        mergeSeed("কথা", new String[]{"হবে", "বলো", "শোনো"});
        mergeSeed("ফোন", new String[]{"দাও", "দিন", "করো", "দিচ্ছি"});
        mergeSeed("কল", new String[]{"দাও", "দিচ্ছি", "ধরো"});
        mergeSeed("মেসেজ", new String[]{"দাও", "দিয়েছি", "পেয়েছো"});
        mergeSeed("ছবি", new String[]{"পাঠাও", "পাঠিয়েছি", "সুন্দর"});
        mergeSeed("অপেক্ষা", new String[]{"করো", "করুন", "করছি"});
        mergeSeed("তাড়াতাড়ি", new String[]{"আসো", "আসুন", "করো"});
        mergeSeed("সাবধানে", new String[]{"যেও", "যাবেন", "থেকো"});
        mergeSeed("ভালো", new String[]{"আছি", "আছো", "থেকো", "লাগছে", "হয়েছে"});
        mergeSeed("নিজের", new String[]{"যত্ন", "খেয়াল"});
        mergeSeed("যত্ন", new String[]{"নিও", "নিবেন"});
        mergeSeed("খেয়েছো", new String[]{"কি", "তুমি"});
        mergeSeed("খেয়েছেন", new String[]{"কি", "আপনি"});
        mergeSeed("খাবার", new String[]{"খেয়েছি", "খাবো", "রেডি"});
        mergeSeed("ঘুম", new String[]{"থেকে", "পাচ্ছে", "আসছে", "হয়নি"});
        mergeSeed("ঘুমাতে", new String[]{"যাচ্ছি", "যাবো"});
        mergeSeed("উঠেছি", new String[]{"সকালে", "এখনই"});
        mergeSeed("বাসায়", new String[]{"আছি", "যাচ্ছি", "পৌঁছেছি", "সবাই"});
        mergeSeed("বাড়িতে", new String[]{"সবাই", "আছি", "যাবো"});
        mergeSeed("সবাই", new String[]{"ভালো", "কেমন", "আছে"});
        mergeSeed("মা", new String[]{"কেমন", "ভালো", "আছেন", "বলেছেন"});
        mergeSeed("বাবা", new String[]{"কেমন", "ভালো", "আছেন", "বলেছেন"});
        mergeSeed("ভাই", new String[]{"কেমন", "কোথায়", "আসবে"});
        mergeSeed("বোন", new String[]{"কেমন", "কোথায়"});
        mergeSeed("বন্ধু", new String[]{"কেমন", "কোথায়", "আমার"});
        mergeSeed("কাজ", new String[]{"শেষ", "শুরু", "আছে", "করছি"});
        mergeSeed("কাজে", new String[]{"আছি", "যাচ্ছি", "ব্যস্ত"});
        mergeSeed("ডিউটি", new String[]{"শেষ", "শুরু", "আছে"});
        mergeSeed("অফিসে", new String[]{"আছি", "যাচ্ছি"});
        mergeSeed("বেতন", new String[]{"পেয়েছি", "হয়েছে", "পাবো"});
        mergeSeed("টাকা", new String[]{"পাঠিয়েছি", "পাঠাবো", "লাগবে", "পেয়েছো"});
        mergeSeed("ব্যাংকে", new String[]{"গিয়েছিলাম", "যাবো", "পাঠিয়েছি"});
        mergeSeed("ছুটি", new String[]{"পেয়েছি", "পাবো", "শেষ"});
        mergeSeed("দেশে", new String[]{"যাবো", "যাব", "আসবো", "সবাই"});
        mergeSeed("যাবো", new String[]{"বাসায়", "দেশে", "কালকে", "ইনশাআল্লাহ"});
        mergeSeed("যাব", new String[]{"বাসায়", "দেশে", "কালকে"});
        mergeSeed("আসবো", new String[]{"কালকে", "বাসায়", "ইনশাআল্লাহ"});
        mergeSeed("আসব", new String[]{"কালকে", "বাসায়"});
        mergeSeed("বিমানের", new String[]{"টিকিট"});
        mergeSeed("টিকিট", new String[]{"কেটেছি", "পেয়েছি", "কাটবো"});
        mergeSeed("সৌদি", new String[]{"আরবে", "আরব", "আছি"});
        mergeSeed("রিয়াদে", new String[]{"আছি", "থাকি"});
        mergeSeed("দাম্মামে", new String[]{"আছি"});
        mergeSeed("বাংলাদেশে", new String[]{"যাবো", "বাড়ি", "সবাই"});
        mergeSeed("ঢাকায়", new String[]{"আছি", "যাবো", "পৌঁছেছি"});
        mergeSeed("আজ", new String[]{"খুব", "কি", "বৃষ্টি", "গরম"});
        mergeSeed("আজকে", new String[]{"কি", "আমি", "খুব", "বৃষ্টি", "গরম"});
        mergeSeed("কাল", new String[]{"সকালে", "দেখা", "আসবো"});
        mergeSeed("কালকে", new String[]{"আসবো", "যাবো", "দেখা", "সকালে"});
        mergeSeed("আগামীকাল", new String[]{"দেখা", "আসবো", "যাবো"});
        mergeSeed("সকালে", new String[]{"উঠেছি", "কাজ", "দেখা"});
        mergeSeed("রাতে", new String[]{"কথা", "ঘুমাবো", "খাবো"});
        mergeSeed("খুব", new String[]{"ভালো", "গরম", "ক্লান্ত", "ব্যস্ত", "সুন্দর"});
        mergeSeed("মন", new String[]{"খারাপ", "ভালো", "চায়"});
        mergeSeed("শরীর", new String[]{"খারাপ", "ভালো", "কেমন"});
        mergeSeed("ক্লান্ত", new String[]{"লাগছে", "আমি", "খুব"});
        mergeSeed("ক্ষুধা", new String[]{"লেগেছে", "পেয়েছে"});
        mergeSeed("ব্যস্ত", new String[]{"আছি", "ছিলাম", "আজকে"});
        mergeSeed("গরম", new String[]{"পড়েছে", "লাগছে", "খুব"});
        mergeSeed("বৃষ্টি", new String[]{"হচ্ছে", "হয়েছে", "পড়ছে"});
        mergeSeed("সুন্দর", new String[]{"লাগছে", "হয়েছে", "ছবি"});
        mergeSeed("দেখা", new String[]{"হবে", "করবো", "হয়েছে"});
        mergeSeed("হবে", new String[]{"ইনশাআল্লাহ", "কালকে", "পরে"});
        mergeSeed("ঠিক", new String[]{"আছে", "আছি", "হয়ে"});
        mergeSeed("আছে", new String[]{"কি", "নাকি", "ভালো"});
    }

    private static void mergeSeed(String prev, String[] next) {
        java.util.LinkedHashSet<String> merged =
            new java.util.LinkedHashSet<String>();
        String[] old = SEED_NEXT.get(prev);
        if (old != null) for (String s : old) merged.add(s);
        for (String s : next) merged.add(s);
        SEED_NEXT.put(prev, merged.toArray(new String[merged.size()]));
    }
    public static int seedNextWordCount() { return SEED_NEXT.size(); }
    public static int seedNextSuggestionCount() {
        int n = 0;
        for (String[] v : SEED_NEXT.values()) n += v.length;
        return n;
    }

    public List<String> nextWords(String prev,
            Map<String, Map<String, Integer>> personal, int limit) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (prev == null || prev.isEmpty()) return new ArrayList<String>(out);
        if (personal != null) {
            Map<String, Integer> mine = personal.get(prev);
            if (mine != null && !mine.isEmpty()) {
                List<Map.Entry<String, Integer>> entries =
                    new ArrayList<Map.Entry<String, Integer>>(mine.entrySet());
                Collections.sort(entries,
                    new Comparator<Map.Entry<String, Integer>>() {
                        @Override public int compare(
                                Map.Entry<String, Integer> a,
                                Map.Entry<String, Integer> b) {
                            return b.getValue() - a.getValue();
                        }
                    });
                for (Map.Entry<String, Integer> e : entries) {
                    if (out.size() >= limit) break;
                    out.add(e.getKey());
                }
            }
        }
        String[] seed = SEED_NEXT.get(prev);
        if (seed != null) {
            for (String s : seed) {
                if (out.size() >= limit) break;
                out.add(s);
            }
        }
        if (loaded) {
            String[] next = bigrams.get(prev);
            if (next != null) {
                for (String s : next) {
                    if (out.size() >= limit) break;
                    out.add(s);
                }
            }
        }
        return new ArrayList<String>(out);
    }

    // ---------------------------------------------------------------
    // Personal pair learning storage format (phone-only). One line
    // per pair: prev \t next \t count. Capped and pruned by count.
    // ---------------------------------------------------------------

    public static final int PERSONAL_CAP = 2000;

    public static void learnPair(Map<String, Map<String, Integer>> personal,
                                 String prev, String next) {
        if (prev == null || next == null || prev.isEmpty() || next.isEmpty()
                || prev.equals(next)) return;
        Map<String, Integer> mine = personal.get(prev);
        if (mine == null) {
            mine = new HashMap<String, Integer>();
            personal.put(prev, mine);
        }
        Integer c = mine.get(next);
        mine.put(next, c == null ? 1 : c + 1);
        prunePersonal(personal);
    }

    public static void prunePersonal(Map<String, Map<String, Integer>> personal) {
        int total = 0;
        for (Map<String, Integer> m : personal.values()) total += m.size();
        while (total > PERSONAL_CAP) {
            // Drop the least-used pair.
            String worstPrev = null, worstNext = null;
            int worst = Integer.MAX_VALUE;
            for (Map.Entry<String, Map<String, Integer>> e : personal.entrySet()) {
                for (Map.Entry<String, Integer> n : e.getValue().entrySet()) {
                    if (n.getValue() < worst) {
                        worst = n.getValue();
                        worstPrev = e.getKey();
                        worstNext = n.getKey();
                    }
                }
            }
            if (worstPrev == null) break;
            personal.get(worstPrev).remove(worstNext);
            if (personal.get(worstPrev).isEmpty()) personal.remove(worstPrev);
            total--;
        }
    }

    public static String serializePersonal(
            Map<String, Map<String, Integer>> personal) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Map<String, Integer>> e : personal.entrySet()) {
            for (Map.Entry<String, Integer> n : e.getValue().entrySet()) {
                sb.append(e.getKey()).append('\t').append(n.getKey())
                  .append('\t').append(n.getValue()).append('\n');
            }
        }
        return sb.toString();
    }

    public static Map<String, Map<String, Integer>> parsePersonal(String data) {
        Map<String, Map<String, Integer>> personal =
            new HashMap<String, Map<String, Integer>>();
        if (data == null || data.isEmpty()) return personal;
        for (String line : data.split("\n")) {
            String[] p = line.split("\t");
            if (p.length != 3) continue;
            try {
                Map<String, Integer> mine = personal.get(p[0]);
                if (mine == null) {
                    mine = new HashMap<String, Integer>();
                    personal.put(p[0], mine);
                }
                mine.put(p[1], Integer.parseInt(p[2].trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return personal;
    }
}
