import com.keyboard.lipi.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * v1.8 corpus-wide spell audit (build-time only, not shipped in APK).
 *
 * Runs the Bengali Phonetic engine exactly as the IME does
 * (SuggestionStrip.displayWord + phoneticCandidates, auto-correct on,
 * smart on, no learned choice) over every roman form in
 * assets/phonetic.txt ordered by corpus frequency, and checks the
 * typed output against the dictionary/seed set (SmartSuggest.isWord).
 *
 * Metrics for top 1k / 5k / 40k forms:
 *  - typed-first: displayWord is a dictionary/seed word
 *  - strip-first: first Bengali strip candidate is a dictionary word
 *  - strip-any:   any Bengali strip candidate is a dictionary word
 * Failures are clustered by the correction that would fix them
 * (inserted sign, confusion swap, completion, none).
 *
 * Usage: java CorpusAudit <assetsDir> [failuresToPrint]
 * Note: the corpus roman forms use a formal romanisation (inherent
 * vowel written "a": kare = করে), not chat spelling (kore), so
 * "typed-first" here is a dictionary-validity rate, not proof the
 * intended word was produced. See audit report.
 */
public class CorpusAudit {
    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args.length > 0 ? args[0] : "assets");
        int printFailures = args.length > 1 ? Integer.parseInt(args[1]) : 60;
        SmartSuggest smart = new SmartSuggest();
        Path romanMap = assets.resolve("romanmap.txt");
        smart.load(Files.newInputStream(assets.resolve("words.txt")),
                   Files.newInputStream(assets.resolve("phonetic.txt")),
                   Files.newInputStream(assets.resolve("bigrams.txt")),
                   Files.exists(romanMap)
                       ? Files.newInputStream(romanMap) : null);

        List<String[]> forms = new ArrayList<String[]>();
        for (String line : Files.readAllLines(
                assets.resolve("phonetic.txt"), StandardCharsets.UTF_8)) {
            String[] p = line.split("\t");
            if (p.length == 2) forms.add(p);
        }
        Collections.sort(forms, new Comparator<String[]>() {
            public int compare(String[] a, String[] b) {
                return Integer.parseInt(b[1]) - Integer.parseInt(a[1]);
            }
        });

        int[] cutoffs = {1000, 5000, forms.size()};
        long[][] hits = new long[cutoffs.length][3];
        Map<String, Integer> clusters = new TreeMap<String, Integer>();
        Map<String, Integer> clustersTop5k = new TreeMap<String, Integer>();
        List<String> failureSamples = new ArrayList<String>();
        long t0 = System.nanoTime();

        for (int i = 0; i < forms.size(); i++) {
            String roman = forms.get(i)[0];
            String typed = SuggestionStrip.displayWord(
                roman, null, smart, true, true);
            List<String> strip = SuggestionStrip.phoneticCandidates(
                roman, Transliteration.MODE_GOOGLE, null, smart, true, true);
            boolean typedOk = smart.isWord(typed);
            // Strip design: literal first, auto-corrected second.
            // "strip-top2" = a dictionary word in the first two
            // Bengali chips (the old first-chip metric is
            // meaningless under literal-first ordering).
            boolean stripFirstOk = false, stripAnyOk = false;
            int seen = 0;
            for (String c : strip) {
                if (c.equals(roman)) continue;
                if (seen < 2 && smart.isWord(c)) stripFirstOk = true;
                seen++;
                if (smart.isWord(c)) stripAnyOk = true;
            }
            for (int k = 0; k < cutoffs.length; k++) {
                if (i < cutoffs[k]) {
                    if (typedOk) hits[k][0]++;
                    if (stripFirstOk) hits[k][1]++;
                    if (stripAnyOk) hits[k][2]++;
                }
            }
            if (!typedOk) {
                String cluster = cluster(typed, smart);
                bump(clusters, cluster);
                if (i < 5000) bump(clustersTop5k, cluster);
                if (failureSamples.size() < printFailures) {
                    failureSamples.add(String.format(
                        "#%d %s (freq %s) typed=%s strip=%s cluster=%s",
                        i + 1, roman, forms.get(i)[1], typed, strip, cluster));
                }
            }
        }
        double secs = (System.nanoTime() - t0) / 1e9;
        System.out.printf("forms=%d dictWords=%d auditSeconds=%.1f%n",
            forms.size(), smart.wordCount(), secs);
        for (int k = 0; k < cutoffs.length; k++) {
            System.out.printf(
                "top%-6d typed-first %d (%.1f%%)  strip-top2 %d (%.1f%%)"
                + "  strip-any %d (%.1f%%)%n",
                cutoffs[k], hits[k][0], 100.0 * hits[k][0] / cutoffs[k],
                hits[k][1], 100.0 * hits[k][1] / cutoffs[k],
                hits[k][2], 100.0 * hits[k][2] / cutoffs[k]);
        }
        System.out.println("failure clusters (all): " + clusters);
        System.out.println("failure clusters (top5k): " + clustersTop5k);
        System.out.println("--- top failure samples ---");
        for (String s : failureSamples) System.out.println(s);
    }

    private static void bump(Map<String, Integer> m, String k) {
        Integer v = m.get(k);
        m.put(k, v == null ? 1 : v + 1);
    }

    /** What kind of correction turns the typed form into a word? */
    private static String cluster(String typed, SmartSuggest smart) {
        List<String> corr = smart.corrections(typed, 4);
        for (String c : corr) {
            if (!smart.isWord(c)) continue;
            if (c.length() == typed.length() + 1) {
                int i = 0;
                while (i < typed.length()
                        && typed.charAt(i) == c.charAt(i)) i++;
                if (typed.substring(i).equals(c.substring(i + 1))) {
                    return "insert-" + c.substring(i, i + 1);
                }
                return "insert-other";
            }
            if (c.length() == typed.length()) {
                int diff = 0; String pair = "";
                for (int i = 0; i < typed.length(); i++) {
                    if (typed.charAt(i) != c.charAt(i)) {
                        diff++;
                        pair = typed.substring(i, i + 1) + ">"
                             + c.substring(i, i + 1);
                    }
                }
                if (diff == 1) return "swap-" + pair;
                return "swap-multi";
            }
            if (c.length() < typed.length()) return "delete-sign";
            return "longer-word";
        }
        // No exact correction: is a completion available?
        if (!corr.isEmpty()) return "completion-only";
        if (!smart.prefixWords(typed, 1).isEmpty()) return "prefix-only";
        return "no-correction";
    }
}
