package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Looper;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import org.robolectric.RuntimeEnvironment;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;

import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.persistent.RetroAchievementsPrefsActivity;
import paulscode.android.mupen64plusae.util.LibraryProgressStore;

/** Opens the main screens with made-up games and saves screenshots */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class AppScreensTest {
    private static final String[] GAMES = {"Cosmic Courier", "Frog Kart Derby", "Mystic Lagoon", "Pixel Rally",
            "Robo Garden", "Turbo Penguin"};

    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void addGamesAndProgress() throws Exception {
        // The app asks the graphics chip for this, and there isn't one here
        ReflectionHelpers.setStaticField(AppData.class, "openGlVersion", "3.2");
        ReflectionHelpers.setStaticField(AppData.class, "openGlRenderer", "Test");

        ConfigFile library = new ConfigFile(context.getFilesDir() + "/romInfoCache.cfg");
        StringBuilder hashes = new StringBuilder();
        StringBuilder progress = new StringBuilder();
        for (int i = 0; i < GAMES.length; i++) {
            String md5 = "0000000000000000000000000000000" + i;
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
            hashes.append(i == 0 ? "" : ",").append("\"").append(md5).append("\":").append(i + 1);
            if (i != 3) progress.append(i == 0 ? "" : ",").append("\"").append(i + 1)
                    .append("\":{\"Achievements\":80,\"Unlocked\":40,\"UnlockedHardcore\":").append(12 * i).append("}");
        }
        library.save();

        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean("retroAchievementsEnabled", true).putString("retroAchievementsUsername", "Player")
                .putString("retroAchievementsToken", "test").commit();
        new LibraryProgressStore(LibraryProgressStore.directory(context.getFilesDir()),
                form -> form.startsWith("r=hashlibrary") ? "{\"Success\":true,\"MD5List\":{" + hashes + "}}"
                        : "{\"Success\":true,\"Response\":{" + progress + "}}").refresh("Player", "test");
    }

    private static void settle() throws InterruptedException {
        // Screens load their lists on other threads
        for (int i = 0; i < 100; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(10);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void libraryShowsAchievementProgress() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        settle();
        Screenshots.save(library, "library");
        RecyclerView grid = library.findViewById(R.id.gridview);
        assertNotNull(grid.getAdapter());
        // Heading, two recent games, heading, then all games in order
        TextView progress = grid.findViewHolderForAdapterPosition(5).itemView.findViewById(R.id.raProgress);
        assertEquals("🏆 12 / 80", progress.getText().toString());
    }

    @Test
    public void retroAchievementsSettingsOpen() throws Exception {
        Activity settings = Robolectric.buildActivity(RetroAchievementsPrefsActivity.class).setup().get();
        settle();
        Screenshots.save(settings, "settings-retroachievements");
    }
}
