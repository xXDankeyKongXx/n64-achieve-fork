package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.widget.TextView;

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

import paulscode.android.mupen64plusae.persistent.DataPrefsActivity;

/** Opens the main screens with made-up games and saves screenshots */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class AppScreensTest {
    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void addGames() throws Exception {
        TestLibrary.create(context);
    }

    @Test
    public void libraryListsTheGames() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(library, "library");
        RecyclerView grid = library.findViewById(R.id.gridview);
        // Heading, two recent games, heading, then all games in order
        TextView name = grid.findViewHolderForAdapterPosition(5).itemView.findViewById(R.id.text1);
        assertEquals(TestLibrary.GAMES[1], name.getText().toString());
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-xxhdpi")
    public void librarySideways() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(library, "library-sideways");
        assertTrue(library.findViewById(R.id.libraryBackground).getWidth() > library.findViewById(R.id.libraryBackground).getHeight());
    }

    @Test
    public void libraryBackgroundMovesUnlessTurnedOff() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        VaporwaveBackground background = library.findViewById(R.id.libraryBackground);
        assertFalse(picture(background).sameAs(pictureLater(background)));
        String frames = System.getenv("BACKGROUND_FRAMES"); // A folder, to make a video of it
        for (int i = 0; frames != null && i < 32; i++) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(frames + "/" + (100 + i) + ".png")) {
                picture(library.getWindow().getDecorView()).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
        }
        background.setMoving(false);
        assertTrue(picture(background).sameAs(pictureLater(background)));
    }

    private static android.graphics.Bitmap picture(android.view.View view) {
        android.graphics.Bitmap picture = android.graphics.Bitmap.createBitmap(view.getWidth(), view.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        view.draw(new android.graphics.Canvas(picture));
        return picture;
    }

    private static android.graphics.Bitmap pictureLater(android.view.View view) {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500));
        return picture(view);
    }

    @Test
    public void appOpensStraightToTheLibrary() {
        Activity start = Robolectric.buildActivity(Activity.class).setup().get();
        ActivityHelper.startGalleryActivity(start, new Intent());
        assertEquals(GalleryActivity.class.getName(),
                Shadows.shadowOf(start).getNextStartedActivity().getComponent().getClassName());
        assertNull(Shadows.shadowOf(start).getNextStartedActivity());
    }

    @Test
    public void sideMenu() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        library.<androidx.drawerlayout.widget.DrawerLayout>findViewById(R.id.drawerLayout)
                .openDrawer(androidx.core.view.GravityCompat.START, false);
        TestLibrary.settle();
        Screenshots.save(library, "side-menu");
        MenuListView menu = library.findViewById(R.id.drawerNavigation);
        assertEquals(R.id.menuItem_refreshRoms, menu.getMenu().getItem(0).getItemId());
    }

    @Test
    public void settingsOpen() throws Exception {
        Activity settings = Robolectric.buildActivity(DataPrefsActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(settings, "settings");
        assertFalse(settings.isFinishing());
    }

    @Test
    public void startScreenShowsTheLogo() throws Exception {
        Activity start = Robolectric.buildActivity(SplashActivity.class).setup().get();
        Screenshots.save(start, "start");
        assertNotNull(start.<android.widget.ImageView>findViewById(R.id.mainImage).getDrawable());
    }
}
