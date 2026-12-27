package com.keyboard.lipi;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java suggestion-strip logic (v1.4), shared by the IME service
 * and unit tests that simulate the editor flow.
 *
 * Why this exists: in v1.3 the strip merge lived inside the IME
 * service and was only tested through SmartSuggest unit calls. On
 * the user's phone the strip showed just "ভালবা + bhaloba" — Avro
 * mode never asked for phonetic completions, the correction engine
 * could not insert a missing vowel sign (ভালবাসা -> ভালোবাসা,
 * তমাকে -> তোমাকে), and the roman keep-option replaced the third
 * Bengali candidate. Next-word also had no answer when the previous
 * word was misspelled (no bigram/seed entry), so the strip went
 * blank. All of that is fixed and regression-tested here.
 */
public final class SuggestionStrip {

    private SuggestionStrip() {}

    // Common continuations when the previous word is unknown even
    // after correction lookup, so the strip never goes blank after
    // a Bengali word + space.
    private static final String[] FALLBACK_NEXT = {"আমি", "তুমি", "আপনি"};

    /**
     * Candidates while composing a phonetic word: up to 3 Bengali
     * candidates (correction/completion first when the typed form is
     * not a dictionary word), then the roman keep-option.
     */
    public static List<String> phoneticCandidates(String roman, int mode,
            String learned, SmartSuggest smart, boolean smartOn) {
        return phoneticCandidates(roman, mode, learned, smart, smartOn,
            false);
    }

    /**
     * As above; when auto-correct is active for this word the strip
     * is [auto-corrected word, literal typed form, other, roman]:
     * the correct word leads (v1.9.1, User report: sonar strip was
     * সনার · সোনার; now সোনার · সনার) and one tap on the literal
     * still restores exactly what was typed and learns it.
     */
    public static List<String> phoneticCandidates(String roman, int mode,
            String learned, SmartSuggest smart, boolean smartOn,
            boolean autoCorrectOn) {
        // v1.9.1: a learned non-word (সনার, committed in an
        // earlier state) no longer overrides a confident
        // correction forever; see learnedOverride.
        String override = mode == Transliteration.MODE_GOOGLE
            ? learnedOverride(roman, learned, smart, smartOn,
                autoCorrectOn)
            : null;
        List<String> base = Transliteration.suggestions(roman, mode,
            override != null ? null : learned);
        LinkedHashSet<String> baseBn = new LinkedHashSet<String>();
        for (String c : base) {
            if (!c.equals(roman)) baseBn.add(c);
        }
        if (baseBn.isEmpty()) return base;
        String best = baseBn.iterator().next();

        LinkedHashSet<String> smartPool = new LinkedHashSet<String>();
        if (smartOn && smart != null) { // seed words answer pre-load
            // v1.8: corpus-decoded word leads the pool when the
            // literal is not a dictionary word (also when
            // auto-correct is off, so the fix is one tap away).
            if (mode == Transliteration.MODE_GOOGLE) {
                // corpusFix itself gates capital-vowel forms
                // (only seed/common mapped words, v1.9.1).
                String mapped = corpusFix(roman, best, smart);
                if (mapped != null) smartPool.add(mapped);
            }
            // v1.9.1: eligible one-edit corrections first, by
            // frequency (কনা -> কণা before কিনা, চর -> চোর
            // before চার), then general corrections/completions
            // (ভালবা -> ভালোবাসা, তমাকে -> তোমাকে).
            if (mode == Transliteration.MODE_GOOGLE) {
                smartPool.addAll(smart.nearCorrections(roman, best));
            }
            for (String c : smart.corrections(best, 4)) {
                // No junk long completions (কেউ -> কেঁউকেঁউ).
                if (c.length() <= best.length() + 3) smartPool.add(c);
            }
            // Phonetic autocomplete in BOTH Google and Avro modes
            // (v1.3 only did Google, so Avro showed nothing).
            // Candidates are shown in their dictionary Bengali form:
            // transliterate the completion as chat spelling, then
            // prefer a dictionary-checked correction of it.
            if (roman.length() >= 2) {
                int completionFixes = 0;
                for (String completion : smart.phoneticCompletions(roman, 4)) {
                    // Corpus-decoded form first (v1.8): the corpus
                    // romanisation is formal (kare = করে), so plain
                    // transliteration of a completion often produced
                    // nonsense strip entries (নিয়েচে). Only real
                    // dictionary words are offered now.
                    String mapped = smart.corpusWord(completion);
                    if (mapped != null) {
                        smartPool.add(mapped);
                        continue;
                    }
                    String bn = Transliteration.transliterate(
                        completion, Transliteration.MODE_GOOGLE);
                    if (smart.isWord(bn)) {
                        smartPool.add(bn);
                    } else if (completionFixes++ < 2) {
                        for (String fixed : smart.corrections(bn, 2)) {
                            if (smart.isWord(fixed)) {
                                smartPool.add(fixed);
                                break;
                            }
                        }
                    }
                }
            }
            // Dictionary prefix completions of the typed form.
            if (best.length() >= 2) {
                smartPool.addAll(smart.prefixWords(best, 3));
            }
        }
        smartPool.remove(best);

        // v1.9: explicit capital-vowel form leads (kO -> কৌ,
        // not the কো correction).
        boolean capFinal = mode == Transliteration.MODE_GOOGLE
            && Transliteration.hasCapitalVowel(roman);
        boolean bestIsWord = capFinal
            || override == null && learned != null
                && !learned.isEmpty()
            || smart != null && smart.isWord(best)
            || !smartOn || smart == null;
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (bestIsWord) {
            out.add(best);
            out.addAll(smartPool);
            out.addAll(baseBn);
        } else {
            // Typed form is not a real word: best correction first,
            // typed form second so it is never pushed out of the
            // strip by completions (v1.5: বাশি/ফাক), then the rest.
            int added = 0;
            for (String c : smartPool) {
                if (added++ >= 1) break;
                out.add(c);
            }
            out.add(best);
            out.addAll(smartPool);
            out.addAll(baseBn);
        }
        List<String> result = new ArrayList<String>();
        for (String c : out) {
            if (result.size() >= 3) break;
            result.add(c);
        }
        result.add(roman); // keep-roman always accessible, never replaces
        if (autoCorrectOn && mode == Transliteration.MODE_GOOGLE
                && (learned == null || override != null)) {
            String ac = override != null ? override
                : autoCorrect(roman, smart, smartOn);
            if (ac != null && (!ac.equals(best) || override != null)) {
                LinkedHashSet<String> ordered =
                    new LinkedHashSet<String>();
                ordered.add(ac);     // correct word first (v1.9.1)
                // Literal typed/learned form second, tap to restore.
                ordered.add(override != null ? learned : best);
                for (String c : result) {
                    if (!c.equals(roman)) ordered.add(c);
                }
                List<String> out2 = new ArrayList<String>();
                for (String c : ordered) {
                    if (out2.size() >= 3) break;
                    out2.add(c);
                }
                out2.add(roman);
                return out2;
            }
        }
        return result;
    }

