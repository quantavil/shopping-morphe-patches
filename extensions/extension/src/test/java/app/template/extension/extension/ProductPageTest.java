package app.template.extension.extension;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ProductPageTest {

    // Shape captured from Myntra 4.2611.16 opening a product from a search listing.
    private static final String PDP = "{\"uuid\":\"x\",\"pagenameWithContext\":\"pdp-myntra\",\"request\":{\"body\":"
        + "{\"pageContext\":{},\"pageUri\":\"/v3/layout/30824180?isMnowCalloutDisplayedInSrc=false\"},"
        + "\"headers\":{},\"uri\":\"/v3/layout/30824180?isMnowCalloutDisplayedInSrc=false\"}}";

    @Test
    public void myntraProductRequestGivesALinkPriceHistoryResolves() {
        assertEquals("https://www.myntra.com/30824180", ProductPage.myntraLink(PDP));
    }

    @Test
    public void otherMyntraPagesAndLazyPartsAreNotProducts() {
        assertNull(ProductPage.myntraLink("{\"pagenameWithContext\":\"search\",\"uri\":\"/v3/layout/123?x=1\"}"));
        assertNull(ProductPage.myntraLink("{\"pagenameWithContext\":\"pdp-myntra\",\"uri\":\"/v3/layout/lazy/3/30824180?x=1\"}"));
        assertNull(ProductPage.myntraLink(null));
    }

    @Test
    public void aLayoutRequestForAnotherPageEndsProductMode() {
        ProductPage.clear();
        ProductPage.onMyntraRequest(PDP);
        assertEquals("https://www.myntra.com/30824180", ProductPage.current());
        ProductPage.onMyntraRequest("{\"pagenameWithContext\":\"search\",\"uri\":\"/v3/layout/9?x=1\"}");
        assertNull(ProductPage.current());
    }

    // Flipkart 9.16: the page uri of a tapped product.
    private static final String FK = "/red-chief-skinny-men-black-jeans/p/itm0fe0f2f32e1c1?pid=JEAHEH9UCMS2FQ4F"
        + "&lid=LSTJEAHEH9UCMS2FQ4FPW8PYJ&hl_lid=&marketplace=FLIPKART&fm=eyJ3dHAiOiJhdGxhcyJ9&ctx=eyJkZWxpdmVyZWRCeSI6IiJ9";

    @Test
    public void flipkartProductUriGivesItsCanonicalLink() {
        assertEquals("https://www.flipkart.com/red-chief-skinny-men-black-jeans/p/itm0fe0f2f32e1c1?pid=JEAHEH9UCMS2FQ4F",
            ProductPage.flipkartLink(FK));
    }

    @Test
    public void flipkartListingAndOtherUrisAreNotProducts() {
        assertNull(ProductPage.flipkartLink("/search?q=mens+jeans&sort=popularity"));
        assertNull(ProductPage.flipkartLink("/mens-jeans-store?otracker=x"));
        assertNull(ProductPage.flipkartLink(null));
    }

    // Meesho 30.2: the widget feed requested for a product page.
    private static final String MEESHO = "{\"cursor\":\"2026-12-03 21:33:24\",\"widget_groups\":[{\"id\":39656,"
        + "\"data\":{\"catalog_id\":602699675,\"metadata\":{\"product_id\":1133298574,\"previous_screen\":\"widget\"},"
        + "\"product_id\":1133298574}}]}";

    @Test
    public void meeshoProductFeedGivesTheBaseThirtySixShareLink() {
        assertEquals("https://www.meesho.com/s/p/" + Long.toString(1133298574L, 36), ProductPage.meeshoLink(MEESHO));
    }

    @Test
    public void meeshoListingsAreNotProducts() {
        assertNull(ProductPage.meeshoLink("{\"catalogs\":[{\"id\":1,\"hero_pid\":5,\"name\":\"x\"}]}"));
        assertNull(ProductPage.meeshoLink(null));
    }
}
