package paulscode.android.mupen64plusae.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.achievement.AchievementIcons;
import paulscode.android.mupen64plusae.achievement.GameAchievements;
import paulscode.android.mupen64plusae.achievement.UnlockStore;
import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;
import paulscode.android.mupen64plusae.util.GameLooks;
import paulscode.android.mupen64plusae.util.Pictures;

/** The player's name, picture, points, achievements and games. Kept on this device for now. */
public final class PlayerProfile {
    /** How many achievements and games show on the profile */
    public static final int SHOWN = 5;
    public static final int MAX_NAME = 20;

    private static final String NAME = "name";
    private static final String PICTURE = "picture";
    private static final String SHOWCASE = "showcase";

    public static final class Unlock {
        public final GameAchievements game;
        public final GameAchievements.Achievement achievement;
        public final long time;

        Unlock(GameAchievements game, GameAchievements.Achievement achievement, long time) {
            this.game = game;
            this.achievement = achievement;
            this.time = time;
        }

        String key() {
            return game.id + "/" + achievement.id;
        }
    }

    public static final class PlayedGame {
        public final String name;
        /** Box art, or null */
        @Nullable
        public final File art;
        /** In seconds since 1970 */
        public final long lastPlayed;
        public final int unlocked;
        public final int achievements;

        PlayedGame(String name, @Nullable File art, long lastPlayed, int unlocked, int achievements) {
            this.name = name;
            this.art = art;
            this.lastPlayed = lastPlayed;
            this.unlocked = unlocked;
            this.achievements = achievements;
        }
    }

    private final Context mContext;
    private final SharedPreferences mSaved;

    public final int points;
    /** The newest first */
    public final List<Unlock> unlocks;
    /** Achievements for getting all the others in a game */
    public final List<Unlock> mastered = new ArrayList<>();
    /** Every game that was played, the latest first */
    public final List<PlayedGame> played;

    public PlayerProfile(Context context, GlobalPrefs prefs) {
        mContext = context;
        mSaved = context.getSharedPreferences("player_profile", Context.MODE_PRIVATE);
        UnlockStore store = new UnlockStore(context);
        points = store.points(context);
        List<Unlock> all = new ArrayList<>();
        for (GameAchievements game : GameAchievements.all(context)) {
            for (GameAchievements.Achievement each : game.achievements) {
                long time = store.unlockedAt(game, each);
                if (time != 0) all.add(new Unlock(game, each, time));
            }
        }
        Collections.sort(all, (a, b) -> Long.compare(b.time, a.time));
        unlocks = Collections.unmodifiableList(all);
        for (Unlock each : unlocks) if (each.achievement.needsAllOthers()) mastered.add(each);
        played = played(context, prefs, store);
    }

    private static List<PlayedGame> played(Context context, GlobalPrefs prefs, UnlockStore store) {
        ConfigFile library = new ConfigFile(prefs.romInfoCacheCfg);
        GameLooks looks = GameLooks.load(context.getFilesDir());
        List<PlayedGame> games = new ArrayList<>();
        for (String md5 : library.keySet()) {
            String time = library.get(md5, "lastPlayed");
            if (TextUtils.isEmpty(time) || time.equals("0")) continue;
            String name = looks.name(md5);
            if (name == null) name = library.get(md5, "baseName");
            if (name == null) name = library.get(md5, "goodName");
            if (name == null) continue;
            File art = looks.picture(md5);
            String path = library.get(md5, "artPath");
            if (art == null && !TextUtils.isEmpty(path)) art = new File(prefs.coverArtDir, new File(path).getName());
            GameAchievements game = GameAchievements.find(context, md5);
            games.add(new PlayedGame(name, art, Long.parseLong(time), game == null ? 0 : store.count(game),
                    game == null ? 0 : game.achievements.size()));
        }
        Collections.sort(games, (a, b) -> Long.compare(b.lastPlayed, a.lastPlayed));
        return games;
    }

    /** Makes the icons of the games the player has, if needed. ready runs on the main thread, only for new ones. */
    public void prepareIcons(GlobalPrefs prefs, Runnable ready) {
        ConfigFile library = new ConfigFile(prefs.romInfoCacheCfg);
        for (String md5 : library.keySet()) {
            GameAchievements game = GameAchievements.find(mContext, md5);
            String rom = library.get(md5, "romPathUri");
            if (game == null || TextUtils.isEmpty(rom)) continue;
            String zip = library.get(md5, "zipPathUri");
            if (!TextUtils.isEmpty(zip)) { // Then the game is found by name, as in the library
                try {
                    rom = URLDecoder.decode(new File(rom).getName(), "UTF-8");
                } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                    continue;
                }
            }
            AchievementIcons.prepare(mContext.getApplicationContext(), game, rom, zip, ready);
        }
    }

    public String name() {
        return mSaved.getString(NAME, mContext.getString(R.string.profile_defaultName));
    }

    public void setName(String name) {
        name = name.trim();
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME).trim();
        mSaved.edit().putString(NAME, name.isEmpty() ? null : name).apply();
    }

    private static File pictures(Context context) {
        return new File(context.getFilesDir(), "profile");
    }

    /** @return The player's picture, which may be a GIF, or null */
    @Nullable
    public File picture() {
        String name = mSaved.getString(PICTURE, null);
        return name == null ? null : new File(pictures(mContext), name);
    }

    /** Copies a picture the player chose. Don't call this on the main thread. */
    public void choosePicture(Uri uri) throws IOException {
        setPicture(Pictures.saveMoving(mContext.getContentResolver(), uri, pictures(mContext)));
    }

    public void removePicture() {
        setPicture(null);
    }

    private void setPicture(@Nullable String name) {
        File old = picture();
        if (mSaved.edit().putString(PICTURE, name).commit() && old != null) old.delete();
    }

    /** @return The achievements the player chose to show, or their best ones if they haven't chosen */
    public List<Unlock> showcase() {
        List<Unlock> shown = new ArrayList<>();
        String saved = mSaved.getString(SHOWCASE, null);
        if (saved != null) {
            try {
                JSONArray keys = new JSONArray(saved);
                for (int i = 0; i < keys.length(); i++) {
                    for (Unlock each : unlocks) if (each.key().equals(keys.getString(i))) shown.add(each);
                }
                return shown;
            } catch (JSONException e) {
                shown.clear();
            }
        }
        shown.addAll(unlocks);
        Collections.sort(shown, (a, b) -> b.achievement.points - a.achievement.points); // The newest first if equal
        return new ArrayList<>(shown.subList(0, Math.min(SHOWN, shown.size())));
    }

    public void setShowcase(List<Unlock> chosen) {
        JSONArray keys = new JSONArray();
        for (Unlock each : chosen) keys.put(each.key());
        mSaved.edit().putString(SHOWCASE, keys.toString()).apply();
    }
}