    /**
     * Shortcut strip merge (v1.2.0): the expansion leads, but the
     * literal/roman keep-option always keeps a visible slot in
     * the 4-chip strip. Before, prepending the expansion to a
     * full 4-candidate list pushed the roman keep-option (last
     * chip) out of the strip. Order: expansion, up to two other
     * candidates, literal last — the same place the keep-option
     * sits without a shortcut. If the literal is already among
     * the first candidates it is not duplicated.
     */
    public static List<String> prependShortcutKeepingLiteral(
            String expansion, List<String> base, String literal) {
        List<String> out = new ArrayList<String>();
        if (expansion == null || expansion.isEmpty()) {
            if (base != null) {
                for (String s : base) {
                    if (out.size() >= 4) break;
                    if (s != null && !out.contains(s)) out.add(s);
                }
            }
            return out;
        }
        out.add(expansion);
        boolean literalIn = literal != null
            && literal.equals(expansion);
        if (base != null) {
            for (String s : base) {
                if (s == null || out.contains(s)) continue;
                boolean isLiteral = s.equals(literal);
                // Reserve the last slot for the literal.
                if (!isLiteral && !literalIn && literal != null
                        && !literal.isEmpty() && out.size() >= 3) {
                    continue;
                }
                if (out.size() >= 4) break;
                out.add(s);
                if (isLiteral) literalIn = true;
            }
        }
        if (!literalIn && literal != null && !literal.isEmpty()
                && out.size() < 4) {
            out.add(literal);
        }
        return out;
    }

