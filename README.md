# ShelfScan

Point your phone at the books on your shelf. ShelfScan reads the barcode (or, when
there is no barcode, the cover text), looks the book up, and builds a searchable
library of your physical books — with an estimated resale value for each copy and
links to legal free ebook and audiobook editions where they exist.

Android-native, Kotlin + Jetpack Compose, no account and no server of its own.

## What it does

| Feature | How it works |
| --- | --- |
| Scan books | CameraX preview with ML Kit barcode scanning for the ISBN, falling back to ML Kit on-device text recognition for the title/author when a barcode is missing or unreadable. |
| Auto-populate the library | Every scan is resolved against Open Library, then Google Books (which also supplies list prices and cover art). Duplicate ISBNs are detected and reported instead of being added twice. |
| Free copies | Project Gutenberg (via Gutendex), the Internet Archive text collection, and LibriVox audiobooks are searched by title. Results are filtered by title coverage so a same-named unrelated work does not show up. |
| Market values | A transparent heuristic in `ValueEstimator`: publisher list price (or a typical retail figure), × a condition factor, with a small premium for older editions, plus a low/high band and a confidence grade. |
| Library management | Search by title, author or ISBN, edit condition, remove books, clear the shelf, see the estimated total value. |

### Where values come from — and what they are not

ShelfScan's numbers are **estimates**, and the UI says so. There is no sold-price
comps API wired in: real comps need a marketplace key (eBay, AbeBooks, BookScouter)
and that is deliberately left as a follow-up rather than guessed at. The model is:

```
mid  = base_price × condition_factor × age_uplift
low  = mid × 0.60          high = mid × 1.50
```

| Condition | Factor |
| --- | --- |
| New | 0.62 |
| Like new | 0.55 |
| Very good | 0.45 |
| Good | 0.33 |
| Fair | 0.20 |
| Poor | 0.08 |

`base_price` is the publisher list price when a provider returns a sane one
(`$1–$400`), otherwise `$18` for pre-1950 editions, `$24` for long-format
(420+ page) editions, or `$14` for a typical trade paperback. Age uplift is
`1.80` before 1900, `1.45` before 1950, `1.15` before 1980, else `1.0`.

### Free copies, legally

Only public-domain and openly licensed sources are searched: Project Gutenberg,
the Internet Archive's text collection, and LibriVox. Nothing links to pirate
sites. When a title is still in copyright, ShelfScan says so and offers
Open Library / Google Books / LibriVox search links instead.

## Privacy

- The library is one JSON file in the app's private storage (`filesDir/library.json`).
  No account, no analytics, no ads, no backend.
- Scans are processed on-device by ML Kit.
- Network calls go only to the catalogues above, and only carry the ISBN or the
  title/author being looked up.

## Build and run

Requirements: JDK 17, Android SDK with platform 35 and build-tools, and Android
Studio (Koala or newer) or a command-line SDK install.

```bash
# Debug build
./gradlew :app:assembleDebug

# Install on a connected device or emulator with a camera
./gradlew :app:installDebug

# JVM unit tests (ISBN validation, scan-text parsing, valuation)
./gradlew :app:testDebugUnitTest
```

`local.properties` with `sdk.dir=/path/to/Android/sdk` is needed for a
command-line build; Android Studio writes it for you. The Gradle wrapper pins
Gradle 8.11.1, AGP 8.7.3 and Kotlin 2.0.21.

`gradle/wrapper/gradle-wrapper.properties` is committed, but the binary
`gradle-wrapper.jar` is not: it cannot be published through the text-only file
API that was used to populate this repository. Either open the project in
Android Studio and let it regenerate the wrapper, or run once:

```bash
gradle wrapper --gradle-version 8.11.1
chmod +x gradlew
```

After that the `./gradlew` commands above work as written.

Min SDK 26 (Android 8.0), target/compile SDK 35.

The barcode and text models ship inside the ML Kit AARs, so scanning works
offline. Catalogue lookups and free-copy searches need a network connection.

## Project layout

```
app/src/main/java/com/roaringbear/shelfscan/
├── MainActivity.kt              # Compose host + state-driven navigation + manual entry
├── ShelfScanApplication.kt      # Service locator (repository, metadata, free copies)
├── data/                        # Book, Condition, JSON LibraryStore, BookRepository
├── metadata/                    # ISBN math, scan-text parser, catalogue resolvers
├── freecopies/                  # Gutenberg / Internet Archive / LibriVox lookups
├── value/                       # ValueEstimator heuristic
├── ui/                          # ViewModel, theme, library / scan / detail / settings screens
└── util/                        # OkHttp wrapper, Play Services Task await
app/src/test/java/...            # JVM unit tests
```

## Known limitations

- **No local build was possible in the environment this was authored in** — it
  had no JDK or Android SDK. The source and resources are complete and internally
  consistent, and the pure-Kotlin logic has JVM unit tests, but the APK has not
  been compiled here. Build it once locally with the commands above.
- Valuation is a heuristic, not live sold-price data.
- Free-copy search covers public-domain catalogues only; in-copyright titles
  correctly return no free copy.
- No cloud sync or multi-device support: the library is local to one device.
- Barcode scanning needs decent light; the OCR fallback needs the cover text to
  fill a reasonable part of the frame.

## Licence

MIT.
