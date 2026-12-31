package paulscode.android.mupen64plusae;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Looper;

import org.robolectric.Shadows;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;

import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.ConfigFile;

/** A library of made-up games, for tests that open screens */
public final class TestLibrary {
    static final String[] GAMES = {"Cosmic Courier", "Frog Kart Derby", "Mystic Lagoon", "Pixel Rally",
            "Robo Garden", "Turbo Penguin"};

    private TestLibrary() {}

    static String md5(int game) {
        return "0000000000000000000000000000000" + game;
    }

    public static void create(Context context) throws Exception {
        // The app asks the graphics chip for this, and there isn't one here
        ReflectionHelpers.setStaticField(AppData.class, "openGlVersion", "3.2");
        ReflectionHelpers.setStaticField(AppData.class, "openGlRenderer", "Test");

        ConfigFile library = new ConfigFile(context.getFilesDir() + "/romInfoCache.cfg");
        for (int i = 0; i < GAMES.length; i++) {
            String md5 = md5(i);
            File art = new File(context.getCacheDir(), i + ".png");
            Bitmap bitmap = Bitmap.createBitmap(512, 354, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.HSVToColor(new float[] {i * 60f, 0.5f, 0.55f}));
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.WHITE);
            paint.setTextSize(52);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(GAMES[i], 256, 190, paint);
            try (FileOutputStream out = new FileOutputStream(art)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            library.put(md5, "goodName", GAMES[i]);
            library.put(md5, "baseName", GAMES[i]);
            library.put(md5, "romPathUri", "file:///games/" + i + ".z64");
            library.put(md5, "crc", "00000000 0000000" + i);
            library.put(md5, "headerName", GAMES[i]);
            library.put(md5, "countryCode", "69");
            library.put(md5, "artPath", art.getPath());
            library.put(md5, "lastPlayed", i < 2 ? "" + (1000 + i) : "0");
        }
        library.save();
    }

    static void settle() throws InterruptedException {
        // Screens load their lists on other threads
        for (int i = 0; i < 100; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20));
            Thread.sleep(10);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20));
    }
}
