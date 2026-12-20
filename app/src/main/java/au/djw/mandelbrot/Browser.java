package au.djw.mandelbrot;

import static au.djw.mandelbrot.Ui.*;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.InputFilter;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class Browser {
    private static final String[] NAMES = {"Places", "Studio", "Saved"};
    private static final int[] ICONS = {R.drawable.ic_compass, R.drawable.ic_studio, R.drawable.ic_bookmark};
    private static final LruCache<Frame, Bitmap> thumbnails = new LruCache<>(42);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private AtomicBoolean stop = new AtomicBoolean();
    private final MainActivity host;
    private final Ui ui;
    private final ScrollView scroller;
    private final LinearLayout content;
    private final TextView[] tabs = new TextView[3];
    private final View[] rows = new View[Tour.PLACES.length];
    private final ImageView[] checks = new ImageView[Tour.PLACES.length];
    private final TextView[] names = new TextView[Tour.PLACES.length];
    private final Studio studio;
    private EditText pendingName;
    final LinearLayout panel;
    int selected = -1, highlighted = -1;

    Browser(MainActivity activity) {
        host = activity;
        ui = host.ui;
        panel = ui.column();
        ui.pad(panel,host.compactPanel ? 8 : 16,0);
        LinearLayout strip = ui.row();
        strip.setBackground(ui.tile(14,0,PANEL));
        ui.pad(strip,4,4);
        for (int i = 0; i < 3; i++) {
            final int id = i;
            TextView v = tabs[i] = ui.label(NAMES[i], host.compactPanel ? 13 : 14, MUTED, true);
            if (!host.compactPanel) ui.centreSymbol(v);
            v.setGravity(Gravity.CENTER);
            v.setOnClickListener(view -> tab(id));
            strip.addView(v, ui.weight(0,42));
        }
        panel.addView(strip, ui.lp(MATCH,WRAP));
        scroller = new ScrollView(host);
        scroller.setVerticalScrollBarEnabled(false);
        content = ui.column();
        content.setPadding(0,ui.dp(4),0,ui.dp(20));
        scroller.addView(content,MATCH,WRAP);
        panel.addView(scroller,ui.weight(MATCH,0));
        studio = new Studio(host,content);
    }

    void close() {
        stop.set(true);
        worker.shutdownNow();
    }

    void tab(int index) {
        selected = index;
        for (int i = 0; i < tabs.length; i++) {
            boolean on = i == selected;
            TextView v = tabs[i];
            v.setSelected(on);
            v.setBackground(ui.ripple(ui.tile(11,0,on ? ACTIVE : 0)));
            int color = on ? MINT : MUTED;
            v.setTextColor(color);
            if (!host.compactPanel) ui.symbol(v, ICONS[i], color, 19);
        }
        stop.set(true);
        stop = new AtomicBoolean();
        content.removeAllViews();
        scroller.scrollTo(0,0);
        if (index == 0) places();
        else if (index == 1) studio.build();
        else saved();
        refresh();
    }

    private void places() {
        highlighted = -2; // Force the first refresh even if no place is selected.
        for (int id : Tour.ORDER) {
            switch (id) {
                case 0 -> ui.heading(content,"PRESETS");
                case 2 -> ui.heading(content,"DEEP ZOOM");
                case 8 -> ui.heading(content,"VALLEYS AND SPIRALS");
                case 12 -> ui.heading(content,"SATELLITES AND FILAMENTS");
            }
            Tour t = new Tour();
            t.select(id);
            LinearLayout row = item(t, t.title(), Tour.PLACES[id].caption(), () -> host.choose(id));
            rows[id] = row;
            ImageView check = checks[id] = new ImageView(host);
            check.setImageDrawable(ui.glyph(R.drawable.ic_tick, MINT,20));
            row.addView(check,ui.lp(22,24));
        }
        if (host.tour.formula == 0 && host.tour.index() > 1) content.post(this::follow);
    }

    void follow() {
        if (selected != 0) return;
        View v = rows[host.tour.place];
        int top = scroller.getScrollY();
        if (v.getTop() < top || v.getBottom() > top + scroller.getHeight())
            scroller.smoothScrollTo(0, Math.max(0,v.getTop() - ui.dp(40)));
    }

    void refresh() {
        if (selected == 1) { studio.refresh(); return; }
        int next = host.tour.formula == 0 && (!host.tour.manual || host.tour.atHome()) ? host.tour.place : -1;
        if (selected != 0 || next == highlighted) return;
        highlighted = next;
        for (int id : Tour.ORDER) {
            boolean on = id == highlighted;
            rows[id].setSelected(on);
            rows[id].setBackground(ui.ripple(on ?
                    ui.tile(13, MINT, 0xff133540, 0xff1b2542) : ui.tile(13,0,0)));
            checks[id].setVisibility(on ? View.VISIBLE : View.GONE);
            names[id].setTextColor(on ? MINT : INK);
        }
    }

    private LinearLayout item(Tour t, String title, String caption, Runnable click) {
        LinearLayout row = ui.row();
        ui.pad(row,9,9);
        row.setOnClickListener(v -> click.run());
        row.setBackground(ui.ripple(ui.tile(12,0,0)));
        ImageView thumbnail = new ImageView(host);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setBackground(ui.tile(8,0,PANEL));
        thumbnail.setClipToOutline(true);
        int width = host.compactPanel ? 58 :
                host.getResources().getConfiguration().screenWidthDp < 370 ? 78 : 96;
        row.addView(thumbnail,ui.lp(width,61));
        renderThumb(thumbnail, t.frame(1.6).thumbnail());
        ui.space(row,13,0);
        LinearLayout info = ui.column();
        TextView name = ui.text(title, host.compactPanel ? 14 : 16, INK, true);
        if (selected == 0) names[t.place] = name;
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        info.addView(name);
        ui.space(info,0,4);
        TextView captionView = ui.text(caption,13,MUTED,false);
        captionView.setMaxLines(2);
        if (!host.compactPanel) info.addView(captionView);
        ui.space(info,0,4);
        info.addView(ui.label(Tour.zoom(t.span) + " zoom",12,LILAC,true));
        row.addView(info,ui.weight(0,WRAP));
        content.addView(row,ui.lp(MATCH,WRAP));
        ui.space(content,0,3);
        return row;
    }

    private void renderThumb(ImageView view, Frame frame) {
        Bitmap preview = thumbnails.get(frame);
        if (preview != null) {
            view.setImageBitmap(preview);
            return;
        }
        AtomicBoolean token = stop;
        worker.execute(() -> {
            if (token.get()) return;
            Bitmap image;
            try {
                image = Renderer.render(frame,256,160,null,token);
            } catch (ArithmeticException | OutOfMemoryError unavailable) {
                // A very expensive thumbnail must not lock the user out of Saved.
                return;
            }
            if (image == null) return;
            thumbnails.put(frame,image);
            view.post(() -> { if (!token.get()) view.setImageBitmap(image); });
        });
    }

    void saveView() {
        saveView(host.tour.title());
    }

    void saveState(Bundle state) {
        if (pendingName != null) state.putString("pendingName",pendingName.getText().toString());
    }

    void saveView(String draft) {
        host.stopTour();
        EditText input = pendingName = new EditText(host);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
        input.setText(draft);
        input.selectAll();
        LinearLayout wrapper = ui.column();
        ui.pad(wrapper,22,8);
        wrapper.addView(input);
        host.present(new AlertDialog.Builder(host).setTitle("Save view").setView(wrapper)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(d,w) -> {
                    String name = input.getText().toString().trim();
                    host.library.add(name.isEmpty() ? host.tour.title() : name, host.tour);
                    host.toast("View saved");
                    if (selected == 2) tab(2);
                }).create(), () -> pendingName = null);
    }

    private void saved() {
        ui.space(content,0,12);
        content.addView(ui.action(R.drawable.ic_bookmark,"Save current view", this::saveView),ui.lp(MATCH,50));
        Tour previous = host.library.previous();
        if (previous != null) {
            ui.heading(content,"LAST VIEW");
            item(previous,previous.title(),"Resume previous view", () -> {
                host.stopTour();
                host.tour = host.library.previous();
                host.update(false);
            });
        }
        if (host.library.stills.isEmpty()) {
            TextView empty = ui.text("Save a view to return to its exact position, colours and zoom.",15,MUTED,false);
            empty.setGravity(Gravity.CENTER);
            ui.pad(empty,24,26);
            content.addView(empty);
            return;
        }
        ui.heading(content,"SAVED VIEWS");
        for (Library.Still still : host.library.stills) {
            Tour t = still.open();
            LinearLayout row = item(t,still.name(),Tour.PALETTES[t.palette], () -> {
                host.stopTour();
                host.tour = still.open();
                host.update(false);
            });
            row.addView(ui.button(R.drawable.ic_trash, "Delete " + still.name(), MUTED, null, () ->
                host.present(new AlertDialog.Builder(host).setTitle("Delete “" + still.name() + "”?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w) -> {
                        host.library.remove(still);
                        tab(2);
                    }).create())),ui.lp(48,48));
        }
    }
}
