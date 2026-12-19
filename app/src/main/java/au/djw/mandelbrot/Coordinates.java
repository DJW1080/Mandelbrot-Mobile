package au.djw.mandelbrot;

import static au.djw.mandelbrot.Ui.*;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.math.BigDecimal;

/** Direct entry is handy for precisely locating a filament or sharing a view. */
final class Coordinates {
    private final MainActivity host;
    private final Ui ui;
    private EditText real, imaginary, zoom;

    Coordinates(MainActivity host) {
        this.host = host;
        ui = host.ui;
    }

    void saveState(Bundle state) {
        if (real != null) state.putStringArray("coordinateDraft", new String[]{
                text(real), text(imaginary), text(zoom)});
    }

    void show(String[] draft) {
        host.stopTour();
        Tour t = host.tour;
        if (draft == null) {
            PlanePoint centre = host.frame().centre();
            draft = new String[]{centre.x().stripTrailingZeros().toString(),
                    centre.y().stripTrailingZeros().toString(), t.magnification().toString()};
        }
        ScrollView scroll = new ScrollView(host);
        LinearLayout list = ui.column();
        scroll.addView(list);
        ui.pad(list,20,12);
        real = field(list,"Real",draft[0]);
        imaginary = field(list,"Imaginary",draft[1]);
        zoom = field(list,"Zoom",draft[2]);
        TextView example = ui.text("Try real 0, imaginary 1 and zoom 1e400 to explore a branching filament.",14,MUTED,false);
        example.setLineSpacing(ui.dp(3),1);
        list.addView(example);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle("Coordinates & zoom")
                .setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Explore",null).create();
        host.present(dialog, () -> real = imaginary = zoom = null);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            BigDecimal x = number(real), y = number(imaginary), z = number(zoom);
            if (x == null || y == null || z == null) return;
            if (z.compareTo(BigDecimal.valueOf(.5)) < 0) {
                zoom.setError("Enter a magnification of 0.5 or more");
                return;
            }
            if (x.abs().compareTo(BigDecimal.valueOf(256)) > 0 || y.abs().compareTo(BigDecimal.valueOf(256)) > 0) {
                real.setError("Choose a centre within the escape radius (±256)");
                return;
            }
            t.goTo(x, y, z);
            dialog.dismiss();
            host.update(false);
        });
    }

    private EditText field(LinearLayout list, String name, String value) {
        list.addView(ui.label(name,13,LILAC,true));
        ui.space(list,0,6);
        EditText box = new EditText(host);
        box.setSingleLine(true);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setTypeface(Typeface.MONOSPACE);
        box.setTextColor(INK);
        box.setContentDescription(name);
        box.setTextSize(15);
        box.setSelectAllOnFocus(true);
        box.setText(value);
        box.setBackground(ui.tile(10,EDGE,NIGHT));
        ui.pad(box,12,0);
        box.setOnFocusChangeListener((v,focused) ->
            box.setBackground(ui.tile(10,focused ? MINT : EDGE,NIGHT)));
        list.addView(box,ui.lp(MATCH,48));
        ui.space(list,0,16);
        return box;
    }

    private static String text(EditText field) { return field.getText().toString().trim(); }

    private static BigDecimal number(EditText field) {
        try {
            BigDecimal n = new BigDecimal(text(field).replace('−','-').replace('×',' ').trim());
            // Reject exponents that cannot fit even the working precision on
            // this device, before expanding a very short pasted expression.
            long digits = Math.abs((long)n.scale()) + n.precision();
            if (digits <= Runtime.getRuntime().maxMemory() / 512) return n;
            field.setError("This precision exceeds the available memory");
        } catch (NumberFormatException e) {
            field.setError("Enter a number, for example −0.75 or 1e40");
        }
        return null;
    }
}
