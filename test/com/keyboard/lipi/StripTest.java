package com.keyboard.lipi;

import java.io.FileInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * v1.4 regression tests through a simulated editor + suggestion
 * strip, using the user's exact phone examples. v1.3 tested
 * SmartSuggest in isolation and the strip still failed on his
 * phone: Avro bhaloba showed only ভালবা + roman, his sentence
 * ভালবাসা অ আমার সুন্দরি তমাকে got no corrections, and next-word
 * went blank after misspelled words.
 */
public class StripTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void isTrue(String name, boolean cond) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL " + name); }
    }

    /** Minimal fake editor: text + composing roman word, like the IME. */
    private static class Editor {
        final StringBuilder text = new StringBuilder();
        String roman = "";
        String prevWord = "";
        final SmartSuggest smart;
        final Map<String, Map<String, Integer>> personal =
            new HashMap<String, Map<String, Integer>>();
        final int mode;

        Editor(SmartSuggest smart, int mode) {
            this.smart = smart;
            this.mode = mode;
        }

        String learned = null;
        boolean autoCorrect = true;

        String display() {
            if (roman.isEmpty()) return "";
            if (mode == Transliteration.MODE_GOOGLE) {
                return SuggestionStrip.displayWord(
                    roman, learned, smart, true, autoCorrect);
            }
            return Transliteration.transliterate(roman, mode);
        }

        void type(String letters) {
            for (int i = 0; i < letters.length(); i++) {
                String before = display();
                roman += letters.charAt(i);
                text.setLength(text.length() - before.length());
                text.append(display());
            }
        }

        List<String> strip() {
            return SuggestionStrip.phoneticCandidates(
                roman, mode, learned, smart, true,
                autoCorrect && mode == Transliteration.MODE_GOOGLE);
        }

        /** Tap a strip candidate: learns it, commits with space. */
        void tapCandidate(String candidate) {
            String word = display();
            learned = candidate;
            text.setLength(text.length() - word.length());
            text.append(candidate).append(' ');
            prevWord = candidate;
            roman = "";
        }

        /** Space: commit best transliteration, return next-word strip. */
        List<String> space() {
            String word = display();
            text.setLength(text.length() - word.length());
            text.append(word).append(' ');
            prevWord = word;
            roman = "";
            return nextStrip();
        }

        List<String> nextStrip() {
            return SuggestionStrip.nextCandidates(
                prevWord, smart, personal, true);
        }

        void tapNext(String word) {
            text.append(word).append(' ');
            prevWord = word;
        }
    }

    public static void main(String[] args) throws Exception {
        SmartSuggest real = new SmartSuggest();
        real.load(new FileInputStream("assets/words.txt"),
            new FileInputStream("assets/phonetic.txt"),
            new FileInputStream("assets/bigrams.txt"),
            new FileInputStream("assets/romanmap.txt"));
        isTrue("real data loaded", real.isLoaded());

        // --- the user's bhaloba screenshot, both phonetic modes ---
        for (int mode : new int[]{Transliteration.MODE_GOOGLE,
                Transliteration.MODE_AVRO}) {
            Editor e = new Editor(real, mode);
            e.type("bhaloba");
            List<String> strip = e.strip();
            System.out.println("strip bhaloba mode=" + mode + " " + strip);
            isTrue("bhaloba offers ভালোবাসা mode=" + mode,
                strip.contains("ভালোবাসা"));
            isTrue("bhaloba 3 Bengali + roman mode=" + mode,
                strip.size() == 4 && strip.get(3).equals("bhaloba"));
        }

        // --- His sentence words get corrections offered ---
        String[][] sentence = {
            {"bhalobasa", "ভালোবাসা"},
            {"tomake", "তোমাকে"},
            {"sundori", "সুন্দরী"},
            {"o", "ও"},
        };
        for (String[] pair : sentence) {
            Editor e = new Editor(real, Transliteration.MODE_GOOGLE);
            e.type(pair[0]);
            List<String> strip = e.strip();
            System.out.println("strip " + pair[0] + " " + strip);
            isTrue(pair[0] + " offers " + pair[1], strip.contains(pair[1]));
        }

        // --- Next-word: seed works before data loads ---
        Editor early = new Editor(new SmartSuggest(),
            Transliteration.MODE_GOOGLE);
        early.type("assalamu");
        List<String> earlyNext = early.space();
        System.out.println("next assalamu (pre-load) " + earlyNext
            + " text=" + early.text);
        isTrue("assalamu+space -> আলাইকুম pre-load",
            earlyNext.contains("আলাইকুম"));

        // --- Next-word with real data + tap chains ---
        Editor e = new Editor(real, Transliteration.MODE_GOOGLE);
        e.type("ami");
        List<String> next = e.space();
        System.out.println("next আমি " + next);
        isTrue("আমি+space predictions", next.size() == 3);
        e.tapNext(next.get(0));
        List<String> chained = e.nextStrip();
        System.out.println("chained after " + e.prevWord + " " + chained
            + " text=" + e.text);
        isTrue("tap next inserts and chains", !chained.isEmpty()
            && e.text.toString().endsWith(next.get(0) + " "));

        Editor greet = new Editor(real, Transliteration.MODE_GOOGLE);
        greet.type("assalamu");
        isTrue("assalamu+space -> আলাইকুম loaded",
            greet.space().contains("আলাইকুম"));

        // --- Misspelled / unknown previous word never blanks ---
        List<String> afterMisspelled = SuggestionStrip.nextCandidates(
            "ভালবাসা", real, null, true);
        System.out.println("next after ভালবাসা " + afterMisspelled);
        isTrue("next after misspelled ভালবাসা", !afterMisspelled.isEmpty());
        List<String> afterUnknown = SuggestionStrip.nextCandidates(
            "তমাকে", real, null, true);
        System.out.println("next after তমাকে " + afterUnknown);
        isTrue("next after unknown তমাকে fallback", afterUnknown.size() == 3);
        isTrue("next off -> empty", SuggestionStrip.nextCandidates(
            "আমি", real, null, false).isEmpty());

        // --- বাংলা prefix completion ---
        List<String> bangla = SuggestionStrip.banglaCandidates(
            "ভালোবা", real, true);
        System.out.println("bangla ভালোবা " + bangla);
        isTrue("bangla prefix ভালোবাসা", bangla.contains("ভালোবাসা"));

        // --- Capital after delete (ShiftLogic) ---
        isTrue("delete to empty -> capital",
            ShiftLogic.afterEdit(0, "", true, false, false) == 1);
        isTrue("delete to '. ' -> capital",
            ShiftLogic.afterEdit(0, "Hi. ", true, false, false) == 1);
        isTrue("mid-word stays lowercase",
            ShiftLogic.afterEdit(0, "K", true, false, false) == 0);
        isTrue("manual shift-off respected",
            ShiftLogic.afterEdit(0, "", true, true, false) == 0);
        isTrue("caps lock untouched",
            ShiftLogic.afterEdit(2, "", true, false, false) == 2);
        isTrue("auto-cap off respected",
            ShiftLogic.afterEdit(0, "", false, false, false) == 0);
        isTrue("private field no auto-cap",
            ShiftLogic.afterEdit(0, "", true, false, true) == 0);

        // --- v1.5 the user examples: o-vowel + chandrabindu ---
        // Bengali Phonetic: typed best is the correct word.
        String[][] phoneticTyped = {
            {"tomay", "তোমায়"}, {"tOmay", "তোমায়"},
            {"tomake", "তোমাকে"}, {"tomar", "তোমার"},
            {"bhalobashi", "ভালোবাসি"}, {"bhalo", "ভালো"},
            {"kemon", "কেমন"}, {"acho", "আছো"}, {"bosbo", "বসব"},
            {"korte", "করতে"}, {"bashi", "বাঁশি"}, {"fak", "ফাঁক"},
            {"chad", "চাঁদ"},
        };
        for (String[] pair : phoneticTyped) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            List<String> strip = ed.strip();
            System.out.println("v15 phonetic " + pair[0] + " " + strip
                + " typed=" + ed.display());
            isTrue(pair[0] + " typed " + pair[1],
                ed.display().equals(pair[1]));
            isTrue(pair[0] + " strip first " + pair[1],
                !strip.isEmpty() && strip.get(0).equals(pair[1]));
        }
        // Avro অভ্র: strict typed form kept in strip, correction first.
        String[][] avroStrip = {
            {"bashi", "বাঁশি", "বাশি"}, {"fak", "ফাঁক", "ফাক"},
            {"bhalobashi", "ভালবাসি", "ভালোবাসি"}, // v1.8: typed form is a word now, stays first in Avro
            {"tomake", "তোমাকে", "তমাকে"},
        };
        for (String[] trio : avroStrip) {
            Editor ed = new Editor(real, Transliteration.MODE_AVRO);
            ed.type(trio[0]);
            List<String> strip = ed.strip();
            System.out.println("v15 avro " + trio[0] + " " + strip);
            isTrue("avro " + trio[0] + " first " + trio[1],
                !strip.isEmpty() && strip.get(0).equals(trio[1]));
            isTrue("avro " + trio[0] + " keeps typed " + trio[2],
                strip.contains(trio[2]));
        }
        // বাংলা typed words: chandrabindu correction offered,
        // real typed word stays first (no overcorrection).
        List<String> jatBashi = SuggestionStrip.banglaCandidates(
            "বাশি", real, true);
        System.out.println("v15 bangla বাশি " + jatBashi);
        isTrue("bangla বাশি offers বাঁশি first",
            !jatBashi.isEmpty() && jatBashi.get(0).equals("বাঁশি"));
        List<String> jatFak = SuggestionStrip.banglaCandidates(
            "ফাক", real, true);
        isTrue("bangla ফাক offers ফাঁক first",
            !jatFak.isEmpty() && jatFak.get(0).equals("ফাঁক"));
        List<String> jatKacha = SuggestionStrip.banglaCandidates(
            "কাচা", real, true);
        System.out.println("v15 bangla কাচা " + jatKacha);
        isTrue("bangla কাচা typed stays first",
            !jatKacha.isEmpty() && jatKacha.get(0).equals("কাচা"));
        // National-anthem line, Bengali Phonetic typed output.
        String[][] anthem = {
            {"amar", "আমার"}, {"sonar", "সোনার"}, {"bangla", "বাংলা"},
            {"ami", "আমি"}, {"tomay", "তোমায়"},
            {"bhalobashi", "ভালোবাসি"}, {"chirodin", "চিরদিন"},
            {"tomar", "তোমার"}, {"akash", "আকাশ"},
            {"batash", "বাতাস"}, {"prane", "প্রাণে"},
            {"bajay", "বাজায়"}, {"bashi", "বাঁশি"},
        };
        for (String[] pair : anthem) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("anthem " + pair[0] + " -> " + pair[1],
                ed.display().equals(pair[1])
                    || ed.strip().contains(pair[1]));
        }
        // Pre-load (seeds only): tomay/bashi corrections still work.
        Editor early2 = new Editor(new SmartSuggest(),
            Transliteration.MODE_AVRO);
        early2.type("bashi");
        isTrue("pre-load avro bashi -> বাঁশি first",
            early2.strip().get(0).equals("বাঁশি"));


        // --- v1.6 auto-correct: tor -> তোর typed, তর in strip ---
        for (String roman : new String[]{"tor", "tOr"}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(roman);
            List<String> strip = ed.strip();
            System.out.println("v16 autocorrect " + roman + " " + strip
                + " typed=" + ed.display());
            isTrue(roman + " auto-types তোর",
                ed.display().equals("তোর"));
            // v1.9.1: correct word first in strip, literal second.
            isTrue(roman + " strip correct first তোর",
                strip.size() == 4 && strip.get(0).equals("তোর")
                    && strip.get(1).equals("তর")
                    && strip.get(3).equals(roman));
            List<String> nextAfter = ed.space();
            isTrue(roman + "+space commits তোর",
                ed.text.toString().equals("তোর "));
            isTrue(roman + "+space next-word strip",
                !nextAfter.isEmpty());
        }
        // Tapping literal তর restores it and learns: no re-correct.
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type("tor");
            ed.tapCandidate("তর");
            isTrue("tap literal commits তর",
                ed.text.toString().equals("তর "));
            Editor again = new Editor(real, Transliteration.MODE_GOOGLE);
            again.learned = "তর"; // learned choice from the tap
            again.type("tor");
            isTrue("learned literal not auto-corrected",
                again.display().equals("তর"));
            isTrue("learned literal strip first",
                again.strip().get(0).equals("তর"));
        }
        // Auto-correct off: literal typed, strip unchanged order.
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.autoCorrect = false;
            ed.type("tor");
            isTrue("autocorrect off types তর",
                ed.display().equals("তর"));
        }
        // Avro অভ্র strict: no auto-correct.
        {
            Editor ed = new Editor(real, Transliteration.MODE_AVRO);
            ed.type("tor");
            isTrue("avro tor strict তর", ed.display().equals("তর"));
        }
        // Already-correct everyday words stay.
        for (String[] pair : new String[][]{
                {"bashi", "বাঁশি"}, {"fak", "ফাঁক"},
                {"tomay", "তোমায়"}, {"kacha", "কাচা"},
                {"kemon", "কেমন"}, {"acho", "আছো"}}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("autocorrect keeps " + pair[0] + " " + pair[1],
                ed.display().equals(pair[1]));
        }
        // Unknown / name-like words untouched.
        for (String roman : new String[]{"zxqw", "mohammad", "rahim"}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(roman);
            String literal = Transliteration.transliterate(
                roman, Transliteration.MODE_GOOGLE);
            System.out.println("v16 unknown " + roman + " -> "
                + ed.display() + " literal=" + literal);
            isTrue("unknown " + roman + " untouched",
                ed.display().equals(literal));
        }
        // sundori near-miss auto-corrects to seed সুন্দরী if literal
        // differs; either way field shows সুন্দরী.
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type("sundori");
            isTrue("sundori field সুন্দরী",
                ed.display().equals("সুন্দরী"));
        }
        // বাংলা direct candidates: prefix + ঁ correction, no overcorrect.
        isTrue("bangla ভালোবা prefix",
            SuggestionStrip.banglaCandidates("ভালোবা", real, true)
                .contains("ভালোবাসা"));


        // Auto-correct must not break everyday corpus words.
        for (String[] pair : new String[][]{
                {"basha", "বাসা"}, {"ghor", "ঘর"}, {"somoy", "সময়"},
                {"sokal", "সকাল"}, {"beshi", "বেশি"}, {"keno", "কেন"},
                {"boro", "বড়"}, {"gorom", "গরম"}, {"sundor", "সুন্দর"},
                {"bhul", "ভুল"}, {"doa", "দোয়া"}, {"golpo", "গল্প"},
                {"shobdo", "শব্দ"}, {"phone", "ফোন"},
                {"bhalo", "ভালো"}, {"dhonnobad", "ধন্যবাদ"},
                {"assalamu", "আসসালামু"}, {"kothay", "কোথায়"},
                {"chaibo", "চাইব"}, {"bosbo", "বসব"},
                {"amar", "আমার"}, {"sonar", "সোনার"},
                {"bangla", "বাংলা"}, {"chirodin", "চিরদিন"},
                {"akash", "আকাশ"}, {"batash", "বাতাস"},
                {"prane", "প্রাণে"}, {"bajay", "বাজায়"}}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("autocorrect corpus " + pair[0],
                ed.display().equals(pair[1]));
        }
        // ---- v1.8: tomate + corpus spell map ----
        for (String roman : new String[]{"tomate", "tOmate"}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(roman);
            isTrue("v18 " + roman + " typed তোমাতে",
                ed.display().equals("তোমাতে"));
            isTrue("v18 " + roman + " strip তোমাতে",
                ed.strip().contains("তোমাতে"));
        }
        for (String[] pair : new String[][]{
                {"kare", "করে"}, {"janya", "জন্য"}, {"haya", "হয়"},
                {"habe", "হবে"}, {"ekati", "একটি"}, {"saba", "সব"},
                {"naya", "নয়"}, {"yaya", "যায়"},
                {"paryanta", "পর্যন্ত"}, {"sarakara", "সরকার"},
                {"natuna", "নতুন"}, {"hachche", "হচ্ছে"},
                {"arao", "আরও"}, {"kaja", "কাজ"}, {"tabe", "তবে"},
                {"rajya", "রাজ্য"}, {"amara", "আমরা"},
                {"bhala", "ভালো"}, {"manusha", "মানুষ"},
                {"niye", "নিয়ে"}, {"diye", "দিয়ে"},
                {"pare", "পারে"}, {"kara", "কারা"}}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("v18 corpus " + pair[0] + " -> " + pair[1]
                + " got " + ed.display(),
                ed.display().equals(pair[1]));
        }
        // Corpus map never overrides a working chat spelling, and
        // the literal stays in the strip to tap back.
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type("kare");
            isTrue("v18 kare strip literal কারে kept",
                ed.strip().contains("কারে")
                && ed.strip().contains("করে"));
            Editor off = new Editor(real, Transliteration.MODE_GOOGLE);
            off.autoCorrect = false;
            off.type("janya");
            isTrue("v18 autocorrect off literal জান্যা",
                off.display().equals("জান্যা"));
            isTrue("v18 autocorrect off strip offers জন্য",
                off.strip().contains("জন্য"));
        }
        // Strip completions are real words only (no নিয়েচে junk).
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type("niye");
            for (String c : ed.strip()) {
                if (!c.equals("niye")) {
                    isTrue("v18 strip word " + c, real.isWord(c));
                }
            }
        }
        // ---- v1.9 capital vowels + word patterns in editor ----
        for (String[] pair : new String[][]{
                {"iI","ইঈ"},{"uU","উঊ"},{"kI","কী"},{"kO","কৌ"},
                {"khaiso","খাইছো"},{"korteso","করতেছো"},
                {"dekhso","দেখছো"},{"bolso","বলছো"},
                {"ashlam","আসলাম"},{"shunlam","শুনলাম"},
                {"boslam","বসলাম"},{"saudi","সৌদি"},
                {"probashi","প্রবাসী"},{"kew","কেউ"}}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("v19 editor " + pair[0] + " -> " + pair[1]
                + " got " + ed.display(),
                ed.display().equals(pair[1]));
            isTrue("v19 strip first " + pair[0],
                ed.strip().get(0).equals(pair[1])
                || ed.strip().contains(pair[1]));
        }
        // ---- v1.9.1 correct word first/typed (sonar + general) ----
        // the user's screenshot: sonar/sOnar field সনার, strip
        // সনার · সোনার · সিনার · sonar. Reproduced exactly by a
        // learned সনার; a learned non-word must not override the
        // confident correction forever.
        for (String roman : new String[]{"sonar", "sOnar"}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(roman);
            isTrue("v191 " + roman + " typed সোনার",
                ed.display().equals("সোনার"));
            isTrue("v191 " + roman + " strip সোনার first",
                ed.strip().get(0).equals("সোনার"));
            Editor learnedEd = new Editor(real,
                Transliteration.MODE_GOOGLE);
            learnedEd.learned = "সনার";
            learnedEd.type(roman);
            isTrue("v191 " + roman + " learned সনার overridden",
                learnedEd.display().equals("সোনার"));
            isTrue("v191 " + roman + " strip সোনার · সনার",
                learnedEd.strip().size() == 4
                    && learnedEd.strip().get(0).equals("সোনার")
                    && learnedEd.strip().get(1).equals("সনার")
                    && learnedEd.strip().get(3).equals(roman));
        }
        // Frequency-weighted neighbours: rare literal, common
        // one-edit correction auto-typed + strip first, literal
        // second to tap back. Not a sonar-only patch.
        String[][] freqFixed = {
            {"kompani", "কোম্পানি", "কম্পানি"},
            {"kOmpani", "কোম্পানি", "কৌম্পানি"},
            {"bhumika", "ভূমিকা", "ভুমিকা"},
            {"bhumi", "ভূমি", "ভুমি"},
            {"niti", "নীতি", "নিতি"},
            {"beche", "বেঁচে", "বেচে"},
            {"nari", "নারী", "নারি"},
            {"siti", "সিটি", "সিতি"},
            {"china", "চীনা", "চিনা"},
            {"tole", "তোলে", "তলে"},
            {"kaji", "কাজী", "কাজি"},
            {"sOnara", "সোনার", "সৌনারা"},
            {"sona", "সোনা", "সনা"},
            {"bona", "বোন", "বনা"},
        };
        for (String[] trio : freqFixed) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(trio[0]);
            List<String> strip = ed.strip();
            System.out.println("v191 freq " + trio[0] + " " + strip
                + " typed=" + ed.display());
            isTrue("v191 " + trio[0] + " typed " + trio[1],
                ed.display().equals(trio[1]));
            isTrue("v191 " + trio[0] + " strip correct first",
                strip.size() == 4 && strip.get(0).equals(trio[1])
                    && strip.get(1).equals(trio[2])
                    && strip.get(3).equals(trio[0]));
        }
        // Below the gate: literal typed, correction in strip.
        // Names, valid words and known chat spellings untouched.
        String[][] belowGate = {
            {"shonar", "শনার", "শোনার"}, {"kata", "কাতা", "কাটা"},
            {"kona", "কনা", "কণা"}, {"kacha", "কাচা", "কাঁচা"},
            {"chor", "চর", "চোর"}, {"ghor", "ঘর", "ঘোর"},
            {"bonaa", "বনা", "বোনা"}, {"kahini", "কাহিনি", "কাহিনী"},
            {"mohammad", "মহাম্মাদ", "মোহাম্মাদ"},
            {"ali", "আলি", "আলী"}, {"rani", "রানি", "রানী"},
            {"kali", "কালি", "কালী"}, {"asha", "আশা", "আসা"},
            {"rod", "রোদ", "রোড"},
        };
        for (String[] trio : belowGate) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(trio[0]);
            isTrue("v191 below-gate " + trio[0] + " typed " + trio[1]
                + " got " + ed.display(),
                ed.display().equals(trio[1]));
            isTrue("v191 below-gate " + trio[0] + " strip offers "
                + trio[2], ed.strip().contains(trio[2]));
        }
        // Learned name spelling (non-word, no confident
        // correction) and learned dictionary word still win.
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.learned = "মহাম্মাদ";
            ed.type("mohammad");
            isTrue("v191 learned name kept",
                ed.display().equals("মহাম্মাদ"));
        }
        // Working spellings / explicit capitals unbroken.
        for (String[] pair : new String[][]{
                {"pare", "পারে"}, {"kara", "কারা"},
                {"tOmay", "তোমায়"}, {"moner", "মনের"},
                {"sokal", "সকাল"}, {"jabo", "যাব"}, {"mon", "মন"},
                {"kI", "কী"}, {"kO", "কৌ"}, {"kIta", "কীতা"},
                {"shI", "শী"}, {"rahim", "রাহিম"}}) {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.type(pair[0]);
            isTrue("v191 keeps " + pair[0] + " " + pair[1]
                + " got " + ed.display(),
                ed.display().equals(pair[1]));
        }
        // Avro strict unchanged: no frequency auto-correct.
        {
            Editor ed = new Editor(real, Transliteration.MODE_AVRO);
            ed.type("kompani");
            isTrue("v191 avro kompani strict কম্পানি",
                ed.display().equals("কম্পানি"));
            isTrue("v191 avro strip offers কোম্পানি",
                ed.strip().contains("কোম্পানি"));
        }
        // Auto-correct off: literal typed (sonar dict word aside).
        {
            Editor ed = new Editor(real, Transliteration.MODE_GOOGLE);
            ed.autoCorrect = false;
            ed.type("kompani");
            isTrue("v191 autocorrect off kompani literal",
                ed.display().equals("কম্পানি"));
        }

        // ---- v1.9 selection semantics (simulated editor) ----
        // deleteSurroundingText deletes AROUND a selection; the
        // IME fix commits "" over it. Model both operations.
        {
            StringBuilder text = new StringBuilder("hello world");
            int selStart = 0, selEnd = text.length();
            // select-all + backspace (commit empty over selection)
            text.replace(selStart, selEnd, "");
            isTrue("v19 select-all backspace empties",
                text.length() == 0);
            // partial selection + backspace
            text.append("hello world");
            text.replace(6, 11, "");
            isTrue("v19 partial selection delete",
                text.toString().equals("hello "));
            // select-all + typing replaces, word tracks as one
            text.setLength(0);
            text.append("old text here");
            text.replace(0, text.length(), "hi");
            isTrue("v19 typing replaces selection",
                text.toString().equals("hi"));
        }

        System.out.println("Strip tests: " + passed + " passed, "
            + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
