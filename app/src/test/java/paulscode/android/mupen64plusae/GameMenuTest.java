package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.GameLooks;
import paulscode.android.mupen64plusae.util.RaPlayers;

/** What the player can do after tapping a game: rename it, change its box art, see its achievements */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class GameMenuTest {
    private static final String BADGES = "https://media.retroachievements.org/Badge/";
    private static final String GAME = "Turbo Penguin";
    private static final String MD5 = TestLibrary.md5(5);

    private final Context context = RuntimeEnvironment.getApplication();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final RaPlayers.Http oldHttp = RaAccount.sHttp;
    private final RaImages.Fetcher oldPictures = RaImages.sFetcher;
    private volatile boolean offline;
    private volatile String patch;

    @Before
    public void fakeLibraryAndRetroAchievements() throws Exception {
        TestLibrary.create(context);
        RaImages.forget();
        RaImages.sFetcher = GameMenuTest::badge;
        patch = "{\"Success\":true,\"PatchData\":{\"ID\":6,\"Achievements\":["
                + achievement(1, "Off the Ice", "Win any race", 5, 3) + ","
                + achievement(2, "Slippery Slope", "Win the Penguin Cup without falling off the track once", 10, 3) + ","
                + achievement(3, "Cold Feet", "Finish a race in reverse", 25, 3) + ","
                + achievement(4, "Not Ready Yet", "Unofficial", 1, 5) + ","
                + achievement(101000001, "Warning: Unknown Emulator", "Not real", 0, 3) + "]}}";
        RaAccount.sHttp = new RaPlayers.Http() {
            @Override public String get(String url) throws IOException {
                throw new IOException("Not needed");
            }

            @Override public String post(String form) throws IOException {
                requests.add(form);
                if (offline) throw new IOException("offline");
                if (form.startsWith("r=patch")) {
                    if (patch == null) throw new RaHttp.Refused(404, 0);
                    return patch;
                }
                return "{\"Success\":true,\"UserUnlocks\":" + (form.endsWith("h=1") ? "[2]" : "[2,3,101000001]") + "}";
            }
        };
    }

    @After
    public void restore() {
        RaAccount.sHttp = oldHttp;
        RaImages.sFetcher = oldPictures;
    }

    private static String achievement(int id, String title, String description, int points, int flags) {
        return "{\"ID\":" + id + ",\"Title\":\"" + title + "\",\"Description\":\"" + description + "\",\"Points\":"
                + points + ",\"Flags\":" + flags + ",\"BadgeURL\":\"" + BADGES + id + ".png\",\"BadgeLockedURL\":\""
                + BADGES + id + "_lock.png\"}";
    }

    private static Bitmap picture(int width, int height, int color, String text) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(color);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTextSize(height / 4f);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(text, width / 2f, height * 0.58f, paint);
        return bitmap;
    }

    private static byte[] badge(String url) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        picture(96, 96, url.contains("_lock") ? Color.DKGRAY : 0xFF7A4E9E, "A")
                .compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    private static GalleryActivity open() throws Exception {
        GalleryActivity library = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        TestLibrary.settle();
        return library;
    }

    private static List<GalleryItem> items(GalleryActivity library) {
        return ((GalleryItem.Adapter) ((RecyclerView) library.findViewById(R.id.gridview)).getAdapter()).getItems();
    }

    private static GalleryItem item(GalleryActivity library, String name) {
        for (GalleryItem item : items(library)) if (!item.isHeading && item.toString().equals(name)) return item;
        return null;
    }

    private static List<String> names(GalleryActivity library) {
        List<String> names = new ArrayList<>();
        for (GalleryItem item : items(library)) names.add(item.toString());
        return names;
    }

    private static void choose(GalleryActivity library, int menuItem) throws Exception {
        GameSidebar menu = library.findViewById(R.id.gameSidebar);
        assertNotNull(menu.getMenu().findItem(menuItem));
        library.onGameSidebarAction(menu.getMenu().findItem(menuItem));
        TestLibrary.settle();
    }

    private static AlertDialog tap(GalleryActivity library, String name, int menuItem) throws Exception {
        library.onGalleryItemClick(item(library, name));
        TestLibrary.settle();
        choose(library, menuItem);
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static EditText field(View view) {
        if (view instanceof EditText) return (EditText) view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            EditText found = field(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    private static EditText field(AlertDialog dialog) {
        return field(dialog.getWindow().getDecorView());
    }

    private static void press(AlertDialog dialog, int button) throws Exception {
        dialog.getButton(button).performClick();
        TestLibrary.settle();
    }

    private static String title(GalleryActivity library) {
        return library.<View>findViewById(R.id.gameSidebar).<TextView>findViewById(R.id.gameTitle).getText().toString();
    }

    @Test
    public void renamingChangesTheLibraryAndSurvivesANewScan() throws Exception {
        GalleryActivity library = open();
        AlertDialog dialog = tap(library, GAME, R.id.menuItem_rename);
        Screenshots.save(library, "game-menu");
        assertEquals(GAME, field(dialog).getText().toString());
        field(dialog).setText("  Zippy Bird  ");
        press(dialog, DialogInterface.BUTTON_POSITIVE);
        assertEquals("Zippy Bird", title(library));
        List<String> names = names(library);
        assertFalse(names.contains(GAME));
        assertEquals("Zippy Bird", names.get(names.size() - 1));
        // Saves are kept under the original name, so it must stay
        assertEquals(GAME, item(library, "Zippy Bird").goodName);

        // Scanning again writes the library's list again
        TestLibrary.create(context);
        library = open();
        assertNotNull(item(library, "Zippy Bird"));

        dialog = tap(library, "Zippy Bird", R.id.menuItem_rename);
        Screenshots.save(dialog.getWindow(), "game-rename");
        press(dialog, DialogInterface.BUTTON_NEUTRAL);
        assertNotNull(item(library, GAME));
        assertNull(GameLooks.load(context.getFilesDir()).name(MD5));
    }

    @Test
    public void savingTheSameOrAnEmptyNameKeepsTheOriginal() throws Exception {
        GalleryActivity library = open();
        press(tap(library, GAME, R.id.menuItem_rename), DialogInterface.BUTTON_POSITIVE);
        assertNull(GameLooks.load(context.getFilesDir()).name(MD5));
        AlertDialog dialog = tap(library, GAME, R.id.menuItem_rename);
        field(dialog).setText("   ");
        press(dialog, DialogInterface.BUTTON_POSITIVE);
        assertNotNull(item(library, GAME));
        assertNull(GameLooks.load(context.getFilesDir()).name(MD5));
    }

    @Test
    public void boxArtIsCopiedShownAndCanGoBack() throws Exception {
        File chosen = new File(context.getCacheDir(), "chosen.png");
        try (FileOutputStream out = new FileOutputStream(chosen)) {
            picture(1600, 1100, 0xFFB03A2E, "My art").compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        GalleryActivity library = open();
        String original = item(library, GAME).artPath;
        tap(library, GAME, R.id.menuItem_boxArt);
        assertNull(ShadowDialog.getLatestDialog()); // Nothing to go back to yet
        assertEquals("image/*", picker(library).getType());
        library.setBoxArt(Uri.fromFile(chosen));
        TestLibrary.settle();
        assertTrue(chosen.delete());

        File saved = GameLooks.load(context.getFilesDir()).picture(MD5);
        assertEquals(saved.getPath(), item(library, GAME).artPath);
        Bitmap shown = item(library, GAME).artBitmap.getBitmap();
        assertEquals(768, shown.getWidth());
        assertEquals(0xFFB03A2E, shown.getPixel(5, 5));
        Screenshots.save(library, "game-menu-own-art");

        AlertDialog dialog = tap(library, GAME, R.id.menuItem_boxArt);
        dialog.getListView().performItemClick(null, 1, 1);
        TestLibrary.settle();
        assertEquals(original, item(library, GAME).artPath);
        assertFalse(saved.exists());
    }

    private static Intent picker(GalleryActivity library) {
        Intent intent = Shadows.shadowOf(library).getNextStartedActivityForResult().intent;
        Intent inside = intent.getParcelableExtra(Intent.EXTRA_INTENT);
        return inside != null ? inside : intent;
    }

    @Test
    public void aFileThatIsNotAPictureChangesNothing() throws Exception {
        File chosen = new File(context.getCacheDir(), "notes.txt");
        try (FileOutputStream out = new FileOutputStream(chosen)) {
            out.write("Not a picture".getBytes());
        }
        GalleryActivity library = open();
        String original = item(library, GAME).artPath;
        tap(library, GAME, R.id.menuItem_boxArt);
        library.setBoxArt(Uri.fromFile(chosen));
        TestLibrary.settle();
        assertEquals(original, item(library, GAME).artPath);
        assertNull(GameLooks.load(context.getFilesDir()).picture(MD5));
    }

    @Test
    public void achievementsOpenForTheTappedGame() throws Exception {
        GalleryActivity library = open();
        tap(library, GAME, R.id.menuItem_gameAchievements);
        Intent intent = Shadows.shadowOf(library).getNextStartedActivity();
        assertEquals(AchievementsActivity.class.getName(), intent.getComponent().getClassName());
        AchievementsActivity screen = achievements(intent);
        assertEquals(GAME, screen.<TextView>findViewById(R.id.raTitle).getText().toString());
        RecyclerView list = screen.findViewById(R.id.raPlayers);
        // Unofficial ones and the server's warnings are left out
        assertEquals(5, list.getAdapter().getItemCount());
        assertEquals("Unlocked: 2 of 3", ((TextView) row(list, 0)).getText().toString());
        assertEquals("Slippery Slope", text(row(list, 1), R.id.raAchievementTitle));
        assertEquals("10 points · Hardcore", text(row(list, 1), R.id.raAchievementPoints));
        assertEquals("Cold Feet", text(row(list, 2), R.id.raAchievementTitle));
        assertEquals("25 points", text(row(list, 2), R.id.raAchievementPoints));
        assertEquals("Still to unlock: 1", ((TextView) row(list, 3)).getText().toString());
        assertEquals("Off the Ice", text(row(list, 4), R.id.raAchievementTitle));
        assertTrue(requests.get(0).contains("&m=" + MD5));
        Screenshots.save(screen, "achievements");
        row(list, 1).performClick();
        assertEquals("https://retroachievements.org/achievement/2",
                Shadows.shadowOf(screen).getNextStartedActivity().getDataString());
    }

    private AchievementsActivity achievements(Intent intent) throws Exception {
        AchievementsActivity screen = Robolectric.buildActivity(AchievementsActivity.class, intent).setup().get();
        TestLibrary.settle();
        return screen;
    }

    private Intent intent() {
        return new Intent(context, AchievementsActivity.class).putExtra(AchievementsActivity.GAME_MD5, MD5)
                .putExtra(AchievementsActivity.GAME_NAME, GAME);
    }

    private static View row(RecyclerView list, int position) {
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private static String text(View view, int id) {
        return view.<TextView>findViewById(id).getText().toString();
    }

    @Test
    public void achievementsSaySoWhenThereAreNoneOrNoConnection() throws Exception {
        patch = null;
        AchievementsActivity screen = achievements(intent());
        assertEquals(context.getString(R.string.achievements_none),
                screen.<TextView>findViewById(R.id.raStatus).getText().toString());
        assertFalse(screen.findViewById(R.id.raRetry).isShown());
        Screenshots.save(screen, "achievements-none");

        offline = true;
        screen = achievements(intent());
        assertTrue(screen.findViewById(R.id.raRetry).isShown());
        offline = false;
        patch = "{\"Success\":true,\"PatchData\":{\"ID\":6,\"Achievements\":[" + achievement(1, "A", "B", 5, 3) + "]}}";
        screen.findViewById(R.id.raRetry).performClick();
        TestLibrary.settle();
        assertEquals(2, screen.<RecyclerView>findViewById(R.id.raPlayers).getAdapter().getItemCount());
    }

    @Test
    public void achievementsAskSignedOutPlayersToSignIn() throws Exception {
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove("retroAchievementsToken").commit();
        requests.clear();
        AchievementsActivity screen = achievements(intent());
        assertTrue(screen.findViewById(R.id.raHint).isShown());
        assertTrue(requests.isEmpty());
        Screenshots.save(screen, "achievements-signed-out");
    }
}
