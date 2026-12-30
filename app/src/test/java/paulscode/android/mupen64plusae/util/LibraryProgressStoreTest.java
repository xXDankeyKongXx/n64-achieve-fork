package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class LibraryProgressStoreTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private final List<String> requests = new ArrayList<>();
    private String hashes = "{\"Success\":true,\"MD5List\":{\"abcd\":7}}";
    private String progress = counts(3);

    private static String counts(int unlocked) {
        return "{\"Success\":true,\"Response\":{\"7\":{\"Achievements\":10,\"Unlocked\":" + unlocked
                + ",\"UnlockedHardcore\":1}}}";
    }

    /** Null means the network is down */
    private String fetch(String form) throws IOException {
        requests.add(form);
        String response = form.startsWith("r=hashlibrary") ? hashes : progress;
        if (response == null) throw new IOException("offline");
        return response;
    }

    private LibraryProgressStore open() {
        return new LibraryProgressStore(folder.getRoot(), this::fetch);
    }

    @Test
    public void refreshMakesLabelsAvailable() {
        LibraryProgressStore store = open();
        assertNull(store.label("ann", "abcd", false));
        assertTrue(store.refresh("ann", "secret"));
        assertEquals("3 / 10", store.label("ann", "abcd", false));
        assertEquals("1 / 10", store.label("ann", "abcd", true));
    }

    @Test
    public void labelsSurviveRestartingTheApp() {
        open().refresh("ann", "secret");
        assertEquals("3 / 10", open().label("ann", "abcd", false));
    }

    @Test
    public void failedOrBrokenResponsesKeepTheOldLabels() {
        LibraryProgressStore store = open();
        store.refresh("ann", "secret");
        for (String bad : new String[] {null, "<html>Bad gateway</html>", "{\"Success\":false}"}) {
            progress = bad;
            assertFalse(store.refresh("ann", "secret"));
            assertEquals("3 / 10", store.label("ann", "abcd", false));
            assertEquals("3 / 10", open().label("ann", "abcd", false));
        }
    }

    @Test
    public void anotherAccountNeverSeesTheseLabels() {
        LibraryProgressStore store = open();
        store.refresh("ann", "secret");
        assertNull(store.label("bob", "abcd", false));
        assertNull(store.label("", "abcd", false));
        progress = null;
        assertFalse(store.refresh("bob", "secret2"));
        assertNull(store.label("bob", "abcd", false));
    }

    @Test
    public void clearForgetsProgressForGood() {
        LibraryProgressStore store = open();
        store.refresh("ann", "secret");
        store.clear();
        assertNull(store.label("ann", "abcd", false));
        assertNull(open().label("ann", "abcd", false));
    }

    @Test
    public void damagedCacheFilesAreIgnored() throws IOException {
        open().refresh("ann", "secret");
        for (File file : folder.getRoot().listFiles()) {
            java.nio.file.Files.write(file.toPath(), new byte[] {'x'});
        }
        LibraryProgressStore store = open();
        assertNull(store.label("ann", "abcd", false));
        assertTrue(store.refresh("ann", "secret"));
        assertEquals("3 / 10", store.label("ann", "abcd", false));
    }

    @Test
    public void gameListIsOnlyFetchedAgainAfterAWeek() {
        LibraryProgressStore store = open();
        store.refresh("ann", "secret");
        store.refresh("ann", "secret");
        assertEquals(1, requests.stream().filter(r -> r.startsWith("r=hashlibrary")).count());

        for (File file : folder.getRoot().listFiles()) {
            assertTrue(file.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(8)));
        }
        store.refresh("ann", "secret");
        assertEquals(2, requests.stream().filter(r -> r.startsWith("r=hashlibrary")).count());
    }

    @Test
    public void requestsNameTheN64AndEscapeTheUser() {
        open().refresh("a&b c", "s=1");
        assertEquals("r=hashlibrary&c=2", requests.get(0));
        assertEquals("r=allprogress&u=a%26b+c&t=s%3D1&c=2", requests.get(1));
    }
}
