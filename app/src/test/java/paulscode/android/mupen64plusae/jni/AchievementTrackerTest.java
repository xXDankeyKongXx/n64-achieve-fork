package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Starting a game with achievements, getting one, and playing again */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class AchievementTrackerTest {
    private static final String OCARINA = "5BD1FE107BF8106B2AB6650ABECD54D6";

    private final Context context = RuntimeEnvironment.getApplication();
    private final List<String> messages = new ArrayList<>();
    private final List<Integer> watched = new ArrayList<>();
    private AeBridgeLibrary.AchievementCallback unlocked;

    // Stands in for the native library, which only runs on Android
    private final AeBridgeLibrary library = (AeBridgeLibrary) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] {AeBridgeLibrary.class}, (proxy, method, args) -> {
                if (method.getName().equals("achievementsStart")) {
                    unlocked = (AeBridgeLibrary.AchievementCallback) args[0];
                    watched.clear();
                }
                if (method.getName().equals("achievementsAdd")) {
                    watched.add((Integer) args[0]);
                    return 0;
                }
                return null;
            });

    private AchievementTracker start(String md5, boolean cheats, boolean netplay) {
        messages.clear();
        return AchievementTracker.start(context, library, md5, null, null, cheats, netplay, (title, text, icon) -> messages.add(title + ": " + text));
    }

    @Test
    public void unlocksAreSavedAndNotWatchedAgain() {
        assertNotNull(start(OCARINA, false, false));
        assertEquals(31, watched.size());
        unlocked.invoke(1);
        assertEquals(Arrays.asList("Achievements: 0 of 32 unlocked",
                "Achievement unlocked!: Boy With a Blade · 5 points"), messages);

        assertNotNull(start(OCARINA.toLowerCase(), false, false));
        assertEquals(30, watched.size());
        assertEquals(Integer.valueOf(2), watched.get(0));
        assertEquals("Achievements: 1 of 32 unlocked", messages.get(0));
    }

    @Test
    public void lastOneAlsoUnlocksTheOneForAll() {
        start(OCARINA, false, false);
        for (int id = 1; id <= 30; id++) unlocked.invoke(id);
        assertEquals(31, messages.size()); // With the one at the start
        unlocked.invoke(31);
        assertEquals("Achievement unlocked!: All Heart · 30 points", messages.get(31));
        assertEquals("Achievement unlocked!: Hero of Time · 100 points", messages.get(32));
        assertEquals(33, messages.size());

        start(OCARINA, false, false);
        assertEquals(0, watched.size());
        assertEquals(Arrays.asList("Achievements: 32 of 32 unlocked"), messages);

        // As if one had been added to the game since: the one for all stays, and isn't announced again
        remove("all-bottles");
        start(OCARINA, false, false);
        assertEquals(Arrays.asList("Achievements: 31 of 32 unlocked"), messages);
        assertEquals(1, watched.size());
        unlocked.invoke(watched.get(0));
        assertEquals(2, messages.size());

        // Players who hadn't got it need the added one too
        remove("all-bottles");
        remove("all-achievements");
        start(OCARINA, false, false);
        assertEquals(Arrays.asList("Achievements: 30 of 32 unlocked"), messages);
        unlocked.invoke(watched.get(0));
        assertEquals("Achievement unlocked!: Hero of Time · 100 points", messages.get(2));

        // As if the app closed just before it was saved
        remove("all-achievements");
        start(OCARINA, false, false);
        assertEquals("Achievement unlocked!: Hero of Time · 100 points", messages.get(1));
    }

    @Test
    public void enoughPointsGiveABadge() {
        String racing = "4F0E07F0EEAC7E5D7CE3A75461888D03";
        start(racing, false, false);
        for (int id = 1; id <= 26; id++) unlocked.invoke(id);
        start(OCARINA, false, false);
        for (int id = 1; id <= 31 && !messages.toString().contains("badge"); id++) unlocked.invoke(id);
        assertEquals("New badge!: Dusk · 1,000 points", messages.get(messages.size() - 1));
        unlocked.invoke(31);
        assertFalse(messages.get(messages.size() - 1).contains("badge")); // Only once
    }

    private void remove(String id) {
        context.getSharedPreferences("achievement_unlocks", Context.MODE_PRIVATE).edit().remove("ocarina-of-time/" + id).commit();
    }

    @Test
    public void cheatsNetplayAndOtherGamesDoNotCount() {
        assertNull(start(OCARINA, true, false));
        assertEquals(Arrays.asList("Achievements: Off while cheats are on"), messages);
        assertNull(start(OCARINA, false, true));
        assertEquals(Arrays.asList("Achievements: Off during netplay"), messages);
        assertNull(start("00000000000000000000000000000001", false, false));
        assertEquals(0, messages.size());
        assertNull(unlocked);
    }
}
