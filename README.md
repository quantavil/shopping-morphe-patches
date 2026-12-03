<div align="center">

# Shopping Morphe Patches

**Rank search results by number of ratings, in the shopping apps that don't let you.**

<a href="#supported-apps"><img src="assets/amazon.png" width="72" alt="Amazon India"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/flipkart.png" width="72" alt="Flipkart"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/myntra.jpg" width="72" alt="Myntra"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/meesho.jpg" width="72" alt="Meesho"></a>

[![Add to Morphe](add-to-morphe.svg)](https://morphe.software/add-source?github=quantavil/shopping-morphe-patches)

[![Release](https://img.shields.io/github/v/release/quantavil/shopping-morphe-patches?style=flat-square)](https://github.com/quantavil/shopping-morphe-patches/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-blue?style=flat-square)](LICENSE)

</div>

---

## Supported apps

| | App | Package | Version |
|---|---|---|---|
| <img src="assets/amazon.png" width="32" alt=""> | **Amazon India** | `in.amazon.mShop.android.shopping` | 32.20.2.300 |
| <img src="assets/flipkart.png" width="32" alt=""> | **Flipkart** | `com.flipkart.android` | 9.16 |
| <img src="assets/myntra.jpg" width="32" alt=""> | **Myntra** | `com.myntra.android` | 4.2611.16 |
| <img src="assets/meesho.jpg" width="32" alt=""> | **Meesho** | `com.meesho.supply` | 30.2 |

Amazon Shopping (global) is not supported. All four apps ship as split APKs: patch from an `.xapk`, or let Morphe Manager merge them.

## Features

- **Sort by rating count:** *Most rated*, *Top rated*, and *Best rated* (Bayesian average, so 5.0 from three ratings doesn't beat 4.5 from twenty thousand). Unrated products go last.
- **4★+ filter:** hides items rated below 4.0 while keeping unrated ones.
- **Hide ads:** removes sponsored products and ad widgets.
- **Ranked list:** one sheet holding every product seen across pages with thumbnails, prices, ratings, counts, and a dustbin clear button. Colour variants are merged.
- **Saved list:** bookmark products from any Ranked row or product page into a persistent cross-session shortlist.
- **BYOK AI shopping assistant:** bring your own **Google Gemini** or **OpenRouter** API key in **Settings** (fetches live available models). Ask questions in a full-screen AI chat with clickable product picks (`Best bang for buck`, `Most reliable`, `Compare top 3`), category-median review baselines, and on-page PDP specs/description context.
- **Product Tools card & Price history:** tap the trend-line floating button (or any row's trend icon) to open [Price History](https://pricehistoryapp.com/), or hold the button on a product page for `Open Price History ↗`, `Save item`, `Clean link`, search rank vs category median, and `✦ AI Verdict`.
- **Floating button:** sits at the bottom-right by default, is draggable, remembers its position, and adapts to each app's brand colour and light/dark theme.
- **Block analytics** (Flipkart, Myntra, Meesho): disables Firebase Analytics, Crashlytics, Performance, AppsFlyer, and Facebook App Events.
- **Install alongside original:** builds a separate copy (`<App> Morphe`) so your original app and data stay untouched.

## Using it

### The floating button

On listing screens, a round sort button sits at the bottom-right of the screen (drag anywhere to reposition). Tap it for the menu:

| Row | What it does |
|---|---|
| **4★+ only** | Hides products rated below 4.0. |
| **Hide ads** | Drops sponsored cards and ad carousels. |
| **Ranked list · N** | Opens the cross-page Ranked sheet. |
| **Saved list · M** | Opens your persistent Saved shortlist. |
| **Settings** | Configures your Gemini / OpenRouter API key, live-fetched model, and response style. |

**On a product page, the button turns into a trend line.** Tap it to open that product's price history, or press and hold to open the centered **Product Tools** card (`Open Price History ↗`, `Save item`, `Clean link`, search rank, and `✦ AI Verdict`). Back restores the listing button.

### The Ranked & Saved sheets

Each page is sorted as it arrives, so a popular item on page 3 cannot jump above page 1 on its own. The Ranked sheet collects every organic product seen so far into one list, lets you bookmark items into **Saved**, and includes a bottom AI dock:

- **AI Chat mode:** tapping a preset chip (such as **Best bang for buck**) or sending a prompt switches the sheet into a full-screen **✦ AI Chat** with `←` to return to the list and clickable product cards under each recommendation.
- **Flipkart, Myntra, and Meesho:** keeps up to 3,000 products in memory across pages, resets after 20 minutes without a new listing, and closes with Back, dragging down, or tapping outside. While a sort is on, Meesho requests 100 items per page and Myntra requests 60.
- **Amazon India:** collects products per search query, shows the top 300 rows, and can **Load 5 pages** directly using the page's own session. Close it with `✕`, dragging the header down, or tapping the dimmed backdrop.

### Price history

Tapping a trend-line button shares the product link to the **Price History** Android app (`in.pricehistory.app`). If that app isn't installed, the link is copied to your clipboard and the matching store page opens on `pricehistoryapp.com` (Meesho: home page).

- On Amazon's first page load after the patch initializes, the native share bridge isn't attached yet, so it copies the link and opens the site; from the second page onward it opens the Price History app directly.

### Native Sort menus

The patch also adds **Most rated** and **Top rated** (and **Best rated** on Amazon) to each app's own Sort menu:

| App | Where |
|---|---|
| Amazon India | Filters → **Sort by** |
| Flipkart | **Sort & Filter** → **Sort** tab |
| Myntra | Bottom **Sort** sheet |
| Meesho | **Sort** sheet |

Picking another sort turns our mode back off. If Flipkart's cached Filters page hides the new entries after an update, clear the app's data.

## Install

1. Open **Morphe Manager** → **Settings → Patch sources** and add `https://github.com/quantavil/shopping-morphe-patches` (or tap the badge above).
2. Select the app, enable **Sort by number of ratings** (and optionally **Block analytics and tracking**), and patch from its `.xapk`.

### Optional patches

- **Block analytics and tracking** (Flipkart, Myntra, Meesho): disables third-party SDK manifest flags and turns reporting methods of Firebase Analytics, Crashlytics, AppsFlyer, and Facebook App Events into no-ops. Shopping, sign-in, payments, and push notifications are untouched. First-party in-house telemetry is not covered.
- **Install alongside original** (on by default): renames the package (`<package>.morphe`), launcher label (`<App> Morphe`), authorities, permissions, and font provider references. Don't combine with Morphe's built-in "Clone app" patch; push notifications and signature-locked sign-ins (like Google Sign-In) may not work in the renamed copy.

## How it works

| App | Mechanism |
|---|---|
| **Amazon India** | `onPageFinished` / `onFragmentPostShown` injects `AmazonSortScript` into the WebView to sort/filter DOM cards and render the UI. |
| **Flipkart** | Hooks the mapi Gson converter and React Native `NetworkCaller` callbacks; `SortByRatingsHelper` rewrites ATLAS `slots` before parsing. |
| **Myntra** | Hooks `LayoutEngineModule`, `APIRequest`, and `BlobModule`; `MyntraListing` rewrites `PRODUCT_TILE` / `PRODUCT_TILE_V2` payloads. |
| **Meesho** | Hooks Retrofit's `MoshiResponseBodyConverter` and `CatalogsRequestBody`; `MeeshoListing` rewrites search/catalog responses. |

Flipkart, Myntra, and Meesho share one programmatic Android view layer (`SortOverlay`, `RankedPanel`, `SettingsSheet`, `PdpToolsSheet`, `OverlayTheme`, `ImageLoader`, `PriceHistory`, `ProductPage`, `Ranker`, `SavedStore`, `AiSettings`, `AiClient`) with zero bundled resources.

## Tested on

Driven on a Motorola edge 50 fusion (Android 16) across **Amazon India 32.20.2.300**, **Flipkart 9.16**, **Myntra 4.2611.16**, and **Meesho 30.2**, installed alongside the originals.

Known rough edges:
- On Amazon, *Hide ads*, *4★+*, and *Load 5 pages* were not re-checked after 1.0.0; the Ranked sheet is closed via `✕`, drag-down, or backdrop tap rather than Back.
- The product-page trend line, Saved list, Settings sheet, and PDP Product Tools hold card were verified end to end on device for Flipkart; live BYOK AI calls and Amazon/Myntra/Meesho visual checks are left for manual confirmation on device.

## Build

```bash
# JDK 17+, Android SDK, and a GitHub token with read:packages
export ANDROID_HOME=~/Android/Sdk GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token)
./gradlew :extensions:extension:testDebugUnitTest
./gradlew patches:build
```

See **[DEVELOPMENT.md](DEVELOPMENT.md)** for patching, device verification, debugging, and release steps.

## License

[GNU General Public License v3.0](LICENSE). App names and logos belong to their respective owners and are used only to identify supported targets.
