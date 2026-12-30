package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import paulscode.android.mupen64plusae.util.GameFolders;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class LibraryFoldersTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private GameFolders folders;
    private String racing;

    @Before
    public void addGamesAndAFolder() throws Exception {
        // Frames must take time, or a list that scrolls while a card is held never settles
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(15));
        TestLibrary.create(context);
        folders = saved();
        racing = folders.create("Racing", null).id;
        folders.save();
    }

    private GameFolders saved() {
        return GameFolders.load(GameFolders.file(context.getFilesDir()));
    }

    private static ActivityController<GalleryActivity> open() throws Exception {
        ActivityController<GalleryActivity> library = Robolectric.buildActivity(GalleryActivity.class).setup();
        TestLibrary.settle();
        return library;
    }

    private static List<String> names(GalleryActivity library) {
        RecyclerView grid = library.findViewById(R.id.gridview);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < grid.getAdapter().getItemCount(); i++) {
            names.add(((TextView) grid.findViewHolderForAdapterPosition(i).itemView.findViewById(R.id.text1))
                    .getText().toString());
        }
        return names;
    }

    private static View card(GalleryActivity library, String name) {
        // The last one, as the first may be under "Recently played"
        return ((RecyclerView) library.findViewById(R.id.gridview))
                .findViewHolderForAdapterPosition(names(library).lastIndexOf(name)).itemView;
    }

    private static void touch(View grid, int action, long down, float x, float y) {
        MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        grid.dispatchTouchEvent(event);
        event.recycle();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
    }

    /** Holds a card, drags it onto another and lets go */
    private static void drag(GalleryActivity library, String name, String onto, String screenshot) throws Exception {
        View grid = library.findViewById(R.id.gridview);
        View from = card(library, name);
        View to = card(library, onto);
        float x = from.getX() + from.getWidth() / 2f;
        float y = from.getY() + from.getHeight() / 2f;
        float toX = to.getX() + to.getWidth() / 2f;
        float toY = to.getY() + to.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(grid, MotionEvent.ACTION_DOWN, down, x, y);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 100));
        for (int i = 1; i <= 20; i++) {
            touch(grid, MotionEvent.ACTION_MOVE, down, x + (toX - x) * i / 20, y + (toY - y) * i / 20);
            Screenshots.save(library, screenshot); // Drawing is what moves the card
        }
        touch(grid, MotionEvent.ACTION_UP, down, toX, toY);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        TestLibrary.settle();
    }

    @Test
    public void draggingAGameOntoAFolderPutsItIn() throws Exception {
        GalleryActivity library = open().get();
        drag(library, "Turbo Penguin", "Racing", "library-dragging");
        assertEquals(racing, saved().folderOf(TestLibrary.md5(5)).id);
        assertEquals(1, names(library).stream().filter("Racing"::equals).count());
        assertTrue(!names(library).contains("Turbo Penguin"));
    }

    @Test
    public void draggingChangesTheOrderAndItStays() throws Exception {
        ActivityController<GalleryActivity> library = open();
        drag(library.get(), "Turbo Penguin", "Frog Kart Derby", "unused");
        List<String> expected = Arrays.asList("Racing", "Cosmic Courier", "Turbo Penguin", "Frog Kart Derby",
                "Mystic Lagoon", "Pixel Rally", "Robo Garden");
        List<String> names = names(library.get());
        assertEquals(expected, names.subList(4, names.size()));
        library.destroy();
        names = names(open().get());
        assertEquals(expected, names.subList(4, names.size()));
    }

    @Test
    public void openingAFolderShowsItsGamesAndBackLeaves() throws Exception {
        folders.move(TestLibrary.md5(5), racing);
        folders.move(TestLibrary.md5(1), racing);
        folders.save();
        GalleryActivity library = open().get();
        Screenshots.save(library, "library-folders");
        card(library, "Racing").performClick();
        TestLibrary.settle();
        assertEquals(Arrays.asList("‹ RACING", "Turbo Penguin", "Frog Kart Derby"), names(library));
        Screenshots.save(library, "library-folder-open");
        library.getOnBackPressedDispatcher().onBackPressed();
        TestLibrary.settle();
        assertTrue(names(library).contains("Pixel Rally"));
    }

    @Test
    public void draggingAGameOntoTheFolderNameTakesItOut() throws Exception {
        folders.move(TestLibrary.md5(5), racing);
        folders.move(TestLibrary.md5(1), racing);
        folders.save();
        GalleryActivity library = open().get();
        card(library, "Racing").performClick();
        TestLibrary.settle();
        View grid = library.findViewById(R.id.gridview);
        View heading = card(library, "‹ RACING");
        View game = card(library, "Turbo Penguin");
        assertTrue(heading.getHeight() > 0 && grid.getHeight() > 0 && game.getHeight() > 0);
        drag(library, "Turbo Penguin", "‹ RACING", "unused");
        assertNull(saved().folderOf(TestLibrary.md5(5)));
        assertEquals(Arrays.asList("‹ RACING", "Frog Kart Derby"), names(library));
    }

    @Test
    public void searchingLooksInFoldersToo() throws Exception {
        folders.move(TestLibrary.md5(5), racing);
        folders.save();
        GalleryActivity library = open().get();
        ((androidx.appcompat.widget.SearchView) library.findViewById(R.id.menuItem_search)).setQuery("turbo", true);
        TestLibrary.settle();
        assertEquals(Arrays.asList("Turbo Penguin"), names(library));
    }

    @Test
    public void theFolderIconMakesANewFolder() throws Exception {
        GalleryActivity library = open().get();
        library.findViewById(R.id.menuItem_folder).performClick();
        Intent intent = Shadows.shadowOf(library).getNextStartedActivity();
        FolderEditActivity edit = Robolectric.buildActivity(FolderEditActivity.class, intent).setup().get();
        ((EditText) edit.findViewById(R.id.folderName)).setText("  Party games ");
        edit.showPicture(Uri.fromFile(new File(context.getCacheDir(), "2.png")));
        TestLibrary.settle();
        Screenshots.save(edit, "folder-new");
        edit.findViewById(R.id.folderSave).performClick();
        TestLibrary.settle();
        assertTrue(edit.isFinishing());
        GameFolders.Folder made = saved().folders().get(1);
        assertEquals("Party games", made.name);
        assertTrue(new File(GameFolders.pictures(context.getFilesDir()), made.picture).length() > 0);
    }

    @Test
    public void aFolderNeedsAName() {
        FolderEditActivity edit = Robolectric.buildActivity(FolderEditActivity.class).setup().get();
        edit.findViewById(R.id.folderSave).performClick();
        assertTrue(!edit.isFinishing());
        assertEquals(1, saved().folders().size());
    }
}
