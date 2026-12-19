package au.djw.mandelbrot;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** A single high-precision reference trajectory for the native perturbation renderer. */
final class Orbit {
    private static final int JULIA = 1, SHIP = 2, TRICORN = 3;
    private static final double BITS_PER_DIGIT = Math.log(10) / Math.log(2);
    private static final int GUARD_BITS = 160;

    private Orbit() {}

    /**
     * Interleaved real and imaginary components, from z[0] through the first
     * iterate outside radius 256 or z[iterations]. Only the output is rounded
     * to doubles. A cancelled calculation returns null.
     */
    static double[] compute(BigDecimal x, BigDecimal y, BigDecimal width, int formula,
                            double juliaX, double juliaY, int iterations, AtomicBoolean stop) {
        if (stop != null && stop.get()) return null;
        if (width.signum() <= 0 || formula < 0 || formula > TRICORN || iterations < 0)
            throw new IllegalArgumentException("Invalid reference orbit parameters");

        // Count fractional digits without converting a tiny viewport to double.
        // Leave headroom beyond the pixel scale for error accumulated along the orbit.
        long digits = Math.max(0L, (long) width.scale() - width.precision() + 1);
        int bits = Math.toIntExact((long) Math.ceil(digits * BITS_PER_DIGIT) + GUARD_BITS);
        BigDecimal cx = x, cy = formula == SHIP ? y.negate() : y;
        if (formula == JULIA) {
            // Preserve the exact binary constants used by the normal renderer.
            cx = new BigDecimal(juliaX);
            cy = new BigDecimal(juliaY);
            // Near the Julia critical point the first step squares the
            // initial displacement. Its scale can be as small as width².
            BigDecimal magnitude = x.abs().max(y.abs()).max(width);
            int loss = Math.max(0,magnitude.scale() - magnitude.precision() + 1);
            bits = Math.addExact(bits,(int)Math.ceil(loss * BITS_PER_DIGIT));
            bits = Math.max(bits, Math.max(cx.scale(), cy.scale()));
        }
        BigDecimal unit = new BigDecimal(BigInteger.ONE.shiftLeft(bits));
        BigInteger cr = fixed(cx, unit), ci = fixed(cy, unit);
        BigInteger real = formula == JULIA ? fixed(x, unit) : BigInteger.ZERO;
        BigInteger imag = formula == JULIA ? fixed(y, unit) : BigInteger.ZERO;
        BigInteger limitSquared = BigInteger.ONE.shiftLeft(Math.multiplyExact(bits + 8, 2));

        long length = 2L * (iterations + 1L);
        double[] points = new double[(int) Math.min(length, 2 * (4096 + 1))];
        BigInteger savedReal = real, savedImag = imag;
        int used = 0, saved = 0;
        while (true) {
            if (stop != null && stop.get()) return null;
            // High zooms can request tens of thousands of iterations. Compare
            // against a checkpoint at powers of two, using the full integers.
            // Repeated doubles alone would miss tiny changes near a repeller.
            if (used > 0 && real.equals(savedReal) && imag.equals(savedImag)) {
                if (points.length != length) points = Arrays.copyOf(points, Math.toIntExact(length));
                while (used < length) {
                    if (stop != null && stop.get()) return null;
                    int count = Math.min(used - saved, points.length - used);
                    System.arraycopy(points, saved, points, used, count);
                    used += count;
                }
                return points;
            }
            if ((used & (used - 1)) == 0) {
                savedReal = real;
                savedImag = imag;
                saved = used;
            }
            if (used == points.length)
                points = Arrays.copyOf(points, Math.toIntExact(Math.min(length, 2L * used)));
            points[used++] = component(real, bits);
            points[used++] = component(imag, bits);
            if (used == length) break;

            // Below 128 in both components the radius cannot exceed 256.
            // Near the boundary compare exact squares, including the equality case.
            if (Math.max(real.bitLength(), imag.bitLength()) > bits + 7 &&
                    real.multiply(real).add(imag.multiply(imag)).compareTo(limitSquared) > 0)
                break;

            // (a+b)(a-b) and 2ab need only two arbitrary-precision products.
            BigInteger difference = real.add(imag).multiply(real.subtract(imag));
            BigInteger product = real.multiply(imag);
            if (formula == SHIP) product = product.abs();
            else if (formula == TRICORN) product = product.negate();
            real = roundedShift(difference, bits).add(cr);
            imag = roundedShift(product, bits - 1).add(ci);
        }
        return used == points.length ? points : Arrays.copyOf(points, used);
    }

    private static BigInteger fixed(BigDecimal value, BigDecimal unit) {
        return value.multiply(unit).setScale(0, RoundingMode.HALF_EVEN).toBigIntegerExact();
    }

    private static BigInteger roundedShift(BigInteger product, int shift) {
        BigInteger result = product.shiftRight(shift);
        return product.testBit(shift - 1) ? result.add(BigInteger.ONE) : result;
    }

    private static double component(BigInteger value, int bits) {
        // Round once, before any floating conversion. Binary64 keeps 53 bits
        // and its smallest subnormal has exponent -1074. The scaled integer
        // itself can far exceed the maximum finite double.
        if (value.signum() == 0) return 0;
        int skip = Math.max(0, Math.max(value.bitLength() - 53, bits - 1074));
        long leading = value.shiftRight(skip).longValue();
        if (skip > 0 && value.testBit(skip - 1) &&
                ((leading & 1) != 0 || value.getLowestSetBit() < skip - 1)) leading++;
        if (leading == 0 && value.signum() < 0) return -0.0;
        return Math.scalb((double) leading, skip - bits);
    }
}
