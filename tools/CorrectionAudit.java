import com.keyboard.lipi.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * v1.9.1 correction-ranking audit (build-time only, not in APK).
 *
 * User report: sonar/sOnar typed সনার in the field with সোনার only
 * second in the strip, and "not just sonar, other word types
 * too". This audit measures, over (a) everyday/chat roman words
 * (the chat-dictionary keys in Transliteration.java plus a
 * hand list of neighbours/names) and (b) the top 8000 corpus
 * roman forms from assets/phonetic.txt by frequency:
 *
 *  - literal-first-but-correction-more-frequent: the field shows
 *    the literal transliteration while a one-edit correction
 *    (SmartSuggest.nearCorrections: dropped ো/ঁ, confusion swap)
 *    is common enough to auto-type (score >= 15 and >= 8x the
 *    literal, SmartSuggest.frequencyCorrection gate), the
 *    literal is not a seed word and not a known chat spelling.
 *    Before the v1.9.1 fix these are the missed auto-corrections;
 *    after it this count should be 0.
 *  - strip-literal-first: same cases where the strip also puts
 *    the literal before the correction.
 *  - below-gate: a correction is more frequent than the literal
 *    but under the auto-type gate (strip-only by design, e.g.
 *    shonar শোনার, mohammad মোহাম্মাদ, kacha কাঁচা).
 *  - display/strip timing per word (pre-commit cost).
 *
 * Usage: java CorrectionAudit <projectDir> [examplesToPrint]
 */
public class CorrectionAudit {

