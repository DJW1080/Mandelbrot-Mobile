package au.djw.mandelbrot;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Northern Lights colours are kept separate from the fractal palette. */
final class Ui {
    static final int NIGHT = 0xff0d0f23, INK = 0xfff1f3ff, MUTED = 0xffa8b1d1,
        MINT = 0xff59f2d5, LILAC = 0xffb9a6ff, EDGE = 0xff33385b, PANEL = 0xff1a1e3a,
        ACTIVE = 0xff2e2c58, CYAN = 0xff63d6f8;
    static final int MATCH = -1, WRAP = -2;
    final Context ctx;
    private final float density;

    Ui(Context context) {
        ctx = context;
        density = ctx.getResources().getDisplayMetrics().density;
    }

    int dp(float n) { return Math.round(n * density); }
    int size(int n) { return n < 0 ? n : dp(n); }
    LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(size(w), size(h));
    }
    LinearLayout.LayoutParams weight(int w, int h) {
        return new LinearLayout.LayoutParams(size(w), size(h), 1);
    }
    void space(LinearLayout parent, int w, int h) { parent.addView(new View(ctx), lp(w,h)); }
    void pad(View v, int h, int vert) { v.setPadding(dp(h),dp(vert),dp(h),dp(vert)); }
    LinearLayout column() {
        LinearLayout v = new LinearLayout(ctx);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    LinearLayout row() {
        LinearLayout v = new LinearLayout(ctx);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    TextView text(String s, float sp, int color, boolean bold) {
        TextView v = new TextView(ctx);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }
    TextView label(String s, float sp, int color, boolean bold) {
        TextView v = text(s, sp, color, bold);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    GradientDrawable tile(float radius, int stroke, int... colors) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(radius));
        if (colors.length == 1) bg.setColor(colors[0]);
        else {
            bg.setColors(colors);
            bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        }
        if (stroke != 0) bg.setStroke(Math.max(1, dp(.75f)), stroke);
        return bg;
    }
    Drawable ripple(Drawable bg) {
        return new RippleDrawable(ColorStateList.valueOf(0x32acdaff), bg, tile(12, 0, INK));
    }
    Drawable glyph(int icon, int color, int size) {
        Drawable d = ctx.getDrawable(icon).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(size), dp(size));
        return d;
    }
    void symbol(TextView v, int icon, int color, int size) {
        v.setCompoundDrawables(glyph(icon, color, size), null, null, null);
        v.setCompoundDrawablePadding(dp(8));
    }
    void centreSymbol(TextView v) {
        // TextView normally pins its drawable to the left edge of the tab.
        v.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> {
            int width = Math.round(v.getPaint().measureText(v.getText().toString()))
                    + v.getCompoundDrawablePadding() + v.getCompoundDrawables()[0].getBounds().width();
            int padding = Math.max(0,(r-l-width)/2 - dp(1));
            if (v.getPaddingLeft() != padding) v.setPadding(padding, 0, padding, 0);
        });
    }
    void setIcon(ImageButton b, int icon, String name, int color) {
        b.setImageDrawable(glyph(icon, color, 24));
        b.setContentDescription(name);
        b.setTooltipText(name);
    }
    ImageButton button(int icon, String name, int color, Drawable bg, Runnable click) {
        ImageButton b = new ImageButton(ctx);
        b.setScaleType(ImageButton.ScaleType.FIT_CENTER);
        setIcon(b, icon, name, color);
        b.setBackground(ripple(bg));
        pad(b, 12, 12);
        b.setOnClickListener(v -> click.run());
        return b;
    }
    Drawable inset(int gap, Drawable bg) { return new InsetDrawable(bg, dp(gap)); }
    TextView action(int icon, String title, Runnable click) {
        TextView b = label(title, 15, INK, true);
        symbol(b, icon, LILAC, 20);
        centreSymbol(b);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(tile(12, EDGE, PANEL)));
        b.setOnClickListener(v -> click.run());
        return b;
    }
    LinearLayout heading(LinearLayout parent, String name) {
        LinearLayout row = row();
        TextView v = label(name, 11, LILAC, true);
        v.setLetterSpacing(.12f);
        row.addView(v);
        space(row,12,0);
        View line = new View(ctx);
        line.setBackgroundColor(EDGE);
        row.addView(line, new LinearLayout.LayoutParams(0, Math.max(1,dp(.5f)),1));
        parent.addView(row, lp(MATCH,38));
        return row;
    }

    SeekBar slider(String label, IntConsumer change, Runnable end) {
        return slider(label, () -> {}, change, end);
    }

    SeekBar slider(String label, Runnable start, IntConsumer change, Runnable end) {
        SeekBar v = new SeekBar(ctx);
        v.setContentDescription(label);
        v.setMax(1000);
        v.setProgressTintList(ColorStateList.valueOf(MINT));
        v.setProgressBackgroundTintList(ColorStateList.valueOf(0xff4b5178));
        v.setThumbTintList(ColorStateList.valueOf(MINT));
        v.setSplitTrack(false);
        pad(v, 7, 0);
        v.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                if (user) change.accept(p);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { start.run(); }
            @Override public void onStopTrackingTouch(SeekBar bar) { end.run(); }
        });
        return v;
    }
}
