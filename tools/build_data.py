#!/usr/bin/env python3
"""Build Lipi v1.3 smart-suggestion data assets.

Inputs (downloaded separately, raw data is NOT shipped):
  BengaliWordList_48.txt            MinhasKamal/BengaliDictionary (GPL-3.0)
  BengaliPhoneticWordFrequency_164.txt  same repo (GPL-3.0)
  bnwiki-latest-pages-articles.xml.bz2  Bengali Wikipedia (CC BY-SA 4.0)

Outputs in assets/:
  words.txt     cleaned unique Bengali word list, sorted
  phonetic.txt  top ~40k roman phonetic forms + frequency, sorted by roman
  bigrams.txt   prev-word -> top next-word predictions (derived data,
                CC BY-SA 4.0; see DATA-LICENSES.md)

Usage: build_data.py <wordlist> <freq> <bnwiki.bz2> <assets-dir>
"""
import bz2
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

BN = re.compile(r"^[\u0980-\u09FF]+$")
WORD = re.compile(r"[\u0980-\u09FF]+")
ROMAN = re.compile(r"^[A-Za-z][A-Za-z']*$")


def build_words(src: Path, out: Path) -> int:
    words = set()
    for line in src.read_text(encoding="utf-8").splitlines():
        w = line.strip().replace("\u200c", "").replace("\u200d", "")
        if BN.match(w) and len(w) >= 1:
            words.add(w)
    ordered = sorted(words)
    out.write_text("\n".join(ordered) + "\n", encoding="utf-8")
    return len(ordered)


def build_phonetic(src: Path, out: Path, top=40000) -> int:
    merged = Counter()
    for line in src.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) != 2 or not parts[1].strip().isdigit():
            continue
        roman = parts[0].strip()
        if not ROMAN.match(roman) or len(roman) < 2:
            continue  # drop numbers / junk / single letters
        merged[roman.lower()] += int(parts[1])
    best = merged.most_common(top)
    best.sort(key=lambda kv: kv[0])
    out.write_text(
        "".join(f"{r}\t{f}\n" for r, f in best), encoding="utf-8")
    return len(best)


TEMPLATE = re.compile(r"\{\{[^{}]*\}\}")
LINK_PIPE = re.compile(r"\[\[[^\]|]*\|([^\]]*)\]\]")
LINK = re.compile(r"\[\[([^\]]*)\]\]")
EXT_LINK = re.compile(r"\[https?://\S+\s+([^\]]*)\]")
REF = re.compile(r"<ref[^>]*>.*?</ref>|<ref[^>]*/>", re.S)
TAG = re.compile(r"<[^>]+>")
URL = re.compile(r"https?://\S+")


def clean_wikitext(text: str) -> str:
    text = REF.sub(" ", text)
    for _ in range(2):  # nested templates, innermost first
        new = TEMPLATE.sub(" ", text)
        if new == text:
            break
        text = new
    text = LINK_PIPE.sub(r"\1", text)
    text = LINK.sub(r"\1", text)
    text = EXT_LINK.sub(r"\1", text)
    text = URL.sub(" ", text)
    text = TAG.sub(" ", text)
    text = text.replace("'''", " ").replace("''", " ")
    return text


TEXT_RE = re.compile(r"<text[^>]*>(.*?)</text>", re.S)
NS_RE = re.compile(r"<ns>(\d+)</ns>")


def iter_article_text(src: Path):
    """Yield main-namespace article wikitext, streaming in chunks."""
    buf = ""
    with bz2.open(src, "rt", encoding="utf-8", errors="ignore") as fh:
        while True:
            chunk = fh.read(1 << 22)
            if not chunk:
                break
            buf += chunk
            # Process complete pages only; keep the tail.
            cut = buf.rfind("</page>")
            if cut < 0:
                continue
            ready, buf = buf[:cut + 7], buf[cut + 7:]
            for page in ready.split("</page>"):
                ns = NS_RE.search(page)
                if ns and ns.group(1) != "0":
                    continue
                m = TEXT_RE.search(page)
                if m:
                    yield m.group(1)
    if buf:
        m = TEXT_RE.search(buf)
        if m:
            yield m.group(1)


def sentence_words(raw: str):
    text = clean_wikitext(raw)
    for sentence in re.split(r"[।.!?\n]+", text):
        words = [w for w in WORD.findall(sentence)
                 if (len(w) >= 2 or w in "ওএঐ")
                 and any("\u0985" <= c <= "\u09b9" for c in w)]
        if words:
            yield words


def build_bigrams(src: Path, out: Path, max_prev=30000) -> tuple:
    # Pass 1: unigram counts only (small memory).
    unigram = Counter()
    pages = 0
    for raw in iter_article_text(src):
        pages += 1
        for words in sentence_words(raw):
            unigram.update(words)
    tokens = sum(unigram.values())
    vocab = {w for w, c in unigram.items() if c >= 30}
    # Pass 2: bigrams only inside the common vocabulary, so the
    # counter stays bounded (unbounded pairs OOMed at 4.5 GB).
    bigram = Counter()
    for raw in iter_article_text(src):
        for words in sentence_words(raw):
            for a, b in zip(words, words[1:]):
                if a != b and a in vocab and b in vocab:
                    bigram[(a, b)] += 1
    by_prev = defaultdict(list)
    for (prev, nxt), count in bigram.items():
        if count >= 5 and unigram[prev] >= 50:
            by_prev[prev].append((count, nxt))
    prevs = sorted(by_prev, key=lambda p: -unigram[p])[:max_prev]
    lines = []
    for prev in prevs:
        nxts = [n for _, n in sorted(by_prev[prev], reverse=True)[:5]]
        if nxts:
            lines.append(prev + "\t" + " ".join(nxts))
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return pages, tokens, len(lines)


def main():
    wordlist, freq, dump, assets = (Path(p) for p in sys.argv[1:5])
    assets.mkdir(parents=True, exist_ok=True)
    n_words = build_words(wordlist, assets / "words.txt")
    n_phon = build_phonetic(freq, assets / "phonetic.txt")
    pages, tokens, n_bi = build_bigrams(dump, assets / "bigrams.txt")
    print(f"words={n_words} phonetic={n_phon} wiki_pages={pages} "
          f"wiki_tokens={tokens} bigram_prevs={n_bi}")
    for name in ("words.txt", "phonetic.txt", "bigrams.txt"):
        print(name, (assets / name).stat().st_size, "bytes")


if __name__ == "__main__":
    main()
