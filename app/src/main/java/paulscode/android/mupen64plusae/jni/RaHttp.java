package paulscode.android.mupen64plusae.jni;

import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import paulscode.android.mupen64plusae.BuildConfig;

/** Shared details for requests to RetroAchievements. */
public final class RaHttp {
    private static final String REQUEST_URL = "https://retroachievements.org/dorequest.php";

    private RaHttp() {}

    /** Sends a form and returns the response body. Must not be called on the UI thread. */
    public static String post(String form) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(REQUEST_URL).openConnection();
        try {
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("User-Agent",
                    userAgent(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE));
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            byte[] body = form.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            return read(connection);
        } finally {
            connection.disconnect();
        }
    }

    /** Gets a public page. Must not be called on the UI thread. */
    public static String get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("User-Agent",
                    userAgent(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE));
            return read(connection);
        } finally {
            connection.disconnect();
        }
    }

    private static String read(HttpURLConnection connection) throws IOException {
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new IOException("HTTP " + connection.getResponseCode());
        }
        ByteArrayOutputStream response = new ByteArrayOutputStream();
        try (InputStream in = connection.getInputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) response.write(buffer, 0, n);
        }
        return new String(response.toByteArray(), StandardCharsets.UTF_8);
    }

    /**
     * RetroAchievements identifies emulators by user agent, so this must stay unique to this app.
     */
    public static String userAgent(String versionName, String androidRelease) {
        return "N64Achieve/" + versionName.split(" ")[0] + " (Android " + androidRelease + ")";
    }
}
