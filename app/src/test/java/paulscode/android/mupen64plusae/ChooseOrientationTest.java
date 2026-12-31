package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.util.Map;

import paulscode.android.mupen64plusae.game.GameActivity;
import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.DisplayPrefsActivity;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;
import paulscode.android.mupen64plusae.task.ExtractAssetsOrCleanupTask;

/** Starting a game asks whether to play in landscape or portrait */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class ChooseOrientationTest {
    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void addGames() throws Exception {
        TestLibrary.create(context);
        // Games only start once the emulator's files are in place
        Map<String, Integer> files = ReflectionHelpers.getStaticField(ExtractAssetsOrCleanupTask.class, "mAssetVersions");
        for (String name : files.keySet()) {
            File file = new File(context.getFilesDir(), name.replace("mupen64plus_data/", ""));
            file.getParentFile().mkdirs();
            file.createNewFile();
        }
    }

    private GalleryActivity start() throws Exception {
        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        play(library);
        return library;
    }

    private static void play(GalleryActivity library) throws Exception {
        library.launchGameActivity("file:///games/5.z64", "", TestLibrary.md5(5), "00000000 00000005", "TURBO PENGUIN",
                (byte) 69, "", "Turbo Penguin", "Turbo Penguin", true, false, false);
        TestLibrary.settle();
    }

    private static boolean gameOpened(GalleryActivity library) {
        for (Intent intent = Shadows.shadowOf(library).getNextStartedActivity(); intent != null;
                intent = Shadows.shadowOf(library).getNextStartedActivity())
            if (intent.getComponent() != null && GameActivity.class.getName().equals(intent.getComponent().getClassName())) return true;
        return false;
    }

    private int orientation() {
        return new GlobalPrefs(context, new AppData(context)).displayOrientation;
    }

    private void choose(int choice, int expected) throws Exception {
        GalleryActivity library = start();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        Screenshots.save(dialog.getWindow(), "choose-orientation");
        assertFalse(gameOpened(library));
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, library.getRequestedOrientation());
        View button = dialog.findViewById(choice);
        button.performClick();
        button.performClick();
        TestLibrary.settle();
        assertTrue(gameOpened(library));
        assertFalse(gameOpened(library)); // Only once
        assertFalse(dialog.isShowing());
        assertEquals(expected, orientation());
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, library.getRequestedOrientation());
    }

    @Test
    public void landscape() throws Exception {
        choose(R.id.playLandscape, ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @Test
    public void portrait() throws Exception {
        choose(R.id.playPortrait, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    @Test
    public void cancellingStaysInTheLibraryAndItAsksAgain() throws Exception {
        GalleryActivity library = start();
        ShadowDialog.getLatestDialog().cancel();
        TestLibrary.settle();
        assertFalse(gameOpened(library));
        assertFalse(library.isFinishing());
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, library.getRequestedOrientation());
        play(library);
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }

    @Test
    public void turnedOffUsesTheSetting() throws Exception {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean("displayOrientationAsk", false)
                .putString("displayOrientation", "9").apply();
        GalleryActivity library = start();
        assertNull(ShadowDialog.getLatestDialog());
        assertTrue(gameOpened(library));
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT, orientation());
    }

    @Test
    public void settingIsInTheDisplaySettings() throws Exception {
        DisplayPrefsActivity settings = Robolectric.buildActivity(DisplayPrefsActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(settings, "settings-display");
        assertNotNull(settings.getWindow());
    }
}