    /**
     * Bengali Phonetic auto-correct (v1.6): the confident
     * near-correct word to show in the field, or null to keep the
     * literal transliteration. User report: tor/tOr typed তর with তোর
     * only in the strip; now তোর is typed automatically and তর
     * stays in the strip to tap back.
     *
     * Confidence gate, so names/unknown words are untouched:
     *  - roman at least 3 letters, smart suggestions on;
     *  - the correction is an exact dictionary/seed word reached by
     *    one dropped-sign insertion (ো or ঁ) or a confusion swap,
     *    never a longer completion;
     *  - if the literal is not a word, the first such exact
     *    correction wins (sundori -> সুন্দরী, bashi -> বাঁশি);
     *  - if the literal IS a dictionary word, only an everyday seed
     *    correction reached by inserting ো (roman contains o) or ঁ
     *    wins, and only when the literal itself is not a seed word
     *    (tor: তর rare/formal -> তোর everyday; kacha কাচা stays);
     *  - v1.9.1 frequency path: a non-seed correction also wins
     *    when it is genuinely common and at least 8x as frequent
     *    as the rare literal (kompani কম্পানি -> কোম্পানি,
     *    bhumika ভুমিকা -> ভূমিকা, nari নারি -> নারী, beche
     *    বেচে -> বেঁচে), unless the literal is a known chat
     *    spelling (rod=রোদ never becomes রোড). Names fail the
     *    gate because their corrections are rare too (mohammad
     *    মোহাম্মাদ, ali আলী, rani রানী stay strip-only).
     * Learned choices are handled by the caller before this: a
     * learned dictionary word (tapped back) disables auto-correct;
     * a learned non-word does not (learnedOverride, v1.9.1).
     */
    public static String autoCorrect(String roman, SmartSuggest smart,
            boolean smartOn) {
        if (!smartOn || smart == null || roman == null
                || roman.length() < 3) return null;
        // Explicit final capital vowel is the user's spelling:
        // never auto-correct away (kI=কী, shI=শী, kO=কৌ).
        if (Transliteration.endsWithCapitalVowel(roman)) return null;
        // Non-final capital vowel (sOnar, tOmay, kOmpani): the
        // chat dictionary usually shields it to the right word;
        // when the literal is a non-word, only a seed/common
        // correction may replace the explicit capital (kOmpani
        // কৌম্পানি -> কোম্পানি), never a rare corpus form
        // (kIta কীতা must not become কিট).
        boolean capital = Transliteration.hasCapitalVowel(roman)
            && !roman.equals("tOr");
        String literal = Transliteration.transliterate(
            roman, Transliteration.MODE_GOOGLE);
        if (literal.isEmpty()) return null;
        boolean literalIsWord = smart.isWord(literal);
        if (literalIsWord && smart.isSeed(literal)) return null;
        if (capital && literalIsWord) return null;
        // v1.8 corpus spell map (see corpusFix; capital-gated).
        String mapped = corpusFix(roman, literal, smart);
        if (mapped != null) return mapped;
        for (String cand : smart.seedCorrections(literal)) {
            if (cand.equals(literal) || !smart.isWord(cand)) continue;
            if (!isSingleSignInsertion(literal, cand)
                    && !isSingleSwap(literal, cand)) continue;
            if (!literalIsWord && smart.isSeed(cand)) return cand;
            if (!literalIsWord) continue;
            // Literal is a real but rare word: only a seed everyday
            // word via a dropped ো/ঁ that the roman spelling supports.
            if (!smart.isSeed(cand)) continue;
            String inserted = insertedSign(literal, cand);
            if ("ো".equals(inserted)
                    && roman.toLowerCase().indexOf('o') >= 0) return cand;
            if ("ঁ".equals(inserted)) return cand;
        }
        // v1.9.1 frequency-weighted path (bounded + cached in
        // SmartSuggest; no full correction scan pre-commit).
        String chat = Transliteration.chatWord(roman);
        if (chat != null && chat.equals(literal)) return null;
        return smart.frequencyCorrection(roman, literal);
    }

    /**
     * Corpus spell fix (v1.8): a roman form from our Bengali corpus
     * database decodes to a real word (kare -> করে, janya -> জন্য,
     * habe -> হবে). Applied when the literal typed form is not a
     * dictionary word, or when the corpus word is an everyday seed
     * and the literal is only a rare dictionary word (কারে/সাবা/
     * কাজা/ভালা). Chat-dictionary forms are excluded from the map
     * at build time, so working chat spellings (pare = পারে,
     * kara = কারা) are never overridden. Literal stays in the
     * strip to tap back, which also teaches Lipi to stop.
     */
    static String corpusFix(String roman, String literal,
            SmartSuggest smart) {
        if (smart == null || roman == null || literal == null) {
            return null;
        }
        String mapped = smart.corpusWord(roman);
        if (mapped == null || mapped.equals(literal)) return null;
        // v1.9.1: an explicit capital vowel is only overridden
        // by a seed/common corpus word (sOnara -> সোনার), never
        // by a rare one (kIta কীতা -> কিট, shI শী -> সি).
        if (Transliteration.hasCapitalVowel(roman)
                && !smart.isSeed(mapped)
                && smart.wordScore(mapped)
                    < SmartSuggest.FREQ_MIN_SCORE) {
            return null;
        }
        if (!smart.isWord(literal)) return mapped;
        if (smart.isSeed(mapped) && !smart.isSeed(literal)) {
            return mapped;
        }
        return null;
    }

