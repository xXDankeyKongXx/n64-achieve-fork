package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class GameFoldersTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final List<String> GAMES = Arrays.asList("a", "b", "c", "d");
    private File file;
    private GameFolders folders;

    @Before
    public void setUp() {
        file = new File(temp.getRoot(), "sub/folders.json");
        folders = GameFolders.load(file);
    }

    private static String key(GameFolders.Folder folder) {
        return GameFolders.key(folder);
    }

    @Test
    public void withoutChangesGamesKeepTheirUsualOrder() {
        assertEquals(GAMES, folders.arrange(GAMES, null));
    }

    @Test
    public void newFoldersComeFirstInTheOrderMade() {
        String racing = key(folders.create("Racing", null));
        String party = key(folders.create("Party", null));
        assertEquals(Arrays.asList(racing, party, "a", "b", "c", "d"), folders.arrange(GAMES, null));
    }

    @Test
    public void aGameInAFolderIsOnlyShownThere() {
        GameFolders.Folder racing = folders.create("Racing", null);
        folders.move("c", racing.id);
        folders.move("a", racing.id);
        assertEquals(Arrays.asList(key(racing), "b", "d"), folders.arrange(GAMES, null));
        assertEquals(Arrays.asList("c", "a"), folders.arrange(GAMES, racing.id));
    }

    @Test
    public void movingToAnotherFolderLeavesTheFirst() {
        GameFolders.Folder one = folders.create("One", null);
        GameFolders.Folder two = folders.create("Two", null);
        folders.move("a", one.id);
        folders.move("a", two.id);
        assertTrue(folders.arrange(GAMES, one.id).isEmpty());
        assertEquals(two, folders.folderOf("a"));
        folders.move("a", null);
        assertNull(folders.folderOf("a"));
        assertTrue(folders.arrange(GAMES, null).contains("a"));
    }

    @Test
    public void thePlayersOrderIsKeptAndNewGamesGoLast() {
        folders.setOrder(Arrays.asList("d", "b", "a", "c"), null);
        assertEquals(Arrays.asList("d", "b", "a", "c", "0"),
                folders.arrange(Arrays.asList("0", "a", "b", "c", "d"), null));
    }

    @Test
    public void reorderingKeepsThePlaceOfGamesThatAreHiddenNow() {
        folders.setOrder(Arrays.asList("a", "b", "c", "d"), null);
        folders.setOrder(Arrays.asList("d", "c", "a"), null); // b is hidden by the region filter
        assertEquals(Arrays.asList("d", "b", "c", "a"), folders.arrange(GAMES, null));
    }

    @Test
    public void reorderingInsideAFolder() {
        GameFolders.Folder racing = folders.create("Racing", null);
        folders.move("a", racing.id);
        folders.move("b", racing.id);
        folders.setOrder(Arrays.asList("b", "a"), racing.id);
        assertEquals(Arrays.asList("b", "a"), folders.arrange(GAMES, racing.id));
    }

    @Test
    public void deletingAFolderPutsItsGamesWhereItWas() {
        GameFolders.Folder racing = folders.create("Racing", null);
        folders.move("b", racing.id);
        folders.setOrder(Arrays.asList("a", key(racing), "c", "d"), null);
        folders.delete(racing.id);
        assertEquals(GAMES, folders.arrange(GAMES, null));
        assertNull(folders.find(racing.id));
    }

    @Test
    public void everythingIsThereAfterARestart() {
        GameFolders.Folder racing = folders.create("Racing \"64\"", "pic.png");
        folders.move("b", racing.id);
        folders.setOrder(Arrays.asList("d", key(racing), "a", "c"), null);
        assertTrue(folders.save());

        GameFolders again = GameFolders.load(file);
        assertEquals(Arrays.asList("d", key(racing), "a", "c"), again.arrange(GAMES, null));
        assertEquals("Racing \"64\"", again.find(racing.id).name);
        assertEquals("pic.png", again.find(racing.id).picture);
        assertEquals(Arrays.asList("b"), again.arrange(GAMES, racing.id));
    }

    @Test
    public void aDamagedFileIsKeptAsideInsteadOfOverwritten() throws Exception {
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), "{broken".getBytes());
        GameFolders damaged = GameFolders.load(file);
        assertEquals(GAMES, damaged.arrange(GAMES, null));
        assertTrue(damaged.save());
        assertEquals("{broken", new String(Files.readAllBytes(new File(file + ".damaged").toPath())));
    }
}
