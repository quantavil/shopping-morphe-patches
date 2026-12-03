package app.template.extension.extension;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.Toast;

/**
 * Colours (and a few view helpers) for the floating button and the ranked sheet, chosen to sit naturally on top of
 * whichever app they are drawn in: light or dark following the system theme the app itself
 * follows, and the host app's brand colour as the accent.
 */
final class OverlayTheme {

    final boolean dark;
    /** The host app's brand colour: toggles that are on, the selected segment, the badge. */
    final int accent;
    final int onAccent = 0xFFFFFFFF;
    final int surface;
    final int onSurface;
    /** Secondary text. */
    final int subtle;
    /** Resting chips and thumbnails' placeholder. */
    final int chip;
    final int stroke;

    private OverlayTheme(boolean dark, int accent) {
        this.dark = dark;
        this.accent = accent;
        this.surface = dark ? 0xFF1F2125 : 0xFFFFFFFF;
        this.onSurface = dark ? 0xFFECEFF1 : 0xFF1F2328;
        this.subtle = dark ? 0xFF9AA3AD : 0xFF68717B;
        this.chip = dark ? 0xFF2C2F35 : 0xFFF0F2F4;
        this.stroke = dark ? 0x33FFFFFF : 0x1F000000;
    }

    static OverlayTheme of(Context context) {
        boolean dark = false;
        String pkg = "";
        try {
            pkg = context.getPackageName();
            // The app's own look, not the phone's night mode: many apps (Myntra) draw a light
            // interface whatever the system says, others follow it through a DayNight theme.
            TypedValue background = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.colorBackground, background, true)
                && background.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && background.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                dark = isDark(background.data);
            }
        } catch (Throwable ignored) {
            // light default
        }
        return new OverlayTheme(dark, accentFor(pkg));
    }

    /** True when a background colour is dark enough that light text belongs on top of it. */
    static boolean isDark(int argb) {
        double r = ((argb >> 16) & 0xFF) / 255.0;
        double g = ((argb >> 8) & 0xFF) / 255.0;
        double b = (argb & 0xFF) / 255.0;
        return 0.299 * r + 0.587 * g + 0.114 * b < 0.5;
    }

    /** Test seam: the same theme without a Context. */
    static OverlayTheme forTest(boolean dark, String packageName) {
        return new OverlayTheme(dark, accentFor(packageName));
    }

    /** The host app's brand colour, by package (also matches the {@code .morphe} side-by-side copies). */
    static int accentFor(String packageName) {
        String p = packageName == null ? "" : packageName;
        if (p.startsWith("com.myntra")) return 0xFFE5325D;
        if (p.startsWith("com.flipkart")) return 0xFF2874F0;
        if (p.startsWith("com.meesho")) return 0xFF9F2089;
        return 0xFF067D62;
    }

    // ---- small view helpers shared by the FAB and the ranked sheet ----

    static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
            context.getResources().getDisplayMetrics()));
    }

    static void toast(Context context, String message) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
            // cosmetic
        }
    }

    /** A rounded rectangle of one colour. */
    static GradientDrawable round(float radiusPx, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(radiusPx);
        d.setColor(color);
        return d;
    }
}
