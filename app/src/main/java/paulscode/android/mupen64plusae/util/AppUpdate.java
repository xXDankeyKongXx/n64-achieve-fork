package paulscode.android.mupen64plusae.util;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/** A newer version of this app, published as a GitHub release. */
public final class AppUpdate {
    public static final String REPOSITORY = "xXDankeyKongXx/n64-achieve-fork";
    public static final String LATEST_RELEASE_URL =
            "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    private static final String DOWNLOAD_PREFIX =
            "https://github.com/" + REPOSITORY + "/releases/download/";
    private static final long CHECK_INTERVAL_MS = TimeUnit.DAYS.toMillis(1);

    public interface Progress {
        /** @return False to cancel the download */
        boolean onProgress(int percent);
    }

    public final String version;
    public final String notes;
    public final String url;
    public final long size;

    private AppUpdate(String version, String notes, String url, long size) {
        this.version = version;
        this.notes = notes;
        this.url = url;
        this.size = size;
    }

    /**
     * @param json GitHub's description of the latest release
     * @return The update, or null if the installed version is up to date
     */
    public static AppUpdate parse(String json, String installedVersion) throws JSONException {
        JSONObject release = new JSONObject(json);
        String tag = release.getString("tag_name");
        if (!isNewer(tag, installedVersion)) return null;

        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String url = asset.getString("browser_download_url");
            if (url.startsWith(DOWNLOAD_PREFIX) && url.endsWith(".apk")) {
                String notes = release.optString("body").replace("\r\n", "\n").trim();
                return new AppUpdate(tag.replaceFirst("^v", ""), notes, url, asset.getLong("size"));
            }
        }
        throw new JSONException("Release " + tag + " has no app file");
    }

    /** How this app names itself to GitHub */
    public static String userAgent(String versionName, String androidRelease) {
        return "Mupen64AfterscoreEdition/" + versionName.split(" ")[0] + " (Android " + androidRelease + ")";
    }

    /** Compares versions such as "v3.0.401" and "3.0.400 (beta)" */
    static boolean isNewer(String candidate, String installed) {
        int[] a = numbers(candidate);
        int[] b = numbers(installed);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int left = i < a.length ? a[i] : 0;
            int right = i < b.length ? b[i] : 0;
            if (left != right) return left > right;
        }
        return false;
    }

    private static int[] numbers(String version) {
        String plain = version.trim().split(" ")[0].replaceFirst("^v", "");
        if (!plain.matches("\\d{1,9}(\\.\\d{1,9})*")) return new int[0];
        String[] parts = plain.split("\\.");
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) numbers[i] = Integer.parseInt(parts[i]);
        return numbers;
    }

    public static boolean isCheckDue(long now, long lastCheck) {
        // A last check in the future means that the phone's clock was changed
        return lastCheck > now || now - lastCheck >= CHECK_INTERVAL_MS;
    }

    /**
     * Saves a download. An incomplete file never stays behind.
     * @return False if cancelled
     */
    public static boolean save(InputStream in, long size, File file, Progress progress) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Can't create " + parent);
        }
        boolean complete = false;
        try {
            long total = 0;
            try (OutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[64 * 1024];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    total += n;
                    if (total > size) throw new IOException("Download is too large");
                    out.write(buffer, 0, n);
                    if (!progress.onProgress((int) (total * 100 / size))) return false;
                }
            }
            if (total != size) throw new IOException("Download is incomplete");
            complete = true;
            return true;
        } finally {
            if (!complete) file.delete();
        }
    }
}
