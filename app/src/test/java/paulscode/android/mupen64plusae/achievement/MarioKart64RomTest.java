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
public class MarioKart64RomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF, BLACK = 0xFF000000, CLEAR = 0;
    private static final int PLAIN = 0x100, COLOURS = 0x200, NUMBERS = 0x500, PACKED = 0x600, WHEELS = 0x700, DARK = 0x800;

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x4000);
        rom.putInt(0, 0x80371240);
        rom.position(PLAIN);
        for (int colour : new int[] {0xF801, 0x07C1, 0x003F, 0}) rom.putShort((short) colour);
        rom.putShort(COLOURS + 2, (short) 0xF801).putShort(COLOURS + 4, (short) 0x07C1);
        rom.putShort(COLOURS + 193 * 2, (short) 0xF801);
        rom.putShort(WHEELS + 2, (short) 0x003F);
        rom.position(NUMBERS);
        rom.put(new byte[] {1, 2, 0, (byte) 193});
        // Two bytes as they are, then four repeats of them, then two more bytes
        rom.position(PACKED);
        rom.putInt(0x4D494F30).putInt(8).putInt(20).putInt(22).putInt(0b11011 << 27).putShort((short) (1 << 12 | 1));
        rom.put(new byte[] {(byte) 0xF8, 1, 7, (byte) 0xC1});
        rom.position(DARK); // A black square with a green middle, a black dot in it, and a hole in the edge
        for (int i = 0; i < 25; i++) {
            int x = i % 5, y = i / 5;
            rom.putShort((short) (x == 0 || y == 0 || x == 4 || y == 4 || i == 12 ? 1 : 0x07C1));
        }
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("marioKart64", rom, 0).get(new JSONObject(place));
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
            assertPixels(get(rom, "{at: '100', size: [2, 2]}"), 2, RED, GREEN, BLUE, CLEAR);
            assertPixels(get(rom, "{at: '500', size: [2, 2], colours: {at: '200'}}"), 2, RED, GREEN, CLEAR, RED);
            assertPixels(get(rom, "{at: '500', size: [2, 2], colours: {at: '200'}, wheels: '700'}"), 2, RED, GREEN, CLEAR, BLUE);
            assertPixels(get(rom, "{at: '600', size: [2, 2]}"), 2, RED, RED, RED, GREEN);
            assertPixels(get(rom, "{at: '600', in: '4', size: [2, 1]}"), 2, RED, GREEN);
        }
    }

    @Test
    public void partsAreCutOutAndTurned() throws Exception {
        assertPixels(get(rom(), "{at: '100', size: [2, 2], crop: [1, 0, 1, 2]}"), 1, GREEN, CLEAR);
        assertPixels(get(rom(), "{at: '100', size: [2, 2], mirror: true}"), 2, GREEN, RED, CLEAR, BLUE);
        Bitmap cut = get(rom(), "{at: '800', size: [5, 5], cut: true}");
        assertEquals(CLEAR, cut.getPixel(0, 0));
        assertEquals(CLEAR, cut.getPixel(4, 3));
        assertEquals(GREEN, cut.getPixel(1, 1));
        assertEquals("Not reached from the edge", BLACK, cut.getPixel(2, 2));
    }

    @Test
    public void otherThingsAreRefused() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{at: '7FFFF0', size: [2, 2]}"));
    }
}
