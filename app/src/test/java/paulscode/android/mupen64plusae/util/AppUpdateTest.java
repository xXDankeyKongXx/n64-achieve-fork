package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

public class AppUpdateTest {
    private static final String BASE = "https://github.com/" + AppUpdate.REPOSITORY + "/releases/download/";

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private static String release(String tag, String url) {
        return "{\"tag_name\":\"" + tag + "\",\"body\":\"Fixes\\r\\nthings\",\"assets\":["
                + "{\"name\":\"notes.zip\",\"size\":1,\"browser_download_url\":\"" + BASE + "x/notes.zip\"},"
                + "{\"name\":\"app.apk\",\"size\":4,\"browser_download_url\":\"" + url + "\"}]}";
    }

    @Test
    public void offersANewerRelease() throws JSONException {
        AppUpdate update = AppUpdate.parse(release("v3.0.402", BASE + "v3.0.402/app.apk"), "3.0.401");
        assertEquals("3.0.402", update.version);
        assertEquals("Fixes\nthings", update.notes);
        assertEquals(BASE + "v3.0.402/app.apk", update.url);
        assertEquals(4, update.size);
    }

    @Test
    public void offersNothingWhenUpToDateOrAhead() throws JSONException {
        assertNull(AppUpdate.parse(release("v3.0.401", BASE + "a.apk"), "3.0.401"));
        assertNull(AppUpdate.parse(release("v3.0.400", BASE + "a.apk"), "3.0.401 (beta)"));
    }

    @Test
    public void comparesVersionsAsNumbersNotText() {
        assertTrue(AppUpdate.isNewer("3.0.1000", "3.0.999"));
        assertTrue(AppUpdate.isNewer("v3.1", "3.0.401"));
        assertFalse(AppUpdate.isNewer("3.0", "3.0.0"));
        assertFalse(AppUpdate.isNewer("Pre-release", "3.0.401"));
    }

    @Test
    public void onlyDownloadsFromThisProject() {
        for (String url : new String[] {"https://example.com/app.apk", "http://github.com/a.apk",
                "https://github.com/someone/else/releases/download/v9/app.apk"}) {
            assertThrows(JSONException.class, () -> AppUpdate.parse(release("v9.0", url), "3.0.401"));
        }
    }

    @Test
    public void aReleaseWithoutAnAppFileIsAnError() {
        assertThrows(JSONException.class,
                () -> AppUpdate.parse("{\"tag_name\":\"v9.0\",\"assets\":[]}", "3.0.401"));
        assertThrows(JSONException.class, () -> AppUpdate.parse("<html>", "3.0.401"));
    }

    @Test
    public void checksOnceADayAndSurvivesAClockChange() {
        long day = TimeUnit.DAYS.toMillis(1);
        assertTrue(AppUpdate.isCheckDue(10 * day, 0));
        assertFalse(AppUpdate.isCheckDue(10 * day, 10 * day - 1000));
        assertTrue(AppUpdate.isCheckDue(10 * day, 9 * day));
        assertTrue(AppUpdate.isCheckDue(10 * day, 20 * day));
    }

    @Test
    public void savesACompleteDownload() throws Exception {
        File file = new File(folder.getRoot(), "updates/app.apk");
        int[] lastPercent = {0};
        assertTrue(AppUpdate.save(new ByteArrayInputStream(new byte[] {1, 2, 3, 4}), 4, file,
                percent -> { lastPercent[0] = percent; return true; }));
        assertArrayEquals(new byte[] {1, 2, 3, 4}, Files.readAllBytes(file.toPath()));
        assertEquals(100, lastPercent[0]);
    }

    @Test
    public void aShortOrOversizedDownloadIsDeleted() {
        for (int size : new int[] {3, 5}) {
            File file = new File(folder.getRoot(), "app.apk");
            assertThrows(IOException.class, () -> AppUpdate.save(
                    new ByteArrayInputStream(new byte[size]), 4, file, percent -> true));
            assertFalse(file.exists());
        }
    }

    @Test
    public void cancellingDeletesTheDownload() throws Exception {
        File file = new File(folder.getRoot(), "app.apk");
        assertFalse(AppUpdate.save(new ByteArrayInputStream(new byte[4]), 4, file, percent -> false));
        assertFalse(file.exists());
    }
}
