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

/** Reads pictures from a made-up ROM, laid out like the real one */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class SmashBrosRomTest {
    private static final int FILES_AT = 0x1000, DATA_AT = FILES_AT + 2133 * 12;
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, CLEAR = 0;

    /** A picture of 3 x 4 made of four tiles of 2 rows, 2 and 1 wide */
    private static byte[] file() {
        ByteBuffer file = ByteBuffer.allocate(0x100);
        file.putShort(0x04, (short) 3).putShort(0x06, (short) 4).putFloat(0x08, 1).putShort(0x14, (short) 0x200);
        file.putInt(0x20, 0x00110000 | 0x44 / 4).putShort(0x28, (short) 4).putShort(0x2C, (short) 2);
        file.put(0x30, (byte) 2).put(0x31, (byte) 0).putInt(0x34, 0xFFFF0000 | 0x50 / 4);
        file.putShort(0x44, (short) 0).putShort(0x46, (short) 0xF801).putShort(0x48, (short) 0x07C1); // Clear, red, green
        for (int tile = 0; tile < 4; tile++) {
            int at = 0x50 + tile * 16;
            file.putShort(at, (short) (tile % 2 == 0 ? 2 : 1)).putShort(at + 2, (short) 16);
            file.putInt(at + 8, (0xA0 + tile * 16) / 4).putShort(at + 12, (short) 3); // One row more than is used
        }
        // Rows of 8 bytes, and every other one has its halves swapped
        file.put(0xA0, (byte) 0x12).put(0xAC, (byte) 0x21).put(0xB0, (byte) 0x00).put(0xBC, (byte) 0x10);
        file.put(0xC0, (byte) 0x11).put(0xCC, (byte) 0x22).put(0xD0, (byte) 0x20).put(0xDC, (byte) 0x00);
        return file.array();
    }

    /** File 1 as it is, file 2 packed */
    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x8000);
        rom.putInt(0, 0x80371240);
        byte[] file = file();
        rom.putInt(FILES_AT + 12, 0).putShort(FILES_AT + 12 + 10, (short) (file.length / 4));
        rom.putInt(FILES_AT + 24, 0x80000000 | file.length);
        rom.position(DATA_AT);
        rom.put(file).putInt(0x76706B30).putInt(file.length);
        StringBuilder bits = new StringBuilder("00000000");
        bits.append("0").append(bits(1, 8)).append("0").append(bits(6, 8)).append("1").append("1"); // Distances of 1 or 6 bits
        bits.append("0").append(bits(3, 8)).append("1"); // Lengths of 3 bits
        for (int at = 0; at < file.length; ) {
            int same = 0;
            while (at > 0 && same < 7 && at + same < file.length && file[at + same] == file[at - 1]) same++;
            if (same > 2) {
                // The previous byte again, or the one 1 byte back written the long way
                bits.append("1").append(at % 2 == 0 ? "0" + "1" : "1" + bits(1, 6)).append(bits(same, 3));
                at += same;
            } else {
                bits.append("0").append(bits(file[at++] & 0xFF, 8));
            }
        }
        while (bits.length() % 8 != 0) bits.append("0");
        for (int i = 0; i < bits.length(); i += 8) rom.put((byte) Integer.parseInt(bits.substring(i, i + 8), 2));
        return rom.array();
    }

    private static String bits(int value, int count) {
        return String.format("%" + count + "s", Integer.toBinaryString(value)).replace(' ', '0');
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("super-smash-bros", rom, FILES_AT).get(new JSONObject(place));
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
            for (int file = 1; file <= 2; file++) {
                assertPixels(get(rom, "{file: " + file + ", sprite: '0'}"), 3,
                        RED, GREEN, CLEAR, GREEN, RED, RED, RED, RED, GREEN, GREEN, GREEN, CLEAR);
            }
            assertPixels(get(rom, "{file: 2, sprite: '0', crop: [1, 0, 2, 1]}"), 2, GREEN, CLEAR);
            assertPixels(get(rom, "{file: 1, sprite: '0', below: 2, crop: [0, 3, 2, 2]}"), 2, GREEN, GREEN, RED, GREEN);
            assertPixels(get(rom, "{file: 2, texture: 'AC', colours: '44', width: 2, height: 1}"), 2, GREEN, RED);
            assertPixels(get(rom, "{file: 1, texture: 'C0', colours: '44', width: 1, height: 2}"), 1, RED, RED);
        }
    }

    @Test
    public void otherThingsAreRefused() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{file: 1, sprite: '50'}")); // Tiles
        assertThrows(RuntimeException.class, () -> get(rom(), "{file: 2132, sprite: '0'}")); // Not there
    }
}
