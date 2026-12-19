package au.djw.mandelbrot;

import org.junit.Test;

import java.math.BigDecimal;
import java.math.MathContext;

import static org.junit.Assert.*;

public class PrecisionTest {
    @Test public void arbitraryWidthsKeepTheirBinaryScale() {
        Tour tour = new Tour();
        tour.select(0);
        for (String value : new String[]{"12", "6", ".5", "1e-10", "9.999998e-315", "3.7e-401", "1.04e-1800"}) {
            tour.span = new BigDecimal(value);
            Frame frame = tour.frame(1.25);
            Frame.BinaryWidth split = frame.binaryWidth();
            assertTrue(split.mantissa() >= 1 && split.mantissa() < 2);
            BigDecimal result = new BigDecimal(split.mantissa()).multiply(
                    BigDecimal.valueOf(2).pow(split.exponent(),MathContext.DECIMAL128));
            assertEquals(1,result.divide(frame.span(),MathContext.DECIMAL128).doubleValue(),3e-16);
        }
    }

    @Test public void deepRootsCanBeRefinedAgainWhenTheUserZoomsFurther() {
        int[] landings = {7,10,5,10,7,9};
        for (int i = 0; i < landings.length; ++i) {
            Tour t = new Tour();
            t.select(i + 2);
            Frame start = t.frame(.8);
            assertFalse(start.needsOrbit());
            PlanePoint first = start.centre();
            assertEquals(Tour.PLACES[i+2].x(),first.x().doubleValue(),2e-16);
            assertEquals(Tour.PLACES[i+2].y(),first.y().doubleValue(),2e-16);
            t.goTo(first.x(), first.y(),new BigDecimal("1e500"));
            Frame zoomed = t.frame(.8);
            assertTrue(zoomed.needsOrbit());
            assertTrue(zoomed.draft(1.12).needsOrbit());
            assertTrue(zoomed.thumbnail().needsOrbit());
            PlanePoint point = zoomed.centre();
            // The non-trivial preperiodic point obeys z[n] = -z[n-1].
            BigDecimal x = BigDecimal.ZERO, y = BigDecimal.ZERO;
            MathContext mc = new MathContext(535);
            for (int n = 1; n <= landings[i]; n++) {
                BigDecimal a = x.multiply(x).subtract(y.multiply(y)).add(point.x(),mc);
                BigDecimal b = x.multiply(y).multiply(BigDecimal.valueOf(2)).add(point.y(),mc);
                if (n == landings[i]) {
                    assertTrue("real residual at " + t.title(),a.add(x).abs().compareTo(new BigDecimal("1e-515")) < 0);
                    assertTrue("imaginary residual at " + t.title(),b.add(y).abs().compareTo(new BigDecimal("1e-515")) < 0);
                }
                x = a;
                y = b;
            }
            t.transform(.8,0,0,.25,-.125,2);
            PlanePoint moved = t.frame(.8).centre();
            assertEquals(0,moved.x().subtract(point.x()).compareTo(new BigDecimal("-4.5e-501")));
            assertEquals(0,moved.y().subtract(point.y()).compareTo(new BigDecimal("2.25e-501")));
        }
    }

    @Test public void automaticIterationsRevealTheSeahorseValleyBoundary() {
        Tour t = new Tour();
        t.goTo(new BigDecimal("-0.743643887037151"), new BigDecimal("0.13182590420533"),
                new BigDecimal("1e14"));
        assertTrue(t.iterationCount() > 3600);
        assertTrue(t.frame(1).needsOrbit());
    }

    @Test public void previewAndExportRememberTheSameCustomPoint() {
        Tour t = new Tour();
        for (int f = 0; f <= 3; f++) {
            t.setFormula(f);
            t.goTo(BigDecimal.ZERO,BigDecimal.ONE,new BigDecimal("1e425"));
            t.transform(.8,.3,-.05,-.12,.4,2);
            Frame full = t.frame(.8);
            assertEquals(full.centre(),full.thumbnail().centre());
            assertEquals(full.centre(),full.draft(1.12).centre());
            assertEquals(1.12,full.scaleFrom(full.draft(1.12)),1e-15);
            assertTrue(full.needsOrbit());
            assertEquals(f,full.formula());
        }
    }
}
