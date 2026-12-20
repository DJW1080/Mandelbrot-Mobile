package au.djw.mandelbrot;

import static au.djw.mandelbrot.Ui.*;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.math.BigDecimal;

public final class MainActivity extends Activity {
    Ui ui;
    Library library;
    Tour tour;
    FractalView canvas;
    private Navigation navigation;
    JuliaPicker julia;
    Browser browser;
    boolean fullScreen;
    private ImageExport export;
    private LinearLayout root, header, body, stage, player;
    private FrameLayout viewport;
    private ImageButton previous, play, next, bookmark;
    private TextView title, meta, magnification;
    private SeekBar timeline;
    private BigDecimal zoomStart;
    private Coordinates coordinates;
    boolean compactPanel;
    private boolean landscape, compactPlayer, playing, paused, manualButtons;
    private long previousTick;
    private WindowInsets insets;
    private Dialog dialog;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        ui = new Ui(this);
        library = new Library(this);
        tour = state == null ? library.start() : Library.resume(this);
        export = new ImageExport(this, state);
        julia = new JuliaPicker(this);
        coordinates = new Coordinates(this);
        Configuration config = getResources().getConfiguration();
        landscape = config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 480;
        int panelWidth = landscape ? Math.min(378, (int)(config.screenWidthDp * .445)) : config.screenWidthDp;
        compactPanel = panelWidth < 305;
        compactPlayer = (landscape ? config.screenWidthDp - panelWidth - 76 : config.screenWidthDp) < 375;
        root = ui.column();
        root.setBackgroundColor(NIGHT);
        root.setOnApplyWindowInsetsListener((v, i) -> {
            insets = i;
            applyInsets();
            return i;
        });
        header = buildHeader();
        root.addView(header, ui.lp(MATCH, landscape ? 62 : 74));
        body = landscape ? ui.row() : ui.column();
        root.addView(body, ui.weight(MATCH, 0));

