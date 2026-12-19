package au.djw.mandelbrot;

import android.graphics.Bitmap;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.concurrent.atomic.AtomicBoolean;

/** Blocking renderer shared by the live preview, place thumbnails and PNG export. */
final class Renderer {
    private static final int CORES = Math.min(4, Runtime.getRuntime().availableProcessors());

    static {
        System.loadLibrary("mandelbrot");
    }

    private Renderer() {}

    static Bitmap render(Frame frame, int width, int height) {
        return render(frame, width, height, null, null);
    }

    // The caller transfers exclusive ownership of an optional unused buffer.
    // A cancelled job returns null, never a partially painted bitmap.
    static Bitmap render(Frame frame, int width, int height, Bitmap unused, AtomicBoolean stop) {
        if (frame.palette() < 0 || frame.palette() >= 13 ||
                (frame.samples() != 1 && frame.samples() != 2 && frame.samples() != 4) ||
                frame.span().signum() <= 0) {
            throw new IllegalArgumentException("Invalid render settings");
        }
        if (stop != null && stop.get()) return null;
        double[] orbit = null;
        double x = frame.x().doubleValue(), y = frame.y().doubleValue();
        int exponent = 0, juliaExponent = 0;
        double widthUnits;
        if (frame.needsOrbit()) {
            PlanePoint centre = frame.centre();
            orbit = Orbit.compute(centre.x(), centre.y(), frame.span(), frame.formula(),
                    frame.juliaX(), frame.juliaY(), frame.iterations(), stop);
            if (orbit == null) return null;
            Frame.BinaryWidth scale = frame.binaryWidth();
            x = centre.x().doubleValue();
            y = centre.y().doubleValue();
            if (frame.formula() == 1 && Math.max(Math.abs(x),Math.abs(y)) < 1e-280) {
                BigDecimal size = centre.x().abs().max(centre.y().abs());
                if (size.signum() > 0) {
                    Frame.BinaryWidth start = Frame.binaryWidth(size);
                    x = centre.x().divide(size,MathContext.DECIMAL128).doubleValue() * start.mantissa();
                    y = centre.y().divide(size,MathContext.DECIMAL128).doubleValue() * start.mantissa();
                    juliaExponent = start.exponent();
                }
            }
            widthUnits = scale.mantissa();
            exponent = scale.exponent();
        } else {
            widthUnits = frame.span().doubleValue();
        }
        Bitmap target = unused;
        if (target == null || target.getWidth() != width || target.getHeight() != height) {
            target = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            target.setHasAlpha(false);
        }
        int threads = width * height < 32_768 ? 1 : CORES;
        boolean complete = draw(target, frame.place(), frame.formula(), frame.palette(),
                frame.iterations(), frame.samples(), x, y, widthUnits,
                frame.phase(), frame.juliaX(), frame.juliaY(), threads, stop, orbit, exponent, juliaExponent);
        return complete ? target : null;
    }

    static native int[] swatch(int palette);

    private static native boolean draw(Bitmap image, int place, int formula, int palette,
            int iterations, int samples, double x, double y, double span, double phase,
            double juliaX, double juliaY, int threads, AtomicBoolean stop, double[] orbit, int exponent,
            int juliaExponent);
}
