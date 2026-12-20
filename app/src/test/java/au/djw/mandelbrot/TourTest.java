package au.djw.mandelbrot;

import static org.junit.Assert.*;

import java.math.BigDecimal;
import org.junit.Test;

public class TourTest {
    private static final double WIDE = 16.0 / 9;

    @Test public void startupShowsTheWholeSetWithFreeZoomAndNoTourMotion() {
        Tour tour = new Tour();
        assertTrue(tour.atHome());
        assertEquals("1×", Tour.zoom(tour.span));
        for (double aspect : new double[]{.46, 1, 1.26, WIDE, 2.2}) {
            Frame frame = tour.frame(aspect);
            double halfWidth = frame.span().doubleValue() / 2;
            double halfHeight = halfWidth / aspect;
            assertTrue(frame.x().doubleValue() - halfWidth < -2);
            assertTrue(frame.x().doubleValue() + halfWidth > .5);
            assertTrue(halfHeight > 1.13);
            assertEquals(0, frame.y().signum());
        }
        Frame start = tour.frame(WIDE);
        tour.zoomFrom(tour.span, 750);
        assertFalse(tour.atHome());
        assertEquals("100×", Tour.zoom(tour.span));
        tour.home();
        assertEquals(start,tour.frame(WIDE));
        tour.seek(0);
        assertFalse(tour.manual);
        assertEquals(start,tour.frame(WIDE));
    }

    @Test public void fullScreenFitsTheWholeSetAndKeepsTheTappedPointFixed() {
        for (double aspect : new double[]{.46, 1, WIDE, 2.2}) {
            Tour tour = new Tour();
            Frame initial = tour.frame(aspect, true);
            double width = initial.span().doubleValue();
            assertTrue(initial.x().doubleValue() - width/2 < -2);
            assertTrue(initial.x().doubleValue() + width/2 > .5);
            assertTrue(width / aspect > 2.26);
            assertTrue(width < tour.frame(aspect).span().doubleValue());
            tour.transform(aspect, true, .25, -.1, .25, -.1, 2);
            Frame zoomed = tour.frame(aspect, true);
            assertEquals(width/2, zoomed.span().doubleValue(), 1e-15);
            assertEquals(initial.x().doubleValue() + width*.25,
                    zoomed.x().doubleValue() + width*.125, 1e-15);
            assertEquals(-width*.1, zoomed.y().doubleValue() - width*.05, 1e-15);
            assertEquals(zoomed.centre(), tour.frame(1.26, false).centre());
            assertEquals("2×", Tour.zoom(tour.span));
        }
    }

    @Test public void holdZoomUsesElapsedTimeAndLimitsStalls() {
        for (int frames : new int[]{10, 30, 60, 90, 120}) {
            double zoom = 1;
            for (int i = 0; i < frames; i++) {
                long elapsed = (i + 1) * 1000 / frames - i * 1000 / frames;
                assertTrue(Tour.holdFactor(elapsed) > 1);
                zoom *= Tour.holdFactor(elapsed);
            }
            assertEquals(2, zoom, 3e-14);
        }
        assertEquals(1, Tour.holdFactor(0), 0);
        assertEquals(Tour.holdFactor(100), Tour.holdFactor(3000), 0);
    }

    @Test public void holdingKeepsTheOffCentrePointFixedAtArbitraryDepth() {
        for (boolean full : new boolean[]{false, true}) {
            for (double aspect : new double[]{.46, 1.26, 2.2}) {
                Tour tour = new Tour();
                tour.goTo(BigDecimal.ZERO, BigDecimal.ONE, new BigDecimal("1e1000"));
                Frame before = tour.frame(aspect,full);
                BigDecimal x = new BigDecimal(".325"), y = new BigDecimal("-.15");
                for (int i = 0; i < 150; ++i) {
                    tour.transform(aspect,full,.325,-.15,.325,-.15,Tour.holdFactor(20));
                }
                Frame after = tour.frame(aspect,full);
                assertEquals(8,after.scaleFrom(before), 2e-13);
                assertEquals(0,before.x().add(before.span().multiply(x))
                        .compareTo(after.x().add(after.span().multiply(x))));
                assertEquals(0,before.y().add(before.span().multiply(y))
                        .compareTo(after.y().add(after.span().multiply(y))));
            }
        }
    }

