package com.keyboard.lipi;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Offline bilingual (English + Bangla) emoji keyword search.
 * Pure Java, zero permissions, unit-tested.
 */
public final class EmojiSearch {

    private static final String[][] INDEX = {
        {"happy smile joy glad laugh grin হাসি খুশি আনন্দ", "😀 😁 😊 🙂 😇 🤩 🥰 😆 😅 🙃"},
        {"laugh lol haha rofl funny মজা হাসি", "😂 🤣 😆 😅 😹"},
        {"love heart kiss romantic crush ভালোবাসা প্রেম হৃদয় চুমু", "❤️ 😍 😘 🥰 💕 💗 💖 💘 💝 💞 💓 💟"},
        {"sad cry tear upset miss দুঃখ কান্না মন খারাপ", "😢 😭 🥺 😿 😔 💔"},
        {"angry mad rage annoyed রাগ রাগান্বিত", "😡 😤 😈 👿"},
        {"cool sunglass swag awesome", "😎 🤩 🔥 💯"},
        {"think hmm question idea চিন্তা ভাবনা", "🤔 🧐 💡 ❓"},
        {"sleep tired yawn night ঘুম রাত", "😴 🥱 😪 🌙 ⭐ 🛌"},
        {"pray thanks please blessing dua namaste ধন্যবাদ দোয়া", "🙏 🤲 😌"},
        {"wink smirk tongue crazy", "😉 😏 😋 😜 🤪 🤭"},
        {"shock surprise omg scared fear ভয় অবাক", "😱 🤯 😳 😬 😵‍💫"},
        {"sick ill mask fever অসুস্থ জ্বর", "😷 🤒 🤕 🥴 🥵 🥶"},
        {"party celebrate birthday congrats উৎসব জন্মদিন শুভেচ্ছা", "🥳 🎉 🎊 🎂 🎁 🎈 🎆 🎇"},
        {"clap bravo applause হাততালি", "👏 🙌"},
        {"ok good yes thumb like approve ঠিক ভালো", "👍 👌 ✅ ☑️ ✔️ ✌️ 🤝"},
        {"bad no dislike down না খারাপ", "👎 ❌ 🚫 ⛔"},
        {"wave hi hello bye সালাম বিদায় হ্যালো", "👋 🙋"},
        {"fire hot lit flame আগুন", "🔥 💥"},
        {"star shine sparkle gold তারা", "⭐ 🌟 ✨ 💫"},
        {"flag bangladesh bd দেশ বাংলাদেশ", "🇧🇩"},
        {"flag saudi arabia ksa sa সৌদি", "🇸🇦"},
        {"flag india in ভারত", "🇮🇳"},
        {"flag pakistan pk পাকিস্তান", "🇵🇰"},
        {"flag usa us america আমেরিকা", "🇺🇸"},
        {"flag uk gb britain যুক্তরাজ্য", "🇬🇧"},
        {"flag canada ca কানাডা", "🇨🇦"},
        {"flag uae dubai ae দুবাই", "🇦🇪"},
        {"flag qatar qa কাতার", "🇶🇦"},
        {"flag malaysia my মালয়েশিয়া", "🇲🇾"},
        {"flag singapore sg সিঙ্গাপুর", "🇸🇬"},
        {"flag flags country পতাকা", "🇧🇩 🇸🇦 🇮🇳 🇵🇰 🇺🇸 🇬🇧 🇨🇦 🇦🇪 🇶🇦 🇲🇾 🇸🇬 🇯🇵 🇩🇪 🇫🇷 🇹🇷"},
        {"tea coffee chai drink চা কফি", "☕ 🍵 🧋 🥤 🧃 🥛"},
        {"food eat rice biryani meal খাবার ভাত", "🍚 🍛 🍜 🍲 🍝 🍕 🍔 🍟 🥪 🌮 🥗"},
        {"fruit apple mango banana orange ফল আম কলা", "🍎 🍏 🥭 🍌 🍊 🍋 🍉 🍇 🍓 🍒 🍑 🍍 🥝"},
        {"sweet cake icecream chocolate মিষ্টি কেক", "🍰 🎂 🧁 🍦 🍨 🍩 🍪 🍫 🍭 🍬 🍯"},
        {"cat dog animal pet বিড়াল কুকুর প্রাণী", "🐶 🐱 🐰 🐻 🐼 🐨 🐯 🦁 🦊 🐵 🐦 🦋"},
        {"car bus train bike travel গাড়ি বাস ট্রেন ভ্রমণ", "🚗 🚕 🚙 🚌 🚆 🏍️ 🚲 ✈️ 🚀 🚢 ⛵"},
        {"phone mobile laptop computer tech ফোন ল্যাপটপ", "📱 📲 💻 ⌨️ 🖥️ 📷 📺 🎧 🔋"},
        {"money cash dollar taka coin টাকা পয়সা", "💰 💸 💵 💶 💷 🪙 💳 💎"},
        {"sport football cricket soccer game খেলা ফুটবল ক্রিকেট", "⚽ 🏏 🏀 🎾 🏸 🏐 🏆 🥇 🎮 🎯"},
        {"music song guitar mic গান সংগীত", "🎵 🎶 🎸 🎹 🥁 🎤 🎧"},
        {"time clock watch সময় ঘড়ি", "⏰ ⌚ ⏱️ ⌛ ⏳"},
        {"sun moon rain weather cloud সূর্য চাঁদ বৃষ্টি মেঘ", "☀️ 🌙 🌧️ ⛈️ ☁️ 🌈 ⚡ ❄️"},
        {"islamic mosque ramadan eid ঈদ মসজিদ", "🌙 ⭐ ☪️ 🤲 🙏"},
        {"broken heart", "💔"},
        {"eyes look see চোখ", "👀 👁️"},
        {"muscle strong gym power শক্তি", "💪 🏋️"},
        {"flower rose gift ফুল গোলাপ", "🎁 🎀 💐"},
        {"warning alert danger সতর্ক", "⚠️ 🚨 ⛔ 🚫 ❗ ‼️"},
        {"check done tick সঠিক", "✅ ☑️ ✔️"},
        {"arrow left right up down তীর", "⬅️ ➡️ ⬆️ ⬇️ ↩️ 🔄"},
        {"home house office কাজ বাসা", "🏠 🪑 🛋️ 🛏️ 💼"},
    };

