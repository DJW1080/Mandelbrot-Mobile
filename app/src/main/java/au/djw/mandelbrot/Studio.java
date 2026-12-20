package au.djw.mandelbrot;

import static au.djw.mandelbrot.Ui.*;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class Studio {
    private static final int[] LIMITS = {0,128,256,512,1024,2048,4096,8192,16384,32768,65536,131072,262144};
    private static final String[] OPTIONS = {"Automatic","128","256","512","1,024","2,048","4,096",
            "8,192","16,384","32,768","65,536","131,072","262,144"};
    private final MainActivity host;
    private final Ui ui;
    private final LinearLayout content;
    private TextView formula, palette, quality, speed, iterations, details;
    private View swatch, julia;
    private int lastPalette = -1;

    Studio(MainActivity activity, LinearLayout group) {
        host = activity;
        ui = host.ui;
        content = group;
    }

    void build() {
        Tour t = host.tour;
        lastPalette = -1;
        ui.heading(content,"FRACTAL");
        content.addView(ui.action(R.drawable.ic_compass,"Coordinates & zoom",host::editCoordinates),
                ui.lp(MATCH,50));
        ui.space(content,0,8);
        palette = field(host.compactPanel ? "Palette" : "Colour palette",true, () ->
                choose("Colour palette", Tour.PALETTES, t.palette,true,i -> t.palette = i));
        ui.space(content,0,8);
        formula = field("Formula",false, () ->
                choose("Formula", Tour.FORMULAS, t.formula,false,i -> {
                    if (i != t.formula) {
                        host.stopTour();
                        t.setFormula(i);
                    }
                }));
        julia = ui.action(R.drawable.ic_compass,"Pick Julia parameter", () -> {
            if (t.formula == 0) {
                PlanePoint centre = host.frame().centre();
                host.julia.show(centre.x().doubleValue(),centre.y().doubleValue());
            } else host.julia.show(t.juliaX,t.juliaY);
        });
        LinearLayout.LayoutParams pickerLayout = ui.lp(MATCH,48);
        pickerLayout.topMargin = ui.dp(8);
        content.addView(julia,pickerLayout);
        ui.space(content,0,8);
        quality = field("Quality",false, () ->
                choose("Rendering quality",Tour.QUALITIES,t.quality,false,i -> t.quality = i));
        ui.space(content,0,8);
        iterations = field("Iterations",false, () -> {
            int current = 0;
            for (int i = 0; i < LIMITS.length; i++) if (LIMITS[i] == t.iterations) current = i;
            choose("Iteration limit",OPTIONS,current,false,i -> t.iterations = LIMITS[i]);
        });
        ui.heading(content,"TOUR");
        toggle("Repeat this place", t.repeat, on -> t.repeat = on);
        toggle("Cycle colours", t.cycle, on -> { t.cycle = on; if (!on) t.phase = 0; });
        LinearLayout rate = ui.row();
        rate.addView(ui.label("Journey speed",15,INK,false),ui.weight(0,WRAP));
        speed = ui.label("",15,MINT,true);
        rate.addView(speed);
        content.addView(rate,ui.lp(MATCH,42));
        var slider = ui.slider("Journey speed", p -> {
            double value = Tour.speedAt(p);
            t.speed = Math.abs(value-1) < .03 ? 1 : value;
            showSpeed();
        }, () -> {});
        slider.setProgress(t.speedProgress());
        content.addView(slider,ui.lp(MATCH,38));
        showSpeed();
        LinearLayout speeds = ui.row();
        speeds.addView(ui.label("0.01×",12,MUTED,false),ui.weight(0,WRAP));
        speeds.addView(ui.label("2.00×",12,MUTED,false));
        content.addView(speeds);
        ui.space(content,0,14);
        content.addView(ui.action(R.drawable.ic_expand,"Android screen saver", () -> {
            host.library.remember(t);
            try {
                host.startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
            } catch (ActivityNotFoundException e) {
                host.toast("Screen saver settings are unavailable on this device");
            }
        }),ui.lp(MATCH,48));
        ui.heading(content,"VIEW DETAILS");
        details = ui.text("",14,MUTED,false);
        details.setLineSpacing(ui.dp(3),1);
        content.addView(details);
        ui.space(content,0,12);
        content.addView(ui.action(R.drawable.ic_copy,"Copy view details", () -> {
            host.stopTour();
            host.getSystemService(ClipboardManager.class).setPrimaryClip(
                    ClipData.newPlainText("Mandelbrot",t.details()));
            if (android.os.Build.VERSION.SDK_INT < 33) host.toast("View details copied");
        }),ui.lp(MATCH,48));
        ui.space(content,0,8);
        content.addView(ui.action(R.drawable.ic_help,"How to explore",this::help),ui.lp(MATCH,48));
        ui.space(content,0,8);
        content.addView(ui.action(R.drawable.ic_back,"Restore defaults", () ->
            host.present(new AlertDialog.Builder(host).setTitle("Restore defaults?")
                .setMessage("This resets the current view and Studio settings. Your saved views stay in the library.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Reset",(d,w) -> {
                    host.stopTour();
                    host.tour = new Tour();
                    host.browser.tab(1);
                    host.update(false);
                }).create())),ui.lp(MATCH,48));
    }

    private void showSpeed() {
        speed.setText(String.format(Locale.ROOT,"%.2f×",host.tour.speed));
    }

    void refresh() {
        Tour t = host.tour;
        if (lastPalette != t.palette) {
            swatch.setBackground(ui.tile(6,0,Renderer.swatch(t.palette)));
            palette.setText(Tour.PALETTES[t.palette]);
            lastPalette = t.palette;
        }
        if (!Tour.FORMULAS[t.formula].contentEquals(formula.getText())) formula.setText(Tour.FORMULAS[t.formula]);
        julia.setVisibility(t.formula <= 1 ? View.VISIBLE : View.GONE);
        String q = Tour.QUALITIES[t.quality] + "  ·  " + Tour.SAMPLES[t.quality] + "×";
        if (!q.contentEquals(quality.getText())) quality.setText(q);
        String limit = (t.iterations == 0 ? "Auto  ·  " : t.iterations < t.iterationCount() ? "Deep minimum  ·  " : "") + t.iterationCount();
        if (!limit.contentEquals(iterations.getText())) iterations.setText(limit);
        if (details.isShown() || details.length() == 0) details.setText(t.details(true));
    }

    private TextView field(String label, boolean colours, Runnable click) {
        LinearLayout row = ui.row();
        row.setBackground(ui.ripple(ui.tile(12,EDGE,PANEL)));
        row.setOnClickListener(v -> click.run());
        ui.pad(row,13,0);
        row.addView(ui.label(label,14,INK,false),ui.weight(0,WRAP));
        if (colours) {
            swatch = new View(host);
            if (!host.compactPanel) {
                row.addView(swatch,ui.lp(40,18));
                ui.space(row,9,0);
            }
        }
        TextView value = ui.label("",14,MINT,true);
        row.addView(value);
        ui.space(row,6,0);
        ImageView arrow = new ImageView(host);
        arrow.setImageDrawable(ui.glyph(R.drawable.ic_down,MUTED,18));
        row.addView(arrow,ui.lp(18,18));
        content.addView(row,ui.lp(MATCH,50));
        return value;
    }

    private void toggle(String label, boolean checked, Consumer<Boolean> change) {
        Switch control = new Switch(host);
        control.setText(label);
        control.setTextColor(INK);
        control.setTextSize(15);
        control.setChecked(checked);
        control.setOnCheckedChangeListener((v,on) -> { change.accept(on); host.update(false); });
        content.addView(control,ui.lp(MATCH,48));
    }

    private void choose(String label, String[] names, int selected, boolean colours, IntConsumer change) {
        Dialog dialog = new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout list = ui.column();
        ui.pad(list,14,12);
        list.setMinimumWidth(ui.dp(308));
        list.addView(ui.label(label,20,INK,true),ui.lp(MATCH,48));
        for (int j = 0; j < names.length; j++) {
            final int i = colours ? (j + 12) % 13 : j;
            LinearLayout row = ui.row();
            row.setBackground(ui.ripple(ui.tile(10,0,i == selected ? ACTIVE : 0)));
            ui.pad(row,12,0);
            row.addView(ui.label(names[i],16,i == selected ? MINT : INK,true),ui.weight(0,WRAP));
            if (colours) {
                View sample = new View(host);
                sample.setBackground(ui.tile(5,0,Renderer.swatch(i)));
                row.addView(sample,ui.lp(88,22));
            }
            ui.space(row,10,0);
            ImageView tick = new ImageView(host);
            if (i == selected) tick.setImageDrawable(ui.glyph(R.drawable.ic_tick,MINT,20));
            row.addView(tick,ui.lp(20,20));
            row.setSelected(i == selected);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                change.accept(i);
                host.update(false);
            });
            list.addView(row,ui.lp(MATCH,49));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.addView(list);
        dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(ui.tile(18,EDGE,NIGHT));
        host.present(dialog);
    }

    private void help() {
        host.present(new AlertDialog.Builder(host).setTitle("How to explore")
            .setMessage("Hold to zoom in. Once the zoom starts, slide your finger to change the target. Lift to stop.\n\n"
                + "Drag straight away to pan. Pinch to zoom, or double tap to zoom in.\n\n"
                + "Tap the fractal once to show or hide controls and presets.\n\n"
                + "Choose a preset in Places or tap Play for a guided tour. Find your last view in Saved.\n\n"
                + "In Free view, slide right to zoom in or left to zoom out. Release and repeat to keep going. Use Coordinates & zoom to enter an exact point.\n\n"
                + "In Studio, tap Pick Julia parameter to preview the Julia set for the centre of your view. Drag on the map to change the parameter.\n\n"
                + "Tap the bookmark to keep a view or the download arrow to save a PNG. Choose Whole set in Places to start again.\n\n"
                + "Select Mandelbrot tour in Android’s screen saver settings to play the tour while idle.")
            .setPositiveButton("Done",null).create());
    }
}
