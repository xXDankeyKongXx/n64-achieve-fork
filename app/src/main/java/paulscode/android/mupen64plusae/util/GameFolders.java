package paulscode.android.mupen64plusae.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The player's folders and the order of their library. Games are known by their MD5. Games that are
 * hidden or removed keep their place, so they return to it. Not thread safe.
 */
public final class GameFolders {
    private static final String FOLDER = "folder:";

    public static final class Folder {
        public final String id;
        public String name;
        /** File name in {@link #pictures}, or null */
        public String picture;
        private final List<String> games = new ArrayList<>();

        private Folder(String id, String name, String picture) {
            this.id = id;
            this.name = name;
            this.picture = picture;
        }
    }

    private final File mFile;
    private final List<Folder> mFolders = new ArrayList<>();
    /** Folders, by {@link #key}, and games that aren't in one */
    private final List<String> mOrder = new ArrayList<>();

    private GameFolders(File file) {
        mFile = file;
    }

    /** Where the app keeps its folders */
    public static File file(File filesDir) {
        return new File(filesDir, "folders/folders.json");
    }

    /** Where the app keeps the pictures of its folders */
    public static File pictures(File filesDir) {
        return new File(filesDir, "folders/pictures");
    }

    public static String key(Folder folder) {
        return FOLDER + folder.id;
    }

    public static GameFolders load(File file) {
        GameFolders result = new GameFolders(file);
        try {
            JSONObject json = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            JSONArray folders = json.getJSONArray("folders");
            for (int i = 0; i < folders.length(); i++) {
                JSONObject saved = folders.getJSONObject(i);
                Folder folder = new Folder(saved.getString("id"), saved.getString("name"),
                        saved.has("picture") ? saved.getString("picture") : null);
                addAll(folder.games, saved.getJSONArray("games"));
                result.mFolders.add(folder);
            }
            addAll(result.mOrder, json.getJSONArray("order"));
        } catch (NoSuchFileException e) {
            // Nothing saved yet
        } catch (IOException | JSONException e) {
            // Start again, but keep what was there
            file.renameTo(new File(file + ".damaged"));
            return new GameFolders(file);
        }
        return result;
    }

    private static void addAll(List<String> list, JSONArray json) throws JSONException {
        for (int i = 0; i < json.length(); i++) list.add(json.getString(i));
    }

    /** @return Whether it was saved */
    public boolean save() {
        try {
            JSONArray folders = new JSONArray();
            for (Folder folder : mFolders) {
                folders.put(new JSONObject().put("id", folder.id).put("name", folder.name)
                        .put("picture", folder.picture).put("games", new JSONArray(folder.games)));
            }
            String json = new JSONObject().put("folders", folders).put("order", new JSONArray(mOrder)).toString();
            Files.createDirectories(mFile.getParentFile().toPath());
            File part = new File(mFile + ".part");
            Files.write(part.toPath(), json.getBytes(StandardCharsets.UTF_8));
            Files.move(part.toPath(), mFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    public List<Folder> folders() {
        return new ArrayList<>(mFolders);
    }

    /** @return The folder, or null */
    public Folder find(String id) {
        for (Folder folder : mFolders) if (folder.id.equals(id)) return folder;
        return null;
    }

    /** @return The folder a game is in, or null */
    public Folder folderOf(String md5) {
        for (Folder folder : mFolders) if (folder.games.contains(md5)) return folder;
        return null;
    }

    /** Adds a folder after the ones at the top of the library */
    public Folder create(String name, String picture) {
        Folder folder = new Folder(UUID.randomUUID().toString(), name, picture);
        mFolders.add(folder);
        int place = 0;
        while (place < mOrder.size() && mOrder.get(place).startsWith(FOLDER)) place++;
        mOrder.add(place, key(folder));
        return folder;
    }

    /** Deletes a folder. Its games go back to the library. */
    public void delete(String id) {
        Folder folder = find(id);
        if (folder == null) return;
        mFolders.remove(folder);
        int place = mOrder.indexOf(key(folder));
        mOrder.remove(key(folder));
        mOrder.addAll(place < 0 ? mOrder.size() : place, folder.games);
    }

    /** @param folderId Where to put the game, or null for the library itself */
    public void move(String md5, String folderId) {
        for (Folder folder : mFolders) folder.games.remove(md5);
        Folder target = find(folderId);
        if (target != null) {
            mOrder.remove(md5);
            target.games.add(md5);
        }
    }

    /**
     * @param games The games that can be shown, in their usual order
     * @param folderId The open folder, or null for the library itself
     * @return What to show: folders by {@link #key}, and games
     */
    public List<String> arrange(List<String> games, String folderId) {
        Set<String> known = new HashSet<>(games);
        Folder open = find(folderId);
        List<String> result = new ArrayList<>();
        if (open != null) {
            for (String md5 : open.games) if (known.contains(md5)) result.add(md5);
            return result;
        }
        Set<String> all = new LinkedHashSet<>(mOrder);
        all.addAll(games);
        for (String entry : all) {
            if (entry.startsWith(FOLDER) ? find(entry.substring(FOLDER.length())) != null
                    : known.contains(entry) && folderOf(entry) == null) result.add(entry);
        }
        return result;
    }

    /** Saves the order of what was shown. Anything hidden keeps its place. */
    public void setOrder(List<String> shown, String folderId) {
        Folder open = find(folderId);
        List<String> order = open != null ? open.games : mOrder;
        Set<String> moving = new HashSet<>(shown);
        List<String> result = new ArrayList<>();
        int next = 0;
        for (String entry : order) result.add(moving.contains(entry) ? shown.get(next++) : entry);
        result.addAll(shown.subList(next, shown.size()));
        order.clear();
        order.addAll(result);
    }
}
