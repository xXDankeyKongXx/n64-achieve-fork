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
import java.util.Arrays;
import java.util.zip.Deflater;

/** Reads pictures from a made-up ROM, laid out like the real one */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class BanjoKazooieRomTest {
    private static final int FILES_AT = 0x100;
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, CLEAR = 0;

    /** Two frames of 3 x 2: a part of 2 x 2 and one of 1 x 1 at the right, then a single green pixel in a clear one */
    private static byte[] sprite() {
        ByteBuffer file = ByteBuffer.allocate(0x140);
        file.putShort(0, (short) 2).putShort(2, (short) 1).putInt(0x10, 0).putInt(0x14, 0x68);
        frame(file, 0x18, 2);
        file.putShort(0x54, (short) 2).putShort(0x56, (short) 2).put(0x58, (byte) 0x12).put(0x59, (byte) 0x21);
        file.putShort(0x5A, (short) 2).putShort(0x5C, (short) 1).putShort(0x5E, (short) 1).putShort(0x60, (short) 1).put(0x68, (byte) 0x10);
        frame(file, 0x80, 1);
        file.putShort(0xB8, (short) 1).putShort(0xBC, (short) 1).putShort(0xBE, (short) 1).put(0xC0, (byte) 0x20);
        return file.array();
    }

    private static void frame(ByteBuffer file, int at, int parts) {
        file.putShort(at + 4, (short) 3).putShort(at + 6, (short) 2).putShort(at + 8, (short) parts);
        int colours = at + 20 + 7 & ~7;
        file.putShort(colours + 2, (short) 0xF801).putShort(colours + 4, (short) 0x07C1);
    }

    /** Two textures of 2 x 2 */
    private static byte[] model() {
        ByteBuffer file = ByteBuffer.allocate(0x100);
        file.putInt(0, 0xB).putShort(8, (short) 0x38).putShort(0x3C, (short) 2);
        file.putShort(0x44, (short) 1).put(0x48, (byte) 2).put(0x49, (byte) 2);
        file.putInt(0x50, 0x28).putShort(0x54, (short) 4).put(0x58, (byte) 2).put(0x59, (byte) 2);
        file.putShort(0x62, (short) 0xF801).putShort(0x64, (short) 0x07C1).put(0x80, (byte) 0x11).put(0x81, (byte) 0x20);
        file.putShort(0x88, (short) 0x07C1).putShort(0x8A, (short) 0x07C1).putShort(0x8C, (short) 0xF801).putShort(0x8E, (short) 0xF801);
        return file.array();
    }

    private static byte[] pack(byte[] file) {
        Deflater deflater = new Deflater(9, true);
        deflater.setInput(file);
        deflater.finish();
        byte[] out = new byte[0x400];
        int size = deflater.deflate(out, 6, out.length - 6);
        deflater.end();
        ByteBuffer.wrap(out).putShort(0, (short) 0x1172).putInt(2, file.length);
        return Arrays.copyOf(out, 6 + size + 7 & ~7);
    }

    /** Files 0 and 1 as they are, 2 and 3 packed */
    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x1000);
        rom.putInt(0, 0x80371240).putInt(FILES_AT, 5);
        byte[][] files = {sprite(), model(), pack(sprite()), pack(model())};
        int at = 0;
        for (int i = 0; i <= 4; i++) {
            rom.putInt(FILES_AT + 8 + i * 8, at);
            if (i == 4) break;
            rom.putShort(FILES_AT + 12 + i * 8, (short) (i / 2));
            rom.position(FILES_AT + 8 + 5 * 8 + at);
            rom.put(files[i]);
            at += files[i].length;
        }
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("banjo-kazooie", rom, FILES_AT).get(new JSONObject(place));
    }

    private static void assertPixels(Bitmap picture, int width, int... pixels) {
        assertEquals(width, picture.getWidth());
        assertEquals(pixels.length / width, picture.getHeight());
        for (int i = 0; i < pixels.length; i++) assertEquals("pixel " + i, pixels[i], picture.getPixel(i % width, i / width));
    }

    @Test
    public void picturesAreReadInEveryByteOrder() throws Exception {
        for (int swap : new int[] {0, 1, 3}) {
            byte[] original = rom(), rom = new byte[original.length];
            for (int i = 0; i < rom.length; i++) rom[i] = original[i ^ swap];
            for (int packed = 0; packed <= 2; packed += 2) {
                assertPixels(get(rom, "{sprite: '" + packed + "'}"), 3, RED, GREEN, CLEAR, GREEN, RED, RED);
                assertPixels(get(rom, "{sprite: '" + packed + "', frame: 1}"), 3, CLEAR, GREEN, CLEAR, CLEAR, CLEAR, CLEAR);
                String model = "{model: '" + (packed + 1) + "', textures: ";
                assertPixels(get(rom, model + "[0, 1], wide: 2}"), 4, GREEN, CLEAR, RED, RED, RED, RED, GREEN, GREEN);
                assertPixels(get(rom, model + "[1, 0], wide: 1}"), 2, RED, RED, GREEN, GREEN, GREEN, CLEAR, RED, RED);
            }
        }
    }

    @Test
    public void otherThingsAreRefused() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{sprite: '1'}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{sprite: '0', frame: 2}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{sprite: '4'}")); // Only the end of the list
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: '0', textures: [0], wide: 1}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: '1', textures: [2], wide: 1}"));
    }
}
