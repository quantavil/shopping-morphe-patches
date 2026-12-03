package app.template.extension.extension;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The product page the user is on, for the native apps: while one is open the floating button
 * turns into a trend line that opens that product's price history.
 *
 * <p>A page is noted when the app asks its server for it, and dropped when the Back key is
 * pressed (the app navigates back without a request) or another kind of page is requested.
 */
final class ProductPage {

    private ProductPage() {}

    private static volatile String sUrl;

    /** The link of the product page being viewed, or null. */
    static String current() {
        return sUrl;
    }

    static void note(String url) {
        if (url == null) return;
        sUrl = url;
        SortOverlay.install();
    }

    static void clear() {
        sUrl = null;
    }

    private static final Pattern MYNTRA_PAGE = Pattern.compile("\"pagenameWithContext\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern MYNTRA_STYLE = Pattern.compile("/v3/layout/(\\d+)[?\"&]");

    /**
     * Myntra's layout request for a product page carries {@code "pagenameWithContext":"pdp-myntra"}
     * and the style id in {@code /v3/layout/<id>}; {@code myntra.com/<id>} is a link Price History
     * resolves. Returns that link, or null when the request is for something else.
     */
    static String myntraLink(String request) {
        if (request == null) return null;
        Matcher page = MYNTRA_PAGE.matcher(request);
        if (!page.find() || !page.group(1).startsWith("pdp")) return null;
        Matcher style = MYNTRA_STYLE.matcher(request);
        return style.find() ? "https://www.myntra.com/" + style.group(1) : null;
    }

    /** A layout request for a page that is not a product page ends product mode. */
    static void onMyntraRequest(String request) {
        String link = myntraLink(request);
        if (link != null) {
            note(link);
        } else if (request != null && MYNTRA_PAGE.matcher(request).find()) {
            clear();
        }
    }

    private static final Pattern FLIPKART_PDP = Pattern.compile("^(/[^/?#]+/p/itm[A-Za-z0-9]+)\\?(?:.*&)?pid=([A-Z0-9]+)");

    /**
     * Flipkart opens a product as the page uri {@code /<slug>/p/itm<id>?pid=<PID>&...}. Returns
     * the canonical product link, or null for any other page.
     */
    static String flipkartLink(String pageUri) {
        if (pageUri == null) return null;
        Matcher m = FLIPKART_PDP.matcher(pageUri);
        return m.find() ? "https://www.flipkart.com" + m.group(1) + "?pid=" + m.group(2) : null;
    }

    static void onFlipkartUri(String pageUri) {
        note(flipkartLink(pageUri));
    }

    private static final Pattern MEESHO_PDP =
        Pattern.compile("\"metadata\"\\s*:\\s*\\{\\s*\"product_id\"\\s*:\\s*(\\d+)\\s*,\\s*\"previous_screen\"");

    /**
     * The widget feed Meesho requests for a product page carries
     * {@code "metadata":{"product_id":N,"previous_screen":...}}; the share link is
     * {@code meesho.com/s/p/<N in base 36>}.
     */
    static String meeshoLink(String response) {
        if (response == null || response.indexOf("\"previous_screen\"") < 0) return null;
        Matcher m = MEESHO_PDP.matcher(response);
        if (!m.find()) return null;
        try {
            return "https://www.meesho.com/s/p/" + Long.toString(Long.parseLong(m.group(1)), 36);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void onMeeshoResponse(String response) {
        note(meeshoLink(response));
    }
}