    @Test public void homeKeepsPreferencesAndAllTheOptionalPresets() {
        Tour tour = new Tour();
        tour.select(2);
        assertEquals("Deep star", tour.title());
        tour.palette = 7;
        tour.quality = 3;
        tour.speed = .5;
        tour.transform(1,.12,.03,.22,.34,4);
        tour.home();
        assertTrue(tour.atHome());
        assertFalse(tour.frame(1).needsOrbit());
        assertEquals(7,tour.palette);
        assertEquals(3,tour.quality);
        assertEquals(.5,tour.speed,0);
        tour.setFormula(1);
        tour.home();
        assertTrue(tour.atHome());
        assertEquals("Whole set", tour.title());
        assertEquals(0,tour.position,0);
    }

    @Test public void tourVisitsAllPlacesAndWrapsBothWays() {
        Tour tour = new Tour();
        int[] order = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        assertEquals(order.length, Tour.PLACES.length);
        assertEquals("Whole set", tour.title());
        for (int i = 0; i < order.length; i++) {
            assertEquals(order[i], tour.place);
            assertEquals(i, tour.index());
            assertEquals(tour.place >= 2 && tour.place <= 7, tour.deep());
            tour.next(1);
        }
        assertEquals(0, tour.index());
        tour.next(-1);
        assertEquals("Antenna island", tour.title());
        tour.next(-order.length);
        assertEquals(15, tour.place);
    }

    @Test public void wholeSetTracksAntennaAndEndsWhereMiniatureBegins() {
        Tour tour = new Tour();
        tour.select(0);
        tour.seek(-1);
        assertEquals(0, tour.position, 0);
        assertEquals(6, tour.span.doubleValue(), 0);
        assertEquals(-.75, tour.x.doubleValue(), 1e-15);
        assertEquals(0, tour.y.doubleValue(), 0);
        tour.seek(.5);
        assertEquals(Math.sqrt(6 * .14), tour.span.doubleValue(), 1e-15);
        assertTrue(tour.x.doubleValue() > -1.76 && tour.x.doubleValue() < -.75);
        tour.seek(2);
        assertEquals(1, tour.position, 0);
        Frame end = tour.frame(WIDE);
        assertEquals(-1.76, end.x().doubleValue(), 1e-15);
        assertEquals(.14, end.span().doubleValue(), 1e-15);
        tour.next(1);
        Frame next = tour.frame(WIDE);
        assertEquals(end.x().doubleValue(), next.x().doubleValue(), 1e-15);
        assertEquals(end.y().doubleValue(), next.y().doubleValue(), 0);
        assertEquals(end.span().doubleValue(), next.span().doubleValue(), 1e-15);
    }

    @Test public void portraitFitsWholeSetAndLandscapePreservesVerticalExtent() {
        Tour tour = new Tour();
        tour.select(0);
        assertEquals(3.6, tour.frame(.5).span().doubleValue(), 1e-15);
        assertEquals(6, tour.frame(WIDE).span().doubleValue(), 0);
        assertEquals(6 / WIDE, tour.frame(2.4).span().doubleValue() / 2.4, 1e-15);
        assertEquals(6, tour.span.doubleValue(), 0);
    }

    @Test public void zoomLabelsIncludeGoogolAndRoundAcrossPowersOfTen() {
        assertEquals("0.5×", Tour.zoom(12));
        assertEquals("1×", Tour.zoom(6));
        assertEquals("42.9×", Tour.zoom(.14));
        assertEquals("1.5 × 10¹³×", Tour.zoom(Tour.PLACES[2].start()));
        assertEquals("5 × 10²⁷×", Tour.zoom(Tour.PLACES[3].start()));
        assertEquals("10¹⁰⁰×", Tour.zoom(Tour.PLACES[7].start()));
        assertEquals("10¹⁰²×", Tour.zoom(Tour.PLACES[7].end()));
        assertEquals("10⁷×", Tour.zoom(6 / 9_999_999.0));
    }

