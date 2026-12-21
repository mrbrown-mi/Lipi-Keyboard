package com.keyboard.lipi;

/**
 * Regression tests for the v1.0 "typed alphabet disappears" bug.
 *
 * A fake editor records every edit the composer makes. The key property:
 * typed text is committed real text from the first letter, so an input
 * restart that discards composing regions (what happened on the user's
 * phone) cannot delete it, and the word keeps building across restarts.
 */
public class ComposerTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void eq(String name, String expected, String actual) {
        if (expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name + ": expected [" + expected
                + "] got [" + actual + "]");
        }
    }

    private static void isTrue(String name, boolean cond) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL " + name); }
    }

    /** Minimal editor: text + cursor at end, applies composer edits. */
    private static class FakeEditor implements WordComposer.Sink {
        final StringBuilder text = new StringBuilder();
        int cursor = 0; // always at end unless a test moves it
        int editCount = 0;
        int totalDeleted = 0;
        int totalInserted = 0;
        int lastDelete = -1;

        @Override public void replaceBeforeCursor(int deleteCount, String insert) {
            editCount++;
            totalDeleted += deleteCount;
            totalInserted += insert.length();
            lastDelete = deleteCount;
            int from = Math.max(0, cursor - deleteCount);
            text.delete(from, cursor);
            text.insert(from, insert);
            cursor = from + insert.length();
        }

        void commitDirect(String s) {
            text.insert(cursor, s);
            cursor += s.length();
        }

        String beforeCursor(int n) {
            int from = Math.max(0, cursor - n);
            return text.substring(from, cursor);
        }

        String all() { return text.toString(); }
    }

    private static WordComposer.DisplayFn googleFn() {
        return new WordComposer.DisplayFn() {
            @Override public String display(String roman) {
                return Transliteration.transliterate(
                    roman, Transliteration.MODE_GOOGLE);
            }
        };
    }

    private static WordComposer.DisplayFn avroFn() {
        return new WordComposer.DisplayFn() {
            @Override public String display(String roman) {
                return Transliteration.transliterate(
                    roman, Transliteration.MODE_AVRO);
            }
        };
    }

    private static WordComposer.DisplayFn englishFn() {
        return new WordComposer.DisplayFn() {
            @Override public String display(String roman) { return roman; }
        };
    }

    private static void typeAll(WordComposer c, FakeEditor ed,
                                WordComposer.DisplayFn fn, String letters) {
        for (int i = 0; i < letters.length(); i++) {
            c.type(String.valueOf(letters.charAt(i)), fn, ed);
        }
    }

    public static void main(String[] args) {
        // Google phonetic: a-m-i stays visible at every step, then space.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            c.type("a", googleFn(), ed);
            eq("google a visible", "অ", ed.all());
            c.type("m", googleFn(), ed);
            eq("google am visible", "আম", ed.all());
            c.type("i", googleFn(), ed);
            eq("google ami visible", "আমি", ed.all());
            c.commit("আমি", true, ed);
            eq("google ami + space", "আমি ", ed.all());
            isTrue("composer empty after space", c.isEmpty());
        }

        // Input restart mid-word (the v1.0 bug): editor discards any
        // composing region; committed text must survive and the word
        // must keep building instead of restarting from one letter.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            c.type("h", avroFn(), ed);
            eq("avro h visible", "হ", ed.all());
            // --- simulated finish/start restart cycle: no editor edit ---
            c.type("g", avroFn(), ed);
            eq("avro hg after restart", "হ্গ", ed.all());
            c.backspace(avroFn(), ed);
            eq("avro backspace to h", "হ", ed.all());
        }

        // Avro bhalO with suggestion-style commit.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, avroFn(), "bhalO");
            eq("avro bhalO visible", "ভালো", ed.all());
            c.commit("ভালো", true, ed);
            eq("avro bhalO + space", "ভালো ", ed.all());
        }

        // Suggestion pick replaces the display, roman option included.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, googleFn(), "chad");
            c.commit("চাঁদ", true, ed);
            eq("suggestion pick chad", "চাঁদ ", ed.all());
            typeAll(c, ed, googleFn(), "ami");
            c.commit("ami", true, ed); // keep-roman option
            eq("keep roman option", "চাঁদ ami ", ed.all());
        }

        // English word, backspace editing, punctuation finish.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, englishFn(), "hello");
            eq("english hello visible", "hello", ed.all());
            c.backspace(englishFn(), ed);
            eq("english backspace", "hell", ed.all());
            c.type("o", englishFn(), ed);
            c.commit("hello", false, ed); // punctuation path: best, no space
            ed.commitDirect(".");
            eq("english hello.", "hello.", ed.all());
        }

        // Backspace to empty removes the display completely.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            c.type("a", googleFn(), ed);
            c.backspace(googleFn(), ed);
            eq("backspace to empty", "", ed.all());
            isTrue("empty after backspace", c.isEmpty());
            isTrue("backspace on empty is no-op", !c.backspace(googleFn(), ed));
        }

        // বাংলা direct commit: ক + ই = কি, conjunct ক্ + ত = ক্ত.
        {
            FakeEditor ed = new FakeEditor();
            ed.commitDirect("ক");
            char prev = ed.beforeCursor(1).charAt(0);
            ed.commitDirect(BanglaLayout.vowelOutput("ই", prev));
            eq("bangla ki", "কি", ed.all());
            FakeEditor ed2 = new FakeEditor();
            ed2.commitDirect("ক্"); // long-press ক hasanta form
            ed2.commitDirect("ত");
            eq("bangla kta", "ক্ত", ed2.all());
        }

        // Layout switch mid-word: finish with best, then type in new layout.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, googleFn(), "ami");
            c.commit("আমি", false, ed); // globe switch commits best
            ed.commitDirect(" ");
            typeAll(c, ed, avroFn(), "bhalO");
            eq("layout switch mid-word", "আমি ভালো", ed.all());
        }

        // Cursor moved elsewhere: guard must forget the word and never
        // delete other text.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, googleFn(), "ami");
            ed.cursor = 0; // user tapped at the start
            boolean still = c.verifyBeforeCursor(ed.beforeCursor(3));
            isTrue("guard detects cursor move", !still && c.isEmpty());
            eq("guard keeps editor text", "আমি", ed.all());
            // Next typing inserts at the new cursor, deleting nothing.
            c.type("k", googleFn(), ed);
            eq("type after cursor move", "কআমি", ed.all());
        }

        // Finish (keyboard hidden / fresh field) keeps committed text.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, googleFn(), "bangla");
            c.finish();
            eq("finish keeps text", "বাংলা", ed.all());
            isTrue("finish clears composer", c.isEmpty());
        }

        // v1.2 speed: English typing is append-only. Each key must be a
        // single insert with zero deletes (v1.1 deleted and re-committed
        // the whole word on every key).
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, englishFn(), "keyboard");
            eq("english append text", "keyboard", ed.all());
            isTrue("english append zero deletes", ed.totalDeleted == 0);
            isTrue("english append one edit per key", ed.editCount == 8);
            isTrue("english append inserts 8 chars", ed.totalInserted == 8);
            c.commit("keyboard", true, ed);
            eq("english commit adds space only", "keyboard ", ed.all());
            isTrue("english commit delete-free", ed.totalDeleted == 0);
        }

        // v1.2 speed: phonetic edits touch only the changed suffix.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, googleFn(), "ami");
            eq("phonetic suffix text", "\u0986\u09AE\u09BF", ed.all());
            isTrue("phonetic suffix deletes minimal", ed.totalDeleted <= 2);
            c.commit("\u0986\u09AE\u09BF", true, ed);
            eq("phonetic commit space", "\u0986\u09AE\u09BF ", ed.all());
        }

        // Long-press alternate replacement sequence (base committed on
        // touch down, alternate replaces it): caf + e -> remove e -> \u00E9.
        {
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            typeAll(c, ed, englishFn(), "cafe");
            c.backspace(englishFn(), ed);
            c.commit("caf", false, ed);
            ed.commitDirect("\u00E9");
            eq("alternate replaces base", "caf\u00E9", ed.all());
        }

        // Keypress-path benchmark: composer edit + suggestion computation
        // per key, the work Lipi itself does before the editor IPC.
        {
            int rounds = 4000;
            long start = System.nanoTime();
            for (int r = 0; r < rounds; r++) {
                FakeEditor ed = new FakeEditor();
                WordComposer c = new WordComposer();
                typeAll(c, ed, googleFn(), "kemon");
                Transliteration.suggestions("kemon",
                    Transliteration.MODE_GOOGLE, null);
                EnglishWords.suggest("keyb");
            }
            long micros = (System.nanoTime() - start) / 1000;
            double perWord = (double) micros / rounds;
            System.out.println("Benchmark: 5 keys + suggestions = "
                + String.format("%.1f", perWord) + " us/word ("
                + String.format("%.2f", perWord / 5) + " us/key)");
            isTrue("keypress path under 1ms per key", perWord / 5 < 1000);
        }

        // ---- v1.7 missed letters: multi-touch press counting ----
        {
            // Two thumbs: second finger lands (POINTER_DOWN on its
            // key) while first is still down. Old listener ignored
            // it; every pointer must press exactly once.
            KeyTouchLogic a = new KeyTouchLogic(false);
            KeyTouchLogic b = new KeyTouchLogic(false);
            int presses = 0;
            if (a.onEvent(KeyTouchLogic.ACTION_DOWN, 0)
                    == KeyTouchLogic.PRESS) presses++;
            if (b.onEvent(KeyTouchLogic.ACTION_POINTER_DOWN, 1)
                    == KeyTouchLogic.PRESS) presses++;
            if (a.onEvent(KeyTouchLogic.ACTION_POINTER_UP, 0)
                    == KeyTouchLogic.PRESS) presses++;
            if (b.onEvent(KeyTouchLogic.ACTION_UP, 1)
                    == KeyTouchLogic.PRESS) presses++;
            isTrue("two-thumb both press once", presses == 2);
            // Same letter twice quickly, overlapping fingers.
            KeyTouchLogic same = new KeyTouchLogic(false);
            presses = 0;
            if (same.onEvent(KeyTouchLogic.ACTION_DOWN, 0)
                    == KeyTouchLogic.PRESS) presses++;
            if (same.onEvent(KeyTouchLogic.ACTION_POINTER_DOWN, 1)
                    == KeyTouchLogic.PRESS) presses++;
            same.onEvent(KeyTouchLogic.ACTION_POINTER_UP, 0);
            same.onEvent(KeyTouchLogic.ACTION_UP, 1);
            if (same.onEvent(KeyTouchLogic.ACTION_DOWN, 0)
                    == KeyTouchLogic.PRESS) presses++;
            same.onEvent(KeyTouchLogic.ACTION_UP, 0);
            isTrue("same letter aa + again = 3", presses == 3);
            // Duplicate down for same pointer never double-fires.
            KeyTouchLogic dup = new KeyTouchLogic(false);
            isTrue("dup down once",
                dup.onEvent(KeyTouchLogic.ACTION_DOWN, 0)
                    == KeyTouchLogic.PRESS
                && dup.onEvent(KeyTouchLogic.ACTION_DOWN, 0)
                    == KeyTouchLogic.NONE);
            // Cancel releases without firing space/globe.
            KeyTouchLogic space = new KeyTouchLogic(true);
            space.onEvent(KeyTouchLogic.ACTION_DOWN, 0);
            isTrue("space cancel no act",
                space.onEvent(KeyTouchLogic.ACTION_CANCEL, 0)
                    == KeyTouchLogic.RELEASE
                && space.activeCount() == 0);
            // Space acts on lift; long-press/swipe suppress it.
            KeyTouchLogic sp2 = new KeyTouchLogic(true);
            sp2.onEvent(KeyTouchLogic.ACTION_DOWN, 0);
            isTrue("space lift acts",
                sp2.onEvent(KeyTouchLogic.ACTION_UP, 0)
                    == KeyTouchLogic.RELEASE_ACT);
            KeyTouchLogic sp3 = new KeyTouchLogic(true);
            sp3.onEvent(KeyTouchLogic.ACTION_DOWN, 0);
            sp3.markSwiped();
            isTrue("space swipe no act",
                sp3.onEvent(KeyTouchLogic.ACTION_UP, 0)
                    == KeyTouchLogic.RELEASE);
            KeyTouchLogic gl = new KeyTouchLogic(true);
            gl.onEvent(KeyTouchLogic.ACTION_DOWN, 0);
            gl.markLongFired();
            isTrue("globe longpress no lift act",
                gl.onEvent(KeyTouchLogic.ACTION_UP, 0)
                    == KeyTouchLogic.RELEASE);
        }

        // ---- v1.7 rapid sequence: 150+ keys, no drops/dupes ----
        {
            // Interleaved two-thumb order incl. aa/ll doubles,
            // spaces, backspaces and layout-style switches
            // (english -> phonetic -> avro -> english).
            FakeEditor ed = new FakeEditor();
            WordComposer c = new WordComposer();
            StringBuilder expected = new StringBuilder();
            int keys = 0;
            for (int round = 0; round < 10; round++) {
                typeAll(c, ed, englishFn(), "hello"); keys += 5;
                c.commit("hello", true, ed); keys++;
                expected.append("hello ");
                typeAll(c, ed, googleFn(), "aami"); keys += 4;
                c.commit(Transliteration.transliterate("aami",
                    Transliteration.MODE_GOOGLE), true, ed); keys++;
                expected.append(Transliteration.transliterate("aami",
                    Transliteration.MODE_GOOGLE)).append(" ");
                typeAll(c, ed, avroFn(), "bhalO"); keys += 5;
                c.backspace(avroFn(), ed); keys++;
                c.type("O", avroFn(), ed); keys++;
                c.commit("ভালো", true, ed); keys++;
                expected.append("ভালো ");
            }
            isTrue("rapid keys >= 150", keys >= 150);
            eq("rapid sequence exact text", expected.toString(),
                ed.all());
            // Letter right after space and after backspace.
            FakeEditor ed2 = new FakeEditor();
            WordComposer c2 = new WordComposer();
            typeAll(c2, ed2, englishFn(), "aa");
            c2.commit("aa", true, ed2);
            typeAll(c2, ed2, englishFn(), "ll");
            c2.backspace(englishFn(), ed2);
            c2.type("l", englishFn(), ed2);
            c2.commit("ll", false, ed2);
            eq("aa ll space/backspace", "aa ll", ed2.all());
        }

        System.out.println("Composer tests: " + passed + " passed, "
            + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
