package paulscode.android.mupen64plusae.achievement;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import androidx.annotation.Nullable;

import org.apache.commons.io.IOUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The achievements of one game, from assets/achievements. docs/achievements.md explains the files. */
public final class GameAchievements {
    public static final class Achievement {
        /** The rule for unlocking every other achievement in the game */
        static final String ALL = "all";

        public final String id;
        public final String title;
        public final String text;
        public final int points;
        /** How to draw it, or null. See {@link AchievementIcons}. */
        @Nullable
        final JSONObject icon;
        /** What to look for in the console's memory, for this version of the game, or {@link #ALL} */
        public final String rule;

        Achievement(JSONObject json, String rule) throws JSONException {
            id = json.getString("id");
            title = json.getString("title");
            text = json.getString("text");
            points = json.getInt("points");
            icon = json.optJSONObject("icon");
            this.rule = rule;
        }

        /** Needs every other achievement, including any added later */
        public boolean needsAllOthers() {
            return rule.equals(ALL);
        }
    }

    private static final String FOLDER = "achievements";
    private static final Pattern ADDRESS = Pattern.compile("\\{(\\w+)(?:\\+([0-9A-F]+))?\\}");

    /** By MD5, once read */
    private static Map<String, GameAchievements> sGames;

    public final String id;
    public final String title;
    public final List<Achievement> achievements;
    /** Where the game keeps its pictures, or null */
    @Nullable
    final JSONObject art;
    /** Which {@link GameArt} reads them */
    final String reader;
    /** Where this version keeps its list of files */
    final int filesAt;

    private GameAchievements(JSONObject json, JSONObject version) throws JSONException {
        id = json.getString("id");
        title = json.getString("title");
        art = json.optJSONObject("art");
        reader = json.optString("reader");
        filesAt = Integer.parseInt(version.optString("files", "0"), 16);
        List<Achievement> list = new ArrayList<>();
        JSONObject shared = json.getJSONObject("shared");
        JSONArray all = json.getJSONArray("achievements");
        for (int i = 0; i < all.length(); i++) {
            JSONObject each = all.getJSONObject(i);
            String rule = each.getString("rule");
            for (Iterator<String> names = shared.keys(); names.hasNext(); ) {
                String name = names.next();
                rule = rule.replace("{" + name + "}", shared.getString(name));
            }
            list.add(new Achievement(each, withAddresses(rule, version)));
        }
        achievements = Collections.unmodifiableList(list);
    }

    private static String withAddresses(String rule, JSONObject version) throws JSONException {
        Matcher matcher = ADDRESS.matcher(rule);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            int address = Integer.parseInt(version.getString(matcher.group(1)), 16);
            if (matcher.group(2) != null) address += Integer.parseInt(matcher.group(2), 16);
            matcher.appendReplacement(result, Integer.toHexString(address));
        }
        return matcher.appendTail(result).toString();
    }

    /** @return The achievements for this exact version of a game, or null if it has none */
    @Nullable
    public static synchronized GameAchievements find(Context context, @Nullable String md5) {
        if (md5 == null) return null;
        if (sGames == null) sGames = readAll(context.getAssets()); // The library asks for every game it shows
        return sGames.get(md5.toUpperCase(Locale.ROOT));
    }

    /** @return Every game that has achievements, once each */
    public static synchronized Collection<GameAchievements> all(Context context) {
        find(context, "");
        Map<String, GameAchievements> games = new TreeMap<>();
        for (GameAchievements each : sGames.values()) games.put(each.id, each); // Versions share their achievements
        return games.values();
    }

    private static Map<String, GameAchievements> readAll(AssetManager assets) {
        Map<String, GameAchievements> games = new HashMap<>();
        try {
            String[] files = assets.list(FOLDER);
            if (files == null) return games;
            for (String file : files) {
                JSONObject json;
                try (InputStream in = assets.open(FOLDER + "/" + file)) {
                    json = new JSONObject(IOUtils.toString(in, StandardCharsets.UTF_8));
                }
                JSONArray versions = json.getJSONArray("versions");
                for (int i = 0; i < versions.length(); i++) {
                    JSONObject version = versions.getJSONObject(i);
                    games.put(version.getString("md5").toUpperCase(Locale.ROOT), new GameAchievements(json, version));
                }
            }
        } catch (IOException | JSONException e) {
            Log.e("GameAchievements", "Can't read the achievements", e);
        }
        return games;
    }
}
