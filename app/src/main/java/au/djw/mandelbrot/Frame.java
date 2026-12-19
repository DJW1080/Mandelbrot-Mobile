package au.djw.mandelbrot;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import static java.math.BigDecimal.valueOf;

/** Immutable render request. X and Y are absolute except at the six algebraic
 * tour centres, where they are exact displacements from the named point. */
record Frame(int place, int formula, int palette, int iterations, int samples,
             BigDecimal x, BigDecimal y, BigDecimal span, double phase, double juliaX, double juliaY,
             boolean presetTour) {
    Frame(int place, int formula, int palette, int iterations, int samples,
          double x, double y, double span, double phase, double juliaX, double juliaY) {
        this(place, formula, palette, iterations, samples, valueOf(x), valueOf(y), valueOf(span),
                phase, juliaX, juliaY, false);
    }

    Frame draft(double margin) {
        return new Frame(place, formula, palette, iterations, 1, x, y,
                span.multiply(valueOf(margin)), phase, juliaX, juliaY, presetTour);
    }

    Frame thumbnail() { return draft(1); }

    // Keep the fast analytic path for the precomputed tour itself. All deep
    // free views use their own reference, including views dragged off a preset.
    boolean needsOrbit() {
        return !presetTour && span.compareTo(BigDecimal.valueOf(1e-7)) < 0;
    }

    PlanePoint centre() { return PlanePoint.resolve(place,formula,x,y,span); }

    // Divide after subtraction. Absolute coordinates can round to the same
    // double and both widths can be smaller than the smallest subnormal.
    private double units(BigDecimal length) {
        return length.signum() == 0 ? 0 : length.divide(span, MathContext.DECIMAL64).doubleValue();
    }

    double scaleFrom(Frame old) { return units(old.span); }
    double shiftX(Frame old) { return units(old.x.subtract(x)); }
    double shiftY(Frame old) { return units(y.subtract(old.y)); }

    record BinaryWidth(double mantissa, int exponent) {}

    /** Split width into a normalised mantissa and an independent binary power.
     * Only the 53 leading bits go through a double, never the unscaled width. */
    BinaryWidth binaryWidth() { return binaryWidth(span); }

    static BinaryWidth binaryWidth(BigDecimal span) {
        BigInteger numerator = span.unscaledValue();
        BigInteger denominator = BigInteger.TEN.pow(Math.max(0,span.scale()));
        if (span.scale() < 0) numerator = numerator.multiply(BigInteger.TEN.pow(-span.scale()));
        int exponent = numerator.bitLength() - denominator.bitLength();
        if (exponent >= 0 && numerator.compareTo(denominator.shiftLeft(exponent)) < 0 ||
                exponent < 0 && numerator.shiftLeft(-exponent).compareTo(denominator) < 0) exponent--;
        BigInteger[] quotient = numerator.shiftLeft(60 - exponent).divideAndRemainder(denominator);
        BigInteger bits = quotient[1].signum() == 0 ? quotient[0] : quotient[0].setBit(0);
        double mantissa = Math.scalb(bits.doubleValue(), -60);
        return mantissa == 2 ? new BinaryWidth(1,exponent + 1) : new BinaryWidth(mantissa, exponent);
    }
}
