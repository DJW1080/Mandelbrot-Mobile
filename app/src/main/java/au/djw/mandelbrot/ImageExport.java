package au.djw.mandelbrot;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Freeze the camera before leaving for the system picker, even across rotation. */
final class ImageExport {
    private static final int PNG = 52;
    private static final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final MainActivity host;
    private String camera;
    private double aspect;

    ImageExport(MainActivity activity, Bundle state) {
        host = activity;
        if (state != null) {
            camera = state.getString("export");
            aspect = state.getDouble("aspect");
        }
    }

    void saveState(Bundle state) {
        state.putString("export",camera);
        state.putDouble("aspect",aspect);
    }

    void choose() {
        if (host.canvas.getWidth() == 0 || host.canvas.getHeight() == 0) {
            host.toast("Enlarge the window to save the preview");
            return;
        }
        host.stopTour();
        camera = Library.encode(host.tour);
        aspect = (double)host.canvas.getWidth()/host.canvas.getHeight();
        Intent document = new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/png")
            .putExtra(Intent.EXTRA_TITLE,"Mandelbrot - " + host.tour.title() + ".png");
        try {
            host.startActivityForResult(document,PNG);
        } catch (ActivityNotFoundException e) { host.toast("No document picker is available"); }
    }

    void finish(int request, int result, Intent data) {
        if (request != PNG || result != Activity.RESULT_OK || data == null) return;
        Tour snapshot = Library.decode(camera);
        Uri destination = data.getData();
        if (snapshot == null || destination == null || !(aspect > 0)) {
            host.toast("Could not restore the view for export");
            return;
        }
        int width = (int)Math.round(2160 * Math.min(1, aspect));
        int height = (int)Math.round(2160 * Math.min(1, 1/aspect));
        Frame frame = snapshot.frame(aspect);
        Context app = host.getApplicationContext();
        host.toast("Rendering " + width + " × " + height + " PNG…");
        writer.execute(() -> {
            String message;
            try (OutputStream out = app.getContentResolver().openOutputStream(destination,"wt")) {
                Bitmap bitmap = Renderer.render(frame,width,height);
                if (out == null || !bitmap.compress(Bitmap.CompressFormat.PNG,100,out))
                    throw new IOException("Unable to write image");
                message = "Image saved";
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                message = "Could not save image";
            }
            String outcome = message;
            new Handler(Looper.getMainLooper()).post(() ->
                    Toast.makeText(app,outcome,Toast.LENGTH_SHORT).show());
        });
    }
}
