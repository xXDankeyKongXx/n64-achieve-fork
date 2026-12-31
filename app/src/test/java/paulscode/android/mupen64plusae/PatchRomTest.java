package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.task.CacheRomInfoService;
import paulscode.android.mupen64plusae.util.BpsPatchTest;
import paulscode.android.mupen64plusae.util.PatchedRoms;
import paulscode.android.mupen64plusae.util.RomDatabase;

/** Makes a romhack from a made-up game, through the library's screens */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class PatchRomTest {
    private static final String GAME = "Turbo Penguin";
    private static final String MD5 = TestLibrary.md5(5);
    private static final int SIZE = 4096;

    private final Context context = RuntimeEnvironment.getApplication();
    private final byte[] rom = new byte[SIZE];
    private final byte[] hack = new byte[SIZE + 100];
    private byte[] patch;
    private File game;
    private File database;

    @Before
    public void addGames() throws Exception {
        TestLibrary.create(context);
        for (int i = 0; i < SIZE; i++) rom[i] = (byte) (i * 7);
        System.arraycopy(new byte[] {(byte) 0x80, 0x37, 0x12, 0x40}, 0, rom, 0, 4);
        System.arraycopy("TURBO PENGUIN       ".getBytes(StandardCharsets.US_ASCII), 0, rom, 0x20, 20);
        rom[0x3E] = 'E';
        game = new File(context.getCacheDir(), "game.z64");
        Files.write(game.toPath(), rom);
        ConfigFile library = library();
        library.put(MD5, "romPathUri", Uri.fromFile(game).toString());
        library.save();

        System.arraycopy(rom, 0, hack, 0, SIZE);
        hack[0x10] = 99; // Hacks nearly always have another checksum
        patch = new BpsPatchTest.Maker(rom, hack, "").same(0x10).add((byte) 99).same(SIZE - 0x11).add(new byte[100]).make();

        database = new File(context.getFilesDir(), "mupen64plus.ini");
        Files.write(database.toPath(), ("[" + MD5 + "]\nGoodName=Turbo Penguin (U)\nCRC=00000000 00000005\nSaveType=SRAM\n")
                .getBytes(StandardCharsets.UTF_8));
        RomDatabase.getInstance().setDatabaseFile(database.getPath());
    }

    private ConfigFile library() {
        return new ConfigFile(context.getFilesDir() + "/romInfoCache.cfg");
    }

    private static GalleryActivity open() throws Exception {
        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        return library;
    }

    private static GalleryItem item(GalleryActivity library, String name) {
        RecyclerView grid = library.findViewById(R.id.gridview);
        for (GalleryItem item : ((GalleryItem.Adapter) grid.getAdapter()).getItems())
            if (!item.isHeading && item.toString().equals(name)) return item;
        return null;
    }

    private static AlertDialog tap(GalleryActivity library, String name, int menuItem) throws Exception {
        library.onGalleryItemClick(item(library, name));
        TestLibrary.settle();
        GameSidebar menu = library.findViewById(R.id.gameSidebar);
        if (menuItem == R.id.menuItem_patch) Screenshots.save(library, "game-menu-patch");
        library.onGameSidebarAction(menu.getMenu().findItem(menuItem));
        TestLibrary.settle();
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static String message(AlertDialog dialog) {
        return dialog.<TextView>findViewById(android.R.id.message).getText().toString();
    }

    private AlertDialog patch(GalleryActivity library, String fileName, byte[] file) throws Exception {
        File chosen = new File(context.getCacheDir(), fileName);
        Files.write(chosen.toPath(), file);
        AlertDialog dialog = tap(library, GAME, R.id.menuItem_patch);
        Screenshots.save(dialog.getWindow(), "patch");
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        TestLibrary.settle();
        library.patchGame(Uri.fromFile(chosen));
        Screenshots.save(ShadowDialog.getLatestDialog().getWindow(), "patch-working");
        TestLibrary.settle();
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private File[] patched() {
        File[] files = PatchedRoms.folder(context).listFiles();
        return files == null ? new File[0] : files;
    }

    @Test
    public void theRomhackIsItsOwnGameAndCanBeRemoved() throws Exception {
        GalleryActivity library = open();
        AlertDialog done = patch(library, "Penguin_Quest: v1.2.bps", patch);
        Screenshots.save(done.getWindow(), "patch-done");
        assertEquals("Penguin Quest v1.2 is now in your library.", message(done));
        done.dismiss();
        TestLibrary.settle();
        Screenshots.save(library, "patch-library");

        GalleryItem item = item(library, "Penguin Quest v1.2");
        assertNotNull(item);
        assertNotNull(item(library, GAME));
        assertEquals(item(library, GAME).artPath, item.artPath);
        assertEquals(1, patched().length);
        assertArrayEquals(hack, Files.readAllBytes(patched()[0].toPath()));
        assertArrayEquals(rom, Files.readAllBytes(game.toPath()));

        // The emulator is told how the original saves, once
        String listPath = context.getFilesDir() + "/romInfoCache.cfg";
        for (int i = 0; i < 2; i++) PatchedRoms.prepare(context, listPath, database.getPath(), item.md5, item.romUri);
        PatchedRoms.prepare(context, listPath, database.getPath(), MD5, Uri.fromFile(game).toString());
        String list = new String(Files.readAllBytes(database.toPath()), StandardCharsets.UTF_8);
        assertTrue(list.endsWith("[" + item.md5 + "]\nGoodName=Penguin Quest v1.2\nSaveType=SRAM\nForceAlignmentOfPiDma=0\n"));
        assertEquals(list.indexOf(item.md5), list.lastIndexOf(item.md5));

        assertEquals(context.getString(R.string.patch_alreadyThere), message(patch(library, "Again.bps", patch)));
        assertEquals(1, patched().length);

        AlertDialog remove = tap(library, "Penguin Quest v1.2", R.id.menuItem_remove);
        assertEquals(context.getString(R.string.patch_removeMessage), message(remove));
        remove.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        TestLibrary.settle();
        assertNull(item(library, "Penguin Quest v1.2"));
        assertNotNull(item(library, GAME));
        assertEquals(0, patched().length);
        assertTrue(game.exists());
    }

    @Test
    public void aZipIsSearchedForThePatchThatFits() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write(1);
            zip.putNextEntry(new ZipEntry("hack/For Europe.bps"));
            zip.write(new BpsPatchTest.Maker(hack, rom, "").same(SIZE).make());
            zip.putNextEntry(new ZipEntry("hack/For USA.bps"));
            zip.write(patch);
        }
        GalleryActivity library = open();
        patch(library, "hack.zip", out.toByteArray());
        assertNotNull(item(library, "For USA"));
        assertArrayEquals(hack, Files.readAllBytes(patched()[0].toPath()));
    }

    @Test
    public void aPatchThatDoesNotFitAddsNothing() throws Exception {
        GalleryActivity library = open();
        AlertDialog failed = patch(library, "other.bps", new BpsPatchTest.Maker(hack, rom, "").same(SIZE).make());
        Screenshots.save(failed.getWindow(), "patch-wrong-game");
        assertEquals(context.getString(R.string.patch_wrongGame), message(failed));
        assertEquals(context.getString(R.string.patch_notBps), message(patch(library, "old.ips", "PATCH...EOF".getBytes())));
        patch[10]++;
        assertEquals(context.getString(R.string.patch_damaged), message(patch(library, "bad.bps", patch)));
        assertEquals(0, patched().length);
        assertEquals(TestLibrary.GAMES.length, count(library()));
        assertFalse(library.isFinishing());
    }

    private static int count(ConfigFile library) {
        int count = 0;
        for (String key : library.keySet()) if (!ConfigFile.SECTIONLESS_NAME.equals(key)) count++;
        return count;
    }

    @Test
    public void scansKeepRomhacksUnlessTheirFileIsGone() throws Exception {
        patch(open(), "Quest.bps", patch);
        CacheRomInfoService scan = Robolectric.buildService(CacheRomInfoService.class, new Intent()).get();
        ConfigFile games = library();
        ReflectionHelpers.ClassParameter<ConfigFile> list = ReflectionHelpers.ClassParameter.from(ConfigFile.class, games);
        ReflectionHelpers.callInstanceMethod(scan, "clearLibrary", list);
        assertEquals(1, count(games));
        ReflectionHelpers.callInstanceMethod(scan, "cleanupMissingFiles", list);
        assertEquals(1, count(games));
        assertTrue(patched()[0].delete());
        ReflectionHelpers.callInstanceMethod(scan, "cleanupMissingFiles", list);
        assertEquals(0, count(games));
    }
}
