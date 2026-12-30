package paulscode.android.mupen64plusae.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import paulscode.android.mupen64plusae.jni.RaHttp;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Players on RetroAchievements, read as the signed-in player. The last five games and the
 * leaderboards need the player's own Web API key. Must not be called on the UI thread.
 */
public final class RaPlayers {
    public static final String KEY_PAGE = "https://retroachievements.org/settings";
    private static final String SITE = "https://retroachievements.org";
    private static final int OFFICIAL = 3;
    private static final int FIRST_WARNING_ID = 101_000_000;
    private static final String MEDIA = "https://media.retroachievements.org";

    public interface Http {
        String get(String url) throws IOException;

        String post(String form) throws IOException;
    }

    public static final class Game {
        /** 0 if the game isn't known on RetroAchievements */
        public final int id;
        public final String title;
        public final String picture;

        public Game(int id, String title, String picture) {
            this.id = id;
            this.title = title;
            this.picture = picture;
        }

        public String page() {
            return SITE + "/game/" + id;
        }
    }

    public static final class Player {
        public final String name;
        public final String picture;
        public final int points;
        /** What they were last doing, or empty */
        public final String activity;
        public final List<Game> games;

        Player(String name, String picture, int points, String activity, List<Game> games) {
            this.name = name;
            this.picture = picture;
            this.points = points;
            this.activity = activity;
            this.games = games;
        }

        public String page() {
            return userPage(name);
        }
    }

    public static final class Achievement {
        public final int id;
        public final String title;
        public final String description;
        public final int points;
        public final String badge;
        public final boolean unlocked;
        public final boolean hardcore;

        Achievement(int id, String title, String description, int points, String badge, boolean unlocked,
                    boolean hardcore) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.points = points;
            this.badge = badge;
            this.unlocked = unlocked;
            this.hardcore = hardcore;
        }

