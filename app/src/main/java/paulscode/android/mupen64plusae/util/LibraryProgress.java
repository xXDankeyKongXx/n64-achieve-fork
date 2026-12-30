package paulscode.android.mupen64plusae.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/** Matches games in the library to the player's RetroAchievements progress. */
public final class LibraryProgress {
    public static final class Counts {
        final int total, casual, hardcore;

        Counts(int total, int casual, int hardcore) {
            this.total = total;
            this.casual = casual;
            this.hardcore = hardcore;
        }
    }

    private LibraryProgress() {}

    /** Reads a hashlibrary response into game IDs by lower-case MD5. */
    public static Map<String, Integer> parseHashes(String json) throws JSONException {
        JSONObject list = map(json, "MD5List");
        Map<String, Integer> hashes = new HashMap<>();
        for (Iterator<String> keys = list.keys(); keys.hasNext(); ) {
            String md5 = keys.next();
            hashes.put(md5.toLowerCase(Locale.ROOT), list.getInt(md5));
        }
        return hashes;
    }

    /** Reads an allprogress response into counts by game ID. */
    public static Map<Integer, Counts> parseProgress(String json) throws JSONException {
        JSONObject games = map(json, "Response");
        Map<Integer, Counts> progress = new HashMap<>();
        for (Iterator<String> keys = games.keys(); keys.hasNext(); ) {
            String id = keys.next();
            JSONObject game = games.getJSONObject(id);
            try {
                progress.put(Integer.parseInt(id), new Counts(game.optInt("Achievements"),
                        game.optInt("Unlocked"), game.optInt("UnlockedHardcore")));
            } catch (NumberFormatException e) {
                throw new JSONException("Not a game ID: " + id);
            }
        }
        return progress;
    }

    /** @return For example "12 / 80", or null if there is nothing to show for this game */
    public static String label(String md5, Map<String, Integer> hashes,
                               Map<Integer, Counts> progress, boolean hardcore) {
        Integer id = md5 == null ? null : hashes.get(md5.toLowerCase(Locale.ROOT));
        Counts counts = id == null ? null : progress.get(id);
        if (counts == null || counts.total == 0) return null;
        return (hardcore ? counts.hardcore : counts.casual) + " / " + counts.total;
    }

    private static JSONObject map(String json, String field) throws JSONException {
        JSONObject response = new JSONObject(json);
        if (!response.optBoolean("Success")) {
            throw new JSONException("Request failed: " + response.optString("Error"));
        }
        // An empty map arrives as an empty list
        JSONArray empty = response.optJSONArray(field);
        if (empty != null && empty.length() == 0) return new JSONObject();
        return response.getJSONObject(field);
    }
}
