package au.djw.mandelbrot;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;

import static java.math.BigDecimal.valueOf;

/** Camera model shared by the explorer, thumbnails and Android screen saver. */
final class Tour {
    record Place(String name, String caption, double x, double y, double start, double end) {}
    // Stable storage IDs match the Windows edition and the native reference orbits.
    static final Place[] PLACES = {
        new Place("Whole set", "Hold to zoom, slide to steer.", -1.76, 0, 6, .14),
        new Place("Miniature Mandelbrot", "A small copy on the antenna.", -1.76, 0, .14, .046),
        new Place("Deep star", "Six rays studded with smaller stars.", .4245127190500397, .20753022816674532, 4e-13, 4e-15),
        new Place("Pinwheel", "Curled spokes around a fine hub.", .3842204298836765, .09842538008758565, 1.2e-27, 1.2e-29),
        new Place("Deep crosses", "Four fronds meet at a point.", .36636298342276435, .5915337732614453, 4e-14, 4e-16),
        new Place("Deep branches", "A web of eight branching arms.", -.3915179598266063, .6778883727235296, 4e-30, 4e-32),
        new Place("Deep fork", "A fork at the edge of a filament.", .0016429555471498961, .8224665300190914, 2e-20, 2e-22),
        new Place("Googol spiral", "Five arms spiral into the distance.", .45494632120659206, .3275915048610586, 6e-100, 6e-102),
        new Place("Bulb junction", "Between the two largest bulbs.", -.746, .098, .32, .013),
        new Place("Seahorse Valley", "A winding shore of paired curls.", -.743643887037151, .13182590420533, .09, .00065),
        new Place("Spiral heart", "Nested scrolls inside the valley.", -.7450048, .1130054, .0048, .00006),
        new Place("Spiral garden", "A chain of smaller spirals.", -.8032529432337429, .17804437382008656, .047, .00002),
        new Place("Northern satellite", "A crown of delicate branches.", -.127, .889, .64, .028),
        new Place("Northern filaments", "Slender threads on the upper rim.", -.16, 1.0405, .16, .012),
        new Place("Three rivers", "Three branches fan into a delta.", -.10109636384562216, .9562865108091415, .135, .001),
        new Place("Antenna island", "An island on the western tip.", -1.94115, 0, .068, .007)
    };
    static final int[] ORDER = {0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15};
    static final String[] PALETTES = {"Aurora", "Ember", "Ocean", "Forest", "Violet", "Sunset",
        "Ice", "Rose", "Copper", "Neon", "Sandstone", "Monochrome", "Cobalt & gold"};
    static final String[] FORMULAS = {"Mandelbrot", "Julia", "Burning Ship", "Tricorn"};
    static final String[] QUALITIES = {"Eco", "Balanced", "High", "Ultra"};
    static final int[] SAMPLES = {1,1,2,4};
    static final double SECONDS = 32;

    int place, formula = 0, palette = 12, quality = 1, iterations = 0;
    double position, phase, speed = 1;
    boolean cycle, repeat, manual;
    double juliaX = -.8, juliaY = .156;
    BigDecimal x, y, span;
    static final BigDecimal OVERVIEW = valueOf(6);
    private static final BigDecimal HOME_X = valueOf(-.75);
    static final BigDecimal WIDEST = valueOf(12);
    private static final MathContext WIDTH_PRECISION = MathContext.DECIMAL128;

    Tour() { home(); }

    // Keep the user's palette, quality and playback settings. The free
    // camera shares its starting position with the first frame of the tour.
    void home() {
        select(0);
        manual = true;
    }

    boolean atHome() {
        return formula == 0 && place == 0 && manual && span.compareTo(OVERVIEW) == 0
                && x.compareTo(HOME_X) == 0 && y.signum() == 0;
    }

