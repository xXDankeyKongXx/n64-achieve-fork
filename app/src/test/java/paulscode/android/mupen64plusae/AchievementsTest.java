package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

import paulscode.android.mupen64plusae.achievement.AchievementPopup;
import paulscode.android.mupen64plusae.achievement.AchievementsDialog;
import paulscode.android.mupen64plusae.achievement.GameAchievements;
import paulscode.android.mupen64plusae.achievement.UnlockStore;
import paulscode.android.mupen64plusae.persistent.ConfigFile;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class AchievementsTest {
    private static final String[] OCARINA = {"5BD1FE107BF8106B2AB6650ABECD54D6",
            "721FDCC6F5F34BE55C43A807F2A16AF4", "57A9719AD547C516342E1A15D5C28C3D"};

    private final Context context = RuntimeEnvironment.getApplication();

    public static class EmptyActivity extends AppCompatActivity {}

    private static AppCompatActivity screen() {
        org.robolectric.android.controller.ActivityController<EmptyActivity> screen = Robolectric.buildActivity(EmptyActivity.class);
        screen.get().setTheme(R.style.Theme_Mupen64plusaeTheme_NoActionBar);
        return screen.setup().get();
    }

    @Test
    public void everyVersionGetsItsOwnAddresses() {
        String[] swords = {"0xM11a66e", "0xM11a82e", "0xM11ad1e"};
        for (int i = 0; i < OCARINA.length; i++) {
            GameAchievements game = GameAchievements.find(context, OCARINA[i]);
            Set<String> ids = new HashSet<>();
            for (GameAchievements.Achievement each : game.achievements) {
                assertTrue(each.id, ids.add(each.id));
                assertFalse(each.rule, each.rule.contains("{"));
            }
            assertTrue(game.achievements.get(0).rule, game.achievements.get(0).rule.endsWith(swords[i] + "=1"));
        }
        assertNull(GameAchievements.find(context, "0"));
    }

    @Test
    public void everyGameIsComplete() throws Exception {
        String[] files = context.getAssets().list("achievements");
        for (String file : files) {
            org.json.JSONObject json;
            try (java.io.InputStream in = context.getAssets().open("achievements/" + file)) {
                json = new org.json.JSONObject(org.apache.commons.io.IOUtils.toString(in, "UTF-8"));
            }
            org.json.JSONArray versions = json.getJSONArray("versions");
            for (int i = 0; i < versions.length(); i++) {
                GameAchievements game = GameAchievements.find(context, versions.getJSONObject(i).getString("md5"));
                assertEquals(file, game.id + ".json");
                Set<String> ids = new HashSet<>();
                Set<String> titles = new HashSet<>();
                for (GameAchievements.Achievement each : game.achievements) {
                    assertTrue(each.id, ids.add(each.id));
                    assertTrue(each.title, titles.add(each.title));
                    assertFalse(each.rule, each.rule.contains("{"));
                }
                assertTrue(game.achievements.get(game.achievements.size() - 1).needsAllOthers());
            }
            // The one for getting all the others has its own frame, and only that one
            org.json.JSONArray achievements = json.getJSONArray("achievements");
            for (int i = 0; i < achievements.length(); i++) {
                org.json.JSONObject each = achievements.getJSONObject(i);
                assertEquals(each.getString("id"), each.getString("rule").equals("all"), each.getJSONObject("icon").has("frame"));
            }
        }
    }

    @Test
    public void listShowsUnlockedOnesFirst() throws Exception {
        GameAchievements game = GameAchievements.find(context, OCARINA[2]);
        UnlockStore store = new UnlockStore(context);
        store.unlock(game, game.achievements.get(1), 1_798_700_000_000L);
        store.unlock(game, game.achievements.get(0), 1_798_700_000_000L);
        AppCompatActivity screen = screen();
        AlertDialog dialog = AchievementsDialog.show(screen, OCARINA[0], null, null); // Versions share unlocks
        TestLibrary.settle();
        Screenshots.save(dialog.getWindow(), "achievements");
        assertEquals(32, dialog.getListView().getCount());
        assertEquals("Boy With a Blade", ((GameAchievements.Achievement) dialog.getListView().getItemAtPosition(0)).title);
        assertEquals("eponas-song", ((GameAchievements.Achievement) dialog.getListView().getItemAtPosition(15)).id);
    }

    @Test
    public void libraryShowsHowManyAreUnlocked() throws Exception {
        TestLibrary.create(context);
        ConfigFile config = new ConfigFile(context.getFilesDir() + "/romInfoCache.cfg");
        String name = "Legend of Zelda, The - Ocarina of Time (USA) (Rev 2)";
        for (String key : new String[] {"goodName", "baseName", "headerName"}) config.put(OCARINA[2], key, name);
        config.put(OCARINA[2], "romPathUri", "file:///games/zelda.z64");
        config.put(OCARINA[2], "crc", "00000000 00000009");
        config.put(OCARINA[2], "countryCode", "69");
        config.put(OCARINA[2], "artPath", "");
        config.put(OCARINA[2], "lastPlayed", "2000");
        config.save();
        GameAchievements game = GameAchievements.find(context, OCARINA[2]);
        UnlockStore store = new UnlockStore(context);
        store.unlock(game, game.achievements.get(0), 1);
        store.unlock(game, game.achievements.get(1), 1);

        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        Screenshots.save(library, "library-achievements");
        RecyclerView grid = library.findViewById(R.id.gridview);
        assertEquals("2/32", count(grid, 1)); // Played last, so it comes first
        assertEquals("0/0", count(grid, 2));

        store.unlock(game, game.achievements.get(2), 1);
        library.refreshGrid();
        TestLibrary.settle();
        assertEquals("3/32", count(grid, 1));
    }

    private static String count(RecyclerView grid, int position) {
        return grid.findViewHolderForAdapterPosition(position).itemView.<TextView>findViewById(R.id.itemCount).getText().toString();
    }

    @Test
    public void gameMenuOpensTheList() throws Exception {
        TestLibrary.create(context);
        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        for (GalleryItem item : ((GalleryItem.Adapter) library.<androidx.recyclerview.widget.RecyclerView>findViewById(R.id.gridview).getAdapter()).getItems()) {
            if (!item.isHeading) {
                library.onGalleryItemClick(item);
                break;
            }
        }
        TestLibrary.settle();
        library.onGameSidebarAction(library.<GameSidebar>findViewById(R.id.gameSidebar).getMenu().findItem(R.id.menuItem_gameAchievements));
        TestLibrary.settle();
        assertEquals(context.getString(R.string.achievements_none),
                ShadowDialog.getLatestDialog().<TextView>findViewById(android.R.id.message).getText().toString());
    }

    @Test
    public void popupsWaitForEachOther() throws Exception {
        checkPopups("achievement-popup");
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-xxhdpi")
    public void popupsWorkSideways() throws Exception {
        checkPopups("achievement-popup-sideways");
    }

    /** Uses the game screen's own layout, which differs between upright and sideways */
    private void checkPopups(String screenshot) throws Exception {
        AppCompatActivity screen = screen();
        screen.setContentView(R.layout.game_activity);
        AchievementPopup popup = new AchievementPopup(screen);
        View view = screen.findViewById(R.id.achievementPopup);
        popup.show("Achievement unlocked!", "Boy With a Blade · 5 points", null);
        popup.show("Achievement unlocked!", "Out of the Woods · 10 points", null);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        Screenshots.save(screen, screenshot);
        assertEquals("Boy With a Blade · 5 points", view.<TextView>findViewById(R.id.popupText).getText().toString());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals("Out of the Woods · 10 points", view.<TextView>findViewById(R.id.popupText).getText().toString());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertEquals(View.GONE, view.getVisibility());
    }
}
