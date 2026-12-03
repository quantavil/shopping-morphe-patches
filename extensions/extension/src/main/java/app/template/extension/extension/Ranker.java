package app.template.extension.extension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The ordering rules, shared by every app and by the ranked list.
 *
 * <ul>
 *   <li>{@code COUNT}: most ratings first; ties go to the higher average.</li>
 *   <li>{@code RATING}: highest average first; ties go to more ratings.</li>
 *   <li>{@code BEST}: Bayesian average (see {@link #bayes}); ties go to more ratings.</li>
 *   <li>A product with nothing to sort by (no count / no rating) goes last and
 *       keeps its original order. Unknown is never treated as zero.</li>
 *   <li>The 4★+ filter drops products rated below 4.0. A product with no rating
 *       is unknown, not "below 4", so it is kept.</li>
 * </ul>
 */
final class Ranker {

    private Ranker() {}

    static final double MIN_RATING = 4.0;
    /** From this many ratings on, colours of one style are matched on brand + numbers alone. */
    private static final int LARGE_COUNT = 1000;
    private static final java.util.regex.Pattern NON_ALNUM = java.util.regex.Pattern.compile("[^a-z0-9]+");

    /** How many ratings it takes for a product's own average to outweigh the prior. */
    private static final double PRIOR_COUNT = 50;
    /** The average assumed for a product with no ratings of its own. */
    private static final double PRIOR_RATING = 4.0;

    /**
     * Bayesian average, so a 5.0 from three ratings does not beat a 4.5 from twenty thousand.
     * -1 when either number is unknown.
     */
    static double bayes(double rating, int count) {
        if (rating <= 0 || count <= 0) return -1;
        return (count * rating + PRIOR_COUNT * PRIOR_RATING) / (count + PRIOR_COUNT);
    }

    /** True when the 4★+ filter would drop a product with this rating (-1 = unknown = kept). */
    static boolean belowMin(double rating) {
        return rating > 0 && rating < MIN_RATING;
    }

    /**
     * Compares two products for {@code mode}: negative when {@code a} ranks
     * ahead of {@code b}. Unknown values (-1) compare as the worst.
     */
    static int compare(SortState.Mode mode, double ratingA, int countA, double ratingB, int countB) {
        if (mode == SortState.Mode.BEST) {
            int byScore = Double.compare(bayes(ratingB, countB), bayes(ratingA, countA));
            return byScore != 0 ? byScore : Integer.compare(countB, countA);
        }
        if (mode == SortState.Mode.RATING) {
            int byRating = Double.compare(ratingB, ratingA);
            return byRating != 0 ? byRating : Integer.compare(countB, countA);
        }
        int byCount = Integer.compare(countB, countA);
        return byCount != 0 ? byCount : Double.compare(ratingB, ratingA);
    }

    /** Is there anything to sort by in this mode? */
    static boolean known(SortState.Mode mode, double rating, int count) {
        if (mode == SortState.Mode.BEST) return rating > 0 && count > 0;
        return mode == SortState.Mode.RATING ? rating > 0 : count > 0;
    }

    /**
     * The ranked view of {@code products}: filtered (optionally) and ordered by
     * {@code mode}; {@code OFF} keeps the order they were collected in.
     */
    static List<Product> rank(List<Product> products, SortState.Mode mode, boolean minFour) {
        List<Product> out = new ArrayList<>();
        for (Product p : products) {
            if (minFour && belowMin(p.rating)) continue;
            out.add(p);
        }
        if (mode == SortState.Mode.OFF) return out;
        // Stable sort: unknowns tie as the worst and keep their collected order.
        final SortState.Mode m = mode;
        Collections.sort(out, new Comparator<Product>() {
            @Override
            public int compare(Product a, Product b) {
                return Ranker.compare(m, a.rating, a.count, b.rating, b.count);
            }
        });
        return out;
    }

    /** One line of the ranked list: the best product, and how many other colours/variants it stands for. */
    static final class Row {
        final Product product;
        /** Other products with the same name, rating and rating count (colour variants). */
        final int variants;

        Row(Product product, int variants) {
            this.product = product;
            this.variants = variants;
        }
    }

    /**
     * Collapses colour variants. Sites list one product once per colour, each with its own
     * id but the same name and the same ratings (a style's reviews are shared). Rows keep the
     * ranked order, so the first of a group — its best-placed variant — is the one shown.
     * Products with neither a rating nor a rating count are never merged: nothing says they match.
     */
    static List<Row> collapse(List<Product> ranked) {
        java.util.Map<String, Integer> firstIndex = new java.util.HashMap<>();
        List<Product> shown = new ArrayList<>();
        List<Integer> extra = new ArrayList<>();
        for (Product p : ranked) {
            String key = variantKey(p);
            Integer at = key == null ? null : firstIndex.get(key);
            if (at == null) {
                if (key != null) firstIndex.put(key, shown.size());
                shown.add(p);
                extra.add(0);
            } else {
                extra.set(at, extra.get(at) + 1);
            }
        }
        List<Row> rows = new ArrayList<>(shown.size());
        for (int i = 0; i < shown.size(); i++) rows.add(new Row(shown.get(i), extra.get(i)));
        return rows;
    }

    /**
     * Colours of one style share a rating and a rating count, but the shade is part of the title.
     * A large, specific count (e.g. 240.6k) plus the brand (first word) is enough to tell they are
     * the same style; for small counts, where unrelated products can coincide, the whole title must
     * match. Null when there is nothing to compare.
     */
    static String variantKey(Product p) {
        if (!p.hasRating() && !p.hasCount()) return null;
        String name = NON_ALNUM.matcher(p.title.toLowerCase(java.util.Locale.ROOT)).replaceAll(" ").trim();
        if (p.hasCount() && p.count >= LARGE_COUNT) {
            int space = name.indexOf(' ');
            name = space < 0 ? name : name.substring(0, space);
        }
        return name + "|" + String.format(java.util.Locale.US, "%.1f", p.rating) + "|" + p.count;
    }

}