    /** cand = literal with one vowel sign / ঁ inserted. */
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

    private static boolean isSingleSignInsertion(String literal,
            String cand) {
        String sign = insertedSign(literal, cand);
        return sign != null && "ািীুূৃেৈোৌঁংঃ".indexOf(sign) >= 0;
    }

    /** cand differs from literal by one character (শ/স, ি/ী...). */
    private static boolean isSingleSwap(String literal, String cand) {
        if (cand.length() != literal.length()) return false;
        int diff = 0;
        for (int i = 0; i < literal.length(); i++) {
            if (literal.charAt(i) != cand.charAt(i)) diff++;
        }
        return diff == 1;
    }

    /**
     * v1.9.1: the confident correction that overrides a learned
     * choice, or null to keep the learned choice. Root cause of
     * the user's sonar screenshot (field সনার, strip সনার ·
     * সোনার · সিনার · sonar, reproduced exactly in tests): a
     * সনার committed in an earlier state had been learned, and
     * the learned choice unconditionally beat the chat
     * dictionary (sonar=সোনার), the seed word and auto-correct
     * forever. A learned dictionary word still wins (tapping
     * তর back teaches Lipi to keep tor=তর); a learned non-word
     * only wins when no confident correction exists, so learned
     * name spellings (মহাম্মাদ) are still respected.
     */
    static String learnedOverride(String roman, String learned,
            SmartSuggest smart, boolean smartOn,
            boolean autoCorrectOn) {
        if (!autoCorrectOn || !smartOn || smart == null
                || roman == null || learned == null
                || learned.isEmpty() || smart.isWord(learned)) {
            return null;
        }
        String chat = Transliteration.chatWord(roman);
        if (chat != null && !chat.equals(learned)
                && smart.isWord(chat)) {
            return chat;
        }
        return autoCorrect(roman, smart, smartOn);
    }

    /**
     * What the field shows while composing a Bengali Phonetic word:
     * learned dictionary word first (tapping the literal back
     * teaches Lipi not to auto-correct that roman again), then
     * the confident auto-correction, then the literal
     * transliteration. A learned non-word is overridden by a
     * confident correction (v1.9.1, sonar=সোনার not সনার).
     */
    public static String displayWord(String roman, String learned,
            SmartSuggest smart, boolean smartOn,
            boolean autoCorrectOn) {
        if (learned != null && !learned.isEmpty()) {
            String override = learnedOverride(roman, learned, smart,
                smartOn, autoCorrectOn);
            return override != null ? override : learned;
        }
        if (autoCorrectOn) {
            String ac = autoCorrect(roman, smart, smartOn);
            if (ac != null) return ac;
        }
        return Transliteration.transliterate(
            roman, Transliteration.MODE_GOOGLE);
    }

    /** Candidates while composing a বাংলা (direct Bengali) word. */
    public static List<String> banglaCandidates(String bnPrefix,
            SmartSuggest smart, boolean smartOn) {
        List<String> out = new ArrayList<String>();
        if (!smartOn || smart == null
                || bnPrefix == null || bnPrefix.length() < 2) return out;
        // Typed form stays first when it is a real word, so a
        // chandrabindu correction (কাচা -> কাঁচা) never overcorrects.
        if (smart.isWord(bnPrefix)) out.add(bnPrefix);
        for (String c : smart.corrections(bnPrefix, 3)) {
            if (out.size() >= 3) break;
            if (!out.contains(c)) out.add(c);
        }
        for (String c : smart.prefixWords(bnPrefix, 3)) {
            if (out.size() >= 3) break;
            if (!out.contains(c)) out.add(c);
        }
        return out;
    }

    /**
     * Next-word candidates after a committed Bengali word. Seed
     * phrases answer instantly before data loads; a misspelled
     * previous word is corrected before bigram lookup; unknown
     * words fall back to common continuations instead of blank.
     */
    public static List<String> nextCandidates(String prevWord,
            SmartSuggest smart, Map<String, Map<String, Integer>> personal,
            boolean nextWordOn) {
        List<String> out = new ArrayList<String>();
        if (!nextWordOn || prevWord == null || prevWord.isEmpty()
                || smart == null) return out;
        out.addAll(smart.nextWords(prevWord, personal, 3));
        if (out.isEmpty()) {
            for (String corrected : smart.corrections(prevWord, 3)) {
                out.addAll(smart.nextWords(corrected, personal, 3));
                if (!out.isEmpty()) break;
            }
        }
        if (out.isEmpty()) {
            for (String s : FALLBACK_NEXT) {
                if (!s.equals(prevWord) && out.size() < 3) out.add(s);
            }
        }
        return out;
    }
}
