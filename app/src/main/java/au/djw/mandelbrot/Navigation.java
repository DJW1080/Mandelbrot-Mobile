package au.djw.mandelbrot;

import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Drag to pan, or hold first and then slide to steer the continuous zoom. */
final class Navigation extends GestureDetector.SimpleOnGestureListener
        implements View.OnTouchListener, Runnable {
    private enum Gesture { IDLE, PENDING, MOVING, HOLDING, DOUBLE_TAP }

    private final MainActivity host;
    private final GestureDetector detector;
    private final int slop;
    private double lastX, lastY, distance;
    private Gesture gesture = Gesture.IDLE;
    private long lastFrame;

    Navigation(MainActivity host) {
        this.host = host;
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        detector = new GestureDetector(host, this);
    }

    @Override public boolean onDown(MotionEvent e) { return true; }
    @Override public boolean onSingleTapConfirmed(MotionEvent e) {
        if (host.canvas.hasWindowFocus()) host.canvas.performClick();
        return true;
    }

    @Override public boolean onDoubleTap(MotionEvent e) {
        gesture = Gesture.DOUBLE_TAP;
        host.transform(e.getX(), e.getY(), e.getX(), e.getY(), 2);
        host.update(false);
        return true;
    }

    @Override public void onLongPress(MotionEvent e) {
        if (gesture != Gesture.PENDING || !host.canvas.hasWindowFocus()) return;
        gesture = Gesture.HOLDING;
        host.stopTour();
        lastX = e.getX();
        lastY = e.getY();
        lastFrame = SystemClock.uptimeMillis();
        host.canvas.postOnAnimation(this);
    }

    @Override public void run() {
        if (gesture != Gesture.HOLDING) return;
        long now = SystemClock.uptimeMillis();
        if (now > lastFrame) {
            // Use the latest position for both ends of this frame's transform.
            // Using the previous position as the start would drag the image.
            host.transform(lastX, lastY, lastX, lastY, Tour.holdFactor(now - lastFrame));
            lastFrame = now;
        }
        host.canvas.postOnAnimation(this);
    }

    boolean holding() { return gesture == Gesture.HOLDING; }

    void cancel() {
        Gesture previous = gesture;
        gesture = Gesture.IDLE;
        if (previous == Gesture.HOLDING) host.canvas.removeCallbacks(this);
        if (previous == Gesture.HOLDING || previous == Gesture.MOVING) host.update(false);
    }

    // Single taps wait for the double-tap timeout in onSingleTapConfirmed.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouch(View v, MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancel();
            gesture = Gesture.PENDING;
            v.getParent().requestDisallowInterceptTouchEvent(true);
        }
        detector.onTouchEvent(e);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            cancel();
            v.getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        if (gesture == Gesture.IDLE || gesture == Gesture.DOUBLE_TAP) return true;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            // Re-establish the pinch midpoint before applying any movement.
            if (holding()) cancel();
            gesture = Gesture.MOVING;
        }
        if (holding()) {
            if (action == MotionEvent.ACTION_MOVE) {
                // The canvas keeps receiving moves even outside its bounds.
                lastX = Tour.clamp(e.getX(), 0, v.getWidth());
                lastY = Tour.clamp(e.getY(), 0, v.getHeight());
            }
            return true;
        }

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
            if (gesture == Gesture.PENDING && Math.hypot(x - lastX, y - lastY) <= slop) return true;
            gesture = Gesture.MOVING;
            double factor = length > 1 && distance > 1 ? length / distance : 1;
            host.transform(lastX, lastY, x, y, factor);
        }
        lastX = x;
        lastY = y;
        distance = length;
        return true;
    }
}
