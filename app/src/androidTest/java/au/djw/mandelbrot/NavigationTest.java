package au.djw.mandelbrot;

import android.os.SystemClock;
import android.test.ActivityInstrumentationTestCase2;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Exercise the real long-press detector and animation callbacks on a device. */
@SuppressWarnings("deprecation")
public class NavigationTest extends ActivityInstrumentationTestCase2<MainActivity> {
    private MainActivity activity;
    private int w, h;
    private long down;
    private Frame frame;

    public NavigationTest() { super(MainActivity.class); }

    @Override protected void setUp() throws Exception {
        super.setUp();
        activity = getActivity();
        // A launched activity can still be behind the splash screen. The
        // gesture detector intentionally ignores holds until it has focus.
        CountDownLatch ready = new CountDownLatch(1);
        getInstrumentation().runOnMainSync(() -> {
            if (activity.hasWindowFocus()) ready.countDown();
            else activity.canvas.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
                if (focused) ready.countDown();
            });
        });
        assertTrue("Waiting for the explorer to open", ready.await(5, TimeUnit.SECONDS));
        getInstrumentation().runOnMainSync(() -> {
            w = activity.canvas.getWidth();
            h = activity.canvas.getHeight();
        });
    }

    private Frame touch(int action, float x, float y) {
        getInstrumentation().runOnMainSync(() -> {
            long now = SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_DOWN) down = now;
            MotionEvent event = MotionEvent.obtain(down, now, action, x, y, 0);
            activity.canvas.dispatchTouchEvent(event);
            event.recycle();
            frame = activity.frame();
        });
        return frame;
    }

    private Frame snapshot() {
        getInstrumentation().runOnMainSync(() -> frame = activity.frame());
        return frame;
    }

    public void testSlideRetargetsEachZoomWithoutPanningAndReleaseStopsIt() {
        Frame start = touch(MotionEvent.ACTION_DOWN, w/2f, h/2f);
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 350);
        Frame middle = touch(MotionEvent.ACTION_MOVE, w*.75f, h*.25f);
        assertTrue("Holding should zoom in", middle.scaleFrom(start) > 1);
        assertEquals(0, middle.shiftX(start), 1e-10);
        assertEquals(0, middle.shiftY(start), 1e-10);

        SystemClock.sleep(350);
        Frame right = touch(MotionEvent.ACTION_MOVE, w*.25f, h*.75f);
        assertPivot(middle, right, .25, -.25*h/w);
        SystemClock.sleep(350);
        Frame left = touch(MotionEvent.ACTION_UP, w*.25f, h*.75f);
        assertPivot(right, left, -.25, .25*h/w);
        SystemClock.sleep(350);
        assertEquals(left, snapshot());
        assertTrue(activity.fullScreen);
    }

    // A zoom by s around p shifts the old centre by (1 - s) * p.
    private void assertPivot(Frame before, Frame after, double x, double y) {
        double scale = after.scaleFrom(before);
        assertTrue("Sliding should keep zooming", scale > 1);
        assertEquals((1 - scale) * x, after.shiftX(before), 1e-10);
        assertEquals((1 - scale) * y, after.shiftY(before), 1e-10);
    }

    public void testImmediateDragStillPans() {
        Frame start = touch(MotionEvent.ACTION_DOWN, w/2f, h/2f);
        touch(MotionEvent.ACTION_MOVE, w*.75f, h/2f);
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 200);
        Frame end = touch(MotionEvent.ACTION_UP, w*.75f, h/2f);
        assertEquals(1, end.scaleFrom(start), 0);
        assertEquals(.25, end.shiftX(start), 1e-10);
        assertEquals(0, end.shiftY(start), 1e-10);
    }
}
