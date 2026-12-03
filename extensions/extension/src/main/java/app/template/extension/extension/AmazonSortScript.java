package app.template.extension.extension;

/**
 * Page script injected into Amazon's WebView.
 *
 * <p>Safe to evaluate any number of times per page: the first evaluation
 * installs the UI and a MutationObserver, later ones only trigger a refresh.
 * It stays idle on pages without search result cards.
 *
 * <ul>
 *   <li>One small round button (drag it anywhere; it remembers where) opens a menu with
 *       these. "Sort" cycles off / "Most rated" / "Top rated". Most rated orders every
 *       loaded organic result by number of ratings (ties: higher average), Top
 *       rated by average rating (ties: more ratings), across all infinite-scroll
 *       chunks, and keeps doing so as new results stream in. Sponsored cards keep
 *       their slots; products with no number to sort by go last.</li>
 *   <li>"4&#9733;+" hides products rated below 4. Unrated ones are unknown, not
 *       "below 4", so they stay.</li>
 *   <li>"Hide ads" hides sponsored results, including ones loaded later.</li>
 *   <li>"Ranked (N)" opens a list of every product seen so far, across pages, in
 *       either order; "Load 5 more pages" fetches the following result pages with
 *       the page's own session (same origin) and adds them, so the ranking is not
 *       limited to what has been scrolled. Each row opens the product, and its chart button
 *       opens the product's price history in Price History.</li>
 *   <li>The toggles are remembered, so the next search is sorted / cleaned as
 *       soon as it renders.</li>
 * </ul>
 *
 * <p>Note: this is a Java text block, so every JS backslash is doubled.
 */
final class AmazonSortScript {

    private AmazonSortScript() {}

