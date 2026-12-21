#!/usr/bin/env python3
"""Build assets/romanmap.txt (v1.8 corpus spell audit).

The phonetic frequency corpus (MinhasKamal/BengaliDictionary,
GPL-3.0) uses a formal romanisation: inherent vowel written "a"
(kare = করে, manusha = মানুষ, sarakara = সরকার), া also "a",
ি/ী "i", ে "e", ো "o", য় "y", ট/ত both "t", শ/ষ "sh", ণ/ন "n".

Chat spelling differs (kore, manush), so the rule engine typed
most corpus forms as non-words (audit baseline: top-1000 typed
dictionary-valid 25.5%). This script inverts the corpus
romanisation over our vocabulary (GPL word list + Bengali
Wikipedia bigram vocabulary, CC BY-SA 4.0, + everyday seeds),
choosing the most frequent Bengali word (Wikipedia unigram rank
from bigrams.txt order) for each roman form in phonetic.txt.

Runtime guard (SuggestionStrip.autoCorrect): the map is applied
only when the literal typed form is NOT a dictionary word, and
forms that are chat-dictionary keys are excluded here, so working
chat spellings (pare = পারে, kara = কারা) are never overridden.

Usage: build_romanmap.py <assets-dir> <transliteration.java>
"""
import re
import sys
from collections import defaultdict
from pathlib import Path

CONS = {
    'ক': ['k'], 'খ': ['kh'], 'গ': ['g'], 'ঘ': ['gh'], 'ঙ': ['ng'],
    'চ': ['ch', 'c'], 'ছ': ['ch', 'chh'], 'জ': ['j'], 'ঝ': ['jh'],
    'ঞ': ['n'], 'ট': ['t'], 'ঠ': ['th'], 'ড': ['d'], 'ঢ': ['dh'],
    'ণ': ['n'], 'ত': ['t'], 'থ': ['th'], 'দ': ['d'], 'ধ': ['dh'],
    'ন': ['n'], 'প': ['p'], 'ফ': ['f', 'ph'], 'ব': ['b'],
    'ভ': ['bh', 'v'], 'ম': ['m'], 'য': ['j', 'y'], 'র': ['r'],
    'ল': ['l'], 'শ': ['sh', 's'], 'ষ': ['sh'], 'স': ['s', 'sh'],
    'হ': ['h'], 'ড়': ['r'], 'ঢ়': ['rh', 'r'], 'য়': ['y'],
    'ৎ': ['t'], 'ক্ষ': ['kkh', 'ksh'], 'জ্ঞ': ['gg', 'gy'],
}
SIGNS = {
    'া': ['a', 'aa'], 'ি': ['i'], 'ী': ['i', 'ee'], 'ু': ['u'],
    'ূ': ['u'], 'ৃ': ['ri', 'rri'], 'ে': ['e'], 'ৈ': ['oi', 'ai'],
    'ো': ['o'], 'ৌ': ['ou', 'au'], 'ং': ['ng'], 'ঃ': ['h'],
    'ঁ': ['n', ''],
}
VOWELS = {
    'অ': ['a', 'o'], 'আ': ['a', 'aa'], 'ই': ['i'], 'ঈ': ['i'],
    'উ': ['u'], 'ঊ': ['u'], 'ঋ': ['ri'], 'এ': ['e'],
    'ঐ': ['oi', 'ai'], 'ও': ['o'], 'ঔ': ['ou', 'au'],
}
HASANTA = '্'
NUKTA = '়'

SEEDS = """তোমাতে আমাতে তোমাদেরকে নিয়ে দিয়ে হয়ে হয় জন্য কোনো যে হয়েছে একটি
সব নয় যায় দেওয়া পর্যন্ত সরকার নতুন হচ্ছে আরও করে হবে আমরা তবে রাজ্য
হলো ছিল থেকে বলে করা করার পারে পরে আছে গেছে এসেছে এই ওই সেই যা তা এটা
ওটা সেটা করতে যেতে খেতে দিতে নিতে হতে বলতে শুনতে দেখতে পড়তে লিখতে
ঘুমাতে বসতে তোমাকে আমাকে তাকে ভালোবাসা ভালোবাসি ভালো সুন্দরী চিঠি গাড়ি
বাড়ি আসসালামু আলাইকুম ধন্যবাদ আপনাকে আমাদের তোমাদের আপনাদের আমার
সোনার তোমায় তোমার চিরদিন প্রাণে বাজায় বাঁশি ফাঁক চাঁদ তোর""".split()


