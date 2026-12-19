package au.djw.mandelbrot;

import android.os.SystemClock;
import android.service.dreams.DreamService;

/** Android owns idle detection, activation, display power and dismissal. */
public final class TourDream extends DreamService {
    private FractalView view;
    private Tour tour;
    private long previous;
    private boolean running;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        view = new FractalView(this);
        view.setTouring(true);
        setContentView(view);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        tour = Library.resume(this);
        tour.select(tour.place);
        previous = SystemClock.uptimeMillis();
        running = true;
        view.setActive(true);
        view.postOnAnimation(draw);
    }

    private final Runnable draw = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = SystemClock.uptimeMillis();
            tour.tick((now - previous) / 1000.);
            previous = now;
            if (view.getHeight() > 0) view.show(tour.frame((double)view.getWidth() / view.getHeight()), true);
            view.postDelayed(this, 40);
        }
    };

    @Override public void onDreamingStopped() {
        running = false;
        view.removeCallbacks(draw);
        view.setActive(false);
        super.onDreamingStopped();
    }
}
