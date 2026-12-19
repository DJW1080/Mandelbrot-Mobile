package au.djw.mandelbrot;

import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** One pointer translates, two translate and scale about their moving midpoint. */
final class Navigation extends GestureDetector.SimpleOnGestureListener implements View.OnTouchListener {
    private final MainActivity host;
    private final GestureDetector detector;
    private final int slop;
    private double lastX, lastY, distance;
    private boolean moving, consumed;

    Navigation(MainActivity host) {
        this.host = host;
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        detector = new GestureDetector(host, this);
    }

    @Override public boolean onDown(MotionEvent e) { return true; }
    @Override public boolean onSingleTapConfirmed(MotionEvent e) {
        if (host.fullScreen) host.canvas.performClick();
        return true;
    }

    @Override public boolean onDoubleTap(MotionEvent e) {
        consumed = true;
        host.transform(e.getX(), e.getY(), e.getX(), e.getY(), 2);
        host.update(false);
        return true;
    }

    @Override public void onLongPress(MotionEvent e) {
        if (moving || consumed || host.tour.formula != 0) return;
        consumed = true;
        Frame f = host.frame();
        // The Julia picker uses a double-valued parameter. Resolve the
        // full camera first, and round only for this secondary preview.
        PlanePoint point = f.centre();
        double units = f.span().doubleValue() / host.canvas.getWidth();
        double x = point.x().doubleValue() + (e.getX() - host.canvas.getWidth() * .5) * units;
        double y = point.y().doubleValue() - (e.getY() - host.canvas.getHeight() * .5) * units;
        host.julia.show(x, y);
    }

    // Single taps wait for the double-tap timeout in onSingleTapConfirmed.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouch(View v, MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            moving = consumed = false;
            v.getParent().requestDisallowInterceptTouchEvent(true);
        }
        detector.onTouchEvent(e);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (moving) host.update(false);
            v.getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        if (consumed) return true;

        int skip = action == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1;
        int count = e.getPointerCount() - (skip >= 0 ? 1 : 0);
        int a = skip == 0 ? 1 : 0;
        double x = e.getX(a), y = e.getY(a), length = 0;
        if (count > 1) {
            int b = skip == 0 || skip == 1 ? 2 : 1;
            length = Math.hypot(x - e.getX(b), y - e.getY(b));
            x = .5 * (x + e.getX(b));
            y = .5 * (y + e.getY(b));
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (!moving && count == 1 && Math.hypot(x - lastX, y - lastY) <= slop) return true;
            moving = true;
            double factor = length > 1 && distance > 1 ? length / distance : 1;
            host.transform(lastX, lastY, x, y, factor);
        }
        lastX = x;
        lastY = y;
        distance = length;
        return true;
    }
}
