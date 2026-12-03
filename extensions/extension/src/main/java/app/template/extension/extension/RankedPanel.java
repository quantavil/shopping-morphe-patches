package app.template.extension.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static app.template.extension.extension.OverlayTheme.dp;
import static app.template.extension.extension.OverlayTheme.round;
import static app.template.extension.extension.OverlayTheme.toast;

/**
 * Every product the app has loaded so far, across all pages, ranked by number of
 * ratings or by average rating. This is what a per-page rewrite cannot give: a
 * well-rated product on page 3 sits above a poorly rated one on page 1.
 *
 * <p>A bottom sheet drawn with plain views (the extension carries no resources): thumbnail
 * cards, colour variants of one style merged into a single row. Tapping a row opens the
 * product in the app itself; dragging the handle down, tapping outside, or Back closes it.
 */
final class RankedPanel {

    private RankedPanel() {}

    /** The panel's own mode: it can't be "off" — a ranked list needs an order. */
    private static SortState.Mode sMode = SortState.Mode.COUNT;
    private static boolean sMinFour;

    private static final int THUMB_W_DP = 64;
    private static final int THUMB_H_DP = 80;

    static void show(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (SortState.mode() != SortState.Mode.OFF) sMode = SortState.mode();
        sMinFour = SortState.minFour();
        final OverlayTheme theme = OverlayTheme.of(activity);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        final LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        float r = dp(activity, 20);
        sheetBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheetBg.setColor(theme.surface);
        sheet.setBackground(sheetBg);

        // Handle + header: dragging either down closes the sheet.
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.VERTICAL);
        View handle = new View(activity);
        handle.setBackground(round(dp(activity, 2), theme.stroke));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = dp(activity, 10);
        top.addView(handle, hlp);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 8), dp(activity, 4));
        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        final TextView title = text(activity, 18, true, theme.onSurface);
        final TextView subtitle = text(activity, 12, false, theme.subtle);
        titles.addView(title);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = text(activity, 20, false, theme.subtle);
        close.setText("✕");
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
        top.addView(header);
        sheet.addView(top);

        // Order, 4★+ and Clear.
        LinearLayout controls = new LinearLayout(activity);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(activity, 16), dp(activity, 4), dp(activity, 16), dp(activity, 10));
        LinearLayout segmented = new LinearLayout(activity);
        segmented.setBackground(round(dp(activity, 20), theme.chip));
        final TextView most = segment(activity, theme, "Most rated");
        final TextView topRated = segment(activity, theme, "Top rated");
        segmented.addView(most, new LinearLayout.LayoutParams(0, dp(activity, 36), 1f));
        segmented.addView(topRated, new LinearLayout.LayoutParams(0, dp(activity, 36), 1f));
        final TextView best = segment(activity, theme, "Best rated");
        segmented.addView(best, new LinearLayout.LayoutParams(0, dp(activity, 36), 1f));
        controls.addView(segmented, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        final TextView four = chip(activity, theme);
        final TextView clear = chip(activity, theme);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 36));
        clp.leftMargin = dp(activity, 8);
        controls.addView(four, clp);
        controls.addView(clear, clp);
        sheet.addView(controls);

        final ListView list = new ListView(activity);
        list.setDivider(new ColorDrawable(theme.stroke));
        list.setDividerHeight(1);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        final Adapter adapter = new Adapter(activity, theme);
        list.setAdapter(adapter);
        final TextView empty = text(activity, 14, false, theme.subtle);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(activity, 32), dp(activity, 48), dp(activity, 32), dp(activity, 48));
        empty.setText("Nothing collected yet.\nScroll the app's own list and products show up here.");
        FrameLayout body = new FrameLayout(activity);
        body.addView(list, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(empty, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        sheet.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                List<Product> ranked = RankedStore.ranked(sMode, sMinFour);
                List<Ranker.Row> rows = Ranker.collapse(ranked);
                adapter.set(rows);
                empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
                int total = RankedStore.size();
                title.setText("Ranked");
                subtitle.setText(subtitle(total, ranked.size(), rows.size()));
                select(most, theme, sMode == SortState.Mode.COUNT);
                select(topRated, theme, sMode == SortState.Mode.RATING);
                select(best, theme, sMode == SortState.Mode.BEST);
                toggle(four, theme, sMinFour, "4★+");
                toggle(clear, theme, false, "Clear");
            }
        };
        most.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sMode = SortState.Mode.COUNT;
                refresh.run();
                list.setSelection(0);
            }
        });
        topRated.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sMode = SortState.Mode.RATING;
                refresh.run();
                list.setSelection(0);
            }
        });
        best.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sMode = SortState.Mode.BEST;
                refresh.run();
                list.setSelection(0);
            }
        });
        four.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sMinFour = !sMinFour;
                refresh.run();
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                RankedStore.clear();
                refresh.run();
                toast(activity, "Cleared. Products you scroll to from now on are collected again.");
            }
        });
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                Ranker.Row row = adapter.get(position);
                if (row == null) return;
                if (open(activity, row.product)) dialog.dismiss();
            }
        });

        // Drag the top part down to close, like any bottom sheet.
        final float closeAt = dp(activity, 110);
        top.setOnTouchListener(new View.OnTouchListener() {
            private float downY;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        sheet.setTranslationY(Math.max(0, e.getRawY() - downY));
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (sheet.getTranslationY() > closeAt) dialog.dismiss();
                        else sheet.animate().translationY(0).setDuration(150).start();
                        return true;
                    default:
                        return true;
                }
            }
        });

        dialog.setContentView(sheet);
        refresh.run();
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.45f);
            int height = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.88f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height);
        }
    }

    /** "195 of 205 products · 12 colour variants merged"; the total when nothing is filtered. */
    static String subtitle(int total, int afterFilter, int rows) {
        StringBuilder sb = new StringBuilder();
        if (afterFilter == total) sb.append(total).append(total == 1 ? " product" : " products");
        else sb.append(afterFilter).append(" of ").append(total).append(" products");
        int merged = afterFilter - rows;
        if (merged > 0) sb.append(" · ").append(merged).append(merged == 1 ? " colour merged" : " colours merged");
        return sb.toString();
    }

    /** Opens the product in the app itself, falling back to any handler of the link. */
    private static boolean open(Activity activity, Product p) {
        if (p.url == null) return false;
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(p.url));
        try {
            intent.setPackage(activity.getPackageName());
            activity.startActivity(intent);
            return true;
        } catch (Throwable inApp) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(p.url)));
                return true;
            } catch (Throwable ignored) {
                toast(activity, "Couldn't open this product.");
                return false;
            }
        }
    }

    /** "₹1,234", or "" when the price is unknown. */
    static String priceText(Product p) {
        if (p.price <= 0) return "";
        NumberFormat inr = NumberFormat.getInstance(new Locale("en", "IN"));
        inr.setMaximumFractionDigits(0);
        return "₹" + inr.format(p.price);
    }

    /** "46.3k ratings", "812 ratings", "1 rating"; "" when unknown. */
    static String countText(Product p) {
        if (!p.hasCount()) return "";
        int n = p.count;
        String num;
        if (n >= 1_000_000) num = trim(n / 1_000_000.0) + "M";
        else if (n >= 1_000) num = trim(n / 1_000.0) + "k";
        else num = String.valueOf(n);
        return num + (n == 1 ? " rating" : " ratings");
    }

    private static String trim(double v) {
        String s = String.format(Locale.US, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** "+2 colours", or "" when this row stands for a single product. */
    static String variantText(int variants) {
        if (variants <= 0) return "";
        return "+" + variants + (variants == 1 ? " colour" : " colours");
    }

    private static final class Adapter extends BaseAdapter {
        private final Activity activity;
        private final OverlayTheme theme;
        private List<Ranker.Row> items = new ArrayList<>();

        Adapter(Activity activity, OverlayTheme theme) {
            this.activity = activity;
            this.theme = theme;
        }

        void set(List<Ranker.Row> next) {
            items = next;
            notifyDataSetChanged();
        }

        Ranker.Row get(int position) {
            return position >= 0 && position < items.size() ? items.get(position) : null;
        }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int position) { return get(position); }
        @Override public long getItemId(int position) { return position; }

        private static final class Holder {
            TextView rank, title, price, rating, count, variants;
            ImageView history;
            ImageView thumb;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder h;
            View row = convertView;
            if (row == null || !(row.getTag() instanceof Holder)) {
                h = new Holder();
                row = build(h);
                row.setTag(h);
            } else {
                h = (Holder) row.getTag();
            }
            Ranker.Row item = items.get(position);
            Product p = item.product;
            h.rank.setText(String.valueOf(position + 1));
            h.title.setText(p.title);
            h.price.setText(priceText(p));
            h.price.setVisibility(p.price > 0 ? View.VISIBLE : View.GONE);
            h.rating.setText(p.hasRating() ? String.format(Locale.US, "★ %.1f", p.rating) : "");
            h.rating.setVisibility(p.hasRating() ? View.VISIBLE : View.GONE);
            String count = countText(p);
            h.count.setText(count.isEmpty() && !p.hasRating() ? "no rating shown" : count);
            h.variants.setText(variantText(item.variants));
            h.variants.setVisibility(item.variants > 0 ? View.VISIBLE : View.GONE);
            final String link = p.url;
            h.history.setVisibility(PriceHistory.supports(link) ? View.VISIBLE : View.GONE);
            h.history.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    PriceHistory.open(activity, link);
                }
            });
            ImageLoader.load(h.thumb, p.imageUrl, dp(activity, THUMB_W_DP) * 2, dp(activity, THUMB_H_DP) * 2);
            return row;
        }

        private View build(Holder h) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 16), dp(activity, 10));

            h.rank = text(activity, 12, true, theme.subtle);
            h.rank.setGravity(Gravity.CENTER);
            row.addView(h.rank, new LinearLayout.LayoutParams(dp(activity, 28), ViewGroup.LayoutParams.WRAP_CONTENT));

            h.thumb = new ImageView(activity);
            h.thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            h.thumb.setBackground(round(dp(activity, 8), theme.chip));
            final float radius = dp(activity, 8);
            h.thumb.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            h.thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(activity, THUMB_W_DP), dp(activity, THUMB_H_DP));
            tlp.rightMargin = dp(activity, 12);
            row.addView(h.thumb, tlp);

            LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            h.title = text(activity, 14, true, theme.onSurface);
            h.title.setMaxLines(2);
            h.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            h.price = text(activity, 14, false, theme.onSurface);
            col.addView(h.title);
            col.addView(h.price);
            LinearLayout meta = new LinearLayout(activity);
            meta.setOrientation(LinearLayout.HORIZONTAL);
            meta.setGravity(Gravity.CENTER_VERTICAL);
            h.rating = text(activity, 12, true, Color.WHITE);
            h.rating.setBackground(round(dp(activity, 6), 0xFF2E8B57));
            h.rating.setPadding(dp(activity, 6), dp(activity, 2), dp(activity, 6), dp(activity, 2));
            h.count = text(activity, 12, false, theme.subtle);
            h.variants = text(activity, 12, true, theme.accent);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = dp(activity, 8);
            meta.addView(h.rating);
            meta.addView(h.count, gap);
            meta.addView(h.variants, gap);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = dp(activity, 6);
            col.addView(meta, mlp);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // Price history of this product, in the Price History app (or its site).
            h.history = new ImageView(activity);
            h.history.setImageDrawable(new TrendIcon(theme.accent));
            h.history.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            h.history.setPadding(dp(activity, 11), dp(activity, 11), dp(activity, 11), dp(activity, 11));
            h.history.setContentDescription("Price history");
            h.history.setClickable(true);
            h.history.setFocusable(false);
            h.history.setBackground(round(dp(activity, 20), theme.chip));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
            hlp.leftMargin = dp(activity, 8);
            row.addView(h.history, hlp);
            return row;
        }
    }

    private static TextView text(Activity a, int sp, boolean bold, int color) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private static TextView segment(Activity a, OverlayTheme theme, String label) {
        TextView t = text(a, 13, true, theme.onSurface);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        return t;
    }

    /** A pill that is filled with the accent when {@code on}, else {@code offColor}. */
    private static void pill(TextView t, OverlayTheme theme, boolean on, int offColor) {
        t.setBackground(round(dp(t.getContext(), 20), on ? theme.accent : offColor));
        t.setTextColor(on ? theme.onAccent : theme.onSurface);
    }

    private static void select(TextView t, OverlayTheme theme, boolean on) {
        pill(t, theme, on, Color.TRANSPARENT);
    }

    private static TextView chip(Activity a, OverlayTheme theme) {
        TextView t = text(a, 13, true, theme.onSurface);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(a, 14), 0, dp(a, 14), 0);
        t.setClickable(true);
        return t;
    }

    private static void toggle(TextView t, OverlayTheme theme, boolean on, String label) {
        t.setText(on ? label + " ✓" : label);
        pill(t, theme, on, theme.chip);
    }
}
