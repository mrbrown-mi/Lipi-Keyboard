# Lipi Keyboard · লিপি কীবোর্ড

A standalone, fully offline Android keyboard for Bangla and English.

## Download

**[Lipi Keyboard v1.0.0](https://github.com/mrbrown-mi/Lipi-Keyboard/releases/tag/v1.0.0)**
— download `LipiKeyboard.apk` from the release and install it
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
- **Themes** — Deep Green Premium, Light, Dark, Blue & Yellow
  Premium, and System
- **Toolbox** — emoji, clipboard, themes, voice typing (hands over to
  your phone's voice keyboard), text editing, and settings
- **Gboard-style feel** — instant touch-down typing, key popup,
  long-press top row for numbers, swipe the space bar to move the
  cursor, symbols in two pages
- **Easy switching** — 🌐 opens Android's Change keyboard dialog;
  long-press the space bar to switch between Lipi layouts
- English opens first; after that Lipi remembers your last layout.
  Symbols follow the selected layout.

## Privacy

No permissions at all — no internet, no ads, no analytics.
Clipboard history is kept in memory only while the keyboard is open.
Password fields get no suggestions and no learning. Words Lipi
learns from your typing stay on your phone only.

## Build from source

Requires JDK 17 and Android SDK build-tools 36 / platform
android-36.

```sh
./test.sh    # unit tests
./build.sh   # builds LipiKeyboard.apk (version 1.0.0)
```

Launcher icons ship base64-encoded in `icons-base64/` and are
restored automatically by `build.sh`. Set `LIPI_KEYSTORE` /
`LIPI_KEYPASS_FILE` to reuse an existing signing key so updates
install over previous versions; otherwise a local key is created.

## Credits

- Bengali word list and phonetic frequency data:
  [MinhasKamal/BengaliDictionary](https://github.com/MinhasKamal/BengaliDictionary)
  by Minhas Kamal (GNU GPL v3)
- Next-word data derived from
  [Bengali Wikipedia](https://bn.wikipedia.org) contributors
  (CC BY-SA 4.0)
- English word frequencies derived from
  [hermitdave/FrequencyWords](https://github.com/hermitdave/FrequencyWords)
  (CC BY-SA 4.0)

Data details and licenses: see [DATA-LICENSES.md](DATA-LICENSES.md).

Built with Muse.

## License

Lipi Keyboard is free software under the
**GNU General Public License v3** (GPL-3.0). See [LICENSE](LICENSE).
