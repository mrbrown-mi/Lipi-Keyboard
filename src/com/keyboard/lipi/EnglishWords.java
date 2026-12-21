package com.keyboard.lipi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * English word suggestions (v1.8): frequency-ranked completions
 * and corrections for the English layout, fully offline.
 *
 * Data: assets/english.txt — top ~15k words from
 * hermitdave/FrequencyWords (OpenSubtitles frequencies, CC BY-SA
 * 4.0; see DATA-LICENSES.md), loaded once on a background thread.
 * A small built-in list answers instantly before the asset loads.
 * Queries are binary search + bounded edit generation, so a
 * keypress never waits on this class.
 */
public final class EnglishWords {

    private EnglishWords() {}

    private static final String BUILTIN =
        "the of and a to in is you that it he was for on are as with his they i am an "
        + "at be this have from or one had by word but not what all were we when "
        + "your can said there use an each which she do how their if will up other "
        + "about out many then them these so some her would make like him into time "
        + "has look two more write go see number no way could people my than first "
        + "hello thanks thank please sorry yes okay ok good morning night today tomorrow "
        + "yesterday happy birthday welcome brother sister friend family love miss "
        + "keyboard typing english bangla bangladesh dhaka message phone call home "
        + "office work money food water tea rice beautiful nice great wonderful "
        + "receive because tomorrow yesterday morning evening afternoon night";

    // v1.9 contractions: cant -> can't first in the strip.
    private static final java.util.Map<String, String> CONTRACTIONS =
        new java.util.HashMap<String, String>();
    static {
        String[][] pairs = {
            {"cant", "can't"}, {"dont", "don't"}, {"wont", "won't"},
            {"im", "I'm"}, {"didnt", "didn't"}, {"isnt", "isn't"},
            {"doesnt", "doesn't"}, {"couldnt", "couldn't"},
            {"wouldnt", "wouldn't"}, {"shouldnt", "shouldn't"},
            {"havent", "haven't"}, {"hasnt", "hasn't"},
            {"wasnt", "wasn't"}, {"werent", "weren't"},
            {"arent", "aren't"}, {"aint", "ain't"},
            {"ive", "I've"}, {"ill", "I'll"}, {"id", "I'd"},
            {"youre", "you're"}, {"youve", "you've"},
            {"youll", "you'll"}, {"youd", "you'd"},
            {"hes", "he's"}, {"shes", "she's"},
            {"thats", "that's"}, {"whats", "what's"},
            {"lets", "let's"}, {"wanna", "wanna"},
            {"gonna", "gonna"}, {"gotta", "gotta"},
        };
        for (String[] pair : pairs) CONTRACTIONS.put(pair[0], pair[1]);
    }

    public static String contractionFor(String typed) {
        if (typed == null) return null;
        return CONTRACTIONS.get(typed.toLowerCase());
    }

    // v1.9 English next-word seeds (personal pairs rank first).
    private static final java.util.Map<String, String[]> SEED_NEXT =
        new java.util.HashMap<String, String[]>();
    static {
        SEED_NEXT.put("i", new String[]{"am", "have", "will"});
        SEED_NEXT.put("am", new String[]{"a", "the", "going"});
        SEED_NEXT.put("a", new String[]{"good", "little", "lot"});
        SEED_NEXT.put("the", new String[]{"same", "best", "first"});
        SEED_NEXT.put("thank", new String[]{"you", "god"});
        SEED_NEXT.put("thanks", new String[]{"for", "a"});
        SEED_NEXT.put("good", new String[]{"morning", "night", "luck"});
        SEED_NEXT.put("how", new String[]{"are", "is", "do"});
        SEED_NEXT.put("are", new String[]{"you", "we"});
        SEED_NEXT.put("you", new String[]{"are", "have", "know"});
        SEED_NEXT.put("we", new String[]{"are", "have", "will"});
        SEED_NEXT.put("he", new String[]{"is", "was", "has"});
        SEED_NEXT.put("she", new String[]{"is", "was", "has"});
        SEED_NEXT.put("it", new String[]{"is", "was"});
        SEED_NEXT.put("is", new String[]{"a", "the", "it"});
        SEED_NEXT.put("in", new String[]{"the", "a", "my"});
        SEED_NEXT.put("of", new String[]{"the", "a", "course"});
        SEED_NEXT.put("to", new String[]{"the", "be", "go"});
        SEED_NEXT.put("for", new String[]{"you", "me", "the"});
        SEED_NEXT.put("my", new String[]{"name", "friend", "brother"});
        SEED_NEXT.put("this", new String[]{"is", "was"});
        SEED_NEXT.put("that", new String[]{"is", "was", "you"});
        SEED_NEXT.put("what", new String[]{"is", "are", "do"});
        SEED_NEXT.put("please", new String[]{"help", "wait"});
        SEED_NEXT.put("happy", new String[]{"birthday", "to"});
        SEED_NEXT.put("going", new String[]{"to", "home"});
        SEED_NEXT.put("will", new String[]{"be", "come", "go"});
        SEED_NEXT.put("can", new String[]{"you", "i", "we"});
        SEED_NEXT.put("do", new String[]{"you", "not", "it"});
        SEED_NEXT.put("not", new String[]{"a", "the", "sure"});
        SEED_NEXT.put("very", new String[]{"good", "much", "nice"});
        SEED_NEXT.put("so", new String[]{"much", "good", "happy"});
    }

