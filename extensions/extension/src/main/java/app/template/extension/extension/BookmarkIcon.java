package app.template.extension.extension;

/** Outlined bookmark icon drawn on a 24x24 grid for Save item / Saved toggles. */
final class BookmarkIcon extends LineIcon {

    static final String SVG_PATH = "M6 4h12v17l-6-4-6 4z";

    BookmarkIcon(int color) {
        super(color);
        seg(6, 4, 18, 4);
        seg(18, 4, 18, 21);
        seg(18, 21, 12, 17);
        seg(12, 17, 6, 21);
        seg(6, 21, 6, 4);
    }
}
