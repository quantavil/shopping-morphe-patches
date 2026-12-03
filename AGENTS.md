# AGENTS.md

Guidance for AI agents working in this repo. Humans: see [DEVELOPMENT.md](DEVELOPMENT.md) for the full loop; this file is the short version plus the rules that are easy to break.

## What this is

A [Morphe](https://morphe.software) patch bundle for **Amazon India, Flipkart, Myntra and Meesho** (`quantavil/shopping-morphe-patches`, branch `main`). Features: ratings sort (Most / Top / Best rated), 4★+ filter, hide ads, a Ranked sheet, a price-history button, and a separate block-analytics patch.

## Layout

| Path | What |
|---|---|
| `patches/src/main/kotlin/app/template/patches/<app>/sortbyratingscount/` | Thin patches: fingerprints and hooks that hand data to the extension. |
| `patches/src/main/kotlin/app/template/patches/shared/` | Shared patches (`BlockAnalyticsPatch`, `InstallAlongsidePatch`) and `Constants.kt` (versions, packages). |
| `extensions/extension/src/main/java/.../extension/` | The Java code that runs inside the patched app: sorting, overlay, Ranked sheet, price history. |
| `extensions/extension/src/test/java/` | JVM unit tests. |
| `patches-list.json`, `patches-bundle.json`, `CHANGELOG.md` | Written by the release workflow. Do not hand-edit. |

## Rules

- **Logic goes in the extension, patches stay thin.** A patch finds a method and calls into `extension`; ordering and detection rules live in plain Java so they can be unit-tested (`Ranker`, `ListingSorter`, `ProductPage`).
- **The extension ships no resources.** Every view is built in code (`SortOverlay`, `RankedPanel`, `TrendIcon`). No XML, no drawables, no emoji for icons: draw vectors.
- **Amazon's UI is a Java text block** (`AmazonSortScript.JS`) injected into a WebView. Regex backslashes must be doubled in the source (`\\/`) so the page sees one. `AmazonSortScriptTest` checks this; `./gradlew :extensions:extension:testDebugUnitTest` writes `build/amazon-sort.compiled.js` for `node --check`.
- **`Diag.ENABLED` must be `false` when committing.** It dumps responses to `/sdcard/Android/data/<pkg>/files/morphe-dump/` for reverse engineering. `RankingModesTest.diagnosticsAreOffInShippedBuilds` fails if it is on. Revert temporary diagnostics (`git checkout -- <file>`) before the test gate.
- **Never guess an app's traffic shape.** Capture it on the device (see below), build the unit-test fixture from the capture, and say in the docs what was and wasn't verified on a device.
- **Product-page detection** (`ProductPage`) is per app: Myntra from the layout request (`pagenameWithContext: pdp…`), Flipkart from the page uri (`/<slug>/p/itm…?pid=`), Meesho from the widget feed (`"metadata":{"product_id":N,"previous_screen"…}`), Amazon from `location.pathname` (`/dp/<ASIN>`). Do not clear product mode from `SortState.noteListing()`: product pages load recommendation tiles that call it. Back clears it (`SortOverlay.watchBack`).
- **Price History** has no public deep link and its site needs a signed header: don't replicate that. The app `in.pricehistory.app` takes `ACTION_SEND` text. Link shapes it resolves: `myntra.com/<styleId>`, `flipkart.com/<slug>/p/itm…?pid=<PID>`, `meesho.com/s/p/<base36 product id>`, `amazon.in/dp/<ASIN>`.
- **Commits**: Conventional Commits (`feat:`, `fix:`, `chore:`). No `Co-Authored-By` and no "Generated with Claude Code" lines.

## Build and test

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk     # JDK 27 breaks the Android jlink transform
export ANDROID_HOME=~/Android/Sdk GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token)
./gradlew :extensions:extension:testDebugUnitTest   # unit tests (the gate)
./gradlew patches:build                             # → patches/build/libs/patches-<version>.mpp
```

## Patch, install, verify

From a scratch dir (not the repo), with an `.xapk` of the exact target version and a throwaway keystore:

```bash
java -jar ~/.local/opt/morphe/morphe-desktop-2.6.3-all.jar patch -p <patches.mpp> \
  -e "Sort by number of ratings" -e "Install alongside original" --exclusive \
  --keystore ~/test.p12 --keystore-password changeit --keystore-entry-alias test \
  --keystore-entry-password changeit -t ./tmp-<app> -o <app>.apk <app>.xapk
adb install -r <app>.apk
```

Every patch must print `Applied:`. The copy installs as `<package>.morphe`. Device checks: launch with `adb shell monkey -p <pkg> -c android.intent.category.LAUNCHER 1`, screenshot with `adb exec-out screencap -p`, read `adb logcat -d | grep MorpheSort`. Do not bypass a real lock screen: ask the user to unlock. Details and per-app notes are in [DEVELOPMENT.md](DEVELOPMENT.md).

## Release

1. Tests and `patches:build` green, `Diag.ENABLED` false, working tree committed and pushed.
2. `gh workflow run release.yml --ref main`, then `git pull --rebase` (the workflow commits the changelog and lists).
3. Update the **Supported apps** table in `README.md` and `MYNTRA_COMPATIBILITY`-style targets in `shared/Constants.kt` whenever a target version changes.
