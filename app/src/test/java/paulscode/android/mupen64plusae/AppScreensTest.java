package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import org.robolectric.RuntimeEnvironment;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import paulscode.android.mupen64plusae.persistent.RetroAchievementsPrefsActivity;

/** Opens the main screens with made-up games and saves screenshots */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class AppScreensTest {
    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void addGamesAndProgress() throws Exception {
        TestLibrary.create(context);
    }

    @Test
    public void libraryShowsAchievementProgress() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(library, "library");
        RecyclerView grid = library.findViewById(R.id.gridview);
        assertNotNull(grid.getAdapter());
        // Heading, two recent games, heading, then all games in order
        TextView progress = grid.findViewHolderForAdapterPosition(5).itemView.findViewById(R.id.raProgress);
        assertEquals("🏆 12 / 80", progress.getText().toString());
    }

    @Test
    public void sideMenuHasFriendsAndLeaderboards() throws Exception {
        Activity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        library.<androidx.drawerlayout.widget.DrawerLayout>findViewById(R.id.drawerLayout)
                .openDrawer(androidx.core.view.GravityCompat.START, false);
        TestLibrary.settle();
        Screenshots.save(library, "side-menu");
        MenuListView menu = library.findViewById(R.id.drawerNavigation);
        assertNotNull(menu.getMenu().findItem(R.id.menuItem_friends));
        assertNotNull(menu.getMenu().findItem(R.id.menuItem_leaderboards));
    }

    @Test
    public void retroAchievementsSettingsOpen() throws Exception {
        Activity settings = Robolectric.buildActivity(RetroAchievementsPrefsActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(settings, "settings-retroachievements");
    }
}
