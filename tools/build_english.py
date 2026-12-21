#!/usr/bin/env python3
"""Build assets/english.txt (v1.8 English suggestions).

Source: hermitdave/FrequencyWords en_50k.txt (OpenSubtitles 2018
word frequencies), content licensed CC BY-SA 4.0
(https://github.com/hermitdave/FrequencyWords). Credit is in
DATA-LICENSES.md and the app's About & Licenses screen; the
derived list is shared under the same CC BY-SA 4.0 license.

Keeps the top 15,000 clean words (a-z, internal apostrophe),
frequency order preserved, plus a small curated set of everyday
everyday chat vocabulary words appended
if missing.

Usage: build_english.py <en_50k.txt> <assets-dir>
"""
import re
import sys
from pathlib import Path

CURATED = """bangladesh dhaka bengali bangla eid ramadan allah inshallah
alhamdulillah assalamualaikum walaikum assalamu alaikum taka poysa
keyboard typing suggestion suggestions autocorrect internet whatsapp
facebook youtube mobile recharge bkash nagad saudi riyadh dammam
jeddah makkah madinah umrah hajj mosque prayer namaz roja iftar
sehri jummah mubarak janab bhai apa apu vaiya dost adda bazaar
rickshaw cng bus train launch ferry village upazila district thana
passport visa iqama salary remittance probashi expatriate""".split()

WORD = re.compile(r"^[a-z]+(?:'[a-z]+)?$")


def main():
    src, assets = Path(sys.argv[1]), Path(sys.argv[2])
    out, seen = [], set()
    for line in src.read_text(encoding='utf-8').splitlines():
        parts = line.split()
        if not parts:
            continue
        w = parts[0].strip().lower()
        if WORD.match(w) and w not in seen:
            seen.add(w)
            out.append(w)
        if len(out) >= 15000:
            break
    added = 0
    for w in CURATED:
        if w not in seen:
            seen.add(w)
            out.append(w)
            added += 1
    (assets / 'english.txt').write_text(
        '\n'.join(out) + '\n', encoding='utf-8')
    print(f"english words: {len(out)} (curated added: {added})")
    for probe in ('keyboard', 'receive', 'the', 'thank', 'tomorrow'):
        print(probe, 'rank', out.index(probe) if probe in seen else '-')


if __name__ == '__main__':
    main()