        public String page() {
            return SITE + "/achievement/" + id;
        }
    }

    public static String userPage(String user) {
        return SITE + "/user/" + encode(user).replace("+", "%20");
    }

    private final Http mHttp;
    private final String mUser;
    private final String mToken;
    private final String mKey;

    public RaPlayers(Http http, String user, String token, String key) {
        mHttp = http;
        mUser = user.trim();
        mToken = token;
        mKey = key.trim();
    }

    public boolean signedIn() {
        return !mUser.isEmpty() && !mToken.isEmpty();
    }

    public boolean hasKey() {
        return !mKey.isEmpty();
    }

    public Player me() throws IOException {
        try {
            JSONObject json = request("login2");
            return new Player(json.getString("User"), picture(json), json.optInt("Score"), "", Collections.emptyList());
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    /** @return Up to 100 friends, the last seen first */
    public List<Player> friends() throws IOException {
        try {
            JSONArray json = request("getfriendlist").getJSONArray("Friends");
            List<Player> friends = new ArrayList<>();
            for (int i = 0; i < json.length(); i++) {
                JSONObject friend = json.getJSONObject(i);
                List<Game> games = new ArrayList<>();
                if (!friend.isNull("LastGameTitle")) {
                    games.add(new Game(friend.optInt("LastGameId"), friend.getString("LastGameTitle"),
                            friend.optString("LastGameIconUrl")));
                }
                String activity = friend.isNull("LastSeen") ? "" : friend.getString("LastSeen");
                friends.add(new Player(friend.getString("Friend"), picture(friend), friend.optInt("RAPoints"),
                        "Unknown".equals(activity) ? "" : activity, games));
            }
            return friends;
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    /**
     * Needs only the sign-in.
     * @param md5 Of the game file
     * @return The game's achievements in the set's order. Empty if RetroAchievements has none for it.
     */
    public List<Achievement> achievements(String md5) throws IOException {
        try {
            JSONObject game;
            try {
                game = request("patch", "&m=" + encode(md5.toLowerCase(Locale.ROOT))).getJSONObject("PatchData");
            } catch (RaHttp.Refused e) {
                if (e.status == 404) return Collections.emptyList(); // Not a game they know
                throw e;
            }
            JSONArray json = game.getJSONArray("Achievements");
            List<JSONObject> official = new ArrayList<>();
            for (int i = 0; i < json.length(); i++) {
                JSONObject achievement = json.getJSONObject(i);
                int id = achievement.getInt("ID");
                // They add made-up ones to warn about apps or game versions they don't support
                if (id > 0 && id < FIRST_WARNING_ID && achievement.optInt("Flags") == OFFICIAL) official.add(achievement);
            }
            if (official.isEmpty()) return Collections.emptyList();
            Set<Integer> hardcore = unlocks(game.getInt("ID"), true);
            Set<Integer> unlocked = unlocks(game.getInt("ID"), false);
            List<Achievement> achievements = new ArrayList<>();
            for (JSONObject each : official) {
                int id = each.getInt("ID");
                boolean isHardcore = hardcore.contains(id);
                boolean isUnlocked = isHardcore || unlocked.contains(id);
                achievements.add(new Achievement(id, each.getString("Title"), each.optString("Description"),
                        each.optInt("Points"), each.optString(isUnlocked ? "BadgeURL" : "BadgeLockedURL"),
                        isUnlocked, isHardcore));
            }
            return achievements;
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    private Set<Integer> unlocks(int game, boolean hardcore) throws IOException, JSONException {
        JSONArray json = request("unlocks", "&g=" + game + "&h=" + (hardcore ? 1 : 0)).getJSONArray("UserUnlocks");
        Set<Integer> ids = new HashSet<>();
        for (int i = 0; i < json.length(); i++) ids.add(json.getInt(i));
        return ids;
    }

    public List<Game> recentGames(String user) throws IOException {
        try {
            JSONArray json = new JSONArray(api("GetUserRecentlyPlayedGames", "&u=" + encode(user) + "&c=5"));
            List<Game> games = new ArrayList<>();
            for (int i = 0; i < json.length(); i++) {
                JSONObject game = json.getJSONObject(i);
                games.add(new Game(game.getInt("GameID"), game.getString("Title"), MEDIA + game.optString("ImageIcon")));
            }
            return games;
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    /** @return The ten players with the most points */
    public List<Player> top() throws IOException {
        try {
            JSONArray json = new JSONArray(api("GetTopTenUsers", ""));
            List<Player> top = new ArrayList<>();
            for (int i = 0; i < json.length(); i++) {
                JSONObject player = json.getJSONObject(i);
                String name = player.getString("1");
                top.add(new Player(name, MEDIA + "/UserPic/" + encode(name) + ".png", player.getInt("2"), "",
                        Collections.emptyList()));
            }
            return top;
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    /** @return The signed-in player's place on the whole site, or null if they have none */
    public Integer rank() throws IOException {
        try {
            JSONObject json = new JSONObject(api("GetUserRankAndScore", "&u=" + encode(mUser)));
            return json.isNull("Rank") ? null : json.getInt("Rank");
        } catch (JSONException e) {
            throw new IOException("Unexpected reply");
        }
    }

    private JSONObject request(String type) throws IOException, JSONException {
        return request(type, "");
    }

    private JSONObject request(String type, String more) throws IOException, JSONException {
        JSONObject json = new JSONObject(mHttp.post("r=" + type + "&u=" + encode(mUser) + "&t=" + encode(mToken) + more));
        if (!json.optBoolean("Success")) throw new IOException("Refused");
        return json;
    }

    private String api(String name, String query) throws IOException {
        return mHttp.get(SITE + "/API/API_" + name + ".php?y=" + encode(mKey) + query);
    }

    /** The time it changed is added so a new picture isn't mistaken for the saved one */
    private static String picture(JSONObject json) {
        String url = json.optString("AvatarUrl");
        long changed = json.optLong("AvatarUpdatedAt");
        return url.isEmpty() || changed == 0 ? url : url + "?v=" + changed;
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }
}
