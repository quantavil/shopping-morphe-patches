package app.template.extension.extension;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/**
 * A price-trend line with an arrowhead, drawn as a vector on a 24x24 grid, so it is crisp at any
 * size and takes the theme's colour (no emoji, no bitmap, no resources). The same shape is
 * {@link #SVG_PATH} for the Amazon page.
 */
final class TrendIcon extends Drawable {

    /** The same strokes as SVG path data, for a WebView page. */
    static final String SVG_PATH = "M3 17l6-6 4 3 8-8M15 6h6v6";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    TrendIcon(int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        path.moveTo(3, 17);
        path.lineTo(9, 11);
        path.lineTo(13, 14);
        path.lineTo(21, 6);
        path.moveTo(15, 6);
        path.lineTo(21, 6);
        path.lineTo(21, 12);
    }

    @Override public void draw(Canvas canvas) {
        int save = canvas.save();
        float scale = Math.min(getBounds().width(), getBounds().height()) / 24f;
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(scale, scale);
        paint.setStrokeWidth(2f);
        canvas.drawPath(path, paint);
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
