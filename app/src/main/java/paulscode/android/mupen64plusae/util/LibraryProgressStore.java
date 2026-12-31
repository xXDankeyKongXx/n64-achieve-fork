package paulscode.android.mupen64plusae.util;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Fetches achievement progress for the library and keeps it for offline use. Labels can be read
 * from any thread and never wait for the network.
 */
public final class LibraryProgressStore {
    /** Sends a form to RetroAchievements and returns the response body. */
    public interface Fetcher {
        String post(String form) throws IOException;
    }

    private static final int N64_CONSOLE_ID = 2;
    private static final long HASHES_MAX_AGE_MS = TimeUnit.DAYS.toMillis(7);

    private static final class PlayerProgress {
        static final PlayerProgress NONE = new PlayerProgress("", Collections.emptyMap());
        final String user;
        final Map<Integer, LibraryProgress.Counts> games;

        PlayerProgress(String user, Map<Integer, LibraryProgress.Counts> games) {
            this.user = user;
            this.games = games;
        }
    }

    private final Fetcher mFetcher;
    private final File mHashFile;
    private final File mProgressFile; // First line is the user, the rest is the response
    private volatile Map<String, Integer> mHashes = Collections.emptyMap();
    private volatile PlayerProgress mProgress = PlayerProgress.NONE;

    /** Where progress is kept, given the app's private files folder */
    public static File directory(File filesDir) {
        return new File(filesDir, "retroachievements");
    }

    public LibraryProgressStore(File dir, Fetcher fetcher) {
        mFetcher = fetcher;
        mHashFile = new File(dir, "hashes.json");
        mProgressFile = new File(dir, "progress.txt");
        try {
            mHashes = LibraryProgress.parseHashes(read(mHashFile));
        } catch (IOException | JSONException e) {
            // Missing or damaged: the next refresh replaces it
        }
        try {
            String text = read(mProgressFile);
            int end = text.indexOf('\n');
            if (end > 0) {
                mProgress = new PlayerProgress(text.substring(0, end),
                        LibraryProgress.parseProgress(text.substring(end + 1)));
            }
        } catch (IOException | JSONException e) {
            // As above
        }
    }

    /**
     * Fetches the latest progress. Call from a background thread.
     * @return False if it failed, in which case the previous progress is kept
     */
    public synchronized boolean refresh(String user, String token) {
        try {
            long age = System.currentTimeMillis() - mHashFile.lastModified();
            if (mHashes.isEmpty() || age > HASHES_MAX_AGE_MS) {
                String response = mFetcher.post("r=hashlibrary&c=" + N64_CONSOLE_ID);
                Map<String, Integer> hashes = LibraryProgress.parseHashes(response);
                write(mHashFile, response);
                mHashes = hashes;
            }

            String response = mFetcher.post("r=allprogress&u=" + encode(user) + "&t=" + encode(token)
                    + "&c=" + N64_CONSOLE_ID);
            PlayerProgress progress = new PlayerProgress(user, LibraryProgress.parseProgress(response));
            write(mProgressFile, user + "\n" + response);
            mProgress = progress;
            return true;
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    /** @return For example "12 / 80", or null if there is nothing to show */
    public String label(String user, String md5, boolean hardcore) {
        PlayerProgress progress = mProgress;
        if (user == null || user.isEmpty()
                || !user.toLowerCase(Locale.ROOT).equals(progress.user.toLowerCase(Locale.ROOT))) {
            return null;
        }
        return LibraryProgress.label(md5, mHashes, progress.games, hardcore);
    }

    /** Forgets the player's progress. The game list is the same for everyone, so it is kept. */
    public synchronized void clear() {
        mProgress = PlayerProgress.NONE;
        mProgressFile.delete();
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8");
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    /** Replaces the file in one step so that a crash can't leave half of it */
    private static void write(File file, String text) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        File temp = new File(file.getPath() + ".tmp");
        Files.write(temp.toPath(), text.getBytes(StandardCharsets.UTF_8));
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
}
