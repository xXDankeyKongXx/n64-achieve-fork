package paulscode.android.mupen64plusae.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.graphics.drawable.AnimatedImageDrawable;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.math.BigInteger;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import paulscode.android.mupen64plusae.GalleryActivity;
import paulscode.android.mupen64plusae.MenuListView;
import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.Screenshots;
import paulscode.android.mupen64plusae.ShadowCoreInterface;
import paulscode.android.mupen64plusae.TestLibrary;
import paulscode.android.mupen64plusae.achievement.GameAchievements;
import paulscode.android.mupen64plusae.achievement.Milestone;
import paulscode.android.mupen64plusae.achievement.UnlockStore;
import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class ProfileTest {
    private static final String RACING = "4F0E07F0EEAC7E5D7CE3A75461888D03";
    private static final String OCARINA = "5BD1FE107BF8106B2AB6650ABECD54D6";

    private final Context context = RuntimeEnvironment.getApplication();

    @Before
    public void games() throws Exception {
        TestLibrary.create(context);
        ConfigFile library = new ConfigFile(context.getFilesDir() + "/romInfoCache.cfg");
        library.put(RACING, "baseName", "Diddy Kong Racing");
        library.put(RACING, "goodName", "Diddy Kong Racing (U)");
        library.put(RACING, "lastPlayed", "1798700000");
        String roms = System.getenv("TEST_ROMS"); // With the real icons, if there is a real game
        if (roms != null) {
            for (File rom : new File(roms).listFiles()) {
                byte[] md5 = MessageDigest.getInstance("MD5").digest(Files.readAllBytes(rom.toPath()));
                if (String.format("%032X", new BigInteger(1, md5)).equals(RACING)) {
                    library.put(RACING, "romPathUri", Uri.fromFile(rom).toString());
                }
            }
        }
        library.save();
    }

    private void unlockAll(String md5, int first, int count) {
        UnlockStore store = new UnlockStore(context);
        GameAchievements game = GameAchievements.find(context, md5);
        for (int i = first; i < first + count; i++) store.unlock(game, game.achievements.get(i), 1_798_000_000_000L + i * 1000);
    }

    private PlayerProfile profile() {
        return new PlayerProfile(context, new GlobalPrefs(context, new AppData(context)));
    }

    private static void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    private static void save(android.app.Activity screen, String name) throws Exception {
        if (System.getenv("TEST_ROMS") == null) {
            Screenshots.save(screen, name);
            return;
        }
        System.setProperty("screenshots", "build/real-icons"); // Has the game's artwork
        Screenshots.save(screen, name);
        System.clearProperty("screenshots");
    }

    private static void waitForIcons(Context context) throws Exception {
        for (int i = 0; System.getenv("TEST_ROMS") != null && i < 100; i++) {
            Thread.sleep(50);
            settle();
        }
    }

    @Test
    public void addsUpEverything() {
        PlayerProfile empty = profile();
        assertEquals(0, empty.points);
        assertEquals("Player 1", empty.name());
        assertEquals(0, empty.showcase().size());
        assertEquals("Diddy Kong Racing", empty.played.get(0).name);
        assertEquals(3, empty.played.size());

        unlockAll(RACING, 0, 27);
        PlayerProfile some = profile();
        assertEquals(615, some.points); // Once, although the game has five versions
        assertEquals(27, some.unlocks.size());
        assertEquals("Island Legend", some.mastered.get(0).achievement.title);
        assertEquals("Island Legend", some.showcase().get(0).achievement.title); // The best ones, until the player chooses
        assertEquals(5, some.showcase().size());
        assertEquals(27, some.played.get(0).unlocked);
    }

    @Test
    public void playerCanChange() {
        unlockAll(RACING, 0, 8);
        PlayerProfile profile = profile();
        profile.setName("  Neon Rider  ");
        List<PlayerProfile.Unlock> chosen = new ArrayList<>(profile.unlocks.subList(2, 4));
        profile.setShowcase(chosen);
        assertEquals("Neon Rider", profile().name());
        assertEquals(chosen.get(0).achievement.id, profile().showcase().get(0).achievement.id);
        assertEquals(2, profile().showcase().size());
        profile.setShowcase(new ArrayList<>());
        assertEquals(0, profile().showcase().size());
        profile.setName("   ");
        assertEquals("Player 1", profile().name());
    }

    @Test
    public void milestones() {
        assertNull(Milestone.reached(999));
        assertEquals(Milestone.DUSK, Milestone.next(999));
        assertEquals(Milestone.DUSK, Milestone.reached(1000));
        assertEquals(Milestone.NEON, Milestone.next(1000));
        assertEquals(Milestone.AFTERSCORE, Milestone.reached(60000));
        assertNull(Milestone.next(50000));
    }

    @Test
    public void newPlayer() throws Exception {
        ProfileActivity screen = Robolectric.buildActivity(ProfileActivity.class).setup().get();
        settle();
        Screenshots.save(screen, "profile-new");
        assertEquals("1,000 points to Dusk", screen.<TextView>findViewById(R.id.profileNext).getText().toString());
        assertEquals(View.GONE, screen.findViewById(R.id.profileBadgesSection).getVisibility());
    }

    @Test
    public void fullProfile() throws Exception {
        unlockAll(RACING, 0, 27);
        unlockAll(OCARINA, 0, 31);
        ProfileActivity screen = Robolectric.buildActivity(ProfileActivity.class).setup().get();
        waitForIcons(context);
        settle();
        save(screen, "profile");
        assertEquals(5, screen.<LinearLayout>findViewById(R.id.profileShowcase).getChildCount());
        assertEquals(2, screen.<LinearLayout>findViewById(R.id.profileBadges).getChildCount());

        AlertDialog dialog = screen.changeShowcase();
        settle();
        dialog.getListView().performItemClick(null, 0, 0); // It has 5, so this one can't be added
        settle();
        if (System.getenv("TEST_ROMS") == null) Screenshots.save(dialog.getWindow(), "profile-showcase");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        assertEquals(5, profile().showcase().size());
    }

    @Test
    public void pictureCanMove() throws Exception {
        // Two frames of one pixel
        byte[] gif = Base64.getDecoder().decode("R0lGODlhAQABAPAAAP8AAAAA/yH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAQABAAACAkQBACH5BAAKAAAALAAAAAABAAEAAAICTAEAOw==");
        File file = new File(context.getCacheDir(), "picture");
        Files.write(file.toPath(), gif);
        ProfileActivity screen = Robolectric.buildActivity(ProfileActivity.class).setup().get();
        settle();
        screen.choosePicture(Uri.fromFile(file));
        for (int i = 0; i < 100 && profile().picture() == null; i++) Thread.sleep(50);
        settle();
        File saved = profile().picture();
        assertTrue(saved.getName().endsWith(".gif"));
        ImageView view = screen.findViewById(R.id.profilePicture);
        for (int i = 0; i < 100 && view.getDrawable() == null; i++) { // Shown a moment after it's saved
            Thread.sleep(50);
            settle();
        }
        assertNotNull(view.getDrawable());
        assertTrue(view.getClipToOutline());
        profile().removePicture();
        assertNull(profile().picture());
        assertFalse(saved.exists());
    }

    @Test
    public void opensUnderItsMenuItem() throws Exception {
        unlockAll(RACING, 0, 27);
        unlockAll(OCARINA, 0, 31);
        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        waitForIcons(context);
        settle();
        library.<androidx.drawerlayout.widget.DrawerLayout>findViewById(R.id.drawerLayout)
                .openDrawer(androidx.core.view.GravityCompat.START, false);
        MenuListView menu = library.findViewById(R.id.drawerNavigation);
        assertEquals(R.id.menuItem_profile, menu.getMenu().getItem(0).getItemId());
        menu.expandGroup(0);
        settle();
        save(library, "profile-card");
        View card = menu.findViewById(R.id.profileShowcase);
        assertNotNull(card);
        assertEquals(5, ((LinearLayout) card).getChildCount());
        library.onOptionsItemSelected(menu.getMenu().findItem(R.id.menuItem_profileCard));
        assertEquals(ProfileActivity.class.getName(),
                Shadows.shadowOf(library).getNextStartedActivity().getComponent().getClassName());
    }
}