    @Test public void playbackCarriesElapsedTimeAndColourAcrossBoundaries() {
        Tour tour = new Tour();
        tour.cycle = true;
        tour.speed = 2;
        tour.tick(36); // 72 seconds of the 32-second-per-place tour.
        assertEquals("Deep star", tour.title());
        assertEquals(.25, tour.position, 0);
        assertEquals(72.0 / 128, tour.phase, 0);
        tour.tick(28);
        assertEquals("Deep crosses", tour.title());
        assertEquals(0, tour.position, 0);
        assertEquals(0, tour.phase, 0);
        tour.tick(16 * 16);
        assertEquals("Deep crosses", tour.title());
    }

    @Test public void repeatLoopsSamePlaceAndDisabledCycleHoldsColour() {
        Tour tour = new Tour();
        tour.select(15);
        tour.repeat = true;
        tour.phase = .125;
        tour.tick(3.5 * Tour.SECONDS);
        assertEquals(15, tour.place);
        assertEquals(.5, tour.position, 0);
        assertEquals(.125, tour.phase, 0);
        tour.repeat = false;
        tour.tick(.5 * Tour.SECONDS);
        assertEquals("Whole set", tour.title());
        assertEquals(.125, tour.phase, 0);
    }

    @Test public void logarithmicSpeedSliderRoundTrips() {
        Tour tour = new Tour();
        assertEquals(.01, Tour.speedAt(0), 0);
        assertEquals(Math.sqrt(.01 * 2), Tour.speedAt(500), 1e-15);
        assertEquals(2, Tour.speedAt(1000), 0);
        for (int progress = 0; progress <= 1000; progress++) {
            tour.speed = Tour.speedAt(progress);
            assertEquals(progress, tour.speedProgress());
        }
    }

    @Test public void movingPinchKeepsTheSamePointUnderTheCentroid() {
        for (double aspect : new double[]{.5, WIDE, 2.4}) {
            Tour tour = new Tour();
            tour.select(9);
            Frame before = tour.frame(aspect);
            tour.transform(aspect, .25, -.1, -.15, .3, 2);
            Frame after = tour.frame(aspect);
            assertTrue(tour.manual);
            assertEquals(before.span().doubleValue() / 2, after.span().doubleValue(), 1e-15);
            assertEquals(before.x().doubleValue() + .25 * before.span().doubleValue(), after.x().doubleValue() - .15 * after.span().doubleValue(), 1e-15);
            assertEquals(before.y().doubleValue() - .1 * before.span().doubleValue(), after.y().doubleValue() + .3 * after.span().doubleValue(), 1e-15);
            tour.seek(0);
            assertFalse(tour.manual);
            assertEquals(before, tour.frame(aspect));
        }
    }

    @Test public void googolPanPreservesSubDoubleOffsetsAndResetsOnSeek() {
        Tour tour = new Tour();
        tour.select(7);
        tour.transform(WIDE, 0, 0, -.25, .125, 1);
        Frame frame = tour.frame(WIDE);
        assertEquals(1.5e-100, frame.x().doubleValue(), 1e-115);
        assertEquals(-7.5e-101, frame.y().doubleValue(), 1e-115);
        // Rounding into an absolute coordinate would have lost this movement.
        double referenceX = Tour.PLACES[7].x();
        assertEquals(referenceX, referenceX + frame.x().doubleValue(), 0);
        assertTrue(tour.details().contains("Offset (1.5E-100, -7.5E-101)"));
        tour.seek(.5);
        assertEquals(0, tour.x.doubleValue(), 0);
        assertEquals(0, tour.y.doubleValue(), 0);
        assertEquals(6e-101, tour.span.doubleValue(), 1e-115);
    }

    @Test public void offCentreZoomAndPanKeepSubpixelOffsetsAtArbitraryDepth() {
        for (int place : new int[]{0, 2, 7, 9}) {
            Tour tour = new Tour();
            tour.select(place);
            tour.transform(WIDE, 0, 0, -.2, .1, 1);
            BigDecimal centre = tour.x;
            for (int n = 0; n < 110; n++) tour.transform(WIDE,0,0,0,0,1e10);
            Frame before = tour.frame(WIDE);
            assertTrue(before.needsOrbit());
            assertEquals(0, before.span().doubleValue(), 0);
            tour.transform(WIDE,.25,-.1,-.15,.3,2);
            Frame after = tour.frame(WIDE);
            assertNotEquals(0, centre.compareTo(tour.x));
            assertEquals(2,after.scaleFrom(before),1e-14);
            assertEquals(-.65,after.shiftX(before),1e-14);
            assertEquals(-.5,after.shiftY(before),1e-14);
            assertEquals(0, before.x().add(before.span().multiply(new BigDecimal(".25")))
                    .compareTo(after.x().subtract(after.span().multiply(new BigDecimal(".15")))));
            Frame.BinaryWidth binary = after.binaryWidth();
            assertTrue(binary.exponent() < -3000);
            assertTrue(binary.mantissa() >= 1 && binary.mantissa() < 2);
            for (int n = 0; n < 140; n++) tour.transform(WIDE,0,0,0,0,1e-10);
            assertEquals(0, tour.span.compareTo(Tour.WIDEST));
        }
    }

