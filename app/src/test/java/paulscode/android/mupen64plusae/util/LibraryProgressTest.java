package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.json.JSONException;
import org.junit.Test;

import java.util.Map;

public class LibraryProgressTest {
    private static final String HASHES = "{\"Success\":true,\"MD5List\":{\"ABCD\":10003,\"ef01\":10004}}";
    private static final String PROGRESS = "{\"Success\":true,\"Response\":{\"10003\":"
            + "{\"Achievements\":80,\"Unlocked\":12,\"UnlockedHardcore\":5}}}";

    private static String label(String md5, boolean hardcore) throws JSONException {
        return LibraryProgress.label(md5, LibraryProgress.parseHashes(HASHES),
                LibraryProgress.parseProgress(PROGRESS), hardcore);
    }

    @Test
    public void showsCasualOrHardcoreCountIgnoringHashCase() throws JSONException {
        assertEquals("12 / 80", label("abcd", false));
        assertEquals("5 / 80", label("abcd", true));
        assertEquals("12 / 80", label("AbCd", false));
    }

    @Test
    public void unknownGameHasNoLabel() throws JSONException {
        assertNull(label("9999", false));
        assertNull(label(null, false));
    }

    @Test
    public void gameWithoutProgressHasNoLabel() throws JSONException {
        assertNull(label("ef01", false));
    }

    @Test
    public void noGamesStartedYetIsNotAnError() throws JSONException {
        // PHP servers send an empty map as an empty list
        Map<Integer, LibraryProgress.Counts> none =
                LibraryProgress.parseProgress("{\"Success\":true,\"Response\":[]}");
        assertEquals(0, none.size());
    }

    @Test
    public void badResponsesAreRejected() {
        for (String bad : new String[] {"<html>", "", "{\"Success\":false,\"Error\":\"x\"}", "{\"Success\":true}"}) {
            assertThrows(bad, JSONException.class, () -> LibraryProgress.parseHashes(bad));
            assertThrows(bad, JSONException.class, () -> LibraryProgress.parseProgress(bad));
        }
    }
}
