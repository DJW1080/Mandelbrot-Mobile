package au.djw.mandelbrot;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.View;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The UI thread follows the camera using the last complete image. While one
 * image renders, the next camera replaces the previous request, so a slow
 * orbit can never build a queue or starve the view of completed images.
 */
final class FractalView extends View {
    private static final int[] PIXEL_BUDGETS = {
            40_000, 72_000, 120_000, 200_000, 340_000, 550_000, 900_000
    };
    private static final double MARGIN = 1.12;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix projection = new Matrix();
    private final Runnable settle = () -> {
        moving = false;
        request();
    };

    private Frame camera;
    private boolean moving, touring, visible, active = true;
    private int budget = 2;
    private int tourBudget = 4;
    private ExecutorService worker;
    private Pass pending, shown;
    private Bitmap front, retired, spare;
    private View indicator;
    private final Runnable reveal = () -> indicator.setVisibility(VISIBLE);

    FractalView(Context context) {
        super(context);
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    void setTouring(boolean touring) { this.touring = touring; }

    void setIndicator(View indicator) {
        this.indicator = indicator;
        indicator.setVisibility(GONE);
    }

    private void hideIndicator() {
        ui.removeCallbacks(reveal);
        if (indicator != null) indicator.setVisibility(GONE);
    }

    void show(Frame frame, boolean moving) {
        camera = frame;
        this.moving = moving;
        ui.removeCallbacks(settle);
        if (moving) ui.postDelayed(settle, 160);
        invalidate();
        request();
    }

    void setActive(boolean active) {
        this.active = active;
        request();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        worker = Executors.newSingleThreadExecutor(r -> new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 2);
            r.run();
        }, "Fractal preview"));
        request();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        this.visible = visible;
        request();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        // Layout listeners may supply a new aspect-fitted camera in this pass.
        ui.post(this::request);
    }

    @Override protected void onDetachedFromWindow() {
        hideIndicator();
        ui.removeCallbacks(settle);
        if (pending != null) pending.cancel.set(true);
        worker.shutdown();
        worker = null;
        visible = moving = false;
        pending = shown = null;
        image.setShader(null);
        front = retired = spare = null;
        super.onDetachedFromWindow();
    }

    private static final class Pass {
        final Frame desired, render;
        final int width, height, outputWidth, outputHeight;
        final boolean full, refinement;
        final AtomicBoolean cancel = new AtomicBoolean();

        Pass(Frame frame, int w, int h, boolean refine, int pixels) {
            desired = frame;
            width = w;
            height = h;
            refinement = refine;
            full = refine || ((long) w * h <= pixels && frame.samples() == 1);
            if (full) {
                outputWidth = w;
                outputHeight = h;
                render = frame;
            } else {
                double scale = Math.min(1, Math.sqrt((double) pixels / w / h));
                outputWidth = Math.max(1, (int) Math.round(w * scale));
                outputHeight = Math.max(1, (int) Math.round(h * scale));
                // A small border lets the camera move before the next frame.
                render = frame.draft(MARGIN);
            }
        }

        boolean sameScene(Frame frame) {
            return frame.place() == desired.place() && frame.formula() == desired.formula();
        }

        boolean matches(Frame frame, int w, int h) {
            return width == w && height == h && desired.equals(frame);
        }

        // At slow tour speeds, reproject tiny changes instead of spending
        // battery recalculating almost identical orbits on each display tick.
        boolean closeEnough(Frame frame, int w, int h) {
            return width == w && height == h && sameScene(frame) &&
                    desired.palette() == frame.palette() && desired.samples() == frame.samples() &&
                    desired.iterations() == frame.iterations() &&
                    desired.juliaX() == frame.juliaX() && desired.juliaY() == frame.juliaY() &&
                    Math.abs(desired.phase() - frame.phase()) < .0005 &&
                    Math.abs(frame.scaleFrom(desired) - 1) < .005 &&
                    Math.abs(frame.shiftX(desired)) * w < 1 &&
                    Math.abs(frame.shiftY(desired)) * w < 1;
        }
    }

    private void request() {
        int w = getWidth(), h = getHeight();
        if (worker == null || !visible || !active || camera == null || w == 0 || h == 0) {
            if (pending != null) pending.cancel.set(true);
            hideIndicator();
            retired = spare = null;
            return;
        }
        if (pending != null) {
            // Finish an in-flight draft during movement. Expensive refinements
            // become obsolete as soon as the user changes the view.
            if (!pending.sameScene(camera) || pending.width != w || pending.height != h ||
                    ((pending.refinement || (!moving && pending.desired.needsOrbit())) &&
                            !pending.matches(camera, w, h))) {
                pending.cancel.set(true);
            }
            return;
        }
        if (moving && shown != null && shown.closeEnough(camera, w, h)) return;
        boolean matches = shown != null && shown.matches(camera, w, h);
        if (matches && shown.full) return;

        int level = touring ? tourBudget : budget;
        if (camera.needsOrbit()) level = Math.min(level, camera.iterations() > 4096 ? 0 : 2);
        Pass pass = new Pass(camera, w, h, matches, PIXEL_BUDGETS[level]);
        pending = pass;
        if (indicator != null && camera.needsOrbit() && !moving) ui.postDelayed(reveal, 600);
        Bitmap buffer = spare;
        spare = null;
        worker.execute(() -> {
            long start = System.nanoTime();
            Bitmap result;
            try {
                result = pass.cancel.get() ? null : Renderer.render(pass.render,
                        pass.outputWidth, pass.outputHeight, buffer, pass.cancel);
            } catch (ArithmeticException | OutOfMemoryError unavailable) {
                ui.post(() -> fail(pass));
                return;
            }
            long elapsed = System.nanoTime() - start;
            ui.post(() -> complete(pass, result, elapsed));
        });
    }

    private void fail(Pass pass) {
        if (pass != pending) return;
        hideIndicator();
        pending = null;
        retired = spare = null;
        if (pass.cancel.get() || !pass.matches(camera, getWidth(), getHeight())) request();
        else Toast.makeText(getContext(), "This view needs more memory. Zoom out or lower the iteration count.",
                Toast.LENGTH_LONG).show();
    }

    private void complete(Pass pass, Bitmap result, long elapsed) {
        if (pass != pending) return; // Detached or reattached.
        hideIndicator();
        pending = null;
        if (result != null && !pass.cancel.get()) {
            if (touring && !pass.refinement) {
                // A tour zooms smoothly in one direction. Reproject for longer
                // between updates to preserve substantially more fine detail.
                if (elapsed < 165_000_000 && tourBudget + 1 < PIXEL_BUDGETS.length) tourBudget++;
                else if (elapsed > 360_000_000 && tourBudget > 2) tourBudget--;
            } else if (!pass.refinement) {
                // Discrete sizes keep buffers reusable and damp timing jitter.
                if (elapsed < 42_000_000 && budget + 1 < PIXEL_BUDGETS.length) budget++;
                else if (elapsed > 100_000_000 && budget > 0) budget--;
            }
            // Leave one intervening frame before reusing a preview buffer.
            // Large final images are never retained as scratch space.
            spare = retired;
            retired = shown != null && !shown.refinement ? front : null;
            shown = pass;
            front = result;
            image.setShader(new BitmapShader(result, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            invalidate();
        }
        request();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (shown == null) return;
        int w = getWidth(), h = getHeight();
        Frame source = shown.render;
        double scale = camera.scaleFrom(source);
        double dx = camera.shiftX(source);
        double dy = camera.shiftY(source);
        // Across jumps, hold the preceding image until the new one arrives.
        if (shown.width != w || shown.height != h || !shown.sameScene(camera) ||
                scale < .55 || scale > 4 ||
                Math.abs(dx) > .4 || Math.abs(dy) * w > .4 * h) {
            scale = Math.max(1, (double) h * front.getWidth() / w / front.getHeight());
            dx = dy = 0;
        }
        float factor = (float) (w * scale / front.getWidth());
        projection.setScale(factor, factor);
        projection.postTranslate((float) (w * (.5 + dx) - front.getWidth() * factor * .5),
                (float) (h * .5 + w * dy - front.getHeight() * factor * .5));
        image.getShader().setLocalMatrix(projection);
        canvas.drawRect(0, 0, w, h, image);
    }
}
