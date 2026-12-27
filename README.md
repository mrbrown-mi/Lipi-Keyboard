# Lipi Keyboard · লিপি কীবোর্ড

A standalone, fully offline Android keyboard for Bangla and English.

## Download

**[Lipi Keyboard v1.2.0](https://github.com/mrbrown-mi/Lipi-Keyboard/releases/download/v1.2.0/LipiKeyboard.apk)**
— download `LipiKeyboard.apk` and install it
(Android 8.0 / API 26 or newer). Then open Lipi Keyboard, enable it,
and select it as your keyboard.

## Features

- **Four layouts**
  - **English** QWERTY with word suggestions and next-word prediction
  - **Bengali Phonetic** — forgiving chat spelling (bhalo/valo,
    achi/asi, kmn), capital vowels (A আ, I ঈ, U ঊ, E ঐ, O ঔ),
    auto-correct with the literal spelling kept in the suggestions
  - **Avro অভ্র** — strict Avro phonetic rules
  - **বাংলা** — direct Bengali letters: consonant + vowel key gives
    the kar, long-press a consonant for hasanta/ফলা conjuncts
- **Smart suggestions** — dictionary, frequency ranking, autocomplete
  and near-miss correction, fully offline
- **Next-word prediction** in Bengali and English, with personal
  learning that stays on your phone
- **17 themes** — Deep Green Premium, Light, Dark, Blue & Yellow
  Premium, System, Dynamic Color, and premium colour themes
  (Sunset, Red, Green, Teal, Blue, Cyan, Purple, Pink, Orange,
  Slate Dark, Ocean Dark)
- **Text shortcuts** — save your own snippets (salam →
  আসসালামু আলাইকুম); the expansion leads the suggestions and
  your typed word stays beside it
- **Emoji search** — tap the search field in the emoji panel
  and type in English, Bangla, or phonetic spelling (love,
  ভালোবাসা, bhalobasa, flag), plus quick tags and country flags
- **Keyboard height** (Compact / Normal / Tall), **one-handed
  mode** (left or right), and optional **key hints** (off by
  default)
- **Toolbox** — tap the 4-square button beside the suggestions
  (or use the toolbar) for emoji, clipboard with pinned clips,
  themes, text editing, and settings
- **Enter key** — Search/Go/Send/Done in search boxes and chats,
  then the keyboard minimizes; newline in plain text fields
- **Long-press symbols** — fractions, Greek/math, arrows and
  currency alternates in the number/symbol layout; English
  letters long-press for styled variants (a → à á â ä æ ã å ā),
  popup above the key
- **Fast feel** — instant touch-down typing, key popup,
  long-press top row for numbers, swipe the space bar to move the
  cursor, symbols in two pages
- **Easy switching** — 🌐 opens Android's Change keyboard dialog;
  long-press the space bar to switch between Lipi layouts
- English opens first; after that Lipi remembers your last layout.
  Symbols follow the selected layout.

## Privacy

No permissions at all — no internet, no ads, no analytics.
Unpinned clipboard history is kept in memory only while the
keyboard is open; clips you pin are saved only on your phone
and can be unpinned or deleted anytime. Password fields get
no suggestions and no learning. Words Lipi learns from your
typing stay on your phone only.

Some banking apps require Gboard or your phone's built-in
keyboard and may call other keyboards untrusted. Tap 🌐 to
switch before opening your bank app, then switch back to Lipi.

## Build from source

Requires JDK 17 and Android SDK build-tools 36 / platform
android-36.

```sh
./test.sh    # unit tests
./build.sh   # builds LipiKeyboard.apk (version 1.2.0)
```

Launcher icons ship base64-encoded in `icons-base64/` and are
restored automatically by `build.sh`. Set `LIPI_KEYSTORE` /
`LIPI_KEYPASS_FILE` to reuse an existing signing key so updates
install over previous versions; otherwise a local key is created.

## Credits

Third-Party Licenses and Attributions

1. Bengali Dictionary and Word Frequency Data

Author: Minhas Kamal
Source: https://github.com/MinhasKamal/BengaliDictionary
License: GNU General Public License v3.0

2. Bengali Next-Word Prediction Data

Source: Bengali Wikipedia contributors
License: Creative Commons Attribution-ShareAlike 4.0 International
License URL: https://creativecommons.org/licenses/by-sa/4.0/

3. English Word Frequency Data

Author/Source: hermitdave/FrequencyWords
Source: https://github.com/hermitdave/FrequencyWords
License: Creative Commons Attribution-ShareAlike 4.0 International
License URL: https://creativecommons.org/licenses/by-sa/4.0/

All third-party materials remain subject to their respective licenses.

Data details: see [DATA-LICENSES.md](DATA-LICENSES.md).

Built with Muse.

## License

Lipi Keyboard is free software under the
**GNU General Public License v3** (GPL-3.0). See [LICENSE](LICENSE).