        stage = ui.column();
        viewport = new FrameLayout(this);
        canvas = new FractalView(this);
        navigation = new Navigation(this);
        canvas.setOnTouchListener(navigation);
        canvas.setOnClickListener(v -> toggleFull());
        canvas.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol || b-t != ob-ot) navigation.cancel();
            if (r > l && b > t) update(playing);
        });
        viewport.addView(canvas, MATCH, MATCH);
        // Solid regions give no visual motion cue during a hold. Show the
        // magnification only while the usual readout is hidden in full screen.
        magnification = ui.label("", 15, MINT, true);
        magnification.setGravity(Gravity.CENTER);
        magnification.setMinWidth(ui.dp(76));
        magnification.setBackground(ui.tile(18, 0x36ffffff, 0xdd090e27));
        ui.pad(magnification, 14, 7);
        magnification.setVisibility(View.GONE);
        FrameLayout.LayoutParams level = new FrameLayout.LayoutParams(WRAP, WRAP,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        level.topMargin = ui.dp(40);
        viewport.addView(magnification,level);
        TextView rendering = ui.label("Rendering…", 13, MINT, true);
        rendering.setBackground(ui.tile(12, 0x36ffffff, 0xdd090e27));
        ui.pad(rendering, 12, 6);
        FrameLayout.LayoutParams status = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START | Gravity.BOTTOM);
        status.setMargins(ui.dp(12),0,ui.dp(12),ui.dp(12));
        canvas.setIndicator(rendering);
        viewport.addView(rendering, status);
        bookmark = ui.button(R.drawable.ic_bookmark, "Save this view", INK,
                ui.inset(5, ui.tile(24, 0x36ffffff, 0xbb090e27)), () -> browser.saveView());
        FrameLayout.LayoutParams save = new FrameLayout.LayoutParams(ui.dp(50), ui.dp(50), Gravity.END | Gravity.BOTTOM);
        save.setMargins(0,0,ui.dp(6),ui.dp(6));
        viewport.addView(bookmark, save);
        stage.addView(viewport, ui.weight(MATCH, 0));
        player = buildPlayer();
        stage.addView(player, ui.lp(MATCH, WRAP));
        body.addView(stage);

        browser = new Browser(this);
        body.addView(browser.panel, landscape ? ui.lp(panelWidth, MATCH)
                : ui.weight(MATCH, 0));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b-t != ob-ot || r-l != or-ol) root.post(this::sizeStage);
        });
        // Preserve the current layout during rotation and activity recreation.
        fullScreen = state == null || state.getBoolean("full", true);
        playing = state != null && state.getBoolean("playing") && !tour.manual;
        // Leave thumbnail rendering idle until the panel is first revealed.
        if (!fullScreen) browser.tab(state.getInt("tab", 0));
        setContentView(root);
        applyMode();
        update(false);
        if (state != null && state.containsKey("pendingName"))
            browser.saveView(state.getString("pendingName"));
        if (state != null && state.containsKey("pendingX"))
            julia.show(state.getDouble("pendingX"),state.getDouble("pendingY"));
        if (state != null && state.containsKey("coordinateDraft"))
            coordinates.show(state.getStringArray("coordinateDraft"));
    }

    private LinearLayout buildHeader() {
        LinearLayout bar = ui.row();
        bar.setBackgroundResource(R.drawable.northern_lights);
        ui.pad(bar, 14, 0);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.mandelbrot);
        bar.addView(mark, ui.lp(44,44));
        ui.space(bar,8,0);
        LinearLayout name = ui.column();
        TextView brand = ui.label("Mandelbrot", 22, INK, true);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setLetterSpacing(-.02f);
        name.addView(brand);
        TextView subtitle = ui.label("EXPLORER", 10, MINT, true);
        subtitle.setLetterSpacing(.23f);
        name.addView(subtitle);
        bar.addView(name, ui.weight(0,WRAP));
        bar.addView(ui.button(R.drawable.ic_save, "Save PNG image", INK,
                ui.inset(3,ui.tile(13,0x634e5986,0xd11a1e3a)), () -> export.choose()), ui.lp(48,48));
        ui.space(bar,4,0);
        bar.addView(ui.button(R.drawable.ic_expand, "Full screen", INK,
                ui.inset(3,ui.tile(13,0x634e5986,0xd11a1e3a)), this::toggleFull), ui.lp(48,48));
        return bar;
    }

    private LinearLayout buildPlayer() {
        LinearLayout group = ui.column();
        timeline = ui.slider("Tour position", () -> {
            if (tour.manual) zoomStart = tour.span;
        }, progress -> {
            playing = false;
            if (tour.manual) {
                tour.zoomFrom(zoomStart == null ? tour.span : zoomStart, progress);
            } else tour.seek(progress / 1000.0);
            update(true);
        }, () -> {
            zoomStart = null;
            if (tour.manual) timeline.setProgress(500);
            update(false);
        });
        group.addView(timeline, ui.lp(MATCH, compactPanel ? 28 : 35));
        LinearLayout transport = ui.row();
        LinearLayout labels = compactPanel ? ui.row() : ui.column();
        title = ui.text("", compactPanel ? 15 : compactPlayer ? 17 : 21, INK, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-.015f);
        meta = ui.label("", compactPlayer ? 11 : 12, MINT, true);
        if (compactPanel) {
            labels.addView(title,ui.weight(0,WRAP));
            ui.space(labels,4,0);
            labels.addView(meta,ui.lp(WRAP,WRAP));
            group.addView(labels,ui.lp(MATCH,WRAP));
            transport.setGravity(Gravity.CENTER);
        } else {
            labels.addView(title,ui.lp(MATCH, WRAP));
            ui.space(labels,0,4);
            labels.addView(meta,ui.lp(MATCH, WRAP));
            transport.addView(labels, ui.weight(0,WRAP));
        }
        previous = ui.button(R.drawable.ic_prev, "Previous place", INK, ui.inset(5,ui.tile(30,0,PANEL)),
                () -> step(-1));
        play = ui.button(R.drawable.ic_play, "Play tour", NIGHT, ui.inset(3,ui.tile(32,0,MINT,CYAN)),
                this::togglePlay);
        next = ui.button(R.drawable.ic_next, "Next place", INK, ui.inset(5,ui.tile(30,0,PANEL)),
                () -> step(1));
        ui.pad(play,16,16);
        transport.addView(previous,ui.lp(48,48));
        int diameter = compactPlayer ? 50 : 58;
        if (compactPlayer) ui.pad(play,13,13);
        ui.space(transport,compactPlayer ? 0 : 4,0);
        transport.addView(play,ui.lp(diameter,diameter));
        ui.space(transport,compactPlayer ? 0 : 4,0);
        transport.addView(next,ui.lp(48,48));
        group.addView(transport,ui.lp(MATCH, WRAP));
        ui.space(group,0,landscape ? 9 : 16);
        return group;
    }

    private void applyInsets() {
        if (insets == null || fullScreen) root.setPadding(0,0,0,0);
        else root.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        sizeStage();
    }

    private void sizeStage() {
        // On the first reveal the previously hidden header has no measured height.
        int available = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom()
                - header.getLayoutParams().height;
        if (available <= 0) available = ui.dp(getResources().getConfiguration().screenHeightDp - 100);
        LinearLayout.LayoutParams params;
        if (landscape) params = ui.weight(0, MATCH);
        else if (fullScreen) params = ui.lp(MATCH, MATCH);
        else {
            int h = Math.min((int)(available * .57), ui.dp(580));
            params = new LinearLayout.LayoutParams(MATCH, h);
        }
        LinearLayout.LayoutParams old = (LinearLayout.LayoutParams)stage.getLayoutParams();
        if (old.height != params.height || old.width != params.width || old.weight != params.weight)
            stage.setLayoutParams(params);
    }

    void toggleFull() {
        navigation.cancel();
        fullScreen = !fullScreen;
        applyMode();
        if (!fullScreen && browser.selected != 0) browser.tab(0);
    }

    private void applyMode() {
        int visibility = fullScreen ? View.GONE : View.VISIBLE;
        canvas.setContentDescription((fullScreen
                ? "Fractal. Tap for controls and presets. " : "Fractal. Tap for full screen. ")
                + "Hold to zoom in, slide to steer, and lift to stop. Drag to pan, pinch or double tap to zoom.");
        header.setVisibility(visibility);
        player.setVisibility(visibility);
        browser.panel.setVisibility(visibility);
        bookmark.setVisibility(visibility);
        int gap = fullScreen ? 0 : ui.dp(16);
        stage.setPadding(gap, 0, landscape ? 0 : gap, 0);
        viewport.setBackground(fullScreen ? null : ui.tile(16,0,PANEL));
        viewport.setClipToOutline(!fullScreen);
        root.setBackgroundColor(fullScreen ? Color.BLACK : NIGHT);
        getWindow().getDecorView().setSystemUiVisibility(fullScreen ?
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE : 0);
        applyInsets();
        root.requestApplyInsets();
    }

    private double aspect() { return canvas.getWidth() > 0 && canvas.getHeight() > 0 ?
            (double)canvas.getWidth()/canvas.getHeight() : 1; }
    Frame frame() { return tour.frame(aspect(), fullScreen); }

    void editCoordinates() { coordinates.show(null); }

    void transform(double oldX, double oldY, double x, double y, double factor) {
        playing = false;
        double w = canvas.getWidth(), h = canvas.getHeight();
        tour.transform(aspect(), fullScreen, oldX/w-.5, (.5*h-oldY)/w, x/w-.5, (.5*h-y)/w, factor);
        update(true);
    }

    private void step(int direction) {
        if (tour.manual) tour.transform(aspect(), 0,0,0,0,direction > 0 ? 2 : .5);
        else tour.next(direction);
        update(false);
        if (!tour.manual) browser.follow();
    }

    void choose(int place) {
        playing = false;
        if (place == 0) {
            library.keepPrevious(tour);
            tour.home();
            if (browser.selected == 2) browser.tab(2);
        } else tour.select(place);
        update(false);
    }

    void stopTour() {
        playing = false;
        update(false);
    }

    private void togglePlay() {
        if (tour.manual && !tour.atHome()) {
            if (tour.formula == 0 && tour.place == 0) {
                choose(0);
                return;
            }
            if (tour.formula == 0) tour.seek(tour.position);
            else tour.setFormula(tour.formula);
        } else {
            if (tour.atHome() || (!playing && tour.position >= 1)) tour.seek(0);
            playing = !playing;
            previousTick = SystemClock.uptimeMillis();
        }
        update(playing);
    }

    private final Runnable animate = () -> {
        if (!playing || paused) return;
        long now = SystemClock.uptimeMillis();
        int old = tour.place;
        tour.tick((now - previousTick) / 1000.);
        previousTick = now;
        update(true);
        if (old != tour.place) browser.follow();
    };

    void update(boolean moving) {
        canvas.removeCallbacks(animate);
        if (playing && !paused) canvas.postDelayed(animate,32);
        canvas.setKeepScreenOn((playing || navigation.holding()) && !paused);
        canvas.setTouring(playing);
        canvas.show(frame(), moving || playing);
        if (manualButtons != tour.manual) {
            manualButtons = tour.manual;
            ui.setIcon(previous, tour.manual ? R.drawable.ic_minus : R.drawable.ic_prev,
                    tour.manual ? "Zoom out" : "Previous place", INK);
            ui.setIcon(next, tour.manual ? R.drawable.ic_plus : R.drawable.ic_next,
                    tour.manual ? "Zoom in" : "Next place", INK);
            timeline.setContentDescription(tour.manual ? "Zoom" : "Tour position");
        }
        boolean reset = tour.manual && !tour.atHome();
        boolean whole = reset && tour.formula == 0 && tour.place == 0;
        String primary = whole ? "Show whole set" : reset ? (tour.formula == 0 ? "Return to tour" : "Reset view")
                : (playing ? "Pause tour" : "Play tour");
        if (!primary.contentEquals(play.getContentDescription())) {
            int icon = whole ? R.drawable.ic_home : reset ? R.drawable.ic_back :
                    playing ? R.drawable.ic_pause : R.drawable.ic_play;
            ui.setIcon(play, icon, primary, NIGHT);
        }
        if (!timeline.isPressed() && zoomStart == null)
            timeline.setProgress(tour.manual ? 500 : (int)Math.round(1000 * tour.position));
        if (!tour.title().contentEquals(title.getText())) title.setText(tour.title());
        String subtitle = Tour.zoom(tour.span);
        boolean showLevel = fullScreen && navigation.holding();
        magnification.setVisibility(showLevel ? View.VISIBLE : View.GONE);
        if (showLevel && !subtitle.contentEquals(magnification.getText()))
            magnification.setText(subtitle);
        if (!compactPanel) subtitle += (compactPlayer ? " · " : "   ·   ") +
                (tour.manual ? "Free view" : (compactPlayer ? "" : tour.repeat ? "Repeat " : "Tour ")
                + (tour.index()+1) + " / " + Tour.ORDER.length);
        if (!subtitle.contentEquals(meta.getText())) meta.setText(subtitle);
        browser.refresh();
    }

    @Override public void onBackPressed() {
        if (fullScreen) toggleFull();
        else if (browser.selected != 0) browser.tab(0);
        else if (!tour.atHome()) {
            choose(0);
            browser.follow();
        } else super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        paused = false;
        previousTick = SystemClock.uptimeMillis();
        canvas.setActive(true);
        update(playing);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && navigation != null) navigation.cancel();
    }

    @Override protected void onPause() {
        paused = true;
        canvas.removeCallbacks(animate);
        canvas.setActive(false);
        navigation.cancel();
        canvas.setKeepScreenOn(false);
        library.remember(tour);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        browser.close();
        super.onDestroy();
    }

    void present(Dialog next) { present(next, () -> {}); }

    void present(Dialog next, Runnable cleanup) {
        if (dialog != null) dialog.dismiss();
        dialog = next;
        next.setOnDismissListener(d -> {
            if (dialog == next) dialog = null;
            cleanup.run();
        });
        next.show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("full", fullScreen);
        state.putBoolean("playing",playing);
        state.putInt("tab",browser.selected);
        browser.saveState(state);
        julia.saveState(state);
        coordinates.saveState(state);
        export.saveState(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        export.finish(request, result, data);
    }

    void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show(); }
}
