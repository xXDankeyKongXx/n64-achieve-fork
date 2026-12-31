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
public class Bomberman64RomTest {
    private static final int FILES_AT = 0x1000;
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, CLEAR = 0;

    /** One file with a 3 x 2 picture of 16 colours and a 2 x 2 one of 256 colours, each followed by its colours */
    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x4000);
        rom.putInt(0, 0x80371240);
        rom.putInt(FILES_AT + 8 + 8, 0x20); // File 1
        rom.position(FILES_AT + 0x2008 + 0x20);
        ByteBuffer file = ByteBuffer.allocate(80);
        file.putInt(0x36340038).putInt(4).putInt(0x02020202);
        file.putInt(0x12).putShort((short) 3).putShort((short) 2).putInt(60);
        file.putInt(0x1A).putInt(3).putInt(68);
        file.putInt(0x15).putShort((short) 2).putShort((short) 2).putInt(64);
        file.putInt(0x1A).putInt(3).putInt(68);
        file.put(new byte[] {0x12, 0x00, 0x01, 0x20}); // Red green clear, clear red green
        file.put(new byte[] {2, 2, 1, 0});
        file.putShort((short) 0).putShort((short) 0xF801).putShort((short) 0x07C1);
        byte[] data = file.array();
        rom.putInt(data.length);
        // Bytes as they are, then the zeros at the end as a copy from before the start of the file
        for (int at = 0; at < 72; at += 8) rom.put((byte) 0xFF).put(data, at, 8);
        rom.put((byte) 0b011).put(data, 72, 2).put((byte) 100).put((byte) 3);
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("bomberman-64", rom, FILES_AT).get(new JSONObject(place));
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
            assertPixels(get(rom, "{file: 1, part: 0}"), 3, RED, GREEN, CLEAR, CLEAR, RED, GREEN);
            assertPixels(get(rom, "{file: 1, part: 2}"), 2, GREEN, GREEN, RED, CLEAR);
            assertPixels(get(rom, "{file: 1, part: 0, crop: [1, 1, 2, 1]}"), 2, RED, GREEN);
            assertPixels(get(rom, "{file: 1, part: 2, flip: true}"), 2, RED, CLEAR, GREEN, GREEN);
        }
    }

    @Test
    public void otherThingsAreRefused() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{file: 1, part: 1}")); // Colours
        assertThrows(RuntimeException.class, () -> get(rom(), "{file: 0, part: 0}")); // Not there
    }
}
