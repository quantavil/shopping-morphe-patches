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

None of these apps can sort by *how many* people rated a product. Amazon's "Avg. Customer Review" is a blended ranking and Flipkart's "Popularity" is an opaque heuristic. These patches add a true descending sort by the **number** of ratings or the **average** rating, plus a few filters and a cross-page **Ranked list**.

## Features

- **Most rated / Top rated / Best rated** sort. Ties are broken by the other number. *Best rated* is a Bayesian average, so 5.0 from three ratings does not beat 4.5 from twenty thousand. Unrated products go last and are never treated as 0.
- **4★+ only** filter. A product with no rating is unknown, not "below 4", so it stays.
- **Hide ads**: sponsored products and ad widgets are removed.
- **Ranked list**: one bottom sheet with every product from every page you loaded, with thumbnail, price, rating and rating count. Colour variants of the same style are merged into one row.
- **In the app's own Sort menu**: *Most rated* and *Top rated* appear next to "Price - low to high".
- **Price history**: a trend-line button on every Ranked row opens that product in the [Price History](https://pricehistoryapp.com/) app, with its price chart. Works for all four apps.
- **Block analytics and tracking** (separate patch, Flipkart, Myntra and Meesho): switches off the Firebase Analytics, Crashlytics, Performance, AppsFlyer and Facebook App Events SDKs.
- **Install alongside original**: the patched app is a separate copy (`<App> Morphe`), so your original app and its data stay untouched.

## The Morphe button

On a listing screen a round button sits at the screen edge. Drag it anywhere and it remembers its place. It appears only while a listing has recently loaded, so product pages stay clean. It takes each app's brand colour and follows the app's own light or dark theme.

Tap it for the menu:

| Row | What it does |
|---|---|
| **Sort · off / most / top / best rated** | Cycles the order of every page loaded *after* you tap. |
| **4★+ only** | Hides products rated below 4.0. |
| **Hide ads** | Removes sponsored products. |
| **Ranked list · N** | Opens the Ranked sheet with all N products seen so far. |

Everything starts off and is remembered.

### The Ranked sheet

Each page is sorted as it arrives, so on its own a well-rated item on page 3 can't move above page 1. The Ranked sheet fixes that: it holds every product seen so far, ordered by *Most rated*, *Top rated* or *Best rated* (with the 4★+ filter), and tapping a row opens the product in the app.

- **Clear** starts over. The list also resets after 20 minutes without a new page, and shows at most 300 rows.
- **Amazon** can also **load 5 more result pages** itself (it runs in a WebView, so it fetches with the page's own session).
- **Flipkart, Myntra and Meesho** hold the pages *you scroll to*: their next-page requests carry private cursors that can't be replayed safely. To make each page's sort cover more, Meesho asks for 100 items per page and Myntra for 60 while a sort is on.

The numbers are each app's own; the list is not a verdict on the product.

### Price history

Each Ranked row has a trend-line button. It shares the product link to the **Price History** Android app (`in.pricehistory.app`), which shows the price chart, and its price-drop tracking.

- Without that app installed, the link is copied, the site's page for the store opens (Meesho: the home page), and you paste it into the box.
- On a product page (outside the Ranked sheet) use the app's own **Share** button and pick Price History.
- Price History has no public link format that takes a product, and its site checks requests with a signed header, so the patch hands the link over the app's share target instead of calling the site.
- On Amazon the button works from the second page you open after the patch loads; on the first, it copies the link.

### In each app's Sort menu

| App | Where |
|---|---|
| Amazon India | Filters → **Sort by** |
| Flipkart | **Sort & Filter** → **Sort** tab |
| Myntra | the **Sort** sheet at the bottom |
| Meesho | the **Sort** sheet |

The servers can't sort by rating count, so choosing one loads the app's default order and the page is ranked on the phone. Picking any other sort turns the mode back off. Flipkart caches its Filters page: if the new entries don't show after an update, clear the app's data.

## Supported apps

| | App | Package | Version |
|---|---|---|---|
| <img src="assets/amazon.png" width="32" alt=""> | **Amazon India** | `in.amazon.mShop.android.shopping` | 32.20.2.300 |
| <img src="assets/flipkart.png" width="32" alt=""> | **Flipkart** | `com.flipkart.android` | 9.16 |
| <img src="assets/myntra.jpg" width="32" alt=""> | **Myntra** | `com.myntra.android` | 4.2611.16 |
| <img src="assets/meesho.jpg" width="32" alt=""> | **Meesho** | `com.meesho.supply` | 30.2 |

Amazon Shopping (the global app) is not supported. Original apps ship as split APKs: patch from an `.xapk`, or let Morphe Manager merge them.

## Install

1. Open **Morphe Manager** → **Settings → Patch sources**.
2. Add `https://github.com/quantavil/shopping-morphe-patches` (or tap the badge at the top).
3. Pick the app, enable **Sort by number of ratings**, and build.

### Block analytics and tracking

An optional patch for Flipkart, Myntra and Meesho. It sets the SDKs' own manifest switches (analytics, advertising-ID, Crashlytics and Performance collection, Facebook auto-init and auto-logging) to off, and turns the reporting methods of Firebase Analytics, Crashlytics, AppsFlyer and Facebook App Events into no-ops. SDKs an app does not ship are skipped, so it works across versions. Shopping, sign-in, payments and push notifications are not touched.

- It does not reach an app's own in-house analytics (Flipkart's, for example), and Amazon is not covered because it uses no third-party analytics SDK.
- Crashlytics' native crash handler still loads, but it has collection turned off and uploads nothing.
- Verified on a device: Myntra logs `App measurement disabled via the manifest`.

### Next to the original app

**Install alongside original** is on by default. The copy gets its own package and name, for example **Myntra Morphe** (`com.myntra.android.morphe`), so you never have to uninstall the original (which would erase its data).

- It renames the package, provider authorities and custom permissions, relabels the launcher, and rewrites code and font resources that hard-code the old authorities.
- Options: *Package name suffix* (default `morphe`) and *App name* (default `<App> Morphe`). Every copy installed on one device needs its own suffix.
- Turn it off to replace the original app instead. Don't combine it with Morphe's own "Clone app" patch.
- Push notifications and sign-in options tied to the original package or signature (such as Google sign-in) may not work in the copy.
- Coming from a pre-1.0 build? Those copies used `.sorted` / `<App> Sorted`. They are separate apps: the new copy installs beside them and you can remove the old one.

## How it works

The patches hook each app at the point where a listing arrives, and ship a small Java extension that runs inside the patched app.

| App | Hook |
|---|---|
| **Amazon India** | A WebView `onPageFinished` hook injects a script (`AmazonSortScript`) that reads each result card's rating and count, re-orders the cards, hides sponsored ones, and draws the button, menu and sheet in the page. |
| **Flipkart** | The base mapi Gson converter and the React Native `NetworkCaller` callbacks hand each ATLAS response to `SortByRatingsHelper`, which sorts every product row and drops ad cards and widgets before the app reads it. |
| **Myntra** | The layout engine and the other places Myntra gives listing JSON to React Native are rewritten: `PRODUCT_TILE` / `PRODUCT_TILE_V2` tiles are sorted by `ratingInfo.count` and tiles with an `adLabel` are removed. |
| **Meesho** | The body at the top of Retrofit's `MoshiResponseBodyConverter.convert` is rewritten: `catalogs[]` / `products[]` are sorted by `catalog_reviews_summary.rating_count` and ad catalogs are removed. |

Flipkart, Myntra and Meesho also feed every page that goes by into `RankedStore` (in memory, de-duplicated, bounded) whether or not a toggle is on, so the Ranked sheet is already filled when you open it. The overlay (`SortOverlay`, `RankedPanel`, `OverlayTheme`, `ImageLoader`, `PriceHistory`) is built in code and shared by those three; the ordering rules live in `Ranker`.

## Tested on

Driven end to end on a Motorola edge 50 fusion (Android 16): **Myntra 4.2611.16**, **Flipkart 9.16**, **Meesho 30.2** and **Amazon India 32.20.2.300**, each patched with this bundle and installed next to the original. Earlier versions were checked on a Redmi 3S (Android 13).

Known rough edges:

- The Back key doesn't close the Ranked sheet; tap outside it.
- The button can stay on a product page for up to three minutes after a listing.
- The sheet keeps products from earlier pages, home feed included, until you clear it.
- On Amazon, *Hide ads*, *4★+* and *Load 5 more pages* were not re-checked in 1.0.0.
- The trend-line button was checked on a device in Myntra only; Flipkart, Meesho and Amazon use the same code but Price History's handling of their links was not confirmed.

## Build

```bash
# JDK 17+, the Android SDK, and a GitHub token with read:packages (for the Morphe Gradle plugin)
export ANDROID_HOME=~/Android/Sdk GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token)
./gradlew patches:build                         # → patches/build/libs/patches-<version>.mpp
./gradlew :extensions:extension:testDebugUnitTest
```

Patching an APK, installing it on a phone, verifying it and releasing are covered in **[DEVELOPMENT.md](DEVELOPMENT.md)**.

## License

[GNU General Public License v3.0](LICENSE). The app names and logos belong to their owners and are used here only to say which apps the patches work with. This project is not affiliated with Amazon, Flipkart, Myntra or Meesho.
