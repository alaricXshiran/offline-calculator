# ACalculator

A free, fully offline scientific calculator for Android, made for students and anyone who can't afford an expensive calculator. No ads, no accounts, no tracking, no internet permission. It runs on old and low-cost phones (Android 7.0+).

## Download

Get the newest APK from **[Releases](https://github.com/alaricXshiran/offline-calculator/releases/latest)**: on your phone, tap `ACalculator-v….apk` under **Assets**, then allow your browser to install apps when Android asks. Works on Android 7.0 and newer.

## Features

- **Simple mode** by default, **Advanced mode** one tap away (remembered between launches)
- Scientific keys: sin/cos/tan and inverses (DEG/RAD), ln, log, eˣ, 10ˣ, √, ∛, xʸ, x², x³, 1/x, x!, |x|, mod, π, e, Ans
- Exam-style functions: **nCr / nPr**, **mean, sx, σx, Σx**, answers as **fractions** (S⇔D)
- **Equation solver**: quadratic, and simultaneous equations with 2 or 3 unknowns
- Exact decimals (0.1 + 0.2 = 0.3), phone-style %, friendly errors, protection against huge numbers
- Tap anywhere in a calculation to edit it; **undo / redo**
- **History** saved on the phone: search, reuse, copy, share, export to a .txt file, clear with undo
- Copy & paste, physical keyboard support (tablets, Chromebooks)
- **English, Sinhala and Tamil**; light, dark or same-as-phone theme; decimal-places and vibration settings
- Adapts to small phones, landscape, tablets and foldables; maths always reads left to right

## Open it in Android Studio (Windows)

1. Install **Android Studio** (free) from developer.android.com/studio.
2. **File → Open** → pick this folder (the one containing `settings.gradle.kts`).
3. Wait for **Gradle sync**. The first time it downloads Gradle and the libraries, so your computer needs internet. Only building needs internet; the app itself never goes online.
4. Pick a device at the top (your phone with USB debugging on, or an emulator) and press ▶ **Run**.

## Run the tests

Right-click `app/src/test` → **Run 'Tests in test'**, or in the Terminal tab:

```
# runs all unit tests (on Mac/Linux use ./gradlew)
gradlew.bat testDebugUnitTest
```

The web version (`docs/app`) has its own tests. They need [Node.js](https://nodejs.org) 22 or newer:

```
node --test "tests/web/*.test.js"
```

`tests/web/parity.test.js` reads the cases straight out of the Kotlin engine tests, so a case you add there checks both apps give the same answer.

GitHub also runs both sets automatically on every push (see the **Actions** tab).

## Project structure

```
app/src/main/java/com/alaricshiran/calculator/
├── MainActivity.kt          // the only Activity; theme, edge-to-edge, physical keyboard
├── engine/                  // pure Kotlin maths, no Android code
│   ├── Tokenizer.kt, Parser.kt, Evaluator.kt   // text → tokens → tree → answer
│   ├── MathEngine.kt        // the one function the app calls
│   ├── Fractions.kt         // 0.5 → 1/2 (S⇔D)
│   ├── EquationSolver.kt    // quadratic, 2 and 3 unknowns
│   └── NumberFormatter.kt   // 1234.5 → "1,234.5" (or "1.234,5")
├── editor/                  // keypad logic: tokens, cursor, undo/redo, paste
├── data/                    // settings (DataStore), history (SQLite)
├── share/ShareHelper.kt     // share sheet, copy/paste, export, open links
└── ui/                      // Compose screens: calculator, history, equations, settings, about, terms
app/src/main/res/values-si/  // Sinhala text      values-ta/ // Tamil text
docs/                        // the GitHub Pages site: index.html and privacy.html
docs/app/                    // the web version (iPhone, iPad, computers): a JavaScript copy of engine/ and editor/
tests/web/                   // tests for the web version
scripts/stamp-sw.js          // updates the web version's offline copy (see "Changing things")
```

## Website and privacy policy (GitHub Pages, free)

On GitHub: **Settings → Pages → Build and deployment → Source: Deploy from a branch → Branch: `master`, folder `/docs` → Save.**
After a minute the site is at `https://alaricxshiran.github.io/offline-calculator/` and the privacy policy at `.../privacy.html` (the About screen links there).

## Changing things

- **Terms:** edit `TERMS.md`, copy it over `app/src/main/res/raw/terms_of_use.txt`, and bump `TERMS_VERSION` in `legal/Terms.kt` so users are asked to agree again.
- **App name:** `app_name` in `res/values/strings.xml`. The package name (`com.alaricshiran.calculator`) can't change after publishing.
- **Web version:** after changing anything in `docs/app`, run `node scripts/stamp-sw.js` before you commit. It gives the offline copy a new version, so people get the update on their next visit (the web tests fail if you forget). If you add or remove a file, add it to `FILES` in `docs/app/sw.js` too.
- **Translations:** `res/values-si/strings.xml` and `res/values-ta/strings.xml` — please have native speakers check them.

## Acknowledgements

Developed by Alaric Shiran, with help from Claude (an AI assistant made by Anthropic).

## Licence

Code: MIT (see `LICENSE`). Using the app: `TERMS.md`.
