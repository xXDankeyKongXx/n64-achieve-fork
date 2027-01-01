package paulscode.android.mupen64plusae.achievement;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.app.Application;
import android.graphics.Bitmap;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.nio.ByteBuffer;

/** Reads pictures and models from a made-up ROM, laid out like the real one */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class RocketRomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF;
    private static final int FILES = 0x1000, LIST = 0x100, MATERIAL = 0x180, PICTURES = 0x200, OBJECT = 0x3000;
    private static final int SCENERY = 2, PATH = 61;

    /** Bytes that aren't repeats, as the game packs them */
    private static byte[] packed(byte[] data) {
        ByteBuffer result = ByteBuffer.allocate(data.length + (data.length + 7) / 8);
        for (int i = 0; i < data.length; i++) {
            if (i % 8 == 0) result.put((byte) 0);
            result.put(data[i]);
        }
        return result.array();
    }

    private static void picture(ByteBuffer rom, int at, int width, int height, int size, int format, int row, int colours) {
        rom.position(at);
        rom.putShort((short) width).putShort((short) height).put((byte) size).put((byte) format).putShort((short) row);
        rom.putInt(row * height).putShort((short) colours).putShort((short) 0);
    }

    /** A square from -1 to 1 that faces forward, which is towards the one who looks. It's half as big in the file's units. */
    private static byte[] square(int material) {
        ByteBuffer model = ByteBuffer.allocate(200);
        model.putShort((short) 4).putShort((short) 16).putFloat(1);
        for (int[] p : new int[][] {{-16, -16}, {16, -16}, {16, 16}, {-16, 16}}) model.putShort((short) 0).putShort((short) p[0]).putShort((short) p[1]);
        model.putShort((short) 0).putShort((short) 1).put((byte) 255).put((byte) 255).put((byte) 255);
        model.putShort((short) 4);
        for (int i = 0; i < 4; i++) {
            model.putShort((short) i);
            if (i % 2 == 0) model.putShort((short) 0).put((byte) 255); // A colour from the list
            else model.putShort((short) -1).put((byte) 255).put((byte) 255).put((byte) 255);
        }
        model.putShort((short) 0);
        model.put((byte) 0).put(new byte[20]).put((byte) 1).put((byte) 'a').put((byte) 0).put((byte) 2).putFloat(9).put((byte) 4).put((byte) 1);
        model.put((byte) 6).put((byte) 7).putShort((short) material).put((byte) 8).put((byte) 4).put((byte) 0);
        model.put((byte) 9).put((byte) 2).putShort((short) (1 << 5 | 2 << 10)).putShort((short) (2 << 5 | 3 << 10)).put((byte) 13);
        byte[] result = new byte[model.position()];
        model.rewind();
        model.get(result);
        return result;
    }

    private static void object(ByteBuffer rom, int kind, int id, int parts, float y, int material) {
        rom.position(rom.position() + 3 & ~3);
        int start = rom.position();
        rom.putInt(4).putInt(0).putInt(kind).putInt(id);
        if (kind == PATH) {
            rom.putShort((short) 1);
        } else {
            byte[] model = square(material), data = packed(model);
            rom.putInt(parts).putFloat(0).putFloat(y).putFloat(0).putFloat(0).putFloat(0).putFloat(0);
            rom.putInt(5).putInt(10).putShort((short) 7).putShort((short) 0); // Properties
            rom.putInt(0).putInt(model.length).putInt(data.length).put(data);
        }
        rom.putInt(start + 4, rom.position() - start);
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x8000);
        rom.putInt(0, 0x80371240);
        rom.position(FILES + 12);
        rom.putInt(0x121).putShort((short) 4).putShort((short) 0).putShort((short) 0).putShort((short) 4).putInt(LIST);
        rom.putInt(0x80FF0000).putInt(0x8000FF00).putInt(0x800000FF).putInt(MATERIAL); // Three colours and glass
        rom.position(FILES + LIST);
        for (int i = 0; i < 4; i++) rom.putInt(PICTURES + i * 0x80);

        // 2 x 2 with a list of colours, 4 bits each. The second row's halves are the other way around
        int at = FILES + PICTURES;
        picture(rom, at, 2, 2, 0, 2, 8, 8);
        rom.put((byte) 0).put((byte) 0).putShort((short) 0).putInt(16);
        rom.put((byte) 0x01).put(new byte[7]).put(new byte[4]).put((byte) 0x20).put(new byte[3]);
        for (int colour : new int[] {0xF801, 0x07C1, 0x003F, 0}) rom.putShort((short) colour);
        // 1 x 1 in grey, and 16 x 1 of one colour that's mostly a repeat
        picture(rom, at + 0x80, 1, 1, 1, 4, 8, 0);
        rom.putInt(0).putInt(8).put((byte) 0xFF);
        picture(rom, at + 0x100, 16, 1, 2, 0, 32, 0);
        rom.put((byte) 1).put((byte) 1).putShort((short) 0).putInt(5);
        rom.put((byte) 0x20).putShort((short) 0x07C1).putShort((short) (2 << 5 | 28));
        // Glass
        rom.position(FILES + MATERIAL);
        rom.putInt(0x12010101).putShort((short) 0x100).putShort((short) 0x100).putShort((short) 0x100).putShort((short) 0).putInt(0x40);
        rom.putShort(FILES + MATERIAL + 28, (short) 1);

        // A red square with a path that isn't drawn, a green one on its right and a glass one around both
        rom.position(OBJECT);
        object(rom, SCENERY, 10, 3, 50, 0);
        object(rom, PATH, 11, 0, 0, 0);
        object(rom, SCENERY, 12, 0, 2, 1);
        object(rom, SCENERY, 13, 0, 9, 3);
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("rocket", rom, FILES).get(new JSONObject(place));
    }

    private static void assertPixels(Bitmap picture, int width, int... pixels) {
        assertEquals(width, picture.getWidth());
        assertEquals(pixels.length / width, picture.getHeight());
        for (int i = 0; i < pixels.length; i++) assertEquals("pixel " + i, pixels[i], picture.getPixel(i % width, i / width));
    }

    @Test
    public void picturesAreReadInEveryByteOrder() throws Exception {
        byte[] original = rom(), rom = new byte[original.length];
        for (int swap : new int[] {0, 1, 3}) {
            for (int i = 0; i < rom.length; i++) rom[i] = original[i ^ swap];
            assertPixels(get(rom, "{picture: 0}"), 2, BLUE, RED, RED, GREEN); // They're upside down in the game
        }
    }

    @Test
    public void picturesCanBeCutAndPainted() throws Exception {
        assertPixels(get(rom(), "{picture: 0, crop: [1, 0, 1, 2]}"), 1, RED, GREEN);
        assertPixels(get(rom(), "{picture: 1, colour: '#FFD21A'}"), 1, 0xFFFFD21A);
    }

    @Test
    public void repeatsAreUnpacked() throws Exception {
        Bitmap picture = get(rom(), "{picture: 2}");
        assertEquals(16, picture.getWidth());
        for (int x = 0; x < 16; x++) assertEquals(GREEN, picture.getPixel(x, 0));
    }

    @Test
    public void modelsHaveTheirParts() throws Exception {
        Bitmap both = get(rom(), "{model: '3000', turn: 0, tilt: 0}");
        int size = both.getWidth(), middle = size / 2;
        assertEquals(RED, both.getPixel(size / 4, middle));
        assertEquals(GREEN, both.getPixel(size * 3 / 4, middle));
        assertEquals(0, both.getPixel(middle, 2)); // As wide as two squares
        assertEquals(RED, get(rom(), "{model: '3000', turn: 0, tilt: 0, hide: [12]}").getPixel(size * 3 / 4, middle));
        assertEquals(GREEN, get(rom(), "{model: '3000', turn: 0, tilt: 0, move: {'12': [1, -2, 0]}}").getPixel(middle, middle));
    }

    @Test
    public void missingThingsAreNoticed() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: '3000', hide: [10, 12, 13]}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: '100'}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{picture: 9999}"));
    }
}
