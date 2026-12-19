package au.djw.mandelbrot;

import java.math.BigDecimal;
import java.math.MathContext;

import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;

/** A point on the complex plane. A saved tour offset stays relative to the
 * algebraic point so that even future zooms can ask for more digits. */
record PlanePoint(BigDecimal x, BigDecimal y) {
    private static final int[] LANDING = {7, 10, 5, 10, 7, 9};
    private static final PlanePoint[] roots = new PlanePoint[LANDING.length];
    private static final int[] digits = new int[LANDING.length];

    static boolean hasAnchor(int place, int formula) {
        return formula == 0 && place >= 2 && place < 2 + LANDING.length;
    }

    static PlanePoint resolve(int place, int formula, BigDecimal x, BigDecimal y, BigDecimal span) {
        if (!hasAnchor(place, formula)) return new PlanePoint(x, y);
        int precision = Math.max(50, span.scale() - span.precision() + 45);
        PlanePoint reference = root(place - 2, precision);
        return new PlanePoint(reference.x.add(x), reference.y.add(y));
    }

    // z[n](c) + z[n-1](c) = 0 at each of the six deep tour centres.
    // Refine the neighbouring root by Newton iteration, doubling precision
    // as it converges. Only the values for these six roots are cached.
    private static synchronized PlanePoint root(int index, int precision) {
        if (digits[index] >= precision) return roots[index];
        Tour.Place p = Tour.PLACES[index + 2];
        PlanePoint c = roots[index] == null ? new PlanePoint(valueOf(p.x()), valueOf(p.y())) : roots[index];
        int good = Math.max(12, digits[index]);
        int target = Math.max(precision, good * 2);
        while (good < target + 8) {
            int count = Math.min(2 * good, target + 8);
            MathContext mc = new MathContext(count + 12);
            c = refine(c, LANDING[index], mc);
            good = count;
        }
        roots[index] = c;
        digits[index] = target;
        return c;
    }

    private static PlanePoint refine(PlanePoint c, int landing, MathContext mc) {
        PlanePoint z = new PlanePoint(ZERO, ZERO), derivative = z;
        PlanePoint one = new PlanePoint(ONE,ZERO);
        for (int i = 0; i < landing; i++) {
            PlanePoint next = z.times(z, mc).plus(c, mc);
            PlanePoint term = z.times(derivative, mc);
            PlanePoint slope = term.plus(term, mc).plus(one, mc);
            if (i + 1 == landing) {
                PlanePoint f = next.plus(z, mc);
                PlanePoint d = slope.plus(derivative, mc);
                PlanePoint product = f.times(new PlanePoint(d.x, d.y.negate()), mc);
                BigDecimal norm = d.x.multiply(d.x).add(d.y.multiply(d.y));
                return new PlanePoint(c.x.subtract(product.x.divide(norm, mc), mc),
                                      c.y.subtract(product.y.divide(norm, mc), mc));
            }
            z = next;
            derivative = slope;
        }
        throw new IllegalArgumentException("Invalid landing step");
    }

    private PlanePoint times(PlanePoint b, MathContext mc) {
        return new PlanePoint(x.multiply(b.x).subtract(y.multiply(b.y), mc),
                              x.multiply(b.y).add(y.multiply(b.x), mc));
    }

    private PlanePoint plus(PlanePoint b, MathContext mc) {
        return new PlanePoint(x.add(b.x, mc), y.add(b.y, mc));
    }
}
