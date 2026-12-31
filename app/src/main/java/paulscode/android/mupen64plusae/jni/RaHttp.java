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

    /** An answer other than "OK" */
    public static final class Refused extends IOException {
        public final int status;
        /** How long the server asked us to wait, or 0 if it didn't say */
        public final int waitSeconds;

        public Refused(int status, int waitSeconds) {
            super("HTTP " + status);
            this.status = status;
            this.waitSeconds = waitSeconds;
        }

        public boolean badKey() {
            return status == HttpURLConnection.HTTP_UNAUTHORIZED;
        }

        public boolean tooMany() {
            return status == 429;
        }
    }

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
            return text(read(connection, Integer.MAX_VALUE));
        } finally {
            connection.disconnect();
        }
    }

    /** Gets a public page. Must not be called on the UI thread. */
    public static String get(String url) throws IOException {
        return text(getBytes(url, Integer.MAX_VALUE));
    }

    /** Gets a public file, such as a picture. Must not be called on the UI thread. */
    public static byte[] getBytes(String url, int maxBytes) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("User-Agent",
                    userAgent(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE));
            return read(connection, maxBytes);
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] read(HttpURLConnection connection, int maxBytes) throws IOException {
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new Refused(connection.getResponseCode(),
                    Math.max(0, connection.getHeaderFieldInt("Retry-After", 0)));
        }
        ByteArrayOutputStream response = new ByteArrayOutputStream();
        try (InputStream in = connection.getInputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) {
                if (n > maxBytes - response.size()) throw new IOException("Too large");
                response.write(buffer, 0, n);
            }
        }
        return response.toByteArray();
    }

    private static String text(byte[] body) {
        return new String(body, StandardCharsets.UTF_8);
    }

    /**
     * RetroAchievements identifies emulators by user agent, so this must stay unique to this app.
     */
    public static String userAgent(String versionName, String androidRelease) {
        return "N64Achieve/" + versionName.split(" ")[0] + " (Android " + androidRelease + ")";
    }
}