def romanize(word):
    """All corpus-romanisation variants of a Bengali word (capped)."""
    # Tokenise into (base, sign-or-None) units.
    units = []
    i = 0
    while i < len(word):
        ch = word[i]
        if ch in 'কখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহ':
            base = ch
            i += 1
            if i < len(word) and word[i] == NUKTA:
                base = ch + NUKTA
                i += 1
            if i < len(word) and word[i] in SIGNS:
                units.append((base, word[i]))
                i += 1
            elif i < len(word) and word[i] == HASANTA:
                units.append((base, HASANTA))
                i += 1
            else:
                units.append((base, None))  # inherent vowel
            # trailing ং ঃ ঁ after a sign
            while i < len(word) and word[i] in 'ংঃঁ':
                units.append(('', word[i]))
                i += 1
        elif ch in VOWELS:
            units.append((ch, 'V'))
            i += 1
            while i < len(word) and word[i] in 'ংঃঁ':
                units.append(('', word[i]))
                i += 1
        elif ch in 'ংঃঁ':
            units.append(('', ch))
            i += 1
        elif ch == 'ৎ':
            units.append(('ৎ', HASANTA))
            i += 1
        else:
            return set()
    variants = {''}
    for ui, (base, sign) in enumerate(units):
        if sign == 'V':
            opts = VOWELS[base]
        elif base == '':
            opts = SIGNS[sign]
        elif sign == HASANTA:
            opts = CONS.get(base, [])
        elif sign is None:
            opts = [c + 'a' for c in CONS.get(base, [])]
            if ui == len(units) - 1:
                opts += CONS.get(base, [])
        else:
            opts = [c + s for c in CONS.get(base, [])
                    for s in SIGNS[sign]]
        if not opts:
            return set()
        variants = {v + o for v in variants for o in opts}
        if len(variants) > 64:
            variants = set(sorted(variants)[:64])
    return {v for v in variants if v.isalpha() and v.islower()}


def main():
    assets = Path(sys.argv[1])
    translit = Path(sys.argv[2]).read_text(encoding='utf-8')

    # Chat-dictionary keys are protected: never map them.
    chat_keys = set()
    for m in re.finditer(r'"([a-z0-9, ]+)=', translit):
        for k in m.group(1).split(','):
            chat_keys.add(k.strip())

    # Vocabulary with frequency rank: bigram prevs are ordered by
    # Wikipedia unigram count; then bigram nexts; then GPL list.
    rank = {}
    bigram_lines = (assets / 'bigrams.txt').read_text(
        encoding='utf-8').splitlines()
    for line in bigram_lines:
        prev = line.split('\t')[0]
        if prev not in rank:
            rank[prev] = len(rank)
    for line in bigram_lines:
        parts = line.split('\t')
        if len(parts) == 2:
            for nxt in parts[1].split(' '):
                if nxt and nxt not in rank:
                    rank[nxt] = len(rank)
    for w in (assets / 'words.txt').read_text(
            encoding='utf-8').splitlines():
        w = w.strip()
        if w and w not in rank:
            rank[w] = len(rank) + 100000
    for w in SEEDS:
        rank[w] = min(rank.get(w, 5000), 5000)

    # Invert: roman form -> best-ranked Bengali word.
    best = {}
    for word, r in rank.items():
        for form in romanize(word):
            if form not in best or r < best[form][0]:
                best[form] = (r, word)

    forms = []
    for line in (assets / 'phonetic.txt').read_text(
            encoding='utf-8').splitlines():
        roman, freq = line.split('\t')
        forms.append((roman, int(freq)))
    forms.sort(key=lambda kv: -kv[1])

    # Hand-checked overrides where frequency rank picks the wrong
    # homograph, and junk short forms to skip entirely.
    overrides = {
        'amara': 'আমরা', 'bhala': 'ভালো', 'konao': 'কোনো',
        'oi': 'ওই', 'eka': 'একা', 'esa': 'এসো',
        'kintta': 'কিন্তু',
    }
    skip = {'si', 'pi', 'bi', 'di', 'ra', 'ai', 'ema', 'to',
            'mohammad'}  # name: never auto-correct

    out = []
    mapped_at = {}
    for idx, (roman, _freq) in enumerate(forms):
        if roman in chat_keys or roman in skip or len(roman) < 2:
            continue
        if roman in overrides:
            out.append(f"{roman}\t{overrides[roman]}")
            mapped_at[idx] = overrides[roman]
            continue
        hit = best.get(roman)
        if hit:
            out.append(f"{roman}\t{hit[1]}")
            mapped_at[idx] = hit[1]
    out.sort()
    (assets / 'romanmap.txt').write_text(
        '\n'.join(out) + '\n', encoding='utf-8')
    for cutoff in (1000, 5000, 40000):
        n = sum(1 for i in mapped_at if i < cutoff)
        print(f"top{cutoff}: mapped {n} ({100.0*n/cutoff:.1f}%)")
    print(f"romanmap entries: {len(out)}")
    for probe in ('kare', 'janya', 'haya', 'konao', 'ye', 'habe',
                  'ekati', 'saba', 'naya', 'yaya', 'paryanta',
                  'sarakara', 'natuna', 'hachche', 'arao', 'kaja',
                  'tabe', 'rajya', 'amara', 'ara', 'bhala',
                  'manusha', 'kintta', 'si', 'balena', 'karara'):
        print(probe, '->', best.get(probe, (None, '-'))[1])


if __name__ == '__main__':
    main()
