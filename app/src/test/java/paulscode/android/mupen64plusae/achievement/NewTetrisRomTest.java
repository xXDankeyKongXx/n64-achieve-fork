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

import java.nio.ByteBuffer;

/** Uses a made-up ROM, as the real ones can't be in this repository. RealRomsTest uses those, if there are any. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class NewTetrisRomTest {
    private static final int FILES_AT = 0x1000, PICTURES_AT = FILES_AT + 0x1CB870, FILES = 3;
    private static final int TEXTURE = 0, MODEL = 1, SCENE = 2;
    private static final short RED = (short) 0xF801, GREEN = 0x07C1, BLUE = 0x003F, CLEAR = 0;

    private static void add(ByteBuffer rom, int number, int kind, ByteBuffer file) {
        int offset = number * 0x1000, record = FILES_AT + 8 + number * 16;
        rom.putShort(record, (short) kind).putInt(record + 8, file.capacity()).putInt(record + 12, offset);
        System.arraycopy(file.array(), 0, rom.array(), FILES_AT + 16 + FILES * 16 + offset, file.capacity());
    }

    /** 4 x 4 pixels: the left half is one colour and the right half another */
    private static ByteBuffer texture() {
        ByteBuffer file = ByteBuffer.allocate(16 + 32).putInt(0, 4).putShort(4, (short) 4).putInt(12, 16);
        for (int i = 0; i < 16; i++) file.putShort(16 + i * 2, i % 4 < 2 == (i / 4 % 2 == 0) ? RED : BLUE); // Odd rows are swapped
        return file;
    }

    /** A flat square, then a second piece that uses its points with other places in the texture */
    private static ByteBuffer model() {
        ByteBuffer file = ByteBuffer.allocate(0x200).putInt(4, 2).putInt(12, 0x20).putInt(16, 0x30).putInt(28, 0x100);
        file.putInt(0x20, 0x80).putInt(0x24, 0xA0);
        short[][] points = {{0, 0, 0, 2048}, {10, 0, 2048, 2048}, {10, 10, 2048, 0}, {0, 10, 0, 0}};
        for (int i = 0; i < 4; i++) {
            int at = 0x30 + i * 16;
            file.putShort(at, points[i][0]).putShort(at + 2, points[i][1]).putShort(at + 8, points[i][2]).putShort(at + 10, points[i][3]);
        }
        file.putInt(0x80, 0x01004008).putInt(0x84, 0x0A000000).putInt(0x88, 0x06000204).putInt(0x8C, 0x00000406).putInt(0x90, 0xDF000000);
        file.putInt(0xA0, 0x02140002).putInt(0xA4, 0x00000800).putInt(0xA8, 0x02140004).putInt(0xAC, 0);
        file.putInt(0xB0, 0x05000204).putInt(0xB8, 0xDF000000);
        for (int i = 0; i < 3; i++) file.putFloat(0x104 + i * 4, 1).putFloat(0x118 + i * 4, 1);
        return file;
    }

    /** Part 1 is inside part 0, which is turned a quarter to the side. Part 2 is lower and has no texture. */
    private static ByteBuffer scene() {
        ByteBuffer file = ByteBuffer.allocate(0x140 + 20).putInt(0, 3).putInt(8, 1).putInt(12, 1).putInt(24, 0x40);
        file.putInt(44, 0x100).putInt(48, 0x104).putInt(56, 0x140);
        file.putInt(0x100, MODEL).putInt(0x104, TEXTURE).putInt(0x108, 1);
        for (int part = 0; part < 3; part++) {
            for (int i = 0; i < 3; i++) file.putFloat(0x40 + part * 64 + 40 + i * 4, 1);
        }
        file.put(0x43, (byte) 1).putInt(0x44, 0x108).putFloat(0x50, 90);
        file.putFloat(0x80 + 16, -90);
        file.putFloat(0xC0 + 32, -10);
        file.position(0x140);
        file.put(new byte[] {1, 0, 2, 1, 3, 0, 4, 0, 5, 0, 1, (byte) 0xFF, 2, 2, 5, 0});
        return file;
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x200000).putInt(0, 0x80371240).putInt(FILES_AT, FILES);
        add(rom, TEXTURE, 1, texture());
        add(rom, MODEL, 2, model());
        add(rom, SCENE, 5, scene());
        // Three flat pictures: with a list of colours (packed), its colours, and one without
        rom.putShort(PICTURES_AT, (short) 3).putInt(PICTURES_AT + 2, 0x100).putInt(PICTURES_AT + 6, 0x200).putInt(PICTURES_AT + 10, 0x500);
        int at = PICTURES_AT + 0x100;
        rom.putInt(at, 0x48324F53).putInt(at + 4, 8 + 20 * 20); // The size and a green first pixel, then 399 red ones
        rom.position(at + 8);
        rom.put(new byte[] {17 + 10, 0, 20, 0, 20, 0, 3, 0, 0, 2, 1, 32, 0, (byte) (398 - 33 - 255), 0, 0, 17, 0, 0});
        at = PICTURES_AT + 0x200;
        rom.putInt(at, 0x48324F4E).putInt(at + 4, 512).putShort(at + 10, RED).putShort(at + 12, GREEN);
        at = PICTURES_AT + 0x500;
        rom.putInt(at, 0x48324F4E).putInt(at + 4, 12).putShort(at + 8, (short) 2).putShort(at + 10, (short) 1).putShort(at + 16, BLUE).putShort(at + 18, CLEAR);
        return rom.array();
    }

    private static GameArt art(byte[] rom) {
        return GameArt.open("newTetris", rom, FILES_AT);
    }

    @Test
    public void readsPicturesInEveryByteOrder() throws Exception {
        for (int swap : new int[] {0, 1, 3}) {
            byte[] rom = rom(), swapped = new byte[rom.length];
            for (int i = 0; i < rom.length; i++) swapped[i] = rom[i ^ swap];
            Bitmap picture = art(swapped).get(new JSONObject("{picture: 0}"));
            assertEquals(20, picture.getWidth());
            assertEquals(20, picture.getHeight());
            assertEquals(Color.GREEN, picture.getPixel(0, 0));
            assertEquals(Color.RED, picture.getPixel(1, 0));
            assertEquals(Color.RED, picture.getPixel(19, 19));
        }
        GameArt art = art(rom());
        assertEquals(5, art.get(new JSONObject("{picture: 0, crop: [2, 3, 5, 6]}")).getWidth());
        Bitmap small = art.get(new JSONObject("{picture: 2}"));
        assertEquals(Color.BLUE, small.getPixel(0, 0));
        assertEquals("Nothing there", 0, Color.alpha(small.getPixel(1, 0)));
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{picture: 3}")));
    }

    @Test
    public void readsTextures() throws Exception {
        Bitmap texture = art(rom()).get(new JSONObject("{texture: 0}"));
        for (int y = 0; y < 4; y++) {
            assertEquals(Color.RED, texture.getPixel(1, y));
            assertEquals(Color.BLUE, texture.getPixel(2, y));
        }
    }

    @Test
    public void drawsScenes() throws Exception {
        GameArt art = art(rom());
        Bitmap part = art.get(new JSONObject("{scene: 2, parts: [1]}"));
        assertEquals("Turned there and back", 256, part.getWidth());
        assertEquals(256, part.getHeight());
        assertOnly(Color.RED, part.getPixel(20, 128));
        assertOnly(Color.BLUE, part.getPixel(230, 128));
        Bitmap all = art.get(new JSONObject("{scene: 2}"));
        assertEquals("One on top of the other", 128, all.getWidth());
        assertEquals(256, all.getHeight());
        assertOnly(Color.RED, all.getPixel(10, 60));
        int grey = all.getPixel(10, 200);
        assertEquals("No texture", Color.red(grey), Color.blue(grey));
        assertEquals("From the side", 128, art.get(new JSONObject("{scene: 2, parts: [1], turn: 60}")).getWidth(), 1);
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{scene: 2, parts: [0]}")));
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{scene: 1}")));
    }

    @Test
    public void keepsPointsFromOnePieceToTheNext() throws Exception {
        byte[] rom = rom();
        rom[FILES_AT + 16 + FILES * 16 + SCENE * 0x1000 + 0x140 + 9] = 1; // Draw the second piece, whose corners are all left in the texture
        Bitmap part = art(rom).get(new JSONObject("{scene: 2, parts: [1]}"));
        assertOnly(Color.RED, part.getPixel(250, 200));
        assertEquals("Half of the square", 0, Color.alpha(part.getPixel(20, 20)));
    }

    /** As the light makes colours darker */
    private static void assertOnly(int expected, int colour) {
        assertEquals(255, Color.alpha(colour));
        assertEquals(Color.red(expected) > 0, Color.red(colour) > 0);
        assertEquals(Color.green(expected) > 0, Color.green(colour) > 0);
        assertEquals(Color.blue(expected) > 0, Color.blue(colour) > 0);
    }
}
