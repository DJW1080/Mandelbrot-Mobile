package au.djw.mandelbrot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.Test;

public final class OrbitTest {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal TINY = new BigDecimal("1e-1024");

    @Test public void allFourFormulasMatchAnIndependentDecimalIteration() {
        for (int formula = 0; formula <= 3; ++formula) {
            compare(new BigDecimal("-0.637"), new BigDecimal("0.413"),
                    new BigDecimal("1e-47"), formula, -.8, .156, 100);
            compare(new BigDecimal("-0.23"), new BigDecimal("-0.195"),
                    TINY, formula, .123, -.25, 32);
        }
    }

    @Test public void resolvesAnEscapingPointMoreThanAThousandDigitsPastMinusTwo() {
        // The binary64 centre is exactly -2 and stays bounded indefinitely.
        // This very close neighbour only leaves its vicinity after 1,700 steps.
        double[] points = compare(BigDecimal.valueOf(-2).subtract(TINY), ZERO,
                TINY, 0, 0, 0, 2000);
        assertTrue(points.length > 3400 && points.length < 4002);
        assertTrue(points[points.length - 2] > 256);
        double[] bounded = Orbit.compute(BigDecimal.valueOf(-2), ZERO, TINY, 0, 0, 0, 2000, null);
        assertEquals(4002, bounded.length);
        assertEquals(2, bounded[4000], 0);
    }

    @Test public void juliaStartsAtPixelAndPreservesBinaryConstant() {
        // The binary double 0.09 differs slightly from the decimal square of 0.3.
        double[] points = Orbit.compute(ZERO, new BigDecimal("0.3"), TINY, 1, .09, .125, 1, null);
        assertEquals(0, points[0], 0);
        assertEquals(.3, points[1], 0);
        assertEquals(new BigDecimal(.09).subtract(new BigDecimal("0.09")).doubleValue(), points[2], 0);
        assertEquals(.125, points[3], 0);
    }

    @Test public void juliaRetainsASquaredSubnormalDisplacement() {
        BigDecimal tiny = new BigDecimal("1e-400");
        double[] points = Orbit.compute(ZERO, tiny, tiny, 1, -2, 0, 1500, null);
        // z0=i*10^-400 gives z1=-2-10^-800. Losing the final term would
        // leave the orbit fixed at 2, even though it escapes after 1333 steps.
        assertTrue(points.length > 2600 && points.length < 2800);
        assertTrue(points[points.length - 2] > 256);
    }

    @Test public void strictRadiusIncludesTheFirstEscapedPoint() {
        BigDecimal edge = BigDecimal.valueOf(256);
        double[] exact = Orbit.compute(edge, ZERO, TINY, 0, 0, 0, 100, null);
        assertEquals(6, exact.length);
        assertEquals(65792, exact[4], 0);
        assertEquals(4, Orbit.compute(edge.add(TINY), ZERO, TINY, 0, 0, 0, 100, null).length);
        assertEquals(2, Orbit.compute(edge.add(TINY), ZERO, TINY, 1, 0, 0, 100, null).length);
    }

    @Test public void tinyDisplacementBreaksARoundingTieInEitherDirection() {
        BigDecimal midpoint = BigDecimal.ONE.add(new BigDecimal(Math.scalb(1.0, -53)));
        BigDecimal above = midpoint.add(TINY);
        double[] points = Orbit.compute(above, above.negate(), TINY, 0, 0, 0, 1, null);
        assertEquals(Math.nextUp(1.0), points[2], 0);
        assertEquals(Math.nextDown(-1.0), points[3], 0);

        BigDecimal half = new BigDecimal(Double.MIN_VALUE).divide(BigDecimal.valueOf(2));
        BigDecimal subnormal = half.add(TINY);
        points = Orbit.compute(subnormal, subnormal.negate(), TINY, 0, 0, 0, 1, null);
        assertEquals(Double.MIN_VALUE, points[2], 0);
        assertEquals(-Double.MIN_VALUE, points[3], 0);
    }

    @Test public void exactPeriodicTailRetainsEveryOrbitIndex() {
        double[] points = Orbit.compute(BigDecimal.valueOf(-1), ZERO, TINY, 0, 0, 0, 25_001, null);
        assertEquals(50_004, points.length);
        for (int i = 0; i < points.length; i += 2) {
            assertEquals((i / 2) % 2 == 0 ? 0 : -1, points[i], 0);
            assertEquals(0, points[i + 1], 0);
        }
    }

    @Test public void iterationLimitAndCancellationAreRespected() {
        assertEquals(2, Orbit.compute(ZERO, ZERO, TINY, 0, 0, 0, 0, null).length);
        AtomicBoolean stop = new AtomicBoolean();
        assertEquals(20_002, Orbit.compute(ZERO, ZERO, BigDecimal.ONE, 0, 0, 0, 10_000, stop).length);
        stop.set(true);
        assertNull(Orbit.compute(ZERO, ZERO, TINY, 0, 0, 0, 10_000, stop));
    }

    // Decimal arithmetic with extra precision and separate squares provides
    // an independent oracle for both the recurrence and its escape index.
    private static double[] compare(BigDecimal x, BigDecimal y, BigDecimal width,
                                    int formula, double jx, double jy, int iterations) {
        double[] points = Orbit.compute(x, y, width, formula, jx, jy, iterations, null);
        MathContext mc = new MathContext(width.scale() + 120, RoundingMode.HALF_EVEN);
        BigDecimal a = formula == 1 ? x : ZERO;
        BigDecimal b = formula == 1 ? y : ZERO;
        BigDecimal cr = formula == 1 ? new BigDecimal(jx) : x;
        BigDecimal ci = formula == 1 ? new BigDecimal(jy) : formula == 2 ? y.negate() : y;
        int used = 0;
        for (int n = 0; n <= iterations; ++n) {
            assertTrue("early escape at " + n, used + 1 < points.length);
            assertEquals(a.doubleValue(), points[used++], Math.ulp(a.doubleValue()));
            assertEquals(b.doubleValue(), points[used++], Math.ulp(b.doubleValue()));
            BigDecimal aa = a.multiply(a, mc), bb = b.multiply(b, mc);
            if (aa.add(bb, mc).compareTo(BigDecimal.valueOf(65536)) > 0) break;
            if (formula == 2) {
                a = a.abs();
                b = b.abs();
            } else if (formula == 3) {
                b = b.negate();
            }
            b = a.add(a).multiply(b, mc).add(ci, mc);
            if (b.signum() == 0) b = ZERO; // Avoid carrying ever larger scales for an exact zero.
            a = aa.subtract(bb, mc).add(cr, mc);
        }
        assertEquals(used, points.length);
        return points;
    }
}
