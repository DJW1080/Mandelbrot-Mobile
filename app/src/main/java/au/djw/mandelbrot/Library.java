package au.djw.mandelbrot;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The last camera is independent of the user's named stills. */
final class Library {
    record Still(String name, String camera) {
        Tour open() { return decode(camera); }
    }

    private final SharedPreferences prefs;
    final List<Still> stills = new ArrayList<>();

    Library(Context context) {
        prefs = context.getSharedPreferences("mandelbrot", Context.MODE_PRIVATE);
        try {
            JSONArray data = new JSONArray(prefs.getString("stills", "[]"));
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String name = item.optString("name", "").trim();
                String camera = item.optString("camera", "");
                if (!name.isEmpty() && decode(camera) != null) stills.add(new Still(name, camera));
            }
        } catch (JSONException ignored) {
            // A damaged library must not prevent opening the live explorer.
        }
    }

    static Tour resume(Context context) {
        return current(context.getSharedPreferences("mandelbrot", Context.MODE_PRIVATE));
    }

    private static Tour current(SharedPreferences preferences) {
        Tour restored = decode(preferences.getString("camera", ""));
        return restored == null ? new Tour() : restored;
    }

    /** Only a new session starts wide. Android can recreate the same session
     * after rotation, process death or a trip through the PNG picker. */
    Tour start() {
        Tour tour = current(prefs);
        keepPrevious(tour);
        tour.home();
        return tour;
    }

    void keepPrevious(Tour tour) {
        if (!tour.atHome()) prefs.edit().putString("previous", encode(tour)).apply();
    }

    Tour previous() { return decode(prefs.getString("previous", "")); }

    void remember(Tour tour) { prefs.edit().putString("camera", encode(tour)).apply(); }

    void add(String name, Tour tour) {
        stills.add(0, new Still(name, encode(tour)));
        write();
    }

    void remove(Still still) {
        stills.remove(still);
        write();
    }

    private void write() {
        JSONArray data = new JSONArray();
        for (Still s : stills) {
            try {
                data.put(new JSONObject().put("name", s.name).put("camera", s.camera));
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        prefs.edit().putString("stills", data.toString()).apply();
    }

    static String encode(Tour t) {
        try {
            return new JSONObject().put("place", t.place).put("position", t.position)
                .put("formula", t.formula).put("palette", t.palette).put("quality", t.quality)
                .put("iterations", t.iterations).put("speed", t.speed).put("phase", t.phase)
                .put("cycle", t.cycle).put("repeat", t.repeat).put("manual", t.manual)
                .put("x", t.x.toString()).put("y", t.y.toString()).put("span", t.span.toString())
                .put("jx", t.juliaX).put("jy", t.juliaY).toString();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static Tour decode(String stored) {
        try {
            JSONObject j = new JSONObject(stored);
            Tour t = new Tour();
            t.place = j.getInt("place");
            t.formula = j.getInt("formula");
            t.quality = j.getInt("quality");
            t.palette = j.getInt("palette");
            t.iterations = j.getInt("iterations");
            t.manual = j.getBoolean("manual");
            t.cycle = j.getBoolean("cycle");
            t.repeat = j.getBoolean("repeat");
            t.phase = j.getDouble("phase");
            t.speed = j.getDouble("speed");
            t.position = j.getDouble("position");
            // getString also reads numbers from views saved in 0.1.0.
            t.x = new BigDecimal(j.getString("x"));
            t.y = new BigDecimal(j.getString("y"));
            t.span = new BigDecimal(j.getString("span"));
            t.juliaX = j.getDouble("jx");
            t.juliaY = j.getDouble("jy");
            if (t.place < 0 || t.place >= Tour.PLACES.length || t.formula < 0 ||
                t.formula >= Tour.FORMULAS.length || t.quality < 0 || t.quality >= Tour.QUALITIES.length ||
                t.palette < 0 || t.palette >= Tour.PALETTES.length || t.iterations < 0 || t.iterations > 262144 ||
                !(t.speed >= .01 && t.speed <= 2 && t.position >= 0 && t.position <= 1 &&
                  t.phase >= 0 && t.phase < 1 && Double.isFinite(t.x.doubleValue()) && Double.isFinite(t.y.doubleValue()) &&
                  Math.abs(t.juliaX) <= 3 && Math.abs(t.juliaY) <= 3 &&
                  t.span.signum() > 0 && t.span.compareTo(Tour.WIDEST) <= 0))
                return null;
            return t;
        } catch (JSONException | NumberFormatException | NullPointerException e) { return null; }
    }
}
