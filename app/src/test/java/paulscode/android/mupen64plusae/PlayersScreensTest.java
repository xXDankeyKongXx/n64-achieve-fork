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
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.persistent.RetroAchievementsPrefsActivity;
import paulscode.android.mupen64plusae.util.NewsFeed;
import paulscode.android.mupen64plusae.util.RaPlayers;

/** The screens that show RetroAchievements players, with made-up players and pictures */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi")
public class PlayersScreensTest {
    private static final String MEDIA = "https://media.retroachievements.org/";
    private static final String[] FRIENDS = {"PenguinPal", "StarChaser", "KartQueen"};

    private final Context context = RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final RaPlayers.Http oldHttp = RaAccount.sHttp;
    private final RaImages.Fetcher oldPictures = RaImages.sFetcher;
    private final NewsFeed.Fetcher oldNews = NewsActivity.sFetcher;
    private volatile boolean offline;
    private volatile boolean keyWorks = true;

    @Before
    public void fakeRetroAchievements() {
        RaImages.forget();
        RaImages.sFetcher = PlayersScreensTest::picture;
        NewsActivity.sFetcher = () -> "<rss><channel><item><title>Bounty Hunters Board 6</title>"
                + "<link>https://retroachievements.org/forums/topic/1</link></item></channel></rss>";
        RaAccount.sHttp = new RaPlayers.Http() {
            @Override public String get(String url) throws IOException {
                requests.add(url);
                if (offline) throw new IOException("offline");
                if (!keyWorks) throw new RaHttp.Refused(401, 0);
                if (url.contains("RecentlyPlayed")) return games();
                if (url.contains("TopTen")) return top();
                return "{\"Score\":5000,\"Rank\":12345,\"TotalRanked\":90000}";
            }

            @Override public String post(String form) throws IOException {
                requests.add(form);
                if (offline) throw new IOException("offline");
                if (form.startsWith("r=login2")) {
                    return "{\"Success\":true,\"User\":\"Player\",\"AvatarUrl\":\"" + MEDIA + "UserPic/Player.png\",\"Score\":5000}";
                }
                return friends();
            }
        };
        prefs.edit().clear().putBoolean("retroAchievementsEnabled", true)
                .putString("retroAchievementsUsername", "Player").putString("retroAchievementsToken", "test")
                .putString("retroAchievementsWebApiKey", "key").commit();
    }

    @After
    public void restore() {
        RaAccount.sHttp = oldHttp;
        RaImages.sFetcher = oldPictures;
        NewsActivity.sFetcher = oldNews;
    }