    @Test public void repeatedSliderStrokesContinuePastDoubleRange() {
        Tour t = new Tour();
        t.select(0);
        t.transform(WIDE,0,0,0,0,1);
        for (int i = 0; i < 250; i++) t.zoomFrom(t.span,1000);
        assertEquals("10¹⁰⁰⁰×",Tour.zoom(t.span));
        assertEquals(0,t.magnification().compareTo(new BigDecimal("1e1000")));
        t.zoomFrom(t.span,0);
        assertEquals("10⁹⁹⁶×",Tour.zoom(t.span));
        assertTrue(t.iterationCount() > 4096);
    }

    @Test public void absolutePointOverridesPresetWithoutRounding() {
        Tour t = new Tour();
        BigDecimal x = new BigDecimal("-0.74364388703715100792300123456789");
        BigDecimal y = new BigDecimal("0.131825904205330190100123456789");
        t.goTo(x,y,new BigDecimal("1e400"));
        assertFalse(t.deep());
        assertEquals(x,t.frame(1).centre().x());
        assertEquals(y,t.frame(1).centre().y());
        assertEquals("10⁴⁰⁰×",Tour.zoom(t.span));
        assertEquals("Mandelbrot",t.title());
    }

    @Test public void qualityAdjustsSamplesAndIterationsWithinBudget() {
        Tour tour = new Tour();
        tour.select(0);
        int[] samples = {1, 1, 2, 4};
        for (int q = 0; q < samples.length; q++) {
            tour.quality = q;
            assertEquals(samples[q], tour.frame(WIDE).samples());
            assertEquals(256 * (q + 1), tour.iterationCount());
        }
        tour.span = BigDecimal.valueOf(1.8);
        assertEquals(1024 + 128, tour.iterationCount());
        tour.span = new BigDecimal("1e-500");
        assertTrue(tour.iterationCount() > 4096);
        tour.iterations = 128;
        assertEquals(128, tour.iterationCount());
        // A low manual limit would leave deep places black before escape.
        // These are the end-of-journey samples used by engine_test.cpp.
        int[] escapeSteps = {346, 892, 198, 827, 278, 1574};
        for (int place = 2; place <= 7; place++) {
            tour.select(place);
            assertTrue(tour.iterationCount() >= escapeSteps[place - 2]);
            tour.transform(WIDE, 0, 0, 0, 0, 1e30);
            if (place == 3 || place == 5) assertTrue(tour.iterationCount() > 1024);
        }
    }

    @Test public void alternateFormulasLeaveTheDeepReferenceAndPreserveJuliaConstant() {
        Tour tour = new Tour();
        tour.select(7);
        tour.juliaX = -.4;
        tour.juliaY = .6;
        tour.setFormula(1);
        assertEquals("Julia", tour.title());
        assertFalse(tour.deep());
        assertTrue(tour.manual);
        Frame julia = tour.frame(WIDE);
        assertEquals(-.4, julia.juliaX(), 0);
        assertEquals(.6, julia.juliaY(), 0);
        tour.setFormula(2);
        assertEquals("Burning Ship", tour.title());
        assertTrue(tour.y.doubleValue() > 0);
        tour.setFormula(3);
        assertEquals("Tricorn", tour.title());
        tour.setFormula(0);
        assertTrue(tour.atHome());
        assertEquals("Whole set", tour.title());
        tour.setFormula(1);
        Frame restored = tour.frame(WIDE);
        assertEquals(julia.formula(), restored.formula());
        assertEquals(julia.juliaX(), restored.juliaX(), 0);
        assertEquals(julia.juliaY(), restored.juliaY(), 0);
    }
}
