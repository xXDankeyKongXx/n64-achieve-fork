package paulscode.android.mupen64plusae.util;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;

/**
 * Names and box art the player chose for their games, by MD5. They are kept apart from the library's
 * own list so that scanning for games again doesn't lose them.
 */
public final class GameLooks {
    private static final String NAME = "name";
    private static final String PICTURE = "picture";
    private static final Object LOCK = new Object();

    private final File mFolder;
    private final JSONObject mGames;

    private GameLooks(File folder, JSONObject games) {
        mFolder = folder;
        mGames = games;
    }

    private static File file(File folder) {
        return new File(folder, "looks.json");
    }

    /** Where the app keeps the pictures */
    public static File pictures(File filesDir) {
        return new File(filesDir, "looks/pictures");
    }

    public static GameLooks load(File filesDir) {
        File folder = new File(filesDir, "looks");
        synchronized (LOCK) {
            try {
                return new GameLooks(folder, new JSONObject(new String(
                        Files.readAllBytes(file(folder).toPath()), StandardCharsets.UTF_8)));
            } catch (NoSuchFileException e) {
                // Nothing saved yet
            } catch (IOException | JSONException e) {
                // Start again, but keep what was there
                file(folder).renameTo(new File(folder, "looks.json.damaged"));
            }
            return new GameLooks(folder, new JSONObject());
        }
    }

    /** @return The player's name for the game, or null */
    public String name(String md5) {
        return get(md5, NAME);
    }

    /** @return The player's box art for the game, or null */
    public File picture(String md5) {
        String name = get(md5, PICTURE);
        return name == null ? null : new File(mFolder, "pictures/" + name);
    }

    private String get(String md5, String key) {
        JSONObject game = mGames.optJSONObject(md5);
        return game == null || !game.has(key) ? null : game.optString(key);
    }

    /**
     * @param name Null or blank for the original name
     * @return Whether it was saved
     */
    public boolean setName(String md5, String name) {
        return set(md5, NAME, name == null || name.trim().isEmpty() ? null : name.trim());
    }

    /**
     * @param name A file in {@link #pictures}, or null for the original box art. The old one is deleted.
     * @return Whether it was saved
     */
    public boolean setPicture(String md5, String name) {
        File old = picture(md5);
        if (!set(md5, PICTURE, name)) return false;
        if (old != null && !old.getName().equals(name)) old.delete();
        return true;
    }

    private boolean set(String md5, String key, String value) {
        synchronized (LOCK) {
            try {
                JSONObject game = mGames.optJSONObject(md5);
                if (game == null) game = new JSONObject();
                game.put(key, value); // Null removes it
                if (game.length() == 0) mGames.remove(md5);
                else mGames.put(md5, game);
                Files.createDirectories(mFolder.toPath());
                File part = new File(mFolder, "looks.json.part");
                Files.write(part.toPath(), mGames.toString().getBytes(StandardCharsets.UTF_8));
                Files.move(part.toPath(), file(mFolder).toPath(), StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException | JSONException e) {
                return false;
            }
        }
    }
}
