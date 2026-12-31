package paulscode.android.mupen64plusae;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.Window;

import org.robolectric.Shadows;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Saves what a screen draws to app/build/screenshots */
public final class Screenshots {
    private Screenshots() {}

    public static void save(Activity activity, String name) throws IOException {
        save(activity.getWindow(), name);
    }

    /** For a dialog, which has a window of its own */
    public static void save(Window screen, String name) throws IOException {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20));
        View window = screen.getDecorView();
        Bitmap bitmap = Bitmap.createBitmap(window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
        window.draw(new Canvas(bitmap));
        File folder = new File(System.getProperty("screenshots", "build/screenshots"));
        folder.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(folder, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
