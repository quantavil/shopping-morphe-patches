<div align="center">

# Shopping Morphe Patches

**Rank search results by number of ratings, in the shopping apps that don't let you.**

<a href="#supported-apps"><img src="assets/amazon.png" width="72" alt="Amazon India"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/flipkart.png" width="72" alt="Flipkart"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/myntra.jpg" width="72" alt="Myntra"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/meesho.jpg" width="72" alt="Meesho"></a>&nbsp;&nbsp;
<a href="#supported-apps"><img src="assets/pricehistory.png" width="72" alt="Price History"></a>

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
| <img src="assets/pricehistory.png" width="32" alt=""> | **Price History** | `in.pricehistory.app` | 20.4.0 |

Amazon Shopping (global) is not supported. Price History only gets **Block analytics and tracking** and **Bypass Play license check** (without it the patched copy shows "Something went wrong"). Every app ships as split APKs: patch from an `.xapk`, or let Morphe Manager merge them.

## Features

- **Sort by rating count:** *Most rated*, *Top rated*, and *Best rated* (Bayesian average, so 5.0 from three ratings doesn't beat 4.5 from twenty thousand). Unrated products go last.
- **4★+ filter** and **Hide ads**.
- **Ranked / Saved lists:** one sheet with every product seen across pages (thumbnails, price, rating, count; colour variants merged) and a persistent Saved shortlist. Copy either list as JSON, or tap **Load more** to scroll the page for more results.
- **BYOK AI chat:** add a **Google Gemini** or **OpenRouter** key in **Settings**, then ask about `@ranked` or `@saved` in a full-screen chat with clickable product picks (`Best bang for buck`, `Most reliable`, `Compare top 3`).
- **Price History:** the trend-line button (and each row's trend icon) opens [Price History](https://pricehistoryapp.com/) for that product. On a product page, hold the button for **Product Tools**: price history, save, clean link, search rank vs category median, and `✦ AI Verdict`.
- **Block analytics** (Flipkart, Myntra, Meesho, Price History): disables Firebase Analytics, Crashlytics, Performance, AppsFlyer, and Facebook App Events, and switches off the Google ad SDK.
- **Bypass Play license check** (Price History): the patched copy is installed outside Google Play, which the app's licence check rejects.
- **Install alongside original:** a separate `<App> Morphe` copy; your original app and data stay untouched.

## Using it

On listing screens a draggable round button sits at the bottom-right (position is remembered). Tap it for the menu:

| Row | What it does |
|---|---|
| **4★+ only** | Hides products rated below 4.0. |
| **Hide ads** | Drops sponsored cards and ad carousels. |
| **Ranked list · N** | Opens the cross-page Ranked sheet. |
| **Saved list · M** | Opens your Saved shortlist. |
| **Settings** | API key, model, and response style. |

On a product page the button becomes a trend line: tap for price history, hold for Product Tools.

Pages are sorted as they arrive. Sheets close with Back, dragging down, or tapping outside; they stay above the keyboard at any height.

- **Flipkart, Myntra, Meesho:** keeps up to 3,000 products across pages and resets after 20 minutes without a new listing. While a sort is on, Meesho requests 100 items per page and Myntra 60.
- **Amazon India:** collects products per search query, shows the top 300, and can **Load 5 pages** using the page's own session.

Price History opens in the Price History Android app (`in.pricehistory.app`); without it, the link is copied and the matching `pricehistoryapp.com` page opens.

The patch also adds **Most rated** / **Top rated** (and **Best rated** on Amazon) to each app's own Sort menu: Amazon *Filters → Sort by*, Flipkart *Sort & Filter → Sort*, Myntra and Meesho *Sort* sheet. Picking another sort turns ours off. If Flipkart's cached Filters page hides the new entries after an update, clear the app's data.

## Install

1. Open **Morphe Manager** → **Settings → Patch sources** and add `https://github.com/quantavil/shopping-morphe-patches` (or tap the badge above).
2. Select the app, enable **Sort by number of ratings** (and optionally **Block analytics and tracking**), and patch from its `.xapk`.

### Optional patches

- **Block analytics and tracking** (Flipkart, Myntra, Meesho, Price History): removes advertising-ID permissions and the AdMob start-up provider, disables third-party SDK manifest flags and turns reporting methods of Firebase Analytics, Crashlytics, AppsFlyer, and Facebook App Events into no-ops. Shopping, sign-in, payments, and push notifications are untouched. First-party in-house telemetry is not covered.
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

Motorola edge 50 fusion (Android 16) with **Amazon India 32.20.2.300**, **Flipkart 9.16**, **Myntra 4.2611.16**, and **Meesho 30.2**, installed alongside the originals.

Known gaps: the keyboard-aware sheets were verified end to end on Flipkart only; live AI calls and Amazon/Myntra/Meesho visual checks are left for manual confirmation. On Amazon, *Hide ads*, *4★+*, and *Load 5 pages* were not re-checked after 1.0.0.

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
