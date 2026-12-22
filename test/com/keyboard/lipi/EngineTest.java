package com.keyboard.lipi;

import java.util.List;

/** Plain-JVM unit tests. Run via test.sh. */
public class EngineTest {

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

    private static String google(String w) {
        return Transliteration.transliterate(w, Transliteration.MODE_GOOGLE);
    }

    private static String avro(String w) {
        return Transliteration.transliterate(w, Transliteration.MODE_AVRO);
    }

    private static double luminance(int argb) {
        double r = ((argb >> 16) & 0xFF) / 255.0;
        double g = ((argb >> 8) & 0xFF) / 255.0;
        double b = (argb & 0xFF) / 255.0;
        r = r <= 0.03928 ? r / 12.92 : Math.pow((r + 0.055) / 1.055, 2.4);
        g = g <= 0.03928 ? g / 12.92 : Math.pow((g + 0.055) / 1.055, 2.4);
        b = b <= 0.03928 ? b / 12.92 : Math.pow((b + 0.055) / 1.055, 2.4);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double contrast(int fg, int bg) {
        double a = luminance(fg), b = luminance(bg);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    public static void main(String[] args) {
        // ---- Google-style phonetic: required examples ----
        eq("ami", "আমি", google("ami"));
        eq("tumi", "তুমি", google("tumi"));
        eq("kemon", "কেমন", google("kemon"));
        eq("acho", "আছো", google("acho"));
        eq("bhalo", "ভালো", google("bhalo"));
        eq("valo", "ভালো", google("valo"));
        eq("dhonnobad", "ধন্যবাদ", google("dhonnobad"));
        eq("bangla", "বাংলা", google("bangla"));
        eq("banglay", "বাংলায়", google("banglay"));
        eq("likhi", "লিখি", google("likhi"));
        eq("korsi", "করছি", google("korsi"));
        eq("issa", "ইচ্ছা", google("issa"));
        eq("golpo", "গল্প", google("golpo"));
        eq("shobdo", "শব্দ", google("shobdo"));
        eq("bishwo", "বিশ্ব", google("bishwo"));
        eq("shikkha", "শিক্ষা", google("shikkha"));
        eq("biggan", "বিজ্ঞান", google("biggan"));
        eq("dhormo", "ধর্ম", google("dhormo"));
        eq("ki", "কি", google("ki"));
        eq("keno", "কেন", google("keno"));
        eq("achi", "আছি", google("achi"));
        eq("asi", "আছি", google("asi"));
        eq("kmn", "কেমন", google("kmn"));
        eq("Ami capitalised", "আমি", google("Ami"));
        // rule fallback for unknown words
        eq("koro rule final o", "করো", Transliteration.ruleOnly("koro", Transliteration.MODE_GOOGLE));
        eq("dhormo rule", "ধর্ম", Transliteration.ruleOnly("dhormo", Transliteration.MODE_GOOGLE));
        eq("kintu rule", "কিন্তু", Transliteration.ruleOnly("kintu", Transliteration.MODE_GOOGLE));
        eq("condro rule", "চন্দ্র", Transliteration.ruleOnly("condro", Transliteration.MODE_GOOGLE));
        eq("prothom rule", "প্রথম", Transliteration.ruleOnly("prothom", Transliteration.MODE_GOOGLE));
        eq("zani rule", "জানি", Transliteration.ruleOnly("zani", Transliteration.MODE_GOOGLE));
        eq("hoise google dict", "হয়েছে", google("hoise"));
        eq("cad^ avro", "চাঁদ", avro("cad^"));
        eq("angul rule", "আঙুল", Transliteration.ruleOnly("angul", Transliteration.MODE_GOOGLE));
        eq("rong rule", "রং", Transliteration.ruleOnly("rong", Transliteration.MODE_GOOGLE));
        eq("iccha rule", "ইচ্ছা", Transliteration.ruleOnly("iccha", Transliteration.MODE_GOOGLE));
        // suggestions include roman keep-option
        List<String> sug = Transliteration.suggestions("chad", Transliteration.MODE_GOOGLE, null);
        isTrue("chad suggestion চাঁদ", sug.contains("চাঁদ"));
        isTrue("roman option kept", sug.contains("chad"));
        List<String> sug2 = Transliteration.suggestions("ami", Transliteration.MODE_GOOGLE, null);
        eq("ami best suggestion", "আমি", sug2.get(0));
        isTrue("dictionary size > 300", Transliteration.dictionarySize() > 300);

        // ---- v1.3: 8 everyday-word fixes + ch/-bo/-te pattern ----
        eq("assalamu v13", "আসসালামু", google("assalamu"));
        eq("alaikum v13", "আলাইকুম", google("alaikum"));
        eq("chithi v13", "চিঠি", google("chithi"));
        eq("gari v13", "গাড়ি", google("gari"));
        eq("chaibo v13", "চাইব", google("chaibo"));
        eq("bosbo v13", "বসব", google("bosbo"));
        eq("cholbo v13", "চলব", google("cholbo"));
        eq("korte v13", "করতে", google("korte"));
        eq("jete v13", "যেতে", google("jete"));
        // general rule, not only dictionary:
        eq("hashbo rule v13", "হাশব", Transliteration.ruleOnly("hashbo", Transliteration.MODE_GOOGLE));
        eq("khelbo rule v13", "খেলব", Transliteration.ruleOnly("khelbo", Transliteration.MODE_GOOGLE));
        eq("bolte rule v13", "বলতে", Transliteration.ruleOnly("bolte", Transliteration.MODE_GOOGLE));
        eq("likhte rule v13", "লিখতে", Transliteration.ruleOnly("likhte", Transliteration.MODE_GOOGLE));
        eq("chaibo rule v13", "চাইব", Transliteration.ruleOnly("chaibo", Transliteration.MODE_GOOGLE));
        eq("chesta rule v13", "চেস্তা", Transliteration.ruleOnly("chesta", Transliteration.MODE_GOOGLE));
        eq("iccha rule still", "ইচ্ছা", Transliteration.ruleOnly("iccha", Transliteration.MODE_GOOGLE));
        eq("choto still chha", "ছোট", google("choto"));
        eq("chele still chha", "ছেলে", google("chele"));
        eq("avro cha unchanged", "ছা", avro("cha"));

        // ---- everyday-word corpus (89+ words, miss rate reported) ----
        String[][] everyday = {
            {"ami","আমি"},{"tumi","তুমি"},{"apni","আপনি"},{"kemon","কেমন"},
            {"acho","আছো"},{"achen","আছেন"},{"bhalo","ভালো"},{"valo","ভালো"},
            {"dhonnobad","ধন্যবাদ"},{"assalamu","আসসালামু"},{"alaikum","আলাইকুম"},
            {"bhai","ভাই"},{"bon","বোন"},{"baba","বাবা"},{"ma","মা"},
            {"bari","বাড়ি"},{"basha","বাসা"},{"ghor","ঘর"},{"taka","টাকা"},
            {"bazar","বাজার"},{"dokan","দোকান"},{"rasta","রাস্তা"},{"gram","গ্রাম"},
            {"shohor","শহর"},{"desh","দেশ"},{"bangladesh","বাংলাদেশ"},{"dhaka","ঢাকা"},
            {"bangla","বাংলা"},{"boi","বই"},{"khabar","খাবার"},{"pani","পানি"},
            {"cha","চা"},{"bhat","ভাত"},{"mach","মাছ"},{"dim","ডিম"},
            {"chithi","চিঠি"},{"gari","গাড়ি"},{"phone","ফোন"},{"kaj","কাজ"},
            {"chakri","চাকরি"},{"office","অফিস"},{"school","স্কুল"},{"somoy","সময়"},
            {"sokal","সকাল"},{"dupur","দুপুর"},{"bikel","বিকেল"},{"rat","রাত"},
            {"ajke","আজকে"},{"kalke","কালকে"},{"ekhon","এখন"},{"abar","আবার"},
            {"onek","অনেক"},{"khub","খুব"},{"beshi","বেশি"},{"ektu","একটু"},
            {"kothay","কোথায়"},{"kokhon","কখন"},{"keno","কেন"},{"kivabe","কীভাবে"},
            {"chaibo","চাইব"},{"bosbo","বসব"},{"cholbo","চলব"},{"korte","করতে"},
            {"jete","যেতে"},{"korbo","করব"},{"jabo","যাব"},{"asbo","আসব"},
            {"khabo","খাব"},{"dekhbo","দেখব"},{"bolbo","বলব"},{"likhbo","লিখব"},
            {"ghumabo","ঘুমাব"},{"thakbo","থাকব"},{"parbo","পারব"},{"lagbe","লাগবে"},
            {"dorkar","দরকার"},{"iccha","ইচ্ছা"},{"kosto","কষ্ট"},{"shukh","সুখ"},
            {"bhoy","ভয়"},{"chinta","চিন্তা"},{"bondhu","বন্ধু"},{"manush","মানুষ"},
            {"chele","ছেলে"},{"meye","মেয়ে"},{"choto","ছোট"},{"boro","বড়"},
            {"notun","নতুন"},{"gorom","গরম"},{"thanda","ঠান্ডা"},{"sundor","সুন্দর"},
            {"thik","ঠিক"},{"bhul","ভুল"},{"accha","আচ্ছা"},{"inshallah","ইনশাআল্লাহ"},
            {"alhamdulillah","আলহামদুলিল্লাহ"},{"namaz","নামাজ"},{"doa","দোয়া"},
            {"bhalobashi","ভালোবাসি"},{"miss","মিস"},{"golpo","গল্প"},{"shobdo","শব্দ"},
        };
        int misses = 0;
        for (String[] pair : everyday) {
            String got = google(pair[0]);
            if (!pair[1].equals(got)) {
                misses++;
                System.out.println("EVERYDAY MISS " + pair[0] + ": expected ["
                    + pair[1] + "] got [" + got + "]");
            }
        }
        System.out.println("Everyday corpus: " + everyday.length + " words, "
            + misses + " misses");
        isTrue("everyday miss rate <= 2%", misses * 50 <= everyday.length);

        // ---- Avro phonetic: strict rules ----
        eq("amar", "আমার", avro("amar"));
        eq("bhalO", "ভালো", avro("bhalO"));
        eq("shikkha avro", "শিক্ষা", avro("shikkha"));
        eq("korrmo", "কর্ম", avro("korrmo"));
        eq("bidyaloy", "বিদ্যালয়", avro("bidyaloy"));
        eq("bishwo avro", "বিশ্ব", avro("bishwo"));
        eq("du:kho", "দুঃখ", avro("du:kho"));
        eq("chad^", "চাঁদ", avro("chad^"));
        eq("onek", "অনেক", avro("onek"));
        eq("kI", "কী", avro("kI"));
        eq("kee", "কী", avro("kee"));
        eq("bujhi", "বুঝি", avro("bujhi"));
        eq("boojhi", "বুঝি", avro("boojhi"));
        eq("Taka retroflex", "টাকা", avro("Taka"));
        eq("taka dental", "তাকা", avro("taka"));
        eq("rri", "ঋ", avro("rri"));
        eq("krri", "কৃ", avro("krri"));
        eq("OI", "ঐ", avro("OI"));
        eq("kOI", "কৈ", avro("kOI"));
        eq("OU", "ঔ", avro("OU"));
        eq("kOU", "কৌ", avro("kOU"));
        eq("Ng", "ঙ", avro("Ng"));
        eq("NG", "ঞ", avro("NG"));
        eq("kha", "খা", avro("kha"));
        eq("gha", "ঘা", avro("gha"));
        eq("cha", "ছা", avro("cha"));
        eq("ca", "চা", avro("ca"));
        eq("jha", "ঝা", avro("jha"));
        eq("Tha", "ঠা", avro("Tha"));
        eq("Dha", "ঢা", avro("Dha"));
        eq("Na", "ণা", avro("Na"));
        eq("tha", "থা", avro("tha"));
        eq("dha", "ধা", avro("dha"));
        eq("pha", "ফা", avro("pha"));
        eq("fa", "ফা", avro("fa"));
        eq("bha", "ভা", avro("bha"));
        eq("va", "ভা", avro("va"));
        eq("za", "যা", avro("za"));
        eq("sha", "শা", avro("sha"));
        eq("Sa", "শা", avro("Sa"));
        eq("Sha", "ষা", avro("Sha"));
        eq("sa", "সা", avro("sa"));
        eq("Ra", "ড়া", avro("Ra"));
        eq("Rha", "ঢ়া", avro("Rha"));
        eq("ya", "য়া", avro("ya"));
        eq("t` khanda", "ৎ", avro("t`"));
        eq("bangla avro", "বাংলা", avro("bangla"));
        eq("dari", "।", avro("."));
        eq("taka sign", "৳", avro("$"));
        eq("ek`i forced vowel", "একই", avro("ek`i"));
        eq("bigggan avro", "বিজ্ঞান", avro("biggan"));
        eq("gyan avro", "জ্ঞান", avro("gyan"));
        eq("hasanta zwnj", "ক্‌", avro("k,,"));
        eq("digit bangla", "১২৩", avro("123"));

        // ---- বাংলা direct layout (v1.6, the user's reference) ----
        eq("bangla vowels", "অআইঈউঊএঐওঔ",
            String.join("", BanglaLayout.VOWELS));
        eq("bangla row2", "কখগঘঙচছজঝঞ",
            String.join("", BanglaLayout.ROW2));
        eq("bangla row3", "টঠডঢণতথদধন",
            String.join("", BanglaLayout.ROW3));
        eq("bangla row4", "পফবভমযরলশষ",
            String.join("", BanglaLayout.ROW4));
        eq("bangla row5", "সহড়ঢ়য়ৎ্যক্ষঁ",
            String.join("", BanglaLayout.ROW5).replace("্য", "্য"));
        eq("bangla space label", "বাংলা",
            Prefs.LAYOUT_SPACE_LABELS[Prefs.LAYOUT_BANGLA]);
        eq("bangla layout name", "বাংলা",
            Prefs.LAYOUT_NAMES[Prefs.LAYOUT_BANGLA]);
        // Consonant + vowel = kar; word-start vowel independent.
        eq("ka", "া", BanglaLayout.vowelOutput("আ", 'ক'));
        eq("ki", "ি", BanglaLayout.vowelOutput("ই", 'ক'));
        eq("ko", "ো", BanglaLayout.vowelOutput("ও", 'ক'));
        eq("kou", "ৌ", BanglaLayout.vowelOutput("ঔ", 'ক'));
        eq("k inherent o", "", BanglaLayout.vowelOutput("অ", 'ক'));
        eq("vowel at start", "আ", BanglaLayout.vowelOutput("আ", (char) 0));
        eq("vowel after vowel", "ই", BanglaLayout.vowelOutput("ই", 'অ'));
        eq("vowel after kar", "আ", BanglaLayout.vowelOutput("আ", 'া'));
        eq("hasanta+vowel ki", "\bি",
            BanglaLayout.vowelOutput("ই", '্'));
        eq("hasanta+o k", "\b",
            BanglaLayout.vowelOutput("অ", '্'));
        eq("ri kar", "ৃ", BanglaLayout.vowelOutput("ঋ", 'ক'));
        // য-ফলা / ক্ষ / ঁ keys.
        eq("ya-phala after consonant", "্য",
            BanglaLayout.keyOutput("্য", 'ক'));
        eq("ya-phala at start", "য", BanglaLayout.keyOutput("্য", (char) 0));
        eq("ya-phala label", "◌্য", BanglaLayout.label("্য"));
        eq("chandrabindu label", "◌ঁ", BanglaLayout.label("ঁ"));
        // Long-press conjunct paths: ক্ত প্র ত্র জ্ঞ ঙ্ক.
        isTrue("long-press ka hasanta",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("ক")).contains("ক্"));
        isTrue("long-press pa ra-phala",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("প")).contains("প্র"));
        isTrue("long-press ta ra-phala",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("ত")).contains("ত্র"));
        isTrue("long-press ja gya",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("জ")).contains("জ্ঞ"));
        isTrue("long-press nga hasanta",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("ঙ")).contains("ঙ্"));
        isTrue("long-press o ri",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("অ")).contains("ঋ"));
        isTrue("long-press chandrabindu anusvara",
            java.util.Arrays.asList(
                BanglaLayout.longPressAlternates("ঁ")).contains("ং"));
        // Grapheme backspace.
        isTrue("delete kar alone", BanglaLayout.deleteLength("কি") == 1);
        isTrue("delete conjunct", BanglaLayout.deleteLength("ক্ত") == 3);
        isTrue("delete kha", BanglaLayout.deleteLength("ক্ষ") == 3);
        isTrue("delete rra", BanglaLayout.deleteLength("ড়") == 2);
        isTrue("delete chandrabindu",
            BanglaLayout.deleteLength("বাঁ") == 1);
        isTrue("delete consonant", BanglaLayout.deleteLength("ক") == 1);

        // ---- v1.7 layout rendering plan (the user's screenshots:
        // Bengali Phonetic / Avro অভ্র showed বাংলা keys) ----
        // Only বাংলা is direct; English/Bengali Phonetic/Avro QWERTY.
        isTrue("english qwerty", Prefs.usesQwerty(Prefs.LAYOUT_ENGLISH)
            && !Prefs.isBanglaDirect(Prefs.LAYOUT_ENGLISH));
        isTrue("bengali phonetic qwerty",
            Prefs.usesQwerty(Prefs.LAYOUT_GOOGLE)
            && !Prefs.isBanglaDirect(Prefs.LAYOUT_GOOGLE));
        isTrue("avro qwerty", Prefs.usesQwerty(Prefs.LAYOUT_AVRO)
            && !Prefs.isBanglaDirect(Prefs.LAYOUT_AVRO));
        isTrue("bangla direct only",
            Prefs.isBanglaDirect(Prefs.LAYOUT_BANGLA)
            && !Prefs.usesQwerty(Prefs.LAYOUT_BANGLA));
        // Symbols follow layout; return key matches.
        isTrue("english symbols clean",
            !Prefs.symbolsUseBengali(Prefs.LAYOUT_ENGLISH));
        isTrue("phonetic symbols bengali",
            Prefs.symbolsUseBengali(Prefs.LAYOUT_GOOGLE));
        isTrue("avro symbols bengali",
            Prefs.symbolsUseBengali(Prefs.LAYOUT_AVRO));
        isTrue("bangla symbols bengali",
            Prefs.symbolsUseBengali(Prefs.LAYOUT_BANGLA));
        eq("english return ABC", "ABC",
            Prefs.returnKeyLabel(Prefs.LAYOUT_ENGLISH));
        eq("phonetic return ABC", "ABC",
            Prefs.returnKeyLabel(Prefs.LAYOUT_GOOGLE));
        eq("avro return ABC", "ABC",
            Prefs.returnKeyLabel(Prefs.LAYOUT_AVRO));
        eq("bangla return", "অ-ক",
            Prefs.returnKeyLabel(Prefs.LAYOUT_BANGLA));
        eq("english symbols key", "123",
            Prefs.symbolsKeyLabel(Prefs.LAYOUT_ENGLISH));
        eq("phonetic symbols key", "?১২৩",
            Prefs.symbolsKeyLabel(Prefs.LAYOUT_GOOGLE));
        eq("avro symbols key", "?১২৩",
            Prefs.symbolsKeyLabel(Prefs.LAYOUT_AVRO));
        eq("bangla symbols key", "?১২৩",
            Prefs.symbolsKeyLabel(Prefs.LAYOUT_BANGLA));
        // Switching sequence Languages/globe/reopen: plan is a pure
        // function of the stored layout value, every time.
        int[] switchSeq = {Prefs.LAYOUT_GOOGLE, Prefs.LAYOUT_BANGLA,
            Prefs.LAYOUT_AVRO, Prefs.LAYOUT_ENGLISH,
            Prefs.LAYOUT_GOOGLE, Prefs.LAYOUT_AVRO};
        boolean[] expectQwerty = {true, false, true, true, true, true};
        for (int i = 0; i < switchSeq.length; i++) {
            isTrue("switch seq " + i,
                Prefs.usesQwerty(switchSeq[i]) == expectQwerty[i]);
        }

        // ---- v1.8 symbols: phonetic keeps ১২৩ + । ৳ ং ঃ ঁ,
        // no Bengali letters; বাংলা full; English clean ----
        for (int layout : new int[]{Prefs.LAYOUT_GOOGLE,
                Prefs.LAYOUT_AVRO}) {
            String all = String.join(" ", Prefs.symbolRows(layout));
            for (String keep : new String[]{"১","২","৩","০","।",
                    "৳","ং","ঃ","ঁ"}) {
                isTrue("phonetic symbols keep " + keep + " L" + layout,
                    all.contains(keep));
            }
            for (String drop : new String[]{"ক্ষ","জ্ঞ","ঋ","ট",
                    "◌","॥","ৢ","ৣ","ৎ"}) {
                isTrue("phonetic symbols drop " + drop + " L" + layout,
                    !all.contains(drop));
            }
            isTrue("phonetic symbols kind L" + layout,
                Prefs.symbolsKind(layout) == Prefs.SYMBOLS_PHONETIC);
        }
        {
            String all = String.join(" ",
                Prefs.symbolRows(Prefs.LAYOUT_BANGLA));
            isTrue("bangla symbols full",
                all.contains("ক্ষ") && all.contains("জ্ঞ")
                && all.contains("১২৩".substring(0,1)));
            String en = String.join(" ",
                Prefs.symbolRows(Prefs.LAYOUT_ENGLISH));
            isTrue("english symbols no bengali",
                !en.matches(".*[\\u0980-\\u09FF].*"));
        }

        // ---- defaults: English first, Deep Green theme ----
        isTrue("default layout English", Prefs.defaultLayout() == Prefs.LAYOUT_ENGLISH);
        isTrue("default theme deep green", Prefs.defaultTheme() == Themes.DEEP_GREEN);
        isTrue("system theme dark resolves dark",
            Themes.resolve(Themes.SYSTEM, true).dark);
        isTrue("system theme light resolves light",
            !Themes.resolve(Themes.SYSTEM, false).dark);
        isTrue("google light is light", !Themes.resolve(Themes.GOOGLE_LIGHT, true).dark);
        isTrue("english suggestions", EnglishWords.suggest("tha").contains("thank")
            || EnglishWords.suggest("tha").contains("that"));

        // ---- theme contrast: no cream-on-cream / green-on-green ----
        // Regression for the Deep Green home-screen bug (invisible layout
        // cards, placeholder and theme swatch in v1.0).
        for (int id = 0; id < Themes.NAMES.length; id++) {
            Themes.Theme t = Themes.resolve(id, false);
            String n = Themes.NAMES[id] + " ";
            isTrue(n + "key text", contrast(t.keyText, t.keyBg) > 3.0);
            isTrue(n + "special text", contrast(t.specialText, t.specialBg) > 3.0);
            isTrue(n + "space text", contrast(t.spaceText, t.spaceBg) > 3.0);
            isTrue(n + "accent text", contrast(t.accentText, t.accent) > 3.0);
            isTrue(n + "panel text on bg", contrast(t.panelText, t.bg) > 3.0);
            isTrue(n + "panel text on selected", contrast(t.panelText, t.specialBg) > 3.0);
            isTrue(n + "toolbar text", contrast(t.toolbarText, t.bg) > 3.0);
            isTrue(n + "toolbar on active", contrast(t.toolbarText, t.specialBg) > 3.0);
            isTrue(n + "suggestion text", contrast(t.suggestionText, t.bg) > 3.0);
            isTrue(n + "accent text on key (vowel row)",
                contrast(t.accent, t.keyBg) > 2.0);
            isTrue(n + "swatch check", contrast(Themes.swatchCheck(id), Themes.swatch(id)) > 3.0);
            // Swatch border uses panelText: must differ from page bg.
            isTrue(n + "swatch border visible", contrast(t.panelText, t.bg) > 3.0);
        }

        // ---- v1.9 capital vowels (Bengali Phonetic) ----
        String[][] capVowels = {
            {"a","অ"},{"A","আ"},{"i","ই"},{"I","ঈ"},{"u","উ"},
            {"U","ঊ"},{"e","এ"},{"E","ঐ"},{"o","ও"},{"O","ঔ"},
            {"OU","ঔ"},{"iI","ইঈ"},{"uU","উঊ"},
            {"kA","কা"},{"kI","কী"},{"kU","কূ"},{"kE","কৈ"},{"kO","কৌ"},
            {"tOmay","তোমায়"},{"AMI","আমি"},{"ami","আমি"},
        };
        for (String[] pair : capVowels) {
            isTrue("v19 cap " + pair[0] + " -> " + pair[1],
                Transliteration.transliterate(pair[0],
                    Transliteration.MODE_GOOGLE).equals(pair[1]));
        }
        isTrue("v19 kI strip first কী",
            Transliteration.suggestions("kI",
                Transliteration.MODE_GOOGLE, null).get(0).equals("কী"));
        // ---- v1.9 word patterns ----
        String[][] patterns = {
            {"khaiso","খাইছো"},{"korteso","করতেছো"},
            {"dekhso","দেখছো"},{"bolso","বলছো"},
            {"ashlam","আসলাম"},{"shunlam","শুনলাম"},
            {"boslam","বসলাম"},{"saudi","সৌদি"},
            {"probashi","প্রবাসী"},{"kew","কেউ"},
            {"aso","আসো"},{"boso","বসো"},{"haso","হাসো"},
            {"gelam","গেলাম"},{"pare","পারে"},{"kara","কারা"},
        };
        for (String[] pair : patterns) {
            isTrue("v19 word " + pair[0] + " -> " + pair[1],
                Transliteration.transliterate(pair[0],
                    Transliteration.MODE_GOOGLE).equals(pair[1]));
        }
        // General rules, not only dictionary entries:
        isTrue("v19 rule khaiso", Transliteration.ruleOnly("khaiso",
            Transliteration.MODE_GOOGLE).equals("খাইছো"));
        isTrue("v19 rule korteso", Transliteration.ruleOnly("korteso",
            Transliteration.MODE_GOOGLE).equals("করতেছো"));
        isTrue("v19 rule shunlam", Transliteration.ruleOnly("shunlam",
            Transliteration.MODE_GOOGLE).equals("শুনলাম"));
        isTrue("v19 rule ashlam", Transliteration.ruleOnly("ashlam",
            Transliteration.MODE_GOOGLE).equals("আসলাম"));
        // ---- v1.9.1 IME subtypes (system picker) + top-row digits ----
        isTrue("v191 subtype id mapping",
            Prefs.layoutForSubtype(1, null) == Prefs.LAYOUT_ENGLISH
            && Prefs.layoutForSubtype(2, null) == Prefs.LAYOUT_GOOGLE
            && Prefs.layoutForSubtype(3, null) == Prefs.LAYOUT_AVRO
            && Prefs.layoutForSubtype(4, null) == Prefs.LAYOUT_BANGLA
            && Prefs.layoutForSubtype(99, null) == -1);
        isTrue("v191 subtype extra-value mapping",
            Prefs.layoutForSubtype(0, "layout=english")
                == Prefs.LAYOUT_ENGLISH
            && Prefs.layoutForSubtype(0, "layout=bengali_phonetic")
                == Prefs.LAYOUT_GOOGLE
            && Prefs.layoutForSubtype(0, "layout=avro")
                == Prefs.LAYOUT_AVRO
            && Prefs.layoutForSubtype(0, "layout=bangla")
                == Prefs.LAYOUT_BANGLA
            && Prefs.layoutForSubtype(0, "layout=unknown") == -1
            && Prefs.layoutForSubtype(0, null) == -1);
        isTrue("v191 topRowDigit english",
            "1".equals(Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, 0))
            && "9".equals(Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, 8))
            && "0".equals(Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, 9))
            && Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, -1) == null
            && Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, 10) == null);
        isTrue("v191 topRowDigit bengali layouts",
            "১".equals(Prefs.topRowDigit(Prefs.LAYOUT_GOOGLE, 0))
            && "৯".equals(Prefs.topRowDigit(Prefs.LAYOUT_AVRO, 8))
            && "০".equals(Prefs.topRowDigit(Prefs.LAYOUT_BANGLA, 9)));
        isTrue("v19 toolbox back ABC",
            Prefs.toolboxBackLabel(Prefs.LAYOUT_ENGLISH).equals("← ABC")
            && Prefs.toolboxBackLabel(Prefs.LAYOUT_GOOGLE).equals("← ABC")
            && Prefs.toolboxBackLabel(Prefs.LAYOUT_AVRO).equals("← ABC"));
        isTrue("v19 toolbox back bangla",
            Prefs.toolboxBackLabel(Prefs.LAYOUT_BANGLA).equals("← অ-ক"));

        // ---- v1.9.2 symbols two pages: half first, =\< to
        // page 2, ?123 back; no character lost vs v1.9.1 ----
        for (int layout = 0; layout < 4; layout++) {
            String[] inv = Prefs.symbolRows(layout);
            String[] p1 = Prefs.symbolPageRows(layout, 0);
            String[] p2 = Prefs.symbolPageRows(layout, 1);
            isTrue("v192 symbols pages 3 rows L" + layout,
                p1.length == 3 && p2.length == 3);
            // 10 keys per row, except the English last row
            // which already had 11 signs in v1.9.1 (| £ € ¥
            // © ® ° • … × ÷) — kept whole, none dropped.
            boolean tenEach = true;
            for (String r : p1) tenEach &= r.split(" ").length == 10;
            for (int i = 0; i < p2.length; i++) {
                int expect = (layout == Prefs.LAYOUT_ENGLISH && i == 2)
                    ? 11 : 10;
                tenEach &= p2[i].split(" ").length == expect;
            }
            isTrue("v192 symbols keys per row L" + layout, tenEach);
            isTrue("v192 symbols page1 rows L" + layout,
                p1[0].equals(inv[0]) && p1[1].equals(inv[1])
                && p1[2].equals(inv[2]));
            isTrue("v192 symbols page2 digit row repeated L" + layout,
                p2[0].equals(inv[0]) && p2[1].equals(inv[3])
                && p2[2].equals(inv[4]));
            // Inventory: page1 + page2 minus the repeated digit
            // row must equal the v1.9.1 inventory, as multisets.
            java.util.Map<String, Integer> want =
                new java.util.HashMap<String, Integer>();
            for (String r : inv) for (String t : r.split(" "))
                want.put(t, want.containsKey(t) ? want.get(t) + 1 : 1);
            java.util.Map<String, Integer> got =
                new java.util.HashMap<String, Integer>();
            for (String[] page : new String[][]{p1, p2})
                for (String r : page) for (String t : r.split(" "))
                    got.put(t, got.containsKey(t) ? got.get(t) + 1 : 1);
            for (String t : inv[0].split(" "))
                got.put(t, got.get(t) - 1);
            got.values().removeIf(v -> v == 0);
            isTrue("v192 symbols inventory intact L" + layout,
                want.equals(got));
            eq("v192 symbols toggle to page2 L" + layout,
                "=\\<", Prefs.symbolsToggleLabel(layout, 0));
            eq("v192 symbols toggle back L" + layout,
                Prefs.symbolsKeyLabel(layout),
                Prefs.symbolsToggleLabel(layout, 1));
        }
        isTrue("v192 symbols row height qwerty",
            Prefs.symbolRowHeightDp(Prefs.LAYOUT_ENGLISH) == 50
            && Prefs.symbolRowHeightDp(Prefs.LAYOUT_GOOGLE) == 50
            && Prefs.symbolRowHeightDp(Prefs.LAYOUT_AVRO) == 50);
        isTrue("v192 symbols height matches bangla board",
            Prefs.symbolRowHeightDp(Prefs.LAYOUT_BANGLA) * 3 + 50 >= 268
            && Prefs.symbolRowHeightDp(Prefs.LAYOUT_BANGLA) * 3 + 50 <= 272);
        // Phonetic restrictions hold on BOTH pages combined.
        for (int layout : new int[]{Prefs.LAYOUT_GOOGLE,
                Prefs.LAYOUT_AVRO}) {
            String both = String.join(" ",
                Prefs.symbolPageRows(layout, 0)) + " "
                + String.join(" ", Prefs.symbolPageRows(layout, 1));
            isTrue("v192 phonetic pages keep signs L" + layout,
                both.contains("১") && both.contains("।")
                && both.contains("৳") && both.contains("ং")
                && both.contains("ঃ") && both.contains("ঁ"));
            isTrue("v192 phonetic pages no bengali letters L" + layout,
                !both.contains("ক্ষ") && !both.contains("জ্ঞ")
                && !both.contains("◌"));
        }
        // ---- v1.9.2 layout list tick (long-press spacebar) ----
        for (int cur = 0; cur < 4; cur++) {
            for (int row = 0; row < 4; row++) {
                eq("v192 layout tick " + row + "/" + cur,
                    row == cur ? "\u2713" : "",
                    Prefs.layoutListTick(row, cur));
            }
        }
        isTrue("v192 layout names clean order",
            Prefs.LAYOUT_NAMES[0].equals("English")
            && Prefs.LAYOUT_NAMES[1].equals("Bengali Phonetic")
            && Prefs.LAYOUT_NAMES[2].equals("Avro অভ্র")
            && Prefs.LAYOUT_NAMES[3].equals("বাংলা"));
        // ---- v1.9.2 toolbox tint matches + contrasts, all
        // themes incl. System light AND dark ----
        for (int id = 0; id < Themes.NAMES.length; id++) {
            for (boolean dark : new boolean[]{false, true}) {
                Themes.Theme t = Themes.resolve(id, dark);
                String n = "v192 toolbox " + Themes.NAMES[id]
                    + (dark ? " dark " : " light ");
                isTrue(n + "tint is theme toolbar colour",
                    Themes.toolboxTint(t) == t.toolbarText);
                isTrue(n + "contrast on bg",
                    contrast(Themes.toolboxTint(t), t.bg) > 3.0);
                isTrue(n + "contrast on active highlight",
                    contrast(Themes.toolboxTint(t), t.specialBg) > 3.0);
                isTrue(n + "layout tick contrast",
                    contrast(t.suggestionText, t.specialBg) > 2.0);
                isTrue(n + "layout name contrast",
                    contrast(t.panelText, t.bg) > 3.0
                    && contrast(t.panelText, t.specialBg) > 2.0);
            }
        }


        // ---- v1.1.0 enter action / minimize ----
        isTrue("v110 search action",
            EnterLogic.decide(EnterLogic.SEARCH, 0, false, null)
                == EnterLogic.SEARCH);
        isTrue("v110 send in multiline chat",
            EnterLogic.decide(EnterLogic.SEND, 0, true, null)
                == EnterLogic.SEND);
        isTrue("v110 plain multiline newline",
            EnterLogic.decide(EnterLogic.UNSPECIFIED, 0, true, null)
                == EnterLogic.NEWLINE);
        isTrue("v110 no-enter flag newline",
            EnterLogic.decide(EnterLogic.SEND,
                EnterLogic.FLAG_NO_ENTER_ACTION, true, null)
                == EnterLogic.NEWLINE);
        isTrue("v110 label search",
            EnterLogic.decide(0, 0, false, "Search")
                == EnterLogic.SEARCH);
        isTrue("v110 hide after send/search/go/done",
            EnterLogic.hideAfter(EnterLogic.SEND)
            && EnterLogic.hideAfter(EnterLogic.SEARCH)
            && EnterLogic.hideAfter(EnterLogic.GO)
            && EnterLogic.hideAfter(EnterLogic.DONE));
        isTrue("v110 stay after next/previous",
            !EnterLogic.hideAfter(EnterLogic.NEXT)
            && !EnterLogic.hideAfter(EnterLogic.PREVIOUS));
        // ---- v1.1.0 symbol alternates ----
        isTrue("v110 fraction on 1",
            java.util.Arrays.asList(SymbolAlternates.forSymbol("1"))
                .contains("\u00BD"));
        isTrue("v110 bengali digit alternates",
            java.util.Arrays.asList(
                SymbolAlternates.forSymbol("\u09E7")).contains("1"));
        isTrue("v110 dash variants",
            java.util.Arrays.asList(SymbolAlternates.forSymbol("-"))
                .contains("\u2014"));
        isTrue("v110 math alternates",
            java.util.Arrays.asList(SymbolAlternates.forSymbol("="))
                .contains("\u2260")
            && java.util.Arrays.asList(
                SymbolAlternates.forSymbol("^")).contains("\u03C0"));
        isTrue("v110 arrows",
            java.util.Arrays.asList(SymbolAlternates.forSymbol("|"))
                .contains("\u2192"));
        // No Bengali letters in any alternate (phonetic rule):
        // Bengali block allowed only digits and \u0982\u0983\u0981\u09F3.
        boolean altClean = true;
        for (String sym : new String[]{"1","-","=","^","|","$",
                "\u09E7","\u09F3"}) {
            for (String alt : SymbolAlternates.forSymbol(sym)) {
                for (char c : alt.toCharArray()) {
                    if (c >= '\u0980' && c <= '\u09FF'
                            && "\u09E6\u09E7\u09E8\u09E9\u09EA\u09EB\u09EC\u09ED\u09EE\u09EF\u0982\u0983\u0981\u09F3"
                                .indexOf(c) < 0) altClean = false;
                }
            }
        }
        isTrue("v110 alternates no bengali letters", altClean);
        // ---- v1.1.0 clipboard pins ----
        java.util.List<String> pins = ClipboardPins.pin(
            new java.util.ArrayList<String>(), "hello \u09AC\u09BE\u0982\u09B2\u09BE");
        pins = ClipboardPins.pin(pins, "line1\nline2");
        isTrue("v110 pins roundtrip",
            pins.equals(ClipboardPins.parse(
                ClipboardPins.serialize(pins))));
        pins = ClipboardPins.pin(pins, "hello \u09AC\u09BE\u0982\u09B2\u09BE");
        isTrue("v110 repin moves front, no dup",
            pins.size() == 2 && pins.get(0).startsWith("hello"));
        pins = ClipboardPins.unpin(pins, pins.get(0));
        isTrue("v110 unpin/delete", pins.size() == 1);
        // ---- v1.1.0 emoji + flags ----
        isTrue("v110 emoji categories aligned",
            EmojiData.CATEGORY_NAMES.length
                == EmojiData.CATEGORY_ICONS.length
            && EmojiData.CATEGORY_NAMES.length
                == EmojiData.CATEGORIES.length);
        String flags = EmojiData.CATEGORIES[
            EmojiData.CATEGORIES.length - 1];
        isTrue("v110 flags BD SA present",
            flags.contains("\uD83C\uDDE7\uD83C\uDDE9")
            && flags.contains("\uD83C\uDDF8\uD83C\uDDE6"));
        isTrue("v110 emoji total comprehensive",
            EmojiData.totalCount() > 1100);
        isTrue("v110 flags count",
            EmojiData.count(EmojiData.CATEGORIES.length - 1) > 240);
        // ---- v1.1.0 themes ----
        isTrue("v110 theme count", Themes.NAMES.length >= 17);
        isTrue("v110 deep green still first/default",
            Themes.NAMES[0].equals("Deep Green Premium")
            && Prefs.defaultTheme() == Themes.DEEP_GREEN);
        isTrue("v110 dynamic follows system",
            Themes.resolve(Themes.DYNAMIC, true).dark
            && !Themes.resolve(Themes.DYNAMIC, false).dark);

        System.out.println("Tests: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