    private static final String[] EXTRA = {
        "sonar", "sOnar", "shonar", "shOnar", "sOnara", "sona",
        "bona", "bonaa", "bOna", "moner", "mOner", "chor", "ghor",
        "kompani", "kOmpani", "bhumi", "bhumika", "niti", "beche",
        "nari", "siti", "kata", "kona", "bideshi", "china", "sura",
        "bima", "sima", "bhari", "kahini", "chade", "bedhe",
        "pona", "soma", "gole", "tole", "kaji", "tor", "tOr",
        "tOmay", "tomay", "bashi", "fak", "kacha", "pare", "kara",
        "mohammad", "rahim", "ali", "rani", "kali", "asha",
        "rod", "sokal", "jabo", "ek", "mon", "kar", "kal",
    };

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args.length > 0 ? args[0] : ".");
        int print = args.length > 1 ? Integer.parseInt(args[1]) : 40;
        Path assets = root.resolve("assets");
        SmartSuggest smart = new SmartSuggest();
        smart.load(Files.newInputStream(assets.resolve("words.txt")),
                   Files.newInputStream(assets.resolve("phonetic.txt")),
                   Files.newInputStream(assets.resolve("bigrams.txt")),
                   Files.newInputStream(assets.resolve("romanmap.txt")));

        // (a) chat-dictionary keys + extras, de-duplicated.
        LinkedHashSet<String> chat = new LinkedHashSet<String>();
        String src = new String(Files.readAllBytes(root.resolve(
            "src/com/keyboard/lipi/Transliteration.java")),
            StandardCharsets.UTF_8);
        Matcher m = Pattern.compile(
            "\"([a-z][a-z0-9,]*)=([^\"]*)\"").matcher(src);
        while (m.find()) {
            for (String k : m.group(1).split(",")) chat.add(k);
        }
        int chatKeys = chat.size();
        for (String r : EXTRA) chat.add(r);

        // (b) top 8000 corpus roman forms by frequency.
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
        List<String> corpus = new ArrayList<String>();
        for (int i = 0; i < Math.min(8000, forms.size()); i++) {
            corpus.add(forms.get(i)[0]);
        }

        audit("chat+" + "extra", new ArrayList<String>(chat),
              smart, print);
        System.out.println("(chat dictionary keys: " + chatKeys + ")");
        audit("corpus-top8000", corpus, smart, print);

        // The exact screenshot case: a learned সনার (committed in
        // an earlier state, learned by the IME) vs no learned.
        for (String learned : new String[]{null, "সনার"}) {
            System.out.println("sonar learned=" + learned
                + " display=" + SuggestionStrip.displayWord(
                    "sonar", learned, smart, true, true)
                + " strip=" + SuggestionStrip.phoneticCandidates(
                    "sonar", Transliteration.MODE_GOOGLE, learned,
                    smart, true, true));
            System.out.println("sOnar learned=" + learned
                + " display=" + SuggestionStrip.displayWord(
                    "sOnar", learned, smart, true, true)
                + " strip=" + SuggestionStrip.phoneticCandidates(
                    "sOnar", Transliteration.MODE_GOOGLE, learned,
                    smart, true, true));
        }
        for (String r : EXTRA) {
            String lit = Transliteration.transliterate(
                r, Transliteration.MODE_GOOGLE);
            System.out.println("extra " + r + " literal=" + lit
                + " (score " + smart.wordScore(lit) + ")"
                + " display=" + SuggestionStrip.displayWord(
                    r, null, smart, true, true)
                + " strip=" + SuggestionStrip.phoneticCandidates(
                    r, Transliteration.MODE_GOOGLE, null, smart,
                    true, true)
                + " near=" + nearWithScores(smart, r, lit));
        }
    }

    private static String nearWithScores(SmartSuggest smart,
            String roman, String lit) {
        StringBuilder sb = new StringBuilder("[");
        for (String c : smart.nearCorrections(roman, lit)) {
            if (sb.length() > 1) sb.append(", ");
            sb.append(c).append(':').append(smart.wordScore(c));
        }
        return sb.append(']').toString();
    }

    private static void audit(String name, List<String> romans,
            SmartSuggest smart, int print) {
        int missed = 0, missedStrip = 0, belowGate = 0;
        int corrected = 0, stripCorrectionFirst = 0;
        List<String> examples = new ArrayList<String>();
        long t0 = System.nanoTime();
        for (String roman : romans) {
            String lit = Transliteration.transliterate(
                roman, Transliteration.MODE_GOOGLE);
            String display = SuggestionStrip.displayWord(
                roman, null, smart, true, true);
            List<String> strip = SuggestionStrip.phoneticCandidates(
                roman, Transliteration.MODE_GOOGLE, null, smart,
                true, true);
            if (!display.equals(lit)) corrected++;
            if (!strip.isEmpty() && strip.get(0).equals(display)
                    && !display.equals(lit)) {
                stripCorrectionFirst++;
            }
            if (roman.length() < 3 || smart.isSeed(lit)) continue;
            String chat = Transliteration.chatWord(roman);
            if (chat != null && chat.equals(lit)) continue;
            String freq = smart.frequencyCorrection(roman, lit);
            if (freq != null && display.equals(lit)) {
                missed++;
                if (!strip.isEmpty() && strip.get(0).equals(lit)) {
                    missedStrip++;
                }
                if (examples.size() < print) {
                    examples.add(roman + " literal=" + lit
                        + " (score " + smart.wordScore(lit) + ")"
                        + " correction=" + freq
                        + " (score " + smart.wordScore(freq) + ")"
                        + " strip=" + strip);
                }
            } else if (freq == null && display.equals(lit)) {
                List<String> near = smart.nearCorrections(roman, lit);
                if (!near.isEmpty()
                        && smart.wordScore(near.get(0))
                            > Math.max(1, smart.wordScore(lit))) {
                    belowGate++;
                }
            }
        }
        double msPerWord = (System.nanoTime() - t0) / 1e6
            / Math.max(1, romans.size());
        System.out.printf(
            "%s: n=%d missed-auto-correct=%d (strip literal-first"
            + " %d) below-gate-strip-only=%d display-corrected=%d"
            + " strip-correction-first=%d %.3f ms/word"
            + " (display+strip)%n",
            name, romans.size(), missed, missedStrip, belowGate,
            corrected, stripCorrectionFirst, msPerWord);
        for (String e : examples) System.out.println("  " + e);
    }
}