    int index() {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == place) return i;
        throw new IllegalStateException("Unknown place");
    }

    boolean deep() { return PlanePoint.hasAnchor(place,formula); }

    void select(int id) {
        place = id;
        formula = 0;
        phase = 0;
        seek(0);
    }

    void next(int increment) { select(ORDER[Math.floorMod(index() + increment, ORDER.length)]); }

    void seek(double fraction) {
        manual = false;
        position = clamp(fraction, 0, 1);
        Place p = PLACES[place];
        double width = p.start * Math.pow(p.end / p.start, position);
        span = valueOf(width);
        // For a deep place, store displacements instead of adding tiny values to c.
        x = valueOf(deep() ? 0 : p.x);
        y = valueOf(deep() ? 0 : p.y);
        if (place == 0) x = position == 0 ? HOME_X :
                valueOf(p.x + (HOME_X.doubleValue() - p.x) * (width - p.end) / (p.start - p.end));
    }

    void setFormula(int id) {
        if (id == 0) {
            home();
            return;
        }
        formula = id;
        manual = true;
        x = valueOf(id == 2 ? -.45 : 0);
        y = valueOf(id == 2 ? .45 : 0);
        span = valueOf(id == 3 ? 7.5 : 6);
        phase = 0;
    }

    void tick(double elapsedSeconds) {
        double next = position + elapsedSeconds * speed / SECONDS;
        double nextPhase = cycle ? (phase + elapsedSeconds * speed / 128) % 1 : phase;
        if (!repeat && next >= 1) next((int)next);
        phase = nextPhase;
        seek(next % 1);
    }

    // In full screen, leave a small margin around the antenna and both
    // poles. Use the same projection for rendering and gesture coordinates.
    private double fit(double aspect, boolean fullScreen) {
        if (fullScreen && formula == 0) return Math.max(.48, aspect * .45);
        return Math.max(.6, aspect * 9 / 16);
    }
    static double clamp(double v, double min, double max) { return Math.max(min, Math.min(v, max)); }
    static double speedAt(int progress) { return .01 * Math.pow(200, progress / 1000.0); }
    // One doubling per second, with no large catch-up jump after a stalled frame.
    static double holdFactor(long elapsedMillis) {
        return Math.pow(2, clamp(elapsedMillis, 0, 100) / 1000);
    }
    int speedProgress() { return (int)Math.round(Math.log(speed / .01) / Math.log(200) * 1000); }

    void transform(double aspect, double oldX, double oldY, double newX, double newY, double factor) {
        transform(aspect, false, oldX, oldY, newX, newY, factor);
    }

    /** Move the point under the old centroid to the new one. Units are viewport widths. */
    void transform(double aspect, boolean fullScreen, double oldX, double oldY,
                   double newX, double newY, double factor) {
        if (!(factor > 0 && Double.isFinite(factor))) return;
        manual = true;
        BigDecimal before = span;
        span = before.divide(valueOf(factor), WIDTH_PRECISION).min(WIDEST);
        BigDecimal fit = valueOf(fit(aspect, fullScreen));
        // Add displacements without rounding the centre. In particular, an
        // off-centre pinch can move the 500th decimal place of a number near 1.
        x = x.add(before.multiply(valueOf(oldX)).subtract(span.multiply(valueOf(newX))).multiply(fit));
        y = y.add(before.multiply(valueOf(oldY)).subtract(span.multiply(valueOf(newY))).multiply(fit));
    }

    void zoomFrom(BigDecimal startWidth, int progress) {
        // A relative slider. Each stroke covers four decades either way.
        span = startWidth.divide(valueOf(Math.pow(10, (progress - 500) / 125.0)),
                WIDTH_PRECISION).min(WIDEST);
    }

    BigDecimal magnification() { return OVERVIEW.divide(span,WIDTH_PRECISION).stripTrailingZeros(); }

    void goTo(BigDecimal real, BigDecimal imaginary, BigDecimal zoom) {
        BigDecimal width = OVERVIEW.divide(zoom, WIDTH_PRECISION);
        PlanePoint here = PlanePoint.resolve(place,formula,x,y,span);
        if (real.compareTo(here.x()) != 0 || imaginary.compareTo(here.y()) != 0) {
            // An entered point is absolute, independent of the selected tour.
            if (formula == 0) { place = 0; position = 0; }
            x = real;
            y = imaginary;
        }
        manual = true;
        span = width;
    }

    int iterationCount() {
        int base = 256 * (quality + 1);
        int power = span.precision() - span.scale() - 1;
        double mantissa = span.scaleByPowerOfTen(-power).doubleValue();
        double octaves = Math.max(0, (Math.log(3.6 / mantissa) - power * Math.log(10)) / Math.log(2));
        // Tiny copies of the set often first appear after several thousand
        // iterations. Grow the budget more quickly in free exploration, then
        // continue growing with depth instead of fixing an upper limit.
        double automatic = base + base / 8.0 * Math.min(octaves,40)
                + base / 32.0 * Math.max(0,octaves-40);
        if (manual) automatic += base / 5.0 * clamp(octaves-8,0,32);
        int limit = iterations == 0 ? (int)Math.ceil(automatic) : iterations;
        return deep() ? Math.max(limit, place % 2 == 1 ? 2048 : 1024) : limit;
    }

    Frame frame(double aspect) { return frame(aspect, false); }

    Frame frame(double aspect, boolean fullScreen) {
        return new Frame(place, formula, palette, iterationCount(), SAMPLES[quality], x, y,
                span.multiply(valueOf(fit(aspect, fullScreen))), phase, juliaX, juliaY, deep() && !manual);
    }

    String title() {
        if (formula != 0 || (manual && place == 0 && !atHome())) return FORMULAS[formula];
        return PLACES[place].name;
    }

    static String zoom(double span) { return zoom(valueOf(span)); }

    static String zoom(BigDecimal span) {
        BigDecimal z = OVERVIEW.divide(span,MathContext.DECIMAL64);
        int power = z.precision() - z.scale() - 1;
        if (power < 5) return decimal(z.doubleValue()) + "×";
        double significand = z.scaleByPowerOfTen(-power).doubleValue();
        if (significand >= 9.995) { power++; significand = 1; }
        StringBuilder superscript = new StringBuilder();
        for (char c : Integer.toString(power).toCharArray())
            superscript.append("⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(c - '0'));
        return (significand < 1.005 ? "" : decimal(significand) + " × ") + "10" + superscript + "×";
    }

    private static String decimal(double d) {
        String s = String.format(Locale.ROOT, d < 10 ? "%.2f" : d < 100 ? "%.1f" : "%.0f", d);
        if (s.endsWith(".00")) return s.substring(0, s.length() - 3);
        if (s.contains(".") && s.endsWith("0")) return s.substring(0, s.length() - (s.endsWith(".0") ? 2 : 1));
        return s;
    }

    String details() { return details(false); }

    String details(boolean compact) {
        Place p = PLACES[place];
        String point = "(" + coordinate(x, compact) + ", " + coordinate(y, compact) + ")";
        String centre = deep() ? "Reference ≈ (" + p.x + ", " + p.y + ")\nOffset " + point : "Centre " + point;
        if (!compact && deep()) {
            PlanePoint resolved = PlanePoint.resolve(place, formula, x, y, span);
            centre += "\nCentre ≈ (" + resolved.x() + ", " + resolved.y() + ")";
        }
        return title() + " · " + zoom(span) + "\n" + centre + "\nReference width " + span.stripTrailingZeros() +
            (formula == 1 ? "\nJulia c (" + juliaX + ", " + juliaY + ")" : "") +
            "\n" + PALETTES[palette] + " · " + QUALITIES[quality] + " · " + iterationCount() + " iterations";
    }

    private static String coordinate(BigDecimal number, boolean compact) {
        if (compact && number.precision() > 36) return number.round(MathContext.DECIMAL64) + "…";
        return number.stripTrailingZeros().toString();
    }
}
