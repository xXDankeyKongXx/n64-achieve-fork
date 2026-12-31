package paulscode.android.mupen64plusae.achievement;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/** Uses a made-up ROM, as the real ones can't be in this repository. RealRomsTest uses those, if there are any. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class DiddyKongRacingRomTest {
    private static final int PARTS_AT = 0x1000;

    private static byte[] pack(byte[] data) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length).array());
        try (DeflaterOutputStream deflated = new DeflaterOutputStream(out, new Deflater(9, true))) {
            deflated.write(data);
        }
        while (out.size() % 16 != 0) out.write(0);
        return out.toByteArray();
    }

    /** A picture in one colour, whose first column is white */
    private static byte[] picture(int width, int height, int left, int top, boolean interlaced, int colour, boolean packed) throws Exception {
        ByteBuffer data = ByteBuffer.allocate(32 + width * height * 4);
        data.put((byte) width).put((byte) height).put((byte) 0).put((byte) left).put((byte) top).put((byte) 0);
        data.putShort((short) (interlaced ? 0x400 : 0)).put(0x12, (byte) 1).put(0x1D, (byte) (packed ? 1 : 0));
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int column = interlaced && y % 2 == 1 ? x ^ 2 : x; // Swaps pairs of 2 pixels
                data.putInt(32 + (y * width + column) * 4, (x == 0 ? 0xFFFFFF : colour) << 8 | 0xFF);
            }
        }
        if (!packed) return data.array();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(data.array(), 0, 32);
        out.write(pack(data.array()));
        while (out.size() % 16 != 0) out.write(0);
        return out.toByteArray();
    }

    /** A square facing us with texture 0, and a small coloured one flat on it */
    private static byte[] model() throws Exception {
        ByteBuffer data = ByteBuffer.allocate(0x200);
        data.putShort(0x4A, (short) 1).putInt(0x4C, 0x180); // The small one moves
        for (int i = 0; i < 8; i++) data.putShort(0x180 + i * 2, (short) (i < 4 ? -1 : 0));
        data.putInt(0, 0x80).putInt(4, 0x90).putInt(8, 0x100).putInt(0x38, 0x160);
        data.putShort(0x22, (short) 1).putShort(0x24, (short) 8).putShort(0x26, (short) 4).putShort(0x28, (short) 2);
        int[] corners = {-1, -1, 1, -1, 1, 1, -1, 1};
        for (int i = 0; i < 8; i++) {
            int size = i < 4 ? 100 : 50;
            int at = 0x90 + i * 10;
            data.putShort(at, (short) (corners[i % 4 * 2] * size)).putShort(at + 2, (short) (corners[i % 4 * 2 + 1] * size));
            data.putInt(at + 6, 0x00FF00FF);
        }
        for (int i = 0; i < 4; i++) {
            int at = 0x100 + i * 16;
            data.put(at + 1, (byte) 0).put(at + 2, (byte) (1 + i % 2)).put(at + 3, (byte) (2 + i % 2));
            for (int j = 0; j < 3; j++) data.putShort(at + 4 + j * 4, (short) (2 * 32)); // The third column
        }
        data.put(0x160, (byte) 0).put(0x166, (byte) 0);
        data.put(0x16C, (byte) 0xFF).putShort(0x16E, (short) 4).putShort(0x170, (short) 2).put(0x172, (byte) 0xFF);
        data.putShort(0x17C, (short) 4);
        return pack(data.array());
    }

    /** Two frames: 60 to the right, then back to 10 to the right */
    private static byte[] animation() throws Exception {
        return pack(ByteBuffer.allocate(4 + 18 + 15).putInt(0, 2).putShort(16, (short) 60).put(34, (byte) -50).array());
    }

    private static byte[] rom(byte[][] textures, byte[][] pictures, byte[] model, byte[] animation) {
        byte[][] parts = new byte[50][0];
        parts[2] = join(textures); parts[3] = list(textures);
        parts[4] = join(pictures); parts[5] = list(pictures);
        parts[28] = list(model); parts[29] = model;
        parts[31] = list(animation); parts[32] = animation;
        ByteBuffer rom = ByteBuffer.allocate(0x10000);
        rom.putInt(0, 0x80371240).putInt(PARTS_AT, parts.length);
        int at = 0;
        for (int i = 0; i < parts.length; i++) {
            rom.putInt(PARTS_AT + 4 + i * 4, at);
            rom.position(PARTS_AT + 0xD0 + at);
            rom.put(parts[i]);
            at += parts[i].length;
        }
        rom.putInt(PARTS_AT + 4 + parts.length * 4, at);
        return rom.array();
    }

    private static byte[] join(byte[]... files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] file : files) out.writeBytes(file);
        return out.toByteArray();
    }

    private static byte[] list(byte[]... files) {
        ByteBuffer list = ByteBuffer.allocate(files.length * 4 + 8);
        int at = 0;
        for (byte[] file : files) {
            list.putInt(at);
            at += file.length;
        }
        return list.putInt(at).putInt(-1).array();
    }

    private static String sha1(byte[] file) throws Exception {
        StringBuilder hex = new StringBuilder();
        for (byte each : MessageDigest.getInstance("SHA-1").digest(file)) hex.append(String.format("%02x", each));
        return hex.toString();
    }

    @Test
    public void readsPicturesAndModelsInEveryByteOrder() throws Exception {
        byte[] texture = picture(8, 8, 0, 0, false, 0xFF0000, true);
        byte[][] pictures = {picture(8, 4, 20, 5, true, 0x0000FF, true), picture(4, 2, 24, 9, true, 0x00FFFF, false),
                picture(8, 4, 0, 0, false, 0x112233, true), picture(8, 4, 0, 0, false, 0x445566, true)};
        byte[] model = model();
        byte[] animation = animation();
        byte[] original = rom(new byte[][] {texture}, pictures, model, animation);
        for (int swap : new int[] {0, 1, 3}) {
            byte[] rom = new byte[original.length];
            for (int i = 0; i < rom.length; i++) rom[i] = original[i ^ swap];
            GameArt art = GameArt.open("diddy-kong-racing", rom, PARTS_AT);

            Bitmap placed = art.get(new JSONObject("{pictures: ['" + sha1(pictures[0]) + "', '" + sha1(pictures[1]) + "']}"));
            assertEquals(8, placed.getWidth());
            assertEquals(6, placed.getHeight());
            for (int y = 0; y < 4; y++) for (int x = 0; x < 8; x++) assertEquals(x == 0 ? Color.WHITE : Color.BLUE, placed.getPixel(x, y));
            assertEquals(Color.TRANSPARENT, placed.getPixel(3, 5));
            assertEquals(Color.WHITE, placed.getPixel(4, 5));
            assertEquals(Color.CYAN, placed.getPixel(7, 5));

            Bitmap stacked = art.get(new JSONObject("{pictures: ['" + sha1(pictures[2]) + "', '" + sha1(pictures[3]) + "']}"));
            assertEquals(8, stacked.getHeight());
            assertEquals(0xFF112233, stacked.getPixel(5, 3));
            assertEquals(0xFF445566, stacked.getPixel(5, 4));

            Bitmap drawn = art.get(new JSONObject("{model: '" + sha1(model) + "', turn: 0, zoom: 0.5}"));
            int size = drawn.getWidth();
            assertEquals(Color.TRANSPARENT, drawn.getPixel(size / 5, size / 2));
            int lit = drawn.getPixel(size * 3 / 10, size / 2);
            assertEquals(Color.argb(255, Color.red(lit), 0, 0), lit);
            assertEquals(Color.GREEN, drawn.getPixel(size / 2 + 5, size / 2));
            int side = size * 3 / 8 + 5; // Green only until it moves
            assertEquals(Color.GREEN, drawn.getPixel(side, size / 2));
            for (int frame = 0; frame < 2; frame++) {
                Bitmap posed = art.get(new JSONObject("{model: '" + sha1(model) + "', turn: 0, zoom: 0.5, pose: '" + sha1(animation) + "', frame: " + frame + "}"));
                assertEquals(0, Color.green(posed.getPixel(side, size / 2)));
                assertEquals(frame == 0 ? Color.TRANSPARENT : lit, posed.getPixel(size * (frame == 0 ? 1 : 3) / (frame == 0 ? 5 : 10), size / 2));
            }
            assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{model: 'none', turn: 0}")));
        }
    }
}