    public static List<String> nextWords(String prev,
            java.util.Map<String, java.util.Map<String, Integer>> personal,
            int limit) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (prev == null || prev.isEmpty()) return new ArrayList<String>(out);
        String key = prev.toLowerCase();
        if (personal != null) {
            java.util.Map<String, Integer> mine = personal.get(key);
            if (mine != null) {
                List<java.util.Map.Entry<String, Integer>> entries =
                    new ArrayList<java.util.Map.Entry<String, Integer>>(
                        mine.entrySet());
                Collections.sort(entries,
                    new Comparator<java.util.Map.Entry<String, Integer>>() {
                        @Override public int compare(
                                java.util.Map.Entry<String, Integer> a,
                                java.util.Map.Entry<String, Integer> b) {
                            return b.getValue() - a.getValue();
                        }
                    });
                for (java.util.Map.Entry<String, Integer> e : entries) {
                    if (out.size() >= limit) break;
                    out.add(e.getKey());
                }
            }
        }
        String[] seed = SEED_NEXT.get(key);
        if (seed != null) {
            for (String w : seed) {
                if (out.size() >= limit) break;
                out.add(w);
            }
        }
        return new ArrayList<String>(out);
    }

    private static volatile String[] byRank = BUILTIN.split(" ");
    private static volatile String[] sorted = sortedCopy(byRank);
    private static volatile Set<String> wordSet =
        new HashSet<String>(Arrays.asList(byRank));
    private static volatile boolean loaded = false;
    // v1.9 precomputed top completions per first letter, so a
    // single letter never scans ~900 prefix matches per key.
    private static volatile java.util.Map<Character, List<String>>
        firstLetterTop = buildFirstLetterTop(byRank);

    private static java.util.Map<Character, List<String>>
            buildFirstLetterTop(String[] rank) {
        java.util.Map<Character, List<String>> map =
            new java.util.HashMap<Character, List<String>>();
        for (String w : rank) {
            if (w.length() < 2) continue;
            char c = w.charAt(0);
            List<String> list = map.get(c);
            if (list == null) {
                list = new ArrayList<String>();
                map.put(c, list);
            }
            if (list.size() < 6 && !list.contains(w)) list.add(w);
        }
        return map;
    }

    private static String[] sortedCopy(String[] in) {
        String[] out = in.clone();
        Arrays.sort(out);
        return out;
    }

    public static boolean isLoaded() { return loaded; }
    public static int size() { return byRank.length; }
    public static boolean isWord(String w) {
        if (w == null) return false;
        String lower = w.toLowerCase();
        return wordSet.contains(lower)
            || CONTRACTIONS.containsValue(lower)
            || CONTRACTIONS.containsValue(w);
    }

    /** Load the frequency asset (background thread only). */
    public static void load(InputStream in) throws IOException {
        List<String> words = new ArrayList<String>();
        BufferedReader br = new BufferedReader(
            new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty()) words.add(line);
        }
        br.close();
        if (words.size() < 1000) return; // keep built-in on bad data
        String[] rank = words.toArray(new String[words.size()]);
        sorted = sortedCopy(rank);
        wordSet = new HashSet<String>(words);
        rankMap = buildRankMap(rank);
        firstLetterTop = buildFirstLetterTop(rank);
        byRank = rank;
        loaded = true;
    }

    private static int rankOf(String w) {
        // Linear scan is too slow for corrections; rank via a
        // bounded search over byRank is avoided by storing rank in
        // a map built at load time.
        Integer r = rankMap.get(w);
        return r == null ? Integer.MAX_VALUE : r;
    }

    private static volatile java.util.Map<String, Integer> rankMap =
        buildRankMap(byRank);

    private static java.util.Map<String, Integer> buildRankMap(
            String[] rank) {
        java.util.Map<String, Integer> map =
            new java.util.HashMap<String, Integer>();
        for (int i = 0; i < rank.length; i++) {
            if (!map.containsKey(rank[i])) map.put(rank[i], i);
        }
        return map;
    }

    /**
     * Suggestions for the typed English word, best first:
     * learned completions, then frequency completions, then
     * edit-distance-1 corrections (teh -> the, recieve -> receive).
     * The typed word itself is not included; the caller keeps it
     * as the first chip.
     */
    public static List<String> suggest(String typed, Set<String> learned,
                                       int limit) {
        List<String> out = new ArrayList<String>();
        if (typed == null || typed.isEmpty() || limit <= 0) return out;
        // Manual validation/lowercase (v1.9: no regex compile or
        // toLowerCase allocation on the key path).
        StringBuilder lb = null;
        for (int i = 0; i < typed.length(); i++) {
            char c = typed.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                if (lb == null) {
                    lb = new StringBuilder(typed.length());
                    lb.append(typed, 0, i);
                }
                lb.append((char) (c + 32));
            } else if ((c >= 'a' && c <= 'z') || c == '\'') {
                if (lb != null) lb.append(c);
            } else {
                return out;
            }
        }
        String p = lb == null ? typed : lb.toString();
        LinkedHashSet<String> pool = new LinkedHashSet<String>();
        LinkedHashSet<String> learnedPool = new LinkedHashSet<String>();

        // v1.9 contraction first: cant -> can't.
        String contraction = CONTRACTIONS.get(p);
        if (contraction != null && !contraction.equals(p)) {
            pool.add(contraction);
        }
        if (learned != null) {
            for (String w : learned) {
                if (w.startsWith(p) && !w.equals(p)) learnedPool.add(w);
            }
        }
        pool.addAll(learnedPool);
        boolean exact = isWord(p)
            || (learned != null && learned.contains(p));

        // Frequency completions from the FIRST letter (v1.9 fix:
        // v1.8 gated length>=2, so "a"/"I" showed no suggestions).
        // Bounded top-k selection instead of collecting and sorting
        // up to 3000 matches per key.
        if (p.length() == 1) {
            List<String> top = firstLetterTop.get(p.charAt(0));
            if (top != null) pool.addAll(top);
        } else {
            String[] s = sorted;
            int i = Arrays.binarySearch(s, p);
            if (i < 0) i = -i - 1;
            int keep = limit + 3;
            String[] best = new String[keep];
            int[] bestRank = new int[keep];
            int bestCount = 0;
            int scanned = 0;
            while (i < s.length && scanned < 3000
                    && s[i].startsWith(p)) {
                String w = s[i];
                i++;
                scanned++;
                if (w.equals(p)) continue;
                int rank = rankOf(w);
                if (bestCount < keep) {
                    best[bestCount] = w;
                    bestRank[bestCount] = rank;
                    bestCount++;
                } else {
                    int worst = 0;
                    for (int k = 1; k < keep; k++) {
                        if (bestRank[k] > bestRank[worst]) worst = k;
                    }
                    if (rank < bestRank[worst]) {
                        best[worst] = w;
                        bestRank[worst] = rank;
                    }
                }
            }
            // Insertion-sort the tiny top-k by rank.
            for (int a = 1; a < bestCount; a++) {
                String w = best[a];
                int r = bestRank[a];
                int b = a - 1;
                while (b >= 0 && bestRank[b] > r) {
                    best[b + 1] = best[b];
                    bestRank[b + 1] = bestRank[b];
                    b--;
                }
                best[b + 1] = w;
                bestRank[b + 1] = r;
            }
            for (int a = 0; a < bestCount; a++) pool.add(best[a]);
        }

        // Corrections only when not a known word; capped length so
        // a long gibberish word cannot stall the strip (v1.9).
        if (!exact && p.length() >= 3 && p.length() <= 12
                && contraction == null) {
            List<String> fixes = new ArrayList<String>();
            Set<String> seen = new HashSet<String>();
            for (int i = 0; i + 1 < p.length(); i++) {
                String v = p.substring(0, i) + p.charAt(i + 1)
                    + p.charAt(i) + p.substring(i + 2);
                if (wordSet.contains(v) && seen.add(v)) fixes.add(v);
            }
            List<String> other = new ArrayList<String>();
            for (int i = 0; i < p.length(); i++) {
                String v = p.substring(0, i) + p.substring(i + 1);
                if (wordSet.contains(v) && seen.add(v)) other.add(v);
            }
            for (int i = 0; i < p.length(); i++) {
                for (char c = 'a'; c <= 'z'; c++) {
                    if (c == p.charAt(i)) continue;
                    String v = p.substring(0, i) + c + p.substring(i + 1);
                    if (wordSet.contains(v) && seen.add(v)) other.add(v);
                }
            }
            for (int i = 0; i <= p.length(); i++) {
                for (char c = 'a'; c <= 'z'; c++) {
                    String v = p.substring(0, i) + c + p.substring(i);
                    if (wordSet.contains(v) && seen.add(v)) other.add(v);
                }
            }
            Comparator<String> byFreq = new Comparator<String>() {
                @Override public int compare(String a, String b) {
                    return rankOf(a) - rankOf(b);
                }
            };
            Collections.sort(fixes, byFreq);
            Collections.sort(other, byFreq);
            LinkedHashSet<String> merged = new LinkedHashSet<String>();
            merged.addAll(learnedPool);
            merged.addAll(fixes);
            merged.addAll(other);
            merged.addAll(pool);
            pool = merged;
        }

        for (String w : pool) {
            if (out.size() >= limit) break;
            if (!w.equals(p)) out.add(w);
        }
        return out;
    }

    /** Backwards-compatible prefix suggestions (tests, pre-v1.8). */
    public static List<String> suggest(String prefix) {
        return suggest(prefix, null, 3);
    }
}