    public static final String[] QUICK_TAGS = {
        "love", "laugh", "sad", "flag", "tea", "food", "party", "pray", "fire", "ok"
    };

    private EmojiSearch() {}

    /**
     * Free-text search from the emoji panel search field
     * (v1.2.0). Each typed word is matched as-is (English or
     * Bangla keywords); a roman word is also transliterated, so
     * typing bhalobasa on a phonetic layout finds the same
     * hearts as ভালোবাসা or love. Several words narrow the
     * result (flag bd, broken heart). Fully offline.
     */
    public static List<String> searchFreeText(String query, int limit) {
        List<String> empty = new ArrayList<String>();
        if (query == null || limit <= 0) return empty;
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return empty;
        String[] tokens = q.split("\\s+");
        LinkedHashSet<String> result = null;
        for (String token : tokens) {
            LinkedHashSet<String> hits = new LinkedHashSet<String>();
            hits.addAll(search(token, 80));
            if (isRoman(token)) {
                hits.addAll(search(Transliteration.transliterate(
                    token, Transliteration.MODE_GOOGLE), 80));
                hits.addAll(search(Transliteration.transliterate(
                    token, Transliteration.MODE_AVRO), 80));
            }
            if (result == null) {
                result = hits;
            } else {
                result.retainAll(hits);
            }
            if (result.isEmpty()) return empty;
        }
        List<String> out = new ArrayList<String>();
        for (String e : result) {
            if (out.size() >= limit) break;
            out.add(e);
        }
        return out;
    }

    /** Drop Bangla vowel signs/nasal marks for fuzzy matching. */
    private static String stripBanglaSigns(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("ািীুূৃেৈোৌঁংঃ".indexOf(c) < 0) out.append(c);
        }
        return out.toString();
    }

    private static boolean isRoman(String token) {
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'))) {
                return false;
            }
        }
        return token.length() > 0;
    }

    /** One backspace in the search field: removes one whole
     *  unit (Bengali conjunct/kar chain, surrogate pair, or a
     *  single character), never half a character. */
    public static String backspaceQuery(String query) {
        if (query == null || query.isEmpty()) return "";
        int delete = BanglaLayout.deleteLength(query);
        if (delete < 1) delete = 1;
        if (delete > query.length()) delete = query.length();
        // Never split a surrogate pair (emoji/rare letters).
        int cut = query.length() - delete;
        if (cut > 0 && Character.isLowSurrogate(query.charAt(cut))
                && Character.isHighSurrogate(query.charAt(cut - 1))) {
            cut--;
        }
        return query.substring(0, cut);
    }

    /** Search emojis by English or Bangla keyword prefix. */
    public static List<String> search(String query, int limit) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (query == null || limit <= 0) return new ArrayList<String>();
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return new ArrayList<String>();

        // Exact token match first, then substring/prefix match,
        // then a vowel-sign-insensitive Bangla match so a roman
        // spelling transliterated without its ো (bhalobasa ->
        // ভালবাসা) still finds ভালোবাসা while typing.
        String qNorm = stripBanglaSigns(q);
        for (int pass = 0; pass < 3; pass++) {
            for (String[] row : INDEX) {
                boolean matched = false;
                String[] words = row[0].split(" ");
                for (String w : words) {
                    boolean hit;
                    if (pass == 0) {
                        hit = w.equals(q);
                    } else if (pass == 1) {
                        hit = w.startsWith(q)
                            || (q.length() >= 2 && w.contains(q));
                    } else {
                        String wNorm = stripBanglaSigns(w);
                        hit = qNorm.length() >= 2
                            && (wNorm.startsWith(qNorm)
                                || wNorm.contains(qNorm));
                    }
                    if (hit) {
                        matched = true;
                        break;
                    }
                }
                if (matched) {
                    for (String e : row[1].split(" ")) {
                        if (!e.isEmpty()) out.add(e);
                        if (out.size() >= limit) return new ArrayList<String>(out);
                    }
                }
            }
        }
        return new ArrayList<String>(out);
    }
}
