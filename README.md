# Word Power

A vocabulary app: useful English words in five levels, with meanings in simple English, Hinglish, Hindi, Marathi or
Gujarati, and practice that brings a word back just before you forget it. Works offline.

Free, with no ads and no account. Made by [NavGurukul](https://www.navgurukul.org), a non-profit.
[On Google Play](https://play.google.com/store/apps/details?id=org.navgurukul.wordpower) · [On the web](https://vocab.navgurukul.org)

## Set it up on your computer

You need JDK 17 and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

```bash
bash tools/get_fonts.sh                               # the app's own font, once (see below)
./gradlew testDebugUnitTest :app:assembleDebug        # tests, and app/build/outputs/apk/debug/
```

On Windows, run the first line in Git Bash.

### The font

The app's text is set in **Synonym**, by the Indian Type Foundry. It is free to use, but its licence doesn't let us
pass the files on, so they aren't here. `tools/get_fonts.sh` downloads your own copy
[from Fontshare](https://www.fontshare.com/fonts/synonym) into `fonts/brand/`, under the
[ITF Free Font License](https://www.fontshare.com/licenses/itf-ffl), and the next build uses it. If the script can't
download it, get Synonym from that page and save the four OTF files as `fonts/brand/synonym_regular.otf`,
`synonym_medium.otf`, `synonym_semibold.otf` and `synonym_bold.otf`.

Git ignores these files: please never commit them. Without them the app still builds, with
[Hind](https://github.com/google/fonts/tree/main/ofl/hind), an open font, and looks a little different.
Release builds pass `-PrequireBrandFonts=true`, which stops the build if Synonym is missing.

### Reminders and analytics

They need a Firebase project's `app/google-services.json`, which isn't here. Without it the app works, without push
messages or analytics.

## What is where

- `shared/`: the learning logic and every screen (Kotlin Multiplatform, Compose).
- `app/`: the Android app. The word lists are in `app/src/main/assets/content`.
- `iosApp/`, `desktopApp/`, `webApp/`: the iPhone, Windows and Linux, and web apps around the same code.
- `wordbank/`: how the word lists are made (`wordbank/README.md`). One voice for several apps: `docs/shared-voice.md`.
- `voice/`: NavGurukul's own Hindi and English voice.
- `fonts/open/`: the open font used when Synonym isn't there.

## Licence

Copyright © 2026 NavGurukul Foundation for Social Welfare.

Word Power is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License,
version 3, as published by the Free Software Foundation. It comes with no warranty. See [LICENSE](LICENSE).

These parts have their own licences:

| Part | Licence |
|---|---|
| Synonym (not in this repository) | ITF Free Font License. The GPL does not cover it |
| Baloo 2, Hind, Noto Sans, Noto Color Emoji | SIL Open Font License 1.1 |
| The voice (`voice/src/main/assets/voice/model.onnx`, `tokens.txt`) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), credit: NavGurukul. [Its page](https://huggingface.co/abhishekgupta92/hindi-english-piper-voice) |
| `espeak-ng-data/` | GPL-3.0-or-later, from [espeak-ng](https://github.com/espeak-ng/espeak-ng), with changes described on the voice's page |
| sherpa-onnx (downloaded by the build) | Apache-2.0 |
| Google's Firebase and Play libraries (downloaded by the build) | Google's own terms; they are not free software |

The names "Word Power", "Ella" and "NavGurukul" and their logos are not covered by the licence.
