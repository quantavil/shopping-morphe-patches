package app.template.extension.extension;

import android.app.Activity;
import android.app.Application;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.Map;

import static app.template.extension.extension.OverlayTheme.dp;
import static app.template.extension.extension.OverlayTheme.toast;

/**
 * One small floating button drawn over the app's current screen. Tapping it opens a short
 * menu: the sort mode (off / most rated / top rated), "4★+", "Hide ads" and "Ranked list"
 * (everything loaded so far, across pages). It can be dragged anywhere and remembers where
 * it was left; a dot on it shows that a filter is on.
 *
 * <p>It only shows while a product listing has recently loaded, so product pages, the cart,
 * etc. stay clean. Flipping a toggle changes how every page that loads afterwards is
 * rewritten (see {@link SortState}); results already on screen keep their order.
 */
final class SortOverlay {

    private SortOverlay() {}

    private static final String TAG_VIEW = "morphe-sort-overlay";

    private static boolean sInstalled;
    private static Handler sMain;

    /** The current Application via the hidden ActivityThread accessor; null if unavailable. */
    static Application app() {
        try {
            return (Application) Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Registers the lifecycle hook once; safe to call from any thread. */
    static synchronized void install() {
        if (sInstalled) return;
        Application application = app();
        if (application == null) return;
        sInstalled = true;
        sMain = new Handler(Looper.getMainLooper());
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity activity) { attach(activity); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
        // The listing that triggered us is already on screen: attach to it too.
        sMain.post(new Runnable() {
            @Override public void run() { attachToResumed(); }
        });
    }

    private static void attachToResumed() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            Field f = at.getDeclaredField("mActivities");
            f.setAccessible(true);
            Map<?, ?> records = (Map<?, ?>) f.get(thread);
            for (Object rec : records.values()) {
                Field paused = rec.getClass().getDeclaredField("paused");
                Field activity = rec.getClass().getDeclaredField("activity");
                paused.setAccessible(true);
                activity.setAccessible(true);
                if (!paused.getBoolean(rec)) attach((Activity) activity.get(rec));
            }
        } catch (Throwable t) {
            SortByRatingsHelper.log("overlay: could not find resumed activity: " + t);
        }
    }