    static final String JS = """
(function () {
  'use strict';
  if (window.__morpheSort) { window.__morpheSort.refresh(); return; }

  var MODE_KEY = 'morphe.sortMode', LEGACY_SORT_KEY = 'morphe.sortByRatings';
  var FOUR_KEY = 'morphe.minFour', ADS_KEY = 'morphe.hideAds';
  var FAB_ID = 'morphe-fab', MENU_ID = 'morphe-menu', TOAST = 'morphe-toast', POS_KEY = 'morphe.fabPos';
  var PANEL = 'morphe-ranked-panel';
  var ORDER = 'data-morphe-order', HIDDEN = 'data-morphe-ad', LOW = 'data-morphe-low';
  var COUNT_RE = /([0-9][0-9,]*(?:[.][0-9]+)?) ?([kKmM])?/;
  var LABELLED_RE = /([0-9][0-9,.]* ?[kKmM]?) ?(?:global )?(?:ratings?|reviews?)/i;
  var BARE_RE = /^[(]? ?([0-9][0-9,.]* ?[kKmM]?) ?[)]?$/;
  // Mobile cards render "4.3 4.3 out of 5 stars. 4,962₹1,499" - the count
  // follows the stars, optionally in brackets and after a repeated score.
  var AFTER_STARS_RE = /out of 5 stars[.]? ?(?:[0-5][.][0-9] ?)?[(]? ?([0-9][0-9,]*(?:[.][0-9]+)? ?[kKmM]?)/i;
  var STARS_RE = /([0-5](?:[.][0-9]+)?) out of 5/i;
  var MIN_RATING = 4;
  var PAGE_CAP = 5;       // pages fetched per "load more" press

  var seq = 0, timer = null, observer = null;
  var cache = new WeakMap();
  var store = new Map();  // asin -> product, across every page seen or fetched

  function pref(key) { try { return localStorage.getItem(key) === '1'; } catch (e) { return false; } }
  function setPref(key, on) { try { localStorage.setItem(key, on ? '1' : '0'); } catch (e) {} }
  function loadMode() {
    try {
      var m = localStorage.getItem(MODE_KEY);
      if (m === 'off' || m === 'count' || m === 'rating') return m;
      return localStorage.getItem(LEGACY_SORT_KEY) === '1' ? 'count' : 'off';
    } catch (e) { return 'off'; }
  }
  function saveMode(m) { try { localStorage.setItem(MODE_KEY, m); } catch (e) {} }
  var state = { mode: loadMode(), four: pref(FOUR_KEY), ads: pref(ADS_KEY) };
  var panel = { mode: state.mode === 'rating' ? 'rating' : 'count', four: state.four, scanned: 0, scanning: false, note: '', top: true };
  var lastQuery = null;

  function text(el) {
    return String((el && el.textContent) || '').replace(/[\\s ]+/g, ' ').trim();
  }

  function parseCount(s) {
    var m = String(s || '').match(COUNT_RE);
    if (!m) return -1;
    var n = parseFloat(m[1].replace(/,/g, ''));
    if (!isFinite(n) || n <= 0) return -1;
    if (m[2]) n *= /k/i.test(m[2]) ? 1e3 : 1e6;
    return Math.round(n);
  }

  function readCount(card) {
    var i, m;
    var labelled = card.querySelectorAll('[aria-label]');
    for (i = 0; i < labelled.length; i++) {
      m = (labelled[i].getAttribute('aria-label') || '').match(LABELLED_RE);
      if (m) return parseCount(m[1]);
    }
    var holders = card.querySelectorAll('a[href*="customerReviews"], .s-underline-text');
    for (i = 0; i < holders.length; i++) {
      m = text(holders[i]).match(BARE_RE);
      if (m) return parseCount(m[1]);
    }
    var t = text(card);
    m = t.match(LABELLED_RE) || t.match(AFTER_STARS_RE);
    return m ? parseCount(m[1]) : -1;
  }

  // Average rating from "4.3 out of 5 stars"; -1 when the card shows none.
  function readRating(card) {
    var labelled = card.querySelectorAll('[aria-label]');
    for (var i = 0; i < labelled.length; i++) {
      var m = (labelled[i].getAttribute('aria-label') || '').match(STARS_RE);
      if (m) { var v = parseFloat(m[1]); if (v > 0 && v <= 5) return v; }
    }
    var t = text(card).match(STARS_RE);
    if (t) { var w = parseFloat(t[1]); if (w > 0 && w <= 5) return w; }
    return -1;
  }

  function isSponsored(card) {
    var h = String(card.className || '') + ' ' + (card.getAttribute('data-component-type') || '')
      + ' ' + (card.getAttribute('cel_widget_id') || '') + ' ' + (card.getAttribute('data-cel-widget') || '');
    if (/AdHolder|sponsored|sbv-ad|s-widget-sponsored/i.test(h)) return true;
    if (card.querySelector('.puis-sponsored-label-text, .s-sponsored-label-text, '
        + '.puis-sponsored-label-info-icon, [data-ad-feedback], [aria-label="Sponsored"]')) return true;
    return /^Sponsored/.test(text(card).slice(0, 40));
  }

  // Cards whose rating block has not rendered yet are re-read on later
  // passes (up to 5 times) instead of being stuck at "no ratings".
  function info(card) {
    var c = cache.get(card);
    if (!c) { c = { ad: isSponsored(card), n: -1, r: -1, tries: 0 }; cache.set(card, c); }
    if ((c.n < 0 || c.r < 0) && c.tries < 5) {
      c.tries++;
      if (c.n < 0) c.n = readCount(card);
      if (c.r < 0) c.r = readRating(card);
    }
    return c;
  }

  function cardList(root) {
    var list = root.querySelectorAll('[data-component-type="s-search-result"]');
    if (!list.length) {
      list = root.querySelectorAll('.s-main-slot > [data-asin]:not([data-asin=""]), '
        + '.s-search-results > [data-asin]:not([data-asin=""])');
    }
    return list;
  }

  function findCards() {
    var list = cardList(document);
    var out = [];
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      if (!el.parentNode || !el.parentElement) continue;
      // Skip cards nested in another result or inside a carousel widget:
      // only the main list is sorted, so nothing swaps into a carousel slot.
      if (el.parentElement.closest('[data-component-type="s-search-result"], .s-widget')) continue;
      if (!el.hasAttribute(ORDER)) el.setAttribute(ORDER, String(seq++));
      out.push(el);
    }
    return out;
  }

  // Amazon lazy-loads: the live src can be a grey placeholder while the real picture sits in
  // data-src or srcset. A real product image lives under /images/I/.
  function thumbnail(card) {
    var imgs = card.querySelectorAll('img'), fallback = '';
    for (var i = 0; i < imgs.length; i++) {
      var im = imgs[i], srcs = [im.getAttribute('data-src'), im.getAttribute('data-a-hires'),
        im.currentSrc, im.getAttribute('src')];
      var set = im.getAttribute('srcset');
      if (set) srcs.push(set.split(',')[0].trim().split(' ')[0]);
      for (var j = 0; j < srcs.length; j++) {
        var u = srcs[j] || '';
        if (!u || u.indexOf('data:') === 0) continue;
        try { u = new URL(u, location.href).href; } catch (e) { continue; }
        if (u.indexOf('http') !== 0) continue;
        if (u.indexOf('/images/I/') >= 0) return u;
        if (!fallback && !/pixel|transparent|grey|gif$/i.test(u)) fallback = u;
      }
    }
    return fallback;
  }

  // Everything the page says about a card, for the ranked list.
  function describe(card) {
    var asin = card.getAttribute('data-asin') || '';
    if (!asin) return null;
    var heads = card.querySelectorAll('h2'), parts = [];
    for (var i = 0; i < heads.length; i++) { var t = text(heads[i]); if (t) parts.push(t); }
    var price = text(card.querySelector('.a-price .a-offscreen')).replace(/[^0-9.]/g, '');
    var c = info(card);
    // The thumbnail: the live image's current source, or the markup's own for fetched pages.
    var img = thumbnail(card);
    return { id: asin, title: parts.join(' ') || 'Product', price: parseFloat(price) || -1,
      r: c.r, n: c.n, url: '/dp/' + asin, img: img };
  }

  function remember(card) {
    if (info(card).ad) return;
    var p = describe(card);
    if (!p) return;
    var old = store.get(p.id);
    if (!old || (old.r < 0 && p.r > 0) || (old.n < 0 && p.n > 0) || (!old.img && p.img)) store.set(p.id, p);
  }

  // Higher first; unknown (-1) last. Count mode ties go to the higher average, rating mode to more ratings.
  function cmp(mode, a, b) {
    var a1 = mode === 'rating' ? a.r : a.n, b1 = mode === 'rating' ? b.r : b.n;
    var a2 = mode === 'rating' ? a.n : a.r, b2 = mode === 'rating' ? b.n : b.r;
    return (b1 - a1) || (b2 - a2);
  }

  function isLow(r) { return r > 0 && r < MIN_RATING; }

  // Hides organic cards rated below 4 (unrated ones are unknown, not "below 4", and stay).
  function applyMinRating(cards, on) {
    var hidden = 0;
    cards.forEach(function (c) {
      var low = on && !info(c).ad && isLow(info(c).r);
      if (low) {
        if (!c.hasAttribute(LOW)) { c.setAttribute(LOW, '1'); c.style.setProperty('display', 'none', 'important'); }
        hidden++;
      } else if (c.hasAttribute(LOW)) {
        c.removeAttribute(LOW);
        if (!c.hasAttribute(HIDDEN)) c.style.removeProperty('display');
      }
    });
    return hidden;
  }

  // Sorts the organic cards globally. Each card is dropped into one of the
  // slots the organic cards occupied before, so ads, headers and chunk
  // containers stay exactly where the page put them.
  function arrange(cards, mode) {
    var organic = cards.filter(function (c) { return !info(c).ad && !c.hasAttribute(LOW); });
    if (organic.length < 2) return organic.length;
    var items = organic.map(function (c) {
      var i = info(c);
      return { el: c, n: i.n, r: i.r, o: +c.getAttribute(ORDER) };
    });
    items.sort(function (a, b) { return (mode === 'off' ? 0 : cmp(mode, a, b)) || (a.o - b.o); });
    var same = true;
    for (var i = 0; i < items.length && same; i++) same = items[i].el === organic[i];
    if (same) return organic.length;
    var marks = organic.map(function (c) {
      var m = document.createComment('morphe');
      c.parentNode.insertBefore(m, c);
      return m;
    });
    items.forEach(function (it, idx) { marks[idx].parentNode.insertBefore(it.el, marks[idx]); });
    marks.forEach(function (m) { m.parentNode.removeChild(m); });
    return organic.length;
  }

  // Sponsored carousels: a .s-widget whose header carries the sponsored label.
  function adWidgets() {
    var out = [], labels = document.querySelectorAll('.s-widget-sponsored-label-text');
    for (var i = 0; i < labels.length; i++) {
      var w = labels[i].closest('.s-widget');
      if (w && out.indexOf(w) < 0) out.push(w);
    }
    // Sponsored-brand / sponsored-video banners sit outside the results list
    // (data-cel-widget="sb-..." / "sbv-..."); hide the outermost one.
    var sb = document.querySelectorAll('[data-cel-widget^="sb-"], [data-cel-widget^="sbv-"]');
    for (var j = 0; j < sb.length; j++) {
      var outer = sb[j].parentElement && sb[j].parentElement.closest('[data-cel-widget^="sb-"], [data-cel-widget^="sbv-"]');
      if (!outer && out.indexOf(sb[j]) < 0) out.push(sb[j]);
    }
    return out;
  }

  function setAdsHidden(cards, hide) {
    var n = 0;
    var shown = document.querySelectorAll('[' + HIDDEN + '="w"]');
    for (var s = 0; s < shown.length; s++) {
      if (!hide) { shown[s].removeAttribute(HIDDEN); shown[s].style.removeProperty('display'); }
    }
    if (hide) {
      adWidgets().forEach(function (w) {
        if (w.getAttribute(HIDDEN) !== 'w') { w.setAttribute(HIDDEN, 'w'); w.style.setProperty('display', 'none', 'important'); }
        n++;
      });
    }
    cards.forEach(function (c) {
      if (hide && info(c).ad) {
        if (!c.hasAttribute(HIDDEN)) { c.setAttribute(HIDDEN, '1'); c.style.setProperty('display', 'none', 'important'); }
        n++;
      } else if (!hide && c.hasAttribute(HIDDEN)) {
        c.removeAttribute(HIDDEN);
        if (!c.hasAttribute(LOW)) c.style.removeProperty('display');
      }
    });
    return n;
  }

  function nextMode(m) { return m === 'off' ? 'count' : (m === 'count' ? 'rating' : 'off'); }

  /* ------------------------------------------------------------------ look */

  var FONT = 'system-ui,-apple-system,Roboto,"Segoe UI",sans-serif';
  var FAB_SIZE = 48, EDGE = 8, MENU_MS = 7000;
  var ui = { fab: null, menu: null, rows: null, timer: null, dragging: false, product: null };

  function el(tag, css, txt) {
    var e = document.createElement(tag);
    if (css) e.style.cssText = css;
    if (txt != null) e.textContent = txt;
    return e;
  }
  function tap(node, fn) {
    node.addEventListener('click', function (e) { e.preventDefault(); e.stopPropagation(); fn(e); });
  }

  // The trend-line glyph, drawn as a vector.
  function trendSvg(color, size) {
    var NS = 'http://www.w3.org/2000/svg';
    var svg = document.createElementNS(NS, 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('width', size);
    svg.setAttribute('height', size);
    var line = document.createElementNS(NS, 'path');
    line.setAttribute('d', 'M3 17l6-6 4 3 8-8M15 6h6v6');
    line.setAttribute('fill', 'none');
    line.setAttribute('stroke', color);
    line.setAttribute('stroke-width', '2');
    line.setAttribute('stroke-linecap', 'round');
    line.setAttribute('stroke-linejoin', 'round');
    svg.appendChild(line);
    return svg;
  }

  // '/dp/<ASIN>' when the page is a product page, else null.
  function productPath() {
    var m = /\\/(?:dp|gp\\/product)\\/([A-Z0-9]{10})(?:[\\/?]|$)/i.exec(location.pathname);
    return m ? '/dp/' + m[1].toUpperCase() : null;
  }

  // Light or dark follows the page the way the app does, not the phone's night mode.
  function pageIsDark() {
    try {
      var nodes = [document.body, document.documentElement];
      for (var i = 0; i < nodes.length; i++) {
        if (!nodes[i]) continue;
        var m = getComputedStyle(nodes[i]).backgroundColor.match(/[0-9.]+/g);
        if (m && m.length >= 3 && (m.length < 4 || parseFloat(m[3]) > 0.5)) {
          return (0.299 * m[0] + 0.587 * m[1] + 0.114 * m[2]) / 255 < 0.5;
        }
      }
    } catch (e) {}
    return false;
  }

  function colors() {
    var d = pageIsDark();
    return {
      dark: d, accent: '#067D62', onAccent: '#FFFFFF',
      surface: d ? '#1F2125' : '#FFFFFF', onSurface: d ? '#ECEFF1' : '#1F2328',
      subtle: d ? '#9AA3AD' : '#68717B', chip: d ? '#2C2F35' : '#F0F2F4',
      stroke: d ? 'rgba(255,255,255,.2)' : 'rgba(0,0,0,.12)'
    };
  }

  function toast(msg) {
    var c = colors(), t = document.getElementById(TOAST);
    if (!t) { t = el('div'); t.id = TOAST; document.documentElement.appendChild(t); }
    t.style.cssText = 'position:fixed;left:50%;bottom:96px;transform:translateX(-50%);max-width:80%;'
      + 'z-index:2147483647;padding:10px 16px;border-radius:20px;text-align:center;pointer-events:none;'
      + 'font:13px ' + FONT + ';background:' + (c.dark ? '#ECEFF1' : '#323232') + ';color:' + (c.dark ? '#1F2328' : '#fff');
    t.textContent = msg;
    clearTimeout(t._h);
    t._h = setTimeout(function () { t.style.display = 'none'; }, 2200);
  }

  /* ------------------------------------------------------------------ floating button + menu */

  function loadPos() {
    try {
      var p = JSON.parse(localStorage.getItem(POS_KEY));
      if (p && isFinite(p.x) && isFinite(p.y)) return p;
    } catch (e) {}
    return null;
  }

  function place() {
    var f = ui.fab;
    if (!f) return;
    var w = window.innerWidth, h = window.innerHeight, p = loadPos(), x, y;
    if (p) { x = p.x * Math.max(1, w - FAB_SIZE); y = p.y * Math.max(1, h - FAB_SIZE); }
    else { x = w - FAB_SIZE - EDGE; y = h - FAB_SIZE - 150; }
    f.style.left = Math.max(0, Math.min(w - FAB_SIZE, x)) + 'px';
    f.style.top = Math.max(0, Math.min(h - FAB_SIZE, y)) + 'px';
  }

  function menuOpen() { return !!ui.menu && ui.menu.style.display === 'block'; }
  function closeMenu() { clearTimeout(ui.timer); if (ui.menu) ui.menu.style.display = 'none'; }

  // The menu opens above or below the button, toward the side that has room.
  function positionMenu() {
    var f = ui.fab, m = ui.menu, gap = 8, w = window.innerWidth, h = window.innerHeight;
    var fx = parseFloat(f.style.left) || 0, fy = parseFloat(f.style.top) || 0;
    var mw = m.offsetWidth, mh = m.offsetHeight;
    var right = fx + FAB_SIZE / 2 > w / 2, low = fy + FAB_SIZE / 2 > h / 2;
    var mx = right ? fx + FAB_SIZE - mw : fx, my = low ? fy - mh - gap : fy + FAB_SIZE + gap;
    m.style.left = Math.max(gap, Math.min(w - mw - gap, mx)) + 'px';
    m.style.top = Math.max(gap, Math.min(h - mh - gap, my)) + 'px';
  }

  function openMenu() {
    if (!ui.menu) return;
    ui.menu.style.display = 'block';
    positionMenu();
    clearTimeout(ui.timer);
    ui.timer = setTimeout(closeMenu, MENU_MS);
  }

  // Tap opens the menu; dragging moves the button and remembers where it was left.
  function attachDrag(f) {
    var down = null, moved = false, SLOP = 8;
    f.addEventListener('pointerdown', function (e) {
      down = { x: e.clientX, y: e.clientY, l: parseFloat(f.style.left) || 0, t: parseFloat(f.style.top) || 0 };
      moved = false;
      try { f.setPointerCapture(e.pointerId); } catch (x) {}
    });
    f.addEventListener('pointermove', function (e) {
      if (!down) return;
      var dx = e.clientX - down.x, dy = e.clientY - down.y;
      if (!moved && Math.sqrt(dx * dx + dy * dy) > SLOP) { moved = true; ui.dragging = true; closeMenu(); }
      if (!moved) return;
      f.style.left = Math.max(0, Math.min(window.innerWidth - FAB_SIZE, down.l + dx)) + 'px';
      f.style.top = Math.max(0, Math.min(window.innerHeight - FAB_SIZE, down.t + dy)) + 'px';
    });
    function up() {
      if (!down) return;
      down = null;
      if (moved) {
        try {
          localStorage.setItem(POS_KEY, JSON.stringify({
            x: (parseFloat(f.style.left) || 0) / Math.max(1, window.innerWidth - FAB_SIZE),
            y: (parseFloat(f.style.top) || 0) / Math.max(1, window.innerHeight - FAB_SIZE) }));
        } catch (x) {}
      } else if (ui.product) priceHistory(ui.product);
      else if (menuOpen()) closeMenu(); else openMenu();
      ui.dragging = false;
    }
    f.addEventListener('pointerup', up);
    f.addEventListener('pointercancel', function () { down = null; ui.dragging = false; });
    f.addEventListener('click', function (e) { e.preventDefault(); e.stopPropagation(); });
  }

  function menuRow(menu, fn) {
    var r = el('div', 'display:flex;align-items:center;min-height:48px;padding:0 18px;white-space:nowrap;'
      + 'cursor:pointer;-webkit-tap-highlight-color:transparent;font:14px ' + FONT);
    tap(r, fn);
    menu.appendChild(r);
    return r;
  }

  function setRow(r, c, active, label) {
    r.textContent = active ? label + '  ✓' : label;
    r.style.color = active ? c.accent : c.onSurface;
    r.style.fontWeight = active ? '700' : '400';
  }

  function ensureUi() {
    if (ui.fab && ui.fab.isConnected && ui.menu && ui.menu.isConnected) return;
    [FAB_ID, MENU_ID].forEach(function (id) {
      var old = document.getElementById(id);
      if (old && old.parentNode) old.parentNode.removeChild(old);
    });
    var f = el('div', 'position:fixed;z-index:2147483646;width:' + FAB_SIZE + 'px;height:' + FAB_SIZE + 'px;'
      + 'border-radius:50%;box-shadow:0 2px 8px rgba(0,0,0,.3);display:flex;align-items:center;justify-content:center;'
      + 'touch-action:none;-webkit-user-select:none;user-select:none;cursor:pointer;-webkit-tap-highlight-color:transparent');
    f.id = FAB_ID;
    f.setAttribute('role', 'button');
    f.setAttribute('aria-label', 'Sort and filter');
    var glyph = el('div', 'display:flex;flex-direction:column;gap:4.5px;width:18px');
    f._bars = [18, 13, 8].map(function (w) {
      var b = el('div', 'height:2.5px;border-radius:2px');
      b.style.width = w + 'px';
      glyph.appendChild(b);
      return b;
    });
    f.appendChild(glyph);
    f._glyph = glyph;
    f._trend = trendSvg('#067D62', 24);
    f._trend.style.display = 'none';
    f.appendChild(f._trend);
    f._dot = el('div', 'position:absolute;top:4px;right:4px;width:13px;height:13px;border-radius:50%;'
      + 'box-sizing:border-box;display:none');
    f.appendChild(f._dot);
    attachDrag(f);

    var m = el('div', 'position:fixed;z-index:2147483646;display:none;min-width:210px;border-radius:16px;'
      + 'overflow:hidden;box-shadow:0 4px 18px rgba(0,0,0,.3)');
    m.id = MENU_ID;
    ui.rows = {
      sort: menuRow(m, function () {
        state.mode = nextMode(state.mode); saveMode(state.mode);
        if (state.mode !== 'off') panel.mode = state.mode;
        toast(state.mode === 'count' ? 'Most rated: sorted by number of ratings'
          : state.mode === 'rating' ? 'Top rated: sorted by average rating' : 'Sorting: off');
        refresh();
      }),
      four: menuRow(m, function () {
        state.four = !state.four; setPref(FOUR_KEY, state.four);
        toast(state.four ? '4★+: products rated below 4 are hidden' : '4★+: off');
        refresh();
      }),
      ads: menuRow(m, function () {
        state.ads = !state.ads; setPref(ADS_KEY, state.ads);
        toast(state.ads ? 'Ads: hidden' : 'Ads: shown again');
        refresh();
      }),
      ranked: menuRow(m, function () { closeMenu(); togglePanel(); })
    };
    document.documentElement.appendChild(f);
    document.documentElement.appendChild(m);
    ui.fab = f; ui.menu = m;
    place();
  }

  function render(cards, sorted, hidden, low) {
    ui.product = productPath();
    var show = cards.length >= 2 || !!ui.product;
    ensureUi();
    var c = colors(), f = ui.fab, m = ui.menu;
    var active = state.mode !== 'off' || state.four || state.ads;
    f.style.display = show ? 'flex' : 'none';
    if (!show || ui.product) closeMenu();
    // On a product page the button is the price-history shortcut; elsewhere it is the sort button.
    f._glyph.style.display = ui.product ? 'none' : 'flex';
    f._trend.style.display = ui.product ? 'block' : 'none';
    f.setAttribute('aria-label', ui.product ? 'Price history' : 'Sort and filter');
    f.style.background = c.surface;
    // A ring in the brand colour, so a white button does not vanish on a white page.
    f.style.border = '2px solid ' + c.accent;
    f._bars.forEach(function (b) { b.style.background = active ? c.accent : c.onSurface; });
    f._dot.style.display = active && !ui.product ? 'block' : 'none';
    f._dot.style.background = c.accent;
    f._dot.style.border = '2px solid ' + c.surface;
    m.style.background = c.surface;
    m.style.border = '1px solid ' + c.stroke;
    setRow(ui.rows.sort, c, state.mode !== 'off',
      (state.mode === 'count' ? 'Sort · most rated' : state.mode === 'rating' ? 'Sort · top rated' : 'Sort · off')
      + (state.mode !== 'off' ? ' (' + sorted + ')' : ''));
    setRow(ui.rows.four, c, state.four, state.four ? '4★+ only (' + low + ' hidden)' : '4★+ only');
    setRow(ui.rows.ads, c, state.ads, state.ads ? 'Ads hidden (' + hidden + ')' : 'Hide ads');
    setRow(ui.rows.ranked, c, false, 'Ranked list · ' + store.size);
    if (!ui.dragging) place();
    if (menuOpen()) positionMenu();
  }

  /* ------------------------------------------------------------------ ranked list */

  function fmt(n) { try { return Number(n).toLocaleString('en-IN'); } catch (e) { return String(n); } }

  function trimNum(v) { var s = v.toFixed(1); return s.slice(-2) === '.0' ? s.slice(0, -2) : s; }

  // "46.3k ratings", "812 ratings", "1 rating"; '' when unknown.
  function countText(n) {
    if (!(n > 0)) return '';
    var num = n >= 1e6 ? trimNum(n / 1e6) + 'M' : n >= 1e3 ? trimNum(n / 1e3) + 'k' : String(n);
    return num + (n === 1 ? ' rating' : ' ratings');
  }

  function ranked() {
    var list = [];
    store.forEach(function (p) { if (!(panel.four && isLow(p.r))) list.push(p); });
    var i = 0;
    list.forEach(function (p) { p.o = i++; });
    list.sort(function (a, b) { return cmp(panel.mode, a, b) || (a.o - b.o); });
    return list;
  }

  // Colours of one style share a rating and a rating count; with a large count the brand
  // (first word) is enough to tell, with a small one the whole title has to match.
  function variantKey(p) {
    if (!(p.r > 0) && !(p.n > 0)) return null;
    var name = p.title.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
    if (p.n >= 1000) { var s = name.indexOf(' '); if (s >= 0) name = name.substring(0, s); }
    return name + '|' + (p.r > 0 ? p.r.toFixed(1) : '-1') + '|' + p.n;
  }

  function collapse(list) {
    var first = {}, rows = [];
    list.forEach(function (p) {
      var key = variantKey(p);
      if (key !== null && first.hasOwnProperty(key)) { rows[first[key]].variants++; return; }
      if (key !== null) first[key] = rows.length;
      rows.push({ p: p, variants: 0 });
    });
    return rows;
  }

  function subtitleText(total, after, rows) {
    var s = after === total ? total + (total === 1 ? ' product' : ' products') : after + ' of ' + total + ' products';
    var merged = after - rows;
    if (merged > 0) s += ' · ' + merged + (merged === 1 ? ' colour merged' : ' colours merged');
    return s;
  }

  function segBtn(c, label, on, fn) {
    var b = el('div', 'flex:1;height:36px;line-height:36px;text-align:center;border-radius:20px;cursor:pointer;'
      + 'font:700 13px/36px ' + FONT + ';background:' + (on ? c.accent : 'transparent') + ';color:' + (on ? c.onAccent : c.onSurface), label);
    tap(b, fn);
    return b;
  }

  function chipBtn(c, label, on, fn) {
    var b = el('div', 'flex:none;box-sizing:border-box;height:36px;padding:0 14px;display:flex;align-items:center;'
      + 'justify-content:center;border-radius:20px;cursor:pointer;white-space:nowrap;font:700 13px ' + FONT
      + ';background:' + (on ? c.accent : c.chip) + ';color:' + (on ? c.onAccent : c.onSurface), on ? label + ' ✓' : label);
    tap(b, fn);
    return b;
  }

  // Price history of a product, through the Price History app. The Java bridge reaches pages loaded
  // after it was added; on the first page there is none, so the link is copied for pasting instead.
  function priceHistory(path) {
    var url;
    try { url = new URL(path, location.href).href; } catch (e) { return; }
    if (window.MorpheHistory && window.MorpheHistory.open) { window.MorpheHistory.open(url); return; }
    try {
      var box = el('textarea', 'position:fixed;left:-9999px;opacity:0');
      box.value = url;
      document.body.appendChild(box);
      box.select();
      document.execCommand('copy');
      box.remove();
      toast('Link copied. Paste it in Price History.');
    } catch (e) { toast('Price history is not available here.'); }
  }

  function rowEl(c, item, i) {
    var p = item.p;
    var a = el('a', 'display:flex;align-items:center;padding:10px 16px 10px 12px;text-decoration:none;'
      + 'border-bottom:1px solid ' + c.stroke + ';color:' + c.onSurface);
    a.href = p.url;
    a.appendChild(el('div', 'flex:none;width:28px;text-align:center;font:700 12px ' + FONT + ';color:' + c.subtle, String(i + 1)));
    var th = el('div', 'flex:none;width:64px;height:80px;margin-right:12px;border-radius:8px;overflow:hidden;background:#fff');
    if (p.img) {
      var im = el('img', 'width:100%;height:100%;object-fit:contain;display:block');
      im.alt = ''; im.referrerPolicy = 'no-referrer'; im.src = p.img;
      th.appendChild(im);
    }
    a.appendChild(th);
    var col = el('div', 'flex:1;min-width:0');
    col.appendChild(el('div', 'font:700 14px ' + FONT + ';display:-webkit-box;-webkit-line-clamp:2;'
      + '-webkit-box-orient:vertical;overflow:hidden', p.title));
    if (p.price > 0) col.appendChild(el('div', 'font:14px ' + FONT + ';margin-top:2px', '₹' + fmt(Math.round(p.price))));
    var meta = el('div', 'display:flex;align-items:center;flex-wrap:wrap;gap:8px;margin-top:6px');
    if (p.r > 0) meta.appendChild(el('span', 'font:700 12px ' + FONT + ';color:#fff;background:#2E8B57;border-radius:6px;padding:2px 6px', '★ ' + p.r.toFixed(1)));
    var ct = countText(p.n);
    if (ct || !(p.r > 0)) meta.appendChild(el('span', 'font:12px ' + FONT + ';color:' + c.subtle, ct || 'no rating shown'));
    if (item.variants > 0) meta.appendChild(el('span', 'font:700 12px ' + FONT + ';color:' + c.accent,
      '+' + item.variants + (item.variants === 1 ? ' colour' : ' colours')));
    col.appendChild(meta);
    a.appendChild(col);
    var hist = el('span', 'flex:none;margin-left:8px;width:44px;height:44px;border-radius:22px;display:flex;'
      + 'align-items:center;justify-content:center;background:' + c.chip);
    var svg = trendSvg(c.accent, 22);
    hist.appendChild(svg);
    hist.setAttribute('role', 'button');
    hist.setAttribute('aria-label', 'Price history');
    tap(hist, function () { priceHistory(p.url); });
    a.appendChild(hist);
    return a;
  }

  // Dragging the handle or title down closes the sheet, like any bottom sheet.
  function attachSheetDrag(zone, sheet) {
    var y0 = null, dy = 0;
    zone.style.touchAction = 'none';
    zone.addEventListener('pointerdown', function (e) {
      y0 = e.clientY; dy = 0; sheet.style.transition = 'none';
      try { zone.setPointerCapture(e.pointerId); } catch (x) {}
    });
    zone.addEventListener('pointermove', function (e) {
      if (y0 === null) return;
      dy = Math.max(0, e.clientY - y0);
      sheet.style.transform = 'translateY(' + dy + 'px)';
    });
    function end() {
      if (y0 === null) return;
      y0 = null;
      sheet.style.transition = 'transform .15s';
      if (dy > 110) closePanel(); else sheet.style.transform = 'translateY(0)';
    }
    zone.addEventListener('pointerup', end);
    zone.addEventListener('pointercancel', end);
  }

  function drawPanel(force) {
    var box = document.getElementById(PANEL);
    if (!box) return;
    var sheet = box.firstChild, c = colors();
    var list = ranked(), rows = collapse(list), all = store.size;
    // Amazon changes the page all the time: redraw only when something shown has changed,
    // so the list keeps its scroll position.
    var sig = [all, list.length, rows.length, panel.mode, panel.four, panel.scanning, panel.note, c.dark].join('|');
    if (!force && box.getAttribute('data-sig') === sig) return;
    box.setAttribute('data-sig', sig);
    var oldBody = sheet.querySelector('[data-body]');
    var keep = oldBody ? oldBody.scrollTop : 0;
    sheet.textContent = '';
    sheet.style.background = c.surface;
    sheet.style.color = c.onSurface;

    var header = el('div', 'position:relative;flex:none');
    var zone = el('div');
    var handleRow = el('div', 'padding:10px 0 6px');
    handleRow.appendChild(el('div', 'width:36px;height:4px;border-radius:2px;margin:0 auto;background:' + c.stroke));
    zone.appendChild(handleRow);
    var titles = el('div', 'padding:0 56px 4px 20px');
    titles.appendChild(el('div', 'font:700 18px ' + FONT, 'Ranked'));
    var sub = subtitleText(all, list.length, rows.length);
    if (panel.scanning) sub += ' · loading ' + panel.note;
    else if (panel.note) sub += ' · ' + panel.note;
    titles.appendChild(el('div', 'font:12px ' + FONT + ';color:' + c.subtle + ';margin-top:2px', sub));
    zone.appendChild(titles);
    header.appendChild(zone);
    var close = el('div', 'position:absolute;top:8px;right:4px;width:48px;height:48px;display:flex;align-items:center;'
      + 'justify-content:center;font:20px ' + FONT + ';color:' + c.subtle + ';cursor:pointer', '✕');
    close.setAttribute('aria-label', 'Close');
    tap(close, closePanel);
    header.appendChild(close);
    sheet.appendChild(header);
    attachSheetDrag(zone, sheet);

    var ctl = el('div', 'display:flex;align-items:center;gap:8px;padding:4px 16px 10px;flex:none');
    var seg = el('div', 'display:flex;flex:1;border-radius:20px;background:' + c.chip);
    seg.appendChild(segBtn(c, 'Most rated', panel.mode === 'count', function () { panel.mode = 'count'; panel.top = true; drawPanel(); }));
    seg.appendChild(segBtn(c, 'Top rated', panel.mode === 'rating', function () { panel.mode = 'rating'; panel.top = true; drawPanel(); }));
    ctl.appendChild(seg);
    ctl.appendChild(chipBtn(c, '4★+', panel.four, function () { panel.four = !panel.four; drawPanel(); }));
    ctl.appendChild(chipBtn(c, 'Clear', false, function () {
      store.clear(); panel.scanned = 0; panel.note = ''; drawPanel(true);
      toast('Cleared. Products you scroll to from now on are collected again.');
    }));
    sheet.appendChild(ctl);
    var more = el('div', 'padding:0 16px 10px;flex:none');
    var moreBtn = chipBtn(c, panel.scanning ? 'Loading…' : 'Load ' + PAGE_CAP + ' more result pages', false, function () { scanMore(); });
    moreBtn.style.width = '100%';
    more.appendChild(moreBtn);
    sheet.appendChild(more);

    var body = el('div', 'flex:1;min-height:0;overflow-y:auto;-webkit-overflow-scrolling:touch;overscroll-behavior:contain;'
      + 'border-top:1px solid ' + c.stroke);
    body.setAttribute('data-body', '1');
    if (!rows.length) {
      body.appendChild(el('div', 'padding:48px 32px;text-align:center;font:14px ' + FONT + ';color:' + c.subtle,
        'Nothing collected yet. Scroll the results and products show up here.'));
    }
    rows.slice(0, 300).forEach(function (item, i) { body.appendChild(rowEl(c, item, i)); });
    sheet.appendChild(body);
    body.scrollTop = panel.top ? 0 : keep;
    panel.top = false;
  }

  function closePanel() {
    var box = document.getElementById(PANEL);
    if (box && box.parentNode) box.parentNode.removeChild(box);
  }

  function togglePanel() {
    if (document.getElementById(PANEL)) { closePanel(); return; }
    closeMenu();
    var box = el('div', 'position:fixed;left:0;top:0;right:0;bottom:0;z-index:2147483647;background:rgba(0,0,0,.45)');
    box.id = PANEL;
    tap(box, closePanel);
    var sheet = el('div', 'position:absolute;left:0;right:0;bottom:0;height:88%;display:flex;flex-direction:column;'
      + 'overflow:hidden;border-radius:20px 20px 0 0;box-shadow:0 -4px 18px rgba(0,0,0,.25);'
      + 'transform:translateY(100%);transition:transform .2s ease-out');
    // Taps inside the sheet must not reach the dimmed backdrop (which closes it); links still navigate.
    sheet.addEventListener('click', function (e) { e.stopPropagation(); });
    box.appendChild(sheet);
    document.documentElement.appendChild(box);
    findCards().forEach(remember);
    if (state.mode !== 'off') panel.mode = state.mode;
    panel.four = state.four;
    panel.top = true;
    drawPanel(true);
    void sheet.offsetHeight;
    sheet.style.transform = 'translateY(0)';
  }

  function currentPage() {
    try { var p = parseInt(new URL(location.href).searchParams.get('page') || '1', 10); return p > 0 ? p : 1; } catch (e) { return 1; }
  }

  // Fetches the next result pages with the page's own session (same origin) and adds
  // their products to the ranked list. Stops at the first page that has no results.
  function scanMore() {
    if (panel.scanning) return;
    panel.scanning = true;
    var done = Math.max(panel.scanned, currentPage()), target = done + PAGE_CAP;
    var added = 0;
    function step(page) {
      if (page > target) { finish('Loaded pages up to ' + (page - 1) + '.'); return; }
      panel.note = '(page ' + page + ')';
      drawPanel();
      var url;
      try { var u = new URL(location.href); u.searchParams.set('page', String(page)); url = u.toString(); }
      catch (e) { finish('Could not build the next page address.'); return; }
      fetch(url, { credentials: 'include' }).then(function (r) {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.text();
      }).then(function (html) {
        var doc = new DOMParser().parseFromString(html.replace(/<script[\\s\\S]*?<\\/script>/gi, ''), 'text/html');
        var found = 0;
        Array.prototype.forEach.call(cardList(doc), function (card) {
          if (!card.getAttribute('data-asin')) return;
          found++;
          var before = store.size;
          remember(card);
          if (store.size > before) added++;
        });
        if (!found) { finish(page === done + 1 ? 'No more result pages.' : 'Loaded pages up to ' + (page - 1) + ' (no more after that).'); return; }
        panel.scanned = page;
        step(page + 1);
      }).catch(function (e) { finish('Stopped: ' + (e && e.message ? e.message : 'request failed') + '.'); });
    }
    function finish(msg) { panel.scanning = false; panel.note = msg + ' (' + added + ' new products)'; drawPanel(); refresh(); }
    step(done + 1);
  }

  // Amazon's own Sort sheet is a list of links (<a id="sort/review-rank" href="...&s=review-rank">).
  // Add "Most rated" / "Top rated" next to them. Each new link is a copy of an existing one, so
  // choosing it loads a valid page (the server's default order); the click records the mode first
  // and the script sorts the loaded page as usual. Any other sort link switches our mode off.
  var SORT_ENTRIES = [['count', 'Most rated'], ['rating', 'Top rated']];

  function markSortLink(link, mode, label) {
    var on = state.mode === mode;
    var text = link.querySelector('span');
    if (text) text.textContent = on ? label + ' \u2713' : label;
    link.setAttribute('data-csa-c-selected', on ? 'true' : 'false');
    link.setAttribute('aria-current', on ? 'true' : 'false');
  }

  function injectSortLinks() {
    var links = document.querySelectorAll('a[id^="sort/"]');
    if (!links.length) return;
    var hosts = [];
    for (var i = 0; i < links.length; i++) {
      var host = links[i].parentNode;
      if (host && hosts.indexOf(host) < 0) hosts.push(host);
      if (links[i].id.indexOf('sort/morphe-') === 0 || links[i].getAttribute('data-morphe-sort-bound')) continue;
      links[i].setAttribute('data-morphe-sort-bound', '1');
      links[i].addEventListener('click', function () { state.mode = 'off'; saveMode('off'); }, true);
    }
    hosts.forEach(function (host) {
      var source = host.querySelector('a[id="sort/relevanceblender"]') || host.querySelector('a[id^="sort/"]:not([id^="sort/morphe-"])');
      if (!source) return;
      SORT_ENTRIES.forEach(function (entry) {
        var mode = entry[0], label = entry[1], id = 'sort/morphe-' + mode;
        var link = host.querySelector('a[id="' + id + '"]');
        if (!link) {
          link = source.cloneNode(true);
          link.id = id;
          link.setAttribute('data-csa-c-content-id', id);
          link.setAttribute('aria-label', 'Apply the filter ' + label + ' to narrow results');
          link.setAttribute('data-morphe-sort-bound', '1');
          // The default order: the same search without a sort (and its signature).
          try {
            var url = new URL(source.getAttribute('href'), location.href);
            url.searchParams.delete('s'); url.searchParams.delete('ds');
            link.setAttribute('href', url.pathname + url.search);
          } catch (e) {}
          link.addEventListener('click', function () { state.mode = mode; saveMode(mode); }, true);
          host.appendChild(link);
        }
        markSortLink(link, mode, label);
      });
      if (state.mode !== 'off') {
        var others = host.querySelectorAll('a[id^="sort/"]:not([id^="sort/morphe-"])');
        for (var k = 0; k < others.length; k++) {
          others[k].setAttribute('data-csa-c-selected', 'false');
          others[k].setAttribute('aria-current', 'false');
        }
      }
    });
  }

  // A different search starts a fresh ranked list.
  function checkQuery() {
    var q = '';
    try { q = new URL(location.href).searchParams.get('k') || ''; } catch (e) {}
    if (lastQuery !== null && q !== lastQuery) { store.clear(); panel.scanned = 0; panel.note = ''; }
    lastQuery = q;
  }

  function refresh() {
    timer = null;
    checkQuery();
    injectSortLinks();
    var cards = findCards();
    cards.forEach(remember);
    var hidden = setAdsHidden(cards, state.ads);
    var low = applyMinRating(cards, state.four);
    var sorted = arrange(cards, state.mode);
    render(cards, state.mode === 'off' ? 0 : sorted, hidden, low);
    if (document.getElementById(PANEL) && !panel.scanning) drawPanel();
    // Drop the records our own DOM moves produced so they cannot re-trigger us.
    if (observer) observer.takeRecords();
  }

  // Throttled (not debounced): Amazon mutates the DOM constantly, a debounce
  // would never fire while carousels animate.
  function schedule() { if (!timer) timer = setTimeout(refresh, 350); }

  // A tap outside the menu closes it.
  document.addEventListener('pointerdown', function (e) {
    if (menuOpen() && !ui.menu.contains(e.target) && !ui.fab.contains(e.target)) closeMenu();
  }, true);
  window.addEventListener('resize', schedule);

  observer = new MutationObserver(schedule);
  observer.observe(document.documentElement, { childList: true, subtree: true });
  window.__morpheSort = { refresh: schedule, store: store, state: state, panel: panel };
  refresh();
})();
""";
}
