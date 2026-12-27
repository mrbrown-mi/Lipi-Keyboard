package com.keyboard.lipi;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Unit tests for bug fixes and new features:
 *  EmojiData category alignment & dedup, EmojiSearch (EN/BN),
 *  TextShortcuts, BanglaLayout nukta conjunct delete,
 *  dark-mode theme swatches, height scaling, MainActivity safety. */
public class ImprovementsTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL " + name); }
    }

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)),
            StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws Exception {
        // ---- EmojiData alignment & dedup ----
        check("travel starts with car", EmojiData.CATEGORIES[5].startsWith("\uD83D\uDE97"));
        check("travel has no soccer ball", !EmojiData.CATEGORIES[5].contains("\u26BD"));
        check("activities has soccer ball & party",
            EmojiData.CATEGORIES[6].contains("\u26BD")
            && EmojiData.CATEGORIES[6].contains("\uD83C\uDF84"));
        check("objects has phone & laptop",
            EmojiData.CATEGORIES[7].contains("\uD83D\uDCF1")
            && EmojiData.CATEGORIES[7].contains("\uD83D\uDCBB"));
        check("symbols has heart & check",
            EmojiData.CATEGORIES[8].contains("\u2764\uFE0F")
            && EmojiData.CATEGORIES[8].contains("\u2705"));
        check("flags has BD & SA",
            EmojiData.CATEGORIES[9].contains("\uD83C\uDDE7\uD83C\uDDE9")
            && EmojiData.CATEGORIES[9].contains("\uD83C\uDDF8\uD83C\uDDE6"));
        for (int c = 1; c < EmojiData.CATEGORIES.length; c++) {
            String[] items = EmojiData.CATEGORIES[c].trim().split(" ");
            Set<String> seen = new HashSet<String>();
            boolean noDup = true;
            for (String e : items) {
                if (!seen.add(e)) { noDup = false; break; }
            }
            check("emoji cat " + c + " no duplicates", noDup);
        }

        // ---- EmojiSearch (English + Bangla) ----
        check("search love", EmojiSearch.search("love", 10).contains("\u2764\uFE0F"));
        check("search bangla love", EmojiSearch.search("ভালোবাসা", 10).contains("\u2764\uFE0F"));
        check("search bd flag", EmojiSearch.search("bd", 5).contains("\uD83C\uDDE7\uD83C\uDDE9"));
        check("search bangla bd flag", EmojiSearch.search("বাংলাদেশ", 5).contains("\uD83C\uDDE7\uD83C\uDDE9"));
        check("search saudi flag", EmojiSearch.search("saudi", 5).contains("\uD83C\uDDF8\uD83C\uDDE6"));
        check("search tea", EmojiSearch.search("tea", 10).contains("\u2615"));
        check("search bangla tea", EmojiSearch.search("চা", 10).contains("\u2615"));
        check("search prefix hap", EmojiSearch.search("hap", 5).contains("\uD83D\uDE00"));
        check("search empty", EmojiSearch.search("", 5).isEmpty());
        for (String tag : EmojiSearch.QUICK_TAGS) {
            check("quick tag non-empty: " + tag, !EmojiSearch.search(tag, 5).isEmpty());
        }

        // ---- TextShortcuts ----
        List<TextShortcuts.Entry> list = new ArrayList<TextShortcuts.Entry>();
        list = TextShortcuts.put(list, " Salam ", "আসসালামু আলাইকুম");
        list = TextShortcuts.put(list, "addr", "Dhaka, Bangladesh");
        check("shortcut count 2", list.size() == 2);
        check("shortcut normalized lookup",
            "আসসালামু আলাইকুম".equals(TextShortcuts.find(list, "SALAM")));
        String ser = TextShortcuts.serialize(list);
        List<TextShortcuts.Entry> parsed = TextShortcuts.parse(ser + "\nbadline\n!!\t!!");
        check("shortcut roundtrip & ignores bad lines", list.equals(parsed));
        list = TextShortcuts.put(list, "salam", "ওয়ালাইকুম সালাম");
        check("shortcut update moves front, no dup",
            list.size() == 2 && list.get(0).trigger.equals("salam")
            && list.get(0).expansion.equals("ওয়ালাইকুম সালাম"));
        list = TextShortcuts.remove(list, "addr");
        check("shortcut remove", list.size() == 1 && TextShortcuts.find(list, "addr") == null);
        // Max limit check
        for (int i = 0; i < TextShortcuts.MAX_SHORTCUTS + 10; i++) {
            list = TextShortcuts.put(list, "k" + i, "v" + i);
        }
        check("shortcut max cap", list.size() == TextShortcuts.MAX_SHORTCUTS);

        // ---- BanglaLayout nukta inside conjunct chain ----
        String nuktaChain = "ড়্গ"; // ড + ় + ্ + গ (4 chars)
        check("nukta conjunct delete length == 4",
            BanglaLayout.deleteLength(nuktaChain) == 4);
        check("plain conjunct delete length == 3",
            BanglaLayout.deleteLength("ক্ত") == 3);
        check("nukta alone delete length == 2",
            BanglaLayout.deleteLength("ড়") == 2);

        // ---- Themes dark-mode swatch ----
        check("dynamic swatch differs light vs dark",
            Themes.swatch(Themes.DYNAMIC, false) != Themes.swatch(Themes.DYNAMIC, true));
        check("dynamic check dark is white",
            Themes.swatchCheck(Themes.DYNAMIC, true) == 0xFFFFFFFF);
        check("system swatch differs light vs dark",
            Themes.swatch(Themes.SYSTEM, false) != Themes.swatch(Themes.SYSTEM, true));

        // ---- Prefs height scale ----
        check("height scale ordering",
            Prefs.heightScale(Prefs.HEIGHT_COMPACT) < Prefs.heightScale(Prefs.HEIGHT_NORMAL)
            && Prefs.heightScale(Prefs.HEIGHT_NORMAL) < Prefs.heightScale(Prefs.HEIGHT_TALL));

        // ---- MainActivity & LipiImeService fixes ----
        String main = read("src/com/keyboard/lipi/MainActivity.java");
        String ime = read("src/com/keyboard/lipi/LipiImeService.java");
        check("main handles edge-to-edge insets",
            main.contains("setOnApplyWindowInsetsListener"));
        check("main isSelected checks slash boundary",
            main.contains("getPackageName() + \"/\""));
        check("main guards external url intent",
            main.contains("catch (Exception e)"));
        check("ime flushes personal pairs on destroy",
            ime.contains("public void onDestroy()") && ime.contains("flushPersonalPairs();"));
        check("ime guards shortcut learning",
            ime.contains("boolean isShortcut"));

        // ---- v1.2.0 emoji free-text search ----
        check("free search love",
            EmojiSearch.searchFreeText("love", 20).contains("❤️"));
        check("free search bangla love",
            EmojiSearch.searchFreeText("ভালোবাসা", 20).contains("❤️"));
        check("free search roman bhalobasa",
            EmojiSearch.searchFreeText("bhalobasa", 20).contains("❤️"));
        check("free search flag has BD+SA",
            EmojiSearch.searchFreeText("flag", 30).contains("🇧🇩")
            && EmojiSearch.searchFreeText("flag", 30).contains("🇸🇦"));
        check("free search flag bd narrows",
            EmojiSearch.searchFreeText("flag bd", 30).contains("🇧🇩")
            && !EmojiSearch.searchFreeText("flag bd", 30).contains("🇸🇦"));
        check("free search broken heart",
            EmojiSearch.searchFreeText("broken heart", 20).contains("💔"));
        check("free search prefix lov",
            EmojiSearch.searchFreeText("lov", 20).contains("❤️"));
        check("free search case/space tolerant",
            EmojiSearch.searchFreeText("  LOVE  ", 20).contains("❤️"));
        check("free search empty/blank",
            EmojiSearch.searchFreeText("", 20).isEmpty()
            && EmojiSearch.searchFreeText("   ", 20).isEmpty()
            && EmojiSearch.searchFreeText(null, 20).isEmpty());
        check("free search no match is empty",
            EmojiSearch.searchFreeText("zzzzqq", 20).isEmpty());
        check("query backspace letter",
            EmojiSearch.backspaceQuery("love").equals("lov"));
        check("query backspace bangla kar",
            EmojiSearch.backspaceQuery("ভালো").equals("ভাল"));
        check("query backspace conjunct whole",
            EmojiSearch.backspaceQuery("ক্ত").equals(""));
        check("query backspace empty",
            EmojiSearch.backspaceQuery("").equals(""));

        // ---- v1.2.0 key hints default OFF ----
        check("key hints default off", !Prefs.defaultKeyHints());

        // ---- v1.2.0 shortcut strip keeps literal ----
        List<String> phoneticBase = new ArrayList<String>();
        phoneticBase.add("সালাম"); phoneticBase.add("সালামু");
        phoneticBase.add("সালামে"); phoneticBase.add("salam");
        List<String> merged = SuggestionStrip
            .prependShortcutKeepingLiteral("আসসালামু আলাইকুম",
                phoneticBase, "salam");
        check("shortcut strip size 4", merged.size() == 4);
        check("shortcut expansion first",
            merged.get(0).equals("আসসালামু আলাইকুম"));
        check("shortcut roman keep-option visible",
            merged.contains("salam"));
        List<String> enBase = new ArrayList<String>();
        enBase.add("can't"); enBase.add("cant");
        enBase.add("can"); enBase.add("canto");
        List<String> enMerged = SuggestionStrip
            .prependShortcutKeepingLiteral("cannot right now",
                enBase, "cant");
        check("shortcut english literal visible",
            enMerged.size() == 4 && enMerged.contains("cant")
            && enMerged.get(0).equals("cannot right now"));
        List<String> bnBase = new ArrayList<String>();
        bnBase.add("সালাম"); bnBase.add("সালামু"); bnBase.add("সালামে");
        List<String> bnMerged = SuggestionStrip
            .prependShortcutKeepingLiteral("আসসালামু আলাইকুম",
                bnBase, "সালাম");
        check("shortcut bangla literal visible no dup",
            bnMerged.size() == 4 && bnMerged.contains("সালাম"));
        check("shortcut merge no expansion passthrough",
            SuggestionStrip.prependShortcutKeepingLiteral(
                null, phoneticBase, "salam").equals(phoneticBase));

        // ---- v1.2.0 self-copied clip guard ----
        String token = ClipboardPins.selfClipToken("❤️");
        long now = 1000000L;
        check("self clip marked extras",
            ClipboardPins.isSelfClip("❤️", true, null, 0L, now));
        check("self clip token fallback",
            ClipboardPins.isSelfClip("❤️", false, token, now - 1000L, now));
        check("self clip token expired",
            !ClipboardPins.isSelfClip("❤️", false, token,
                now - ClipboardPins.SELF_CLIP_WINDOW_MS - 1L, now));
        check("self clip different text not guarded",
            !ClipboardPins.isSelfClip("hello", false, token, now, now));
        check("capture blocked for self copy",
            !ClipboardPins.shouldCaptureClip("❤️", false, true,
                null, 0L, now, new ArrayList<String>()));
        check("capture blocked in private field",
            !ClipboardPins.shouldCaptureClip("hello", true, false,
                null, 0L, now, new ArrayList<String>()));
        check("capture allowed normal copy",
            ClipboardPins.shouldCaptureClip("hello", false, false,
                token, now, now, new ArrayList<String>()));
        List<String> sess = new ArrayList<String>();
        sess.add("hello");
        check("capture blocked duplicate",
            !ClipboardPins.shouldCaptureClip("hello", false, false,
                null, 0L, now, sess));

        // ---- v1.2.0 source-level guards ----
        String prefs = read("src/com/keyboard/lipi/Prefs.java");
        String build = read("build.sh");
        String readme = read("README.md");
        check("version 1.2.0 vc18 in build",
            build.contains("--version-code 18 --version-name 1.2.0"));
        check("version 1.2.0 in about/home",
            main.contains("Version 1.2.0")
            && main.contains("Lipi Keyboard v1.2.0")
            && !main.contains("1.1.1"));
        check("hints pref default off wired",
            prefs.contains("sp.getBoolean(\"key_hints\", defaultKeyHints())"));
        check("no Active layout subtitle",
            !main.contains("Active layout"));
        check("no like Gboard UI text",
            !main.contains("like Gboard") && !ime.contains("\"like Gboard"));
        check("layout names clean",
            prefs.contains("\"English\", \"Bengali Phonetic\", "
                + "\"Avro অভ্র\", \"বাংলা\""));
        check("emoji search field wired",
            ime.contains("emojiSearchBar()")
            && ime.contains("searchFreeText(emojiQuery")
            && ime.contains("onEmojiSearchKey"));
        check("emoji search never commits query",
            ime.contains("emojiSearchActive && panel == PANEL_EMOJI"));
        check("self clip marked in settings copy",
            main.contains("SELF_CLIP_EXTRA")
            && main.contains("markSelfCopiedClip"));
        check("self clip guarded in ime",
            ime.contains("shouldCaptureClip")
            && ime.contains("currentClipMarkedSelf"));
        check("readme download stays v1.1.1",
            readme.contains("releases/download/v1.1.1/"));
        check("readme new features",
            readme.contains("Text shortcuts")
            && readme.contains("Emoji search")
            && readme.contains("one-handed"));
        check("readme credits intact",
            readme.contains("Minhas Kamal")
            && readme.contains("Bengali Wikipedia")
            && readme.contains("hermitdave/FrequencyWords")
            && readme.contains("GNU General Public License v3"));

        System.out.println("Improvements tests: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