    private static byte[] picture(String url) {
        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.HSVToColor(new float[] {Math.abs(url.hashCode()) % 360, 0.5f, 0.6f}));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTextSize(56);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(url.substring(url.lastIndexOf('/') + 1).substring(0, 1), 48, 68, paint);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    private static String games() {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < 5; i++) {
            json.append(i == 0 ? "" : ",").append("{\"GameID\":").append(i + 1).append(",\"Title\":\"")
                    .append(TestLibrary.GAMES[i]).append("\",\"ImageIcon\":\"/Images/")
                    .append(TestLibrary.GAMES[i].replace(" ", "")).append(".png\"}");
        }
        return json.append("]").toString();
    }

    private static String friends() {
        StringBuilder json = new StringBuilder("{\"Success\":true,\"Friends\":[");
        for (int i = 0; i < FRIENDS.length; i++) {
            json.append(i == 0 ? "" : ",").append("{\"Friend\":\"").append(FRIENDS[i]).append("\",\"AvatarUrl\":\"")
                    .append(MEDIA).append("UserPic/").append(FRIENDS[i]).append(".png\",\"RAPoints\":")
                    .append(4000 + 1500 * i).append(",\"LastSeen\":\"").append(i == 0 ? "Racing in the lagoon" : "Unknown")
                    .append("\",\"LastGameId\":9,\"LastGameTitle\":\"Turbo Penguin\",\"LastGameIconUrl\":\"")
                    .append(MEDIA).append("Images/Turbo.png\"}");
        }
        return json.append("]}").toString();
    }

    private static String top() {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < 10; i++) {
            json.append(i == 0 ? "" : ",").append("{\"1\":\"").append((char) ('A' + i)).append("Champion\",\"2\":")
                    .append(900000 - 10000 * i).append(",\"3\":1}");
        }
        return json.append("]").toString();
    }

    private static <T extends Activity> T open(Class<T> screen) throws InterruptedException {
        T activity = Robolectric.buildActivity(screen).setup().get();
        TestLibrary.settle();
        return activity;
    }

    private static View row(Activity activity, int position) {
        RecyclerView list = activity.findViewById(R.id.raPlayers);
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private static String text(View view, int id) {
        return ((TextView) view.findViewById(id)).getText().toString();
    }

    private static int gameCount(View view, int id) {
        ViewGroup grid = view.findViewById(id);
        int count = 0;
        for (int i = 0; i < grid.getChildCount(); i++) {
            ViewGroup line = (ViewGroup) grid.getChildAt(i);
            for (int j = 0; j < line.getChildCount(); j++) {
                if (line.getChildAt(j).getVisibility() == View.VISIBLE) count++;
            }
        }
        return count;
    }

    private static boolean shown(Activity activity, int id) {
        return activity.findViewById(id).isShown();
    }

    @Test
    public void firstTapShowsMyLastGamesAndSecondOpensMyPage() throws Exception {
        NewsActivity news = open(NewsActivity.class);
        assertFalse(shown(news, R.id.profilePanel));
        Screenshots.save(news, "news-profile-closed");
        View picture = news.findViewById(R.id.newsProfile);
        picture.performClick();
        TestLibrary.settle();
        assertTrue(shown(news, R.id.profilePanel));
        assertEquals(5, gameCount(news.findViewById(R.id.profilePanel), R.id.profileGames));
        assertEquals("Player · 5,000 points", text(news.findViewById(R.id.profilePanel), R.id.profileName));
        assertNull(Shadows.shadowOf(news).getNextStartedActivity());
        Screenshots.save(news, "news-profile-open");
        picture.performClick();
        assertEquals("https://retroachievements.org/user/Player",
                Shadows.shadowOf(news).getNextStartedActivity().getDataString());
        assertFalse(shown(news, R.id.profilePanel));
    }

    @Test
    public void tappingOneOfMyGamesOpensItsPage() throws Exception {
        NewsActivity news = open(NewsActivity.class);
        news.findViewById(R.id.newsProfile).performClick();
        TestLibrary.settle();
        ViewGroup games = news.findViewById(R.id.profileGames);
        ((ViewGroup) games.getChildAt(0)).getChildAt(1).performClick();
        assertEquals("https://retroachievements.org/game/2",
                Shadows.shadowOf(news).getNextStartedActivity().getDataString());
    }

    @Test
    public void withoutAKeyMyPanelExplainsHowToAddOne() throws Exception {
        prefs.edit().remove("retroAchievementsWebApiKey").commit();
        NewsActivity news = open(NewsActivity.class);
        news.findViewById(R.id.newsProfile).performClick();
        TestLibrary.settle();
        Screenshots.save(news, "news-profile-no-key");
        news.findViewById(R.id.profileButton).performClick();
        Intent settings = Shadows.shadowOf(news).getNextStartedActivity();
        assertEquals(RetroAchievementsPrefsActivity.class.getName(), settings.getComponent().getClassName());
        for (String request : requests) assertFalse(request, request.contains("/API/"));
    }

    @Test
    public void signedOutAsksForNothing() throws Exception {
        prefs.edit().remove("retroAchievementsToken").commit();
        NewsActivity news = open(NewsActivity.class);
        news.findViewById(R.id.newsProfile).performClick();
        assertEquals("Sign in", text(news.findViewById(R.id.profilePanel), R.id.profileButton));
        FriendsActivity friends = open(FriendsActivity.class);
        assertTrue(shown(friends, R.id.raHint));
        open(LeaderboardsActivity.class);
        assertTrue(requests.toString(), requests.isEmpty());
    }

    @Test
    public void friendsShowTheirPointsAndLastFiveGames() throws Exception {
        FriendsActivity friends = open(FriendsActivity.class);
        Screenshots.save(friends, "friends");
        assertEquals("PenguinPal", text(row(friends, 0), R.id.raPlayerName));
        assertEquals("4,000 points", text(row(friends, 0), R.id.raPlayerPoints));
        for (int i = 0; i < FRIENDS.length; i++) assertEquals(5, gameCount(row(friends, i), R.id.raPlayerGames));
        assertFalse(shown(friends, R.id.raHint));
        row(friends, 1).performClick();
        assertEquals("https://retroachievements.org/user/StarChaser",
                Shadows.shadowOf(friends).getNextStartedActivity().getDataString());
    }

    @Test
    public void withoutAKeyFriendsShowTheirLatestGame() throws Exception {
        prefs.edit().remove("retroAchievementsWebApiKey").commit();
        FriendsActivity friends = open(FriendsActivity.class);
        Screenshots.save(friends, "friends-no-key");
        assertEquals(1, gameCount(row(friends, 0), R.id.raPlayerGames));
        assertTrue(shown(friends, R.id.raHint));
    }

    @Test
    public void aRefusedKeyIsExplainedAndFriendsStillShow() throws Exception {
        keyWorks = false;
        FriendsActivity friends = open(FriendsActivity.class);
        Screenshots.save(friends, "friends-bad-key");
        assertEquals(context.getString(R.string.ra_badKey), text(friends.findViewById(R.id.raHint), R.id.raHintText));
        assertEquals(1, gameCount(row(friends, 0), R.id.raPlayerGames));
    }

    @Test
    public void leaderboardsShowMeAmongFriendsAndTheTopTen() throws Exception {
        LeaderboardsActivity boards = open(LeaderboardsActivity.class);
        Screenshots.save(boards, "leaderboards");
        assertEquals("Your place on the whole site: 12,345", ((TextView) row(boards, 0)).getText().toString());
        // Heading, then most points first: 7000, 5500, me with 5000, 4000
        assertEquals("KartQueen", text(row(boards, 2), R.id.raPlayerName));
        assertEquals("Player", text(row(boards, 4), R.id.raPlayerName));
        assertEquals("3", text(row(boards, 4), R.id.raPlayerPlace));
        assertEquals("AChampion", text(row(boards, 7), R.id.raPlayerName));
        RecyclerView list = boards.findViewById(R.id.raPlayers);
        assertEquals(17, list.getAdapter().getItemCount());
    }

    @Test
    public void withoutAKeyLeaderboardsStillRankFriends() throws Exception {
        prefs.edit().remove("retroAchievementsWebApiKey").commit();
        LeaderboardsActivity boards = open(LeaderboardsActivity.class);
        Screenshots.save(boards, "leaderboards-no-key");
        assertEquals(5, ((RecyclerView) boards.findViewById(R.id.raPlayers)).getAdapter().getItemCount());
        assertTrue(shown(boards, R.id.raHint));
    }

    @Test
    public void offlineCanTryAgain() throws Exception {
        offline = true;
        FriendsActivity friends = open(FriendsActivity.class);
        Screenshots.save(friends, "friends-offline");
        assertTrue(shown(friends, R.id.raRetry));
        offline = false;
        friends.findViewById(R.id.raRetry).performClick();
        TestLibrary.settle();
        assertFalse(shown(friends, R.id.raRetry));
        assertNotNull(row(friends, 0));
    }

    @Test
    public void picturesAreSavedOnDisk() throws Exception {
        open(FriendsActivity.class);
        RaImages.forget();
        List<String> downloads = new CopyOnWriteArrayList<>();
        RaImages.sFetcher = url -> {
            downloads.add(url);
            return picture(url);
        };
        open(FriendsActivity.class);
        assertTrue(downloads.toString(), downloads.isEmpty());
    }

    @Test
    public void loggingOutForgetsTheKey() throws Exception {
        RetroAchievementsPrefsActivity settings = open(RetroAchievementsPrefsActivity.class);
        Screenshots.save(settings, "settings-web-api-key");
        androidx.preference.PreferenceFragmentCompat fragment = null;
        for (androidx.fragment.app.Fragment f : settings.getSupportFragmentManager().getFragments()) {
            if (f instanceof androidx.preference.PreferenceFragmentCompat) {
                fragment = (androidx.preference.PreferenceFragmentCompat) f;
            }
        }
        assertTrue(fragment.findPreference("retroAchievementsWebApiKey").isVisible());
        fragment.findPreference("retroAchievementsLogout").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("", prefs.getString("retroAchievementsWebApiKey", ""));
        assertFalse(fragment.findPreference("retroAchievementsWebApiKey").isVisible());
    }
}
