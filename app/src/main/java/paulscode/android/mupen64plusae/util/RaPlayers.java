package paulscode.android.mupen64plusae.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Players on RetroAchievements, read as the signed-in player. The last five games and the
 * leaderboards need the player's own Web API key. Must not be called on the UI thread.
 */
public final class RaPlayers {
    public static final String KEY_PAGE = "https://retroachievements.org/settings";
    private static final String SITE = "https://retroachievements.org";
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
        JSONObject json = new JSONObject(mHttp.post("r=" + type + "&u=" + encode(mUser) + "&t=" + encode(mToken)));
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