    private static final int FAB_DP = 48;
    private static final int EDGE_DP = 8;
    private static final long AUTO_COLLAPSE_MS = 7000;

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) return;
        final ViewGroup root = (ViewGroup) content;
        if (root.findViewWithTag(TAG_VIEW) != null) return;

        final OverlayTheme theme = OverlayTheme.of(activity);
        final Fab fab = new Fab(activity, theme);
        fab.setTag(TAG_VIEW);
        fab.setContentDescription("Sort and filter");

        final LinearLayout menu = new LinearLayout(activity);
        menu.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable card = OverlayTheme.round(dp(activity, 16), theme.surface);
        card.setStroke(1, theme.stroke);
        menu.setBackground(card);
        menu.setElevation(dp(activity, 10));
        menu.setMinimumWidth(dp(activity, 210));
        menu.setVisibility(View.GONE);

        final TextView sort = row(activity, theme);
        final TextView four = row(activity, theme);
        final TextView ads = row(activity, theme);
        final TextView ranked = row(activity, theme);
        menu.addView(sort);
        menu.addView(four);
        menu.addView(ads);
        menu.addView(ranked);

        final Runnable collapse = new Runnable() {
            @Override public void run() { menu.setVisibility(View.GONE); }
        };

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                if (!fab.isAttachedToWindow()) return;
                boolean product = ProductPage.current() != null;
                boolean show = product || SortState.listingRecent();
                fab.setVisibility(show ? View.VISIBLE : View.GONE);
                if (!show) menu.setVisibility(View.GONE);
                fab.setProduct(product);
                SortState.Mode mode = SortState.mode();
                fab.setActive(mode != SortState.Mode.OFF || SortState.minFour() || SortState.hideAds());
                state(sort, theme, mode != SortState.Mode.OFF, mode == SortState.Mode.BEST
                    ? "Sort · best rated" : mode == SortState.Mode.RATING
                    ? "Sort · top rated" : mode == SortState.Mode.COUNT ? "Sort · most rated" : "Sort · off");
                state(four, theme, SortState.minFour(), "4★+ only");
                state(ads, theme, SortState.hideAds(), "Hide ads");
                state(ranked, theme, false, "Ranked list · " + RankedStore.size());
                position(activity, root, fab, menu, menu.getVisibility() == View.VISIBLE);
                // Taps call refresh.run() directly: keep a single polling chain.
                fab.removeCallbacks(this);
                fab.postDelayed(this, 1500);
            }
        };

        sort.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SortState.Mode next = SortState.mode().next();
                SortState.setMode(next);
                toast(activity, next == SortState.Mode.COUNT
                    ? "Most rated: new results will load sorted by number of ratings"
                    : next == SortState.Mode.RATING
                        ? "Top rated: new results will load sorted by average rating"
                        : next == SortState.Mode.BEST
                            ? "Best rated: sorted by rating, weighted by how many ratings back it"
                            : "Sorting: off");
                refresh.run();
            }
        });
        four.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !SortState.minFour();
                SortState.setMinFour(on);
                toast(activity, on ? "4★+: new results will hide products rated below 4"
                                   : "4★+: off");
                refresh.run();
            }
        });
        ads.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !SortState.hideAds();
                SortState.setAds(on);
                toast(activity, on ? "Ads: new results will load without ads"
                                   : "Ads: shown again");
                refresh.run();
            }
        });
        ranked.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                menu.setVisibility(View.GONE);
                RankedPanel.show(activity);
            }
        });

        // Tap toggles the menu; dragging moves the button (and remembers where).
        final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        fab.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY, startTx, startTy;
            private boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startTx = fab.getTranslationX();
                        startTy = fab.getTranslationY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!dragging && Math.hypot(dx, dy) > slop) {
                            dragging = true;
                            menu.setVisibility(View.GONE);
                        }
                        if (dragging) {
                            float[] clamped = clamp(activity, root, fab, startTx + dx, startTy + dy);
                            fab.setTranslationX(clamped[0]);
                            fab.setTranslationY(clamped[1]);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (dragging) {
                            savePosition(activity, root, fab);
                        } else if (ProductPage.current() != null && !longPress(e)) {
                            // On a product page a tap is the price history; a long press is the menu.
                            PriceHistory.open(activity, ProductPage.current());
                        } else {
                            boolean open = menu.getVisibility() != View.VISIBLE;
                            menu.setVisibility(open ? View.VISIBLE : View.GONE);
                            if (open) {
                                position(activity, root, fab, menu, true);
                                menu.removeCallbacks(collapse);
                                menu.postDelayed(collapse, AUTO_COLLAPSE_MS);
                            }
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });

        watchBack(activity, fab, refresh);

        int size = dp(activity, FAB_DP);
        root.addView(fab, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.START));
        root.addView(menu, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        fab.setElevation(dp(activity, 6));
        fab.post(refresh);
    }

    private static boolean longPress(MotionEvent up) {
        return up.getEventTime() - up.getDownTime() >= ViewConfiguration.getLongPressTimeout();
    }

    /**
     * Leaving a product page with Back sends the app no request, so the Back key is how we learn
     * of it: it ends product mode. The window's callback is wrapped once and everything else
     * passes through untouched.
     */
    private static void watchBack(Activity activity, final View fab, final Runnable refresh) {
        try {
            final android.view.Window window = activity.getWindow();
            final android.view.Window.Callback original = window.getCallback();
            if (original == null) return;
            window.setCallback((android.view.Window.Callback) java.lang.reflect.Proxy.newProxyInstance(
                original.getClass().getClassLoader(), new Class<?>[]{android.view.Window.Callback.class},
                new java.lang.reflect.InvocationHandler() {
                    @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args)
                            throws Throwable {
                        if ("dispatchKeyEvent".equals(method.getName()) && args != null && args.length == 1
                                && args[0] instanceof android.view.KeyEvent) {
                            android.view.KeyEvent key = (android.view.KeyEvent) args[0];
                            if (key.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK
                                    && key.getAction() == android.view.KeyEvent.ACTION_UP
                                    && ProductPage.current() != null) {
                                ProductPage.clear();
                                fab.post(refresh);
                            }
                        }
                        try {
                            return method.invoke(original, args);
                        } catch (java.lang.reflect.InvocationTargetException e) {
                            throw e.getCause() != null ? e.getCause() : e;
                        }
                    }
                }));
        } catch (Throwable ignored) {
            // without it, product mode simply lasts until the next page request
        }
    }

    /** Where the button goes by default: the right edge, above the app's bottom bar. */
    private static float[] defaultPosition(Activity activity, ViewGroup root, View fab) {
        float x = root.getWidth() - fab.getLayoutParams().width - dp(activity, EDGE_DP);
        float y = root.getHeight() - fab.getLayoutParams().height - dp(activity, 150);
        return new float[]{x, y};
    }

    private static float[] clamp(Activity activity, ViewGroup root, View fab, float x, float y) {
        int w = fab.getLayoutParams().width, h = fab.getLayoutParams().height;
        float maxX = Math.max(0, root.getWidth() - w), maxY = Math.max(0, root.getHeight() - h);
        return new float[]{Math.max(0, Math.min(maxX, x)), Math.max(0, Math.min(maxY, y))};
    }

    private static void savePosition(Activity activity, ViewGroup root, View fab) {
        int w = fab.getLayoutParams().width, h = fab.getLayoutParams().height;
        float freeX = Math.max(1, root.getWidth() - w), freeY = Math.max(1, root.getHeight() - h);
        SortState.setFabPosition(fab.getTranslationX() / freeX, fab.getTranslationY() / freeY);
    }

    /** Puts the button at its saved place and the menu next to it, on the side with room. */
    private static void position(Activity activity, ViewGroup root, View fab, View menu, boolean withMenu) {
        if (root.getWidth() == 0 || root.getHeight() == 0) return;
        int w = fab.getLayoutParams().width, h = fab.getLayoutParams().height;
        float[] saved = SortState.fabPosition();
        float x, y;
        if (saved[0] >= 0 && saved[1] >= 0) {
            x = saved[0] * Math.max(1, root.getWidth() - w);
            y = saved[1] * Math.max(1, root.getHeight() - h);
        } else {
            float[] def = defaultPosition(activity, root, fab);
            x = def[0];
            y = def[1];
        }
        float[] c = clamp(activity, root, fab, x, y);
        fab.setTranslationX(c[0]);
        fab.setTranslationY(c[1]);
        if (!withMenu) return;
        menu.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(root.getHeight(), View.MeasureSpec.AT_MOST));
        int mw = menu.getMeasuredWidth(), mh = menu.getMeasuredHeight(), gap = dp(activity, 8);
        boolean fabOnRight = c[0] + w / 2f > root.getWidth() / 2f;
        boolean fabLow = c[1] + h / 2f > root.getHeight() / 2f;
        float mx = fabOnRight ? c[0] + w - mw : c[0];
        float my = fabLow ? c[1] - mh - gap : c[1] + h + gap;
        mx = Math.max(gap, Math.min(root.getWidth() - mw - gap, mx));
        my = Math.max(gap, Math.min(root.getHeight() - mh - gap, my));
        menu.setTranslationX(mx);
        menu.setTranslationY(my);
    }

    private static TextView row(Activity activity, OverlayTheme theme) {
        TextView t = new TextView(activity);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTextColor(theme.onSurface);
        t.setGravity(Gravity.CENTER_VERTICAL);
        // setSingleLine() calls setLines(1), which resets the minimum height: it must come first.
        t.setSingleLine(true);
        t.setMinHeight(dp(activity, 48));
        t.setPadding(dp(activity, 18), 0, dp(activity, 18), 0);
        t.setClickable(true);
        return t;
    }

    private static void state(TextView t, OverlayTheme theme, boolean on, String label) {
        t.setText(on ? label + "  ✓" : label);
        t.setTextColor(on ? theme.accent : theme.onSurface);
        t.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    /** The round button: three shrinking bars (a sort glyph) and a dot while a filter is on. */
    private static final class Fab extends View {
        private final OverlayTheme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean active;
        private boolean product;
        private final TrendIcon trend;

        Fab(Activity activity, OverlayTheme theme) {
            super(activity);
            this.theme = theme;
            this.trend = new TrendIcon(theme.accent);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(theme.surface);
            // A visible ring in the brand colour: a white button on a white page would vanish.
            bg.setStroke(dp(activity, 2), theme.accent);
            setBackground(bg);
            setClickable(true);
        }

        void setActive(boolean on) {
            if (on != active) {
                active = on;
                invalidate();
            }
        }

        /** On a product page the button is the price-history trend line instead of the sort glyph. */
        void setProduct(boolean on) {
            if (on != product) {
                product = on;
                setContentDescription(on ? "Price history" : "Sort and filter");
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float u = getResources().getDisplayMetrics().density;
            if (product) {
                int size = (int) (24 * u);
                int l = (getWidth() - size) / 2, t = (getHeight() - size) / 2;
                trend.setBounds(l, t, l + size, t + size);
                trend.draw(canvas);
                return;
            }
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            paint.setColor(active ? theme.accent : theme.onSurface);
            float[] widths = {18 * u, 13 * u, 8 * u};
            float barH = 2.5f * u, gap = 4.5f * u;
            float top = cy - (3 * barH + 2 * gap) / 2f;
            for (int i = 0; i < 3; i++) {
                float l = cx - 9 * u, t = top + i * (barH + gap);
                canvas.drawRoundRect(new RectF(l, t, l + widths[i], t + barH), barH, barH, paint);
            }
            if (active) {
                float dx = getWidth() - 11 * u, dy = 11 * u;
                paint.setColor(theme.surface);
                canvas.drawCircle(dx, dy, 6.5f * u, paint);
                paint.setColor(theme.accent);
                canvas.drawCircle(dx, dy, 4.5f * u, paint);
            }
        }
    }
}
