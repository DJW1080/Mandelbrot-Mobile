package au.djw.mandelbrot;

import static au.djw.mandelbrot.Ui.*;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

final class JuliaPicker {
    private final MainActivity host;
    private final Ui ui;
    private double x,y;
    private boolean open;

    JuliaPicker(MainActivity activity) {
        host = activity;
        ui = activity.ui;
    }

    void saveState(Bundle state) {
        if (open) {
            state.putDouble("pendingX",x);
            state.putDouble("pendingY",y);
        }
    }

    void show(double real, double imaginary) {
        open = true;
        host.stopTour();
        x = Tour.clamp(real,-3,3);
        y = Tour.clamp(imaginary,-3,3);
        LinearLayout group = ui.column();
        ui.pad(group,18,8);
        FractalView preview = new FractalView(host);
        preview.setBackground(ui.tile(12,0,NIGHT));
        preview.setClipToOutline(true);
        group.addView(preview,ui.lp(MATCH,176));
        TextView readout = ui.label("",14,MINT,true);
        group.addView(readout,ui.lp(MATCH,40));
        group.addView(ui.text("Drag on the Mandelbrot set to change c.",14,MUTED,false));
        ui.space(group,0,10);
        FrameLayout picker = new FrameLayout(host);
        picker.setBackground(ui.tile(12,0,NIGHT));
        picker.setClipToOutline(true);
        FractalView map = new FractalView(host);
        map.show(new Frame(0,0,host.tour.palette,256,1,-.55,0,4.2,0,0,0),false);
        picker.addView(map, MATCH,MATCH);
        ImageView marker = new ImageView(host);
        marker.setBackground(ui.tile(12,INK,0xc50d0f23));
        marker.setImageDrawable(ui.glyph(R.drawable.ic_plus,MINT,18));
        picker.addView(marker,ui.dp(22),ui.dp(22));
        group.addView(picker,ui.lp(MATCH,182));

        Runnable refresh = () -> {
            int w = map.getWidth(), h = map.getHeight();
            marker.setX((float) (w * (.5 + (x+.55)/4.2)) - ui.dp(11));
            marker.setY((float) (h * .5 - y*w/4.2) - ui.dp(11));
            readout.setText(String.format(Locale.ROOT,"c = %.7f %+.7fi",x,y));
            double span = Math.max(3.6,3.1*preview.getWidth()/Math.max(1,preview.getHeight()));
            preview.show(new Frame(0,1,host.tour.palette,512,1,0,0,span,0,x,y),true);
        };
        map.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> refresh.run());
        map.setContentDescription("Mandelbrot parameter map");
        map.setOnTouchListener((v,event) -> {
            boolean end = event.getActionMasked() == MotionEvent.ACTION_UP ||
                    event.getActionMasked() == MotionEvent.ACTION_CANCEL;
            v.getParent().requestDisallowInterceptTouchEvent(!end);
            x = Tour.clamp((event.getX()/v.getWidth()-.5)*4.2-.55,-3,3);
            y = Tour.clamp((v.getHeight()*.5-event.getY())*4.2/v.getWidth(),-3,3);
            refresh.run();
            if (event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
            return true;
        });
        ScrollView scroll = new ScrollView(host);
        scroll.addView(group);
        host.present(new AlertDialog.Builder(host).setTitle("Julia set").setView(scroll)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Explore",(d,w) -> {
                    host.tour.juliaX = x;
                    host.tour.juliaY = y;
                    host.tour.setFormula(1);
                    host.update(false);
                }).create(), () -> open = false);
    }
}
