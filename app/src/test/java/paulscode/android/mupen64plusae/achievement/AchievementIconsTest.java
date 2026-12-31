package paulscode.android.mupen64plusae.achievement;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import paulscode.android.mupen64plusae.AchievementsTest;
import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.Screenshots;

/**
 * Makes the icons from a made-up ROM, laid out like the real one but with stand-in drawings. The tests
 * can't use the real game.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi")
public class AchievementIconsTest {
    private static final String[] OCARINA = {"5BD1FE107BF8106B2AB6650ABECD54D6",
            "721FDCC6F5F34BE55C43A807F2A16AF4", "57A9719AD547C516342E1A15D5C28C3D"};
    private static final String MAJORA = "2A0A8ACB61538235BC1094D297FB6556";

    private final Context context = RuntimeEnvironment.getApplication();

    /** A coloured shape with the start of its name */
    private static int[] standIn(String name, int width, int height) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean white = name.startsWith("digit") || name.equals("note") || name.equals("clef");
        paint.setColor(white ? Color.WHITE : Color.HSVToColor(new float[] {Math.abs(name.hashCode()) % 360, 0.6f, 0.95f}));
        String text = name.startsWith("digit") ? name.substring(6) : name.substring(0, 2);
        if (!white) {
            canvas.drawOval(1, 1, width - 1, height - 1, paint);
            paint.setColor(Color.BLACK);
        }
        paint.setTextSize(name.startsWith("digit") ? 15 : width * 0.6f);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(text, width / 2f, height * 0.7f, paint);
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        return pixels;
    }

    private static void write(byte[] file, int at, String format, int[] pixels) {
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int a = p >>> 24, r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            switch (format) {
                case "rgba32": ByteBuffer.wrap(file).putInt(at + i * 4, p << 8 | a); break;
                case "rgba16": ByteBuffer.wrap(file).putShort(at + i * 2, (short) (r >> 3 << 11 | g >> 3 << 6 | b >> 3 << 1 | a >> 7)); break;
                case "ia8": file[at + i] = (byte) (g >> 4 << 4 | a >> 4); break;
                case "i8": file[at + i] = (byte) a; break;
                case "i4": file[at + i / 2] |= (byte) (i % 2 == 0 ? a >> 4 << 4 : a >> 4); break;
                default: throw new IllegalArgumentException(format);
            }
        }
    }

    /** Nintendo's compression, with runs of up to 273 bytes and copies from up to 4096 back */
    private static byte[] yaz0(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(ByteBuffer.allocate(16).putInt(0x59617A30).putInt(in.length).array());
        int at = 0;
        while (at < in.length) {
            int flags = 0;
            ByteArrayOutputStream group = new ByteArrayOutputStream();
            for (int bit = 0x80; bit != 0 && at < in.length; bit >>= 1) {
                int best = 0, back = 0;
                for (int distance : new int[] {1, 2, 4, 32, 64, 128, 4096}) {
                    int length = 0;
                    while (distance <= at && length < 273 && at + length < in.length && in[at + length] == in[at + length - distance]) length++;
                    if (length > best) { best = length; back = distance; }
                }
                if (best < 3) {
                    flags |= bit;
                    group.write(in[at++]);
                } else {
                    int nibble = best < 18 ? best - 2 : 0;
                    group.write(nibble << 4 | (back - 1) >> 8);
                    group.write(back - 1);
                    if (nibble == 0) group.write(best - 18);
                    at += best;
                }
            }
            out.write(flags);
            out.writeBytes(group.toByteArray());
        }
        return out.toByteArray();
    }

    /** Majora's Mask's icons: parts of 4 KB compressed one by one, after a list of where each ends */
    private static byte[] archive(byte[] in) {
        int count = in.length / 0x1000;
        ByteBuffer list = ByteBuffer.allocate((count + 1) * 4).putInt((count + 1) * 4);
        ByteArrayOutputStream parts = new ByteArrayOutputStream();
        for (int i = 0; i < count; i++) {
            parts.writeBytes(yaz0(Arrays.copyOfRange(in, i * 0x1000, (i + 1) * 0x1000)));
            while (parts.size() % 16 != 0) parts.write(0);
            list.putInt(parts.size());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(list.array());
        out.writeBytes(parts.toByteArray());
        return out.toByteArray();
    }

    private static byte[] rom(GameAchievements game) throws Exception {
        Set<Integer> archives = new HashSet<>();
        Map<Integer, byte[]> files = new TreeMap<>();
        for (Iterator<String> names = game.art.keys(); names.hasNext(); ) {
            String name = names.next();
            JSONObject place = game.art.getJSONObject(name);
            if (place.optBoolean("archive")) archives.add(place.getInt("file"));
            byte[] file = files.computeIfAbsent(place.getInt("file"), number -> new byte[0x90000]);
            write(file, Integer.parseInt(place.getString("at"), 16), place.getString("format"),
                    standIn(name, place.getInt("width"), place.getInt("height")));
        }
        ByteBuffer rom = ByteBuffer.allocate(0x400000);
        rom.putInt(0, 0x80371240);
        int inMemory = 0x1000000;
        int at = 0x20000;
        for (Map.Entry<Integer, byte[]> file : files.entrySet()) {
            boolean archive = archives.contains(file.getKey());
            boolean compressed = file.getKey() > 9 && !archive;
            byte[] data = archive ? archive(file.getValue()) : compressed ? yaz0(file.getValue()) : file.getValue();
            int entry = game.filesAt + file.getKey() * 16;
            rom.putInt(entry, inMemory).putInt(entry + 4, inMemory + file.getValue().length)
                    .putInt(entry + 8, at).putInt(entry + 12, compressed ? at + data.length : 0);
            rom.position(at);
            rom.put(data);
            inMemory += file.getValue().length;
            at += data.length + 15 & ~15;
        }
        return rom.array();
    }

    /** Byte orders of .z64, .v64 and .n64 files */
    private static byte[] reorder(byte[] rom, int swap) {
        byte[] result = new byte[rom.length];
        for (int i = 0; i < rom.length; i++) result[i] = rom[i ^ swap];
        return result;
    }

    private void prepare(GameAchievements game, String rom, String zip) throws Exception {
        boolean[] ready = new boolean[1];
        AchievementIcons.prepare(context, game, rom, zip, () -> ready[0] = true);
        for (int i = 0; i < 200 && !ready[0]; i++) {
            Thread.sleep(50);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("Icons were made", ready[0]);
    }

    private String save(String name, byte[] data) throws Exception {
        File file = new File(context.getCacheDir(), name);
        Files.write(file.toPath(), data);
        return Uri.fromFile(file).toString();
    }

    @Test
    public void everyPictureIsReadInEveryVersionAndByteOrder() throws Exception {
        int[] swaps = {0, 1, 3};
        List<String> versions = new ArrayList<>(Arrays.asList(OCARINA));
        versions.add(MAJORA);
        for (String version : versions) {
            GameAchievements game = GameAchievements.find(context, version);
            byte[] original = rom(game);
            for (int swap : swaps) {
                ZeldaRom rom = new ZeldaRom(reorder(original, swap), game.filesAt);
                Map<Integer, byte[]> files = new TreeMap<>();
                for (Iterator<String> names = game.art.keys(); names.hasNext(); ) {
                    String name = names.next();
                    JSONObject place = game.art.getJSONObject(name);
                    int at = Integer.parseInt(place.getString("at"), 16);
                    int width = place.getInt("width");
                    int height = place.getInt("height");
                    String format = place.getString("format");
                    int[] pixels = GameArt.pixels(files.computeIfAbsent(place.getInt("file"),
                            number -> place.optBoolean("archive") ? rom.archive(number) : rom.file(number)), at, format, width, height);
                    int[] expected = standIn(name, width, height);
                    if (format.equals("rgba32")) assertArrayEquals(name, expected, pixels);
                    else for (int p = 0; p < pixels.length; p++) assertEquals(name, expected[p] >>> 24, pixels[p] >>> 24, format.equals("rgba16") ? 128 : 17);
                }
            }
        }
    }

    /** Every icon of a game, in one picture */
    private void sheet(GameAchievements game, String name) throws Exception {
        Bitmap sheet = Bitmap.createBitmap(7 * 200, (game.achievements.size() + 6) / 7 * 200, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sheet);
        canvas.drawColor(0xFF1A1033);
        for (int i = 0; i < game.achievements.size(); i++) {
            Bitmap icon = AchievementIcons.load(context, game, game.achievements.get(i));
            assertNotNull(game.achievements.get(i).id, icon);
            canvas.drawBitmap(icon, i % 7 * 200 + 4, i / 7 * 200 + 4, null);
        }
        new File("build/screenshots").mkdirs();
        try (FileOutputStream out = new FileOutputStream("build/screenshots/" + name + ".png")) {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    public void majorasMaskIconsAreMade() throws Exception {
        GameAchievements game = GameAchievements.find(context, MAJORA);
        prepare(game, save("majora.z64", rom(game)), null);
        sheet(game, "achievement-icons-majoras-mask");
    }

    @Test
    public void listShowsIcons() throws Exception {
        GameAchievements game = GameAchievements.find(context, OCARINA[0]);
        String rom = save("game.v64", reorder(rom(game), 1));
        assertNull(AchievementIcons.load(context, game, game.achievements.get(0)));
        prepare(game, rom, null);

        sheet(game, "achievement-icons");

        new UnlockStore(context).unlock(game, game.achievements.get(0), 1_798_700_000_000L);
        org.robolectric.android.controller.ActivityController<AchievementsTest.EmptyActivity> controller =
                Robolectric.buildActivity(AchievementsTest.EmptyActivity.class);
        controller.get().setTheme(R.style.Theme_Mupen64plusaeTheme_NoActionBar);
        AppCompatActivity screen = controller.setup().get();
        AlertDialog dialog = AchievementsDialog.show(screen, OCARINA[0], rom, null);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        Screenshots.save(dialog.getWindow(), "achievements-icons-list");
        dialog.dismiss();

        screen.setContentView(R.layout.game_activity);
        new AchievementPopup(screen).show("Achievement unlocked!", "Boy With a Blade · 5 points",
                AchievementIcons.load(context, game, game.achievements.get(0)));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        Screenshots.save(screen, "achievement-popup-icon");
    }

    @Test
    public void zippedGamesWork() throws Exception {
        GameAchievements game = GameAchievements.find(context, OCARINA[2]);
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(zip)) {
            out.putNextEntry(new ZipEntry("game.z64"));
            out.write(rom(game));
        }
        prepare(game, "game.z64", save("game.zip", zip.toByteArray()));
        assertNotNull(AchievementIcons.load(context, game, game.achievements.get(30)));
    }

    @Test
    public void brokenGamesKeepTrophies() throws Exception {
        GameAchievements game = GameAchievements.find(context, OCARINA[0]);
        AchievementIcons.prepare(context, game, save("bad.z64", new byte[0x1000]), null, null);
        for (Thread each : Thread.getAllStackTraces().keySet()) if (each.getName().equals("AchievementIcons")) each.join(5000);
        assertNull(AchievementIcons.load(context, game, game.achievements.get(0)));
    }
}
