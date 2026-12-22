package com.keyboard.lipi;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.List;
import java.util.Map;

/** v1.3 smart suggestions / next-word tests. Run via test.sh. */
public class SmartTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void isTrue(String name, boolean cond) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL " + name); }
    }

    private static ByteArrayInputStream stream(String s) throws Exception {
        return new ByteArrayInputStream(s.getBytes("UTF-8"));
    }

    public static void main(String[] args) throws Exception {
        // ---- synthetic data ----
        SmartSuggest smart = new SmartSuggest();
        smart.load(
            stream("আমি\nকেমন\nচিঠি\nভালো\nবাংলা\nবাংলাদেশ\nশিক্ষা\nসিক্ষা\n"),
            stream("ami\t1000\nbhalo\t500\nbhai\t300\nbangla\t800\nkemon\t400\n"),
            stream("আমি\tভালো আছি\nকেমন\tআছো আছেন\n"));
        isTrue("loaded", smart.isLoaded());
        isTrue("isWord hit", smart.isWord("ভালো"));
        isTrue("isWord miss", !smart.isWord("ভালোো"));
        isTrue("prefix completion", smart.prefixWords("বাংলা", 3)
            .contains("বাংলাদেশ"));
        isTrue("phonetic completion bhalo first",
            smart.phoneticCompletions("bha", 3).get(0).equals("bhalo"));
        isTrue("phonetic frequency", smart.phoneticFrequency("ami") == 1000);
        isTrue("correction শ/স", smart.corrections("শিক্ষা", 3)
            .contains("সিক্ষা") || smart.corrections("সিক্ষা", 3).contains("শিক্ষা"));
        isTrue("bigram next", smart.nextWords("কেমন", null, 3).contains("আছো"));
        isTrue("seed next assalamu", smart.nextWords("আসসালামু", null, 3)
            .contains("আলাইকুম"));

        // personal learning round-trip + priority
        Map<String, Map<String, Integer>> personal =
            SmartSuggest.parsePersonal("");
        SmartSuggest.learnPair(personal, "কেমন", "আছিস");
        SmartSuggest.learnPair(personal, "কেমন", "আছিস");
        SmartSuggest.learnPair(personal, "কেমন", "আছো");
        isTrue("personal first", smart.nextWords("কেমন", personal, 3)
            .get(0).equals("আছিস"));
        String saved = SmartSuggest.serializePersonal(personal);
        Map<String, Map<String, Integer>> restored =
            SmartSuggest.parsePersonal(saved);
        isTrue("personal round-trip",
            restored.get("কেমন").get("আছিস") == 2);
        SmartSuggest.learnPair(personal, "একই", "একই");
        isTrue("self pair ignored", !personal.containsKey("একই"));

        // ---- real assets, if present ----
        File words = new File("assets/words.txt");
        if (words.exists()) {
            SmartSuggest real = new SmartSuggest();
            long t0 = System.nanoTime();
            real.load(new FileInputStream("assets/words.txt"),
                new FileInputStream("assets/phonetic.txt"),
                new FileInputStream("assets/bigrams.txt"),
                new FileInputStream("assets/romanmap.txt"));
            long loadMs = (System.nanoTime() - t0) / 1000000;
            System.out.println("Real data: words=" + real.wordCount()
                + " phonetic=" + real.phoneticCount()
                + " bigramPrevs=" + real.bigramCount()
                + " loadMs=" + loadMs);
            isTrue("real words > 40000", real.wordCount() > 40000);
            isTrue("real phonetic ~40k", real.phoneticCount() > 35000
                && real.phoneticCount() <= 40000);
            isTrue("real bigrams > 5000", real.bigramCount() > 5000);
            isTrue("real isWord বাংলা", real.isWord("বাংলা"));
            isTrue("real next কেমন", !real.nextWords("কেমন", null, 3).isEmpty());
            // ---- v1.9.1 frequency score + near corrections ----
            isTrue("v191 score non-word 0",
                real.wordScore("সনার") == 0);
            isTrue("v191 score seed floor সোনার",
                real.wordScore("সোনার") >= SmartSuggest.SEED_SCORE);
            isTrue("v191 score কোম্পানি >> কম্পানি",
                real.wordScore("কোম্পানি")
                    >= 8 * Math.max(1, real.wordScore("কম্পানি")));
            isTrue("v191 near kompani কোম্পানি first",
                real.nearCorrections("kompani", "কম্পানি").get(0)
                    .equals("কোম্পানি"));
            isTrue("v191 near sonar-rule সনার -> সোনার first",
                real.nearCorrections("sonar", "সনার").get(0)
                    .equals("সোনার"));
            isTrue("v191 near no invented vowel sokal",
                !real.nearCorrections("sokal", "সকাল")
                    .contains("সকালে"));
            isTrue("v191 near no deletion kara",
                !real.nearCorrections("kara", "কারা")
                    .contains("করা"));
            isTrue("v191 freq kompani",
                "কোম্পানি".equals(real.frequencyCorrection(
                    "kompani", "কম্পানি")));
            isTrue("v191 freq mohammad below gate",
                real.frequencyCorrection("mohammad", "মহাম্মাদ")
                    == null);
            isTrue("v191 freq kacha below gate",
                real.frequencyCorrection("kacha", "কাচা") == null);
            isTrue("v191 freq seed literal protected",
                real.frequencyCorrection("pare", "পারে") == null);
            isTrue("v191 corrections সনার সোনার first",
                real.corrections("সনার", 4).get(0).equals("সোনার"));
            // Pre-commit cost: displayWord (auto-correct decision)
            // must stay cheap; near-corrections are bounded+cached.
            String[] benchWords = {"kompani", "bhumika", "sonar",
                "mohammad", "bhalobashi", "kemon", "nari", "beche"};
            long bs = System.nanoTime();
            int bsink = 0;
            for (int r = 0; r < 2000; r++) {
                for (String w : benchWords) {
                    bsink += SuggestionStrip.displayWord(
                        w, null, real, true, true).length();
                }
            }
            double bUs = (System.nanoTime() - bs) / 1000.0
                / (2000 * benchWords.length);
            System.out.println("Benchmark displayWord per-key: "
                + String.format("%.1f", bUs) + " us/key (sink="
                + bsink + ")");
            isTrue("v191 displayWord per-key < 1000us", bUs < 1000);
            isTrue("real next আমি", !real.nextWords("আমি", null, 3).isEmpty());
            System.out.println("next(আমি)=" + real.nextWords("আমি", null, 3));
            System.out.println("next(বাংলাদেশ)=" + real.nextWords("বাংলাদেশ", null, 3));
            System.out.println("phonetic(bha)=" + real.phoneticCompletions("bha", 3));
            System.out.println("prefix(বাংলা)=" + real.prefixWords("বাংলা", 3));

            // Per-key benchmark: transliterate + smart queries.
            String[] probes = {"ami", "kemon", "bhalo", "assalamu", "chaibo"};
            int rounds = 2000;
            long start = System.nanoTime();
            int sink = 0;
            for (int r = 0; r < rounds; r++) {
                for (String probe : probes) {
                    String bn = Transliteration.transliterate(
                        probe, Transliteration.MODE_GOOGLE);
                    sink += bn.length();
                    sink += real.phoneticCompletions(probe, 3).size();
                    sink += real.corrections(bn, 2).size();
                    sink += real.nextWords(bn, personal, 3).size();
                }
            }
            double usPerKey = (System.nanoTime() - start) / 1000.0
                / (rounds * probes.length);
            System.out.println("Benchmark smart per-key: "
                + String.format("%.1f", usPerKey) + " us/key (sink=" + sink + ")");
            isTrue("smart per-key < 1000us", usPerKey < 1000);

            // ---- v1.8 corpus map + expanded vocabulary ----
            isTrue("romanmap loaded", real.romanMapCount() > 15000);
            isTrue("corpus kare", "করে".equals(real.corpusWord("kare")));
            isTrue("corpus janya", "জন্য".equals(real.corpusWord("janya")));
            isTrue("vocab নিয়ে", real.isWord("নিয়ে"));
            isTrue("vocab দিয়ে", real.isWord("দিয়ে"));
            isTrue("vocab তোমাতে", real.isWord("তোমাতে"));
            isTrue("vocab জন্য", real.isWord("জন্য"));

            // ---- v1.8 English suggestions (real asset) ----
            EnglishWords.load(new FileInputStream("assets/english.txt"));
            isTrue("english loaded >14000", EnglishWords.size() > 14000);
            isTrue("english keyb -> keyboard",
                EnglishWords.suggest("keyb", null, 3)
                    .contains("keyboard"));
            isTrue("english teh -> the first",
                EnglishWords.suggest("teh", null, 3).get(0)
                    .equals("the"));
            isTrue("english recieve -> receive",
                EnglishWords.suggest("recieve", null, 3)
                    .contains("receive"));
            isTrue("english tha completions",
                !EnglishWords.suggest("tha", null, 3).isEmpty());
            java.util.Set<String> learnedEn =
                new java.util.HashSet<String>(
                    java.util.Arrays.asList("lipikeyboard"));
            isTrue("english learned first",
                EnglishWords.suggest("lipi", learnedEn, 3).get(0)
                    .equals("lipikeyboard"));
            isTrue("english exact word no correction junk",
                !EnglishWords.suggest("the", null, 3).contains("teh"));
            long es = System.nanoTime();
            int esink = 0;
            for (int r = 0; r < 2000; r++) {
                esink += EnglishWords.suggest("keyb", null, 3).size();
                esink += EnglishWords.suggest("recieve", null, 3).size();
            }
            double eUs = (System.nanoTime() - es) / 1000.0 / 4000;
            System.out.println("Benchmark english per-key: "
                + String.format("%.1f", eUs) + " us/key (sink="
                + esink + ")");
            isTrue("english per-key < 1000us", eUs < 1000);
        } else {
            System.out.println("Real assets not present, synthetic only");
        }

        // ---- v1.9 English: first letter, sequence, contractions ----
        // Simulated real-editor sequence I -> am -> a -> keyb -> teh:
        // every step offers suggestions (v1.8 showed only "a").
        isTrue("v19 english I suggestions",
            EnglishWords.suggest("I", null, 3).size() >= 2);
        isTrue("v19 english am suggestions",
            EnglishWords.suggest("am", null, 3).size() >= 2);
        isTrue("v19 english a suggestions from first letter",
            EnglishWords.suggest("a", null, 3).size() == 3);
        isTrue("v19 english keyb keyboard",
            EnglishWords.suggest("keyb", null, 3).contains("keyboard"));
        isTrue("v19 english teh the",
            EnglishWords.suggest("teh", null, 3).get(0).equals("the"));
        isTrue("v19 english next I->am",
            EnglishWords.nextWords("i", null, 3).get(0).equals("am"));
        isTrue("v19 english next am->a",
            EnglishWords.nextWords("am", null, 3).get(0).equals("a"));
        String[][] contractions = {
            {"cant","can't"},{"dont","don't"},{"wont","won't"},
            {"im","I'm"},{"didnt","didn't"},{"isnt","isn't"},
            {"doesnt","doesn't"},
        };
        for (String[] pair : contractions) {
            isTrue("v19 contraction " + pair[0] + " -> " + pair[1],
                EnglishWords.suggest(pair[0], null, 3).get(0)
                    .equals(pair[1]));
        }
        // Long gibberish: bounded, no correction explosion.
        isTrue("v19 long gibberish bounded",
            EnglishWords.suggest("qwertyuiopasdfghjklzxcvbnm",
                null, 3).size() <= 3);


        // ---- v1.1.0 chat seed pack ----
        SmartSuggest seedSmart = new SmartSuggest();
        isTrue("v110 seed pack size",
            SmartSuggest.seedNextWordCount() >= 91
            && SmartSuggest.seedNextSuggestionCount() >= 280);
        String[][] seedExamples = {
            {"\u09AE\u09BE", "\u0995\u09C7\u09AE\u09A8"},
            {"\u099F\u09BE\u0995\u09BE", "\u09AA\u09BE\u09A0\u09BF\u09AF\u09BC\u09C7\u099B\u09BF"},
            {"\u0995\u09BE\u099C", "\u09B6\u09C7\u09B7"},
            {"\u09A6\u09C7\u09B6\u09C7", "\u09AF\u09BE\u09AC\u09CB"},
            {"\u09AA\u09B0\u09C7", "\u0995\u09A5\u09BE"},
        };
        for (String[] ex : seedExamples) {
            java.util.List<String> nx =
                seedSmart.nextWords(ex[0], null, 3);
            isTrue("v110 seed " + ex[0] + " -> " + ex[1],
                !nx.isEmpty() && nx.get(0).equals(ex[1]));
        }
        // Personal learning still wins over seeds.
        java.util.Map<String, java.util.Map<String, Integer>> mine =
            new java.util.HashMap<String, java.util.Map<String, Integer>>();
        SmartSuggest.learnPair(mine, "\u09AE\u09BE", "\u09AD\u09BE\u09B2\u09CB");
        isTrue("v110 personal wins over seed",
            seedSmart.nextWords("\u09AE\u09BE", mine, 3)
                .get(0).equals("\u09AD\u09BE\u09B2\u09CB"));

        System.out.println("Smart tests: " + passed + " passed, "
            + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
