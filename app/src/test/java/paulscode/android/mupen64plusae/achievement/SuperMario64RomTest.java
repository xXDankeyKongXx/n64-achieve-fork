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
public class SuperMario64RomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF;
    private static final int PLAIN = 0x100, GREY = 0x140, LAYOUT = 0x1000, LISTS = 0x2000, SKY = 0x30000, POSES = 0x4EC000;
    private static final String MODEL = "model: '05000000', files: {'5': '1000', '6': '2000'}, turn: 0, tilt: 0";

    /** A square of one colour without light, whose corners are at places from -100 to 100 */
    private static void square(ByteBuffer rom, int at, int colour) {
        int points = at + 0x40;
        rom.position(at);
        rom.putInt(0xB6000000).putInt(0x20000).putInt(0xFC000000).putInt(4 << 15);
        rom.putInt(0x04300040).putInt(0x06000000 | points - LISTS);
        rom.putInt(0xBF000000).putInt(10 << 8 | 20).putInt(0xBF000000).putInt(20 << 8 | 30);
        rom.putInt(0xB8000000).putInt(0);
        rom.position(points);
        for (int i = 0; i < 4; i++) {
            rom.putShort((short) (i == 0 || i == 3 ? -100 : 100)).putShort((short) (i < 2 ? -100 : 100)).putShort((short) 0);
            rom.putShort((short) 0).putInt(0).putInt(colour);
        }
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x500000);
        rom.putInt(0, 0x80371240);
        rom.position(PLAIN);
        for (int colour : new int[] {0xF801, 0x07C1, 0x003F, 0xF801, 0x07C1, 0x07C1, 0x003F, 0x003F}) rom.putShort((short) colour);
        rom.putShort(GREY, (short) 0x80FF).put(GREY + 2, (byte) 0xF8);

        // A choice of red or green, then a blue square that the pose moves
        rom.position(LAYOUT);
        rom.putInt(0x20000000).putInt(0x04000000); // The start, and its parts
        rom.putInt(0x0E000000).putInt(0x80001234).putInt(0x04000000);
        rom.putInt(0x15010000).putInt(0x06000000).putInt(0x15010000).putInt(0x06000100).putInt(0x05000000);
        rom.putInt(0x02010000).putInt(0x05000100); // Goes on somewhere else, and comes back
        rom.putInt(0x05000000).putInt(0x01000000);
        rom.position(LAYOUT + 0x100);
        rom.putInt(0x13010000).putInt(0).putInt(0x06000200).putInt(0x03000000);
        square(rom, LISTS, 0xFF0000FF);
        square(rom, LISTS + 0x100, 0x00FF00FF);
        square(rom, LISTS + 0x200, 0x0000FFFF);

        // Two of Mario's poses, one 200 to the right and one 200 up at its second moment
        for (int i = 0; i < 2; i++) {
            int at = POSES + 0x100 + i * 0x100;
            rom.putInt(POSES + 8 + i * 8, at - POSES).putInt(POSES + 12 + i * 8, 0x100);
            rom.putInt(at + 12, 0x40).putInt(at + 16, 0x20);
            rom.putShort(at + 0x40, (short) 0).putShort(at + 0x42, (short) 0).putShort(at + 0x44, (short) 200);
            for (int number = 0; number < 6; number++) rom.putShort(at + 0x20 + number * 4, (short) 1);
            rom.putShort(at + 0x20 + i * 4, (short) 2).putShort(at + 0x22 + i * 4, (short) 1);
        }

        // A sky that uses its first small picture everywhere but once, packed without any repeats
        int size = 2 * 2048 + 320, bits = (size + 31) / 32 * 4;
        rom.position(SKY);
        rom.putInt(0x4D494F30).putInt(size).putInt(16 + bits).putInt(16 + bits);
        for (int i = 0; i < bits; i++) rom.put((byte) 0xFF);
        for (int i = 0; i < 2048; i++) rom.putShort((short) (i < 1024 ? 0xF801 : 0x07C1));
        for (int i = 0; i < 80; i++) rom.putInt(0x0A000000 | (i == 11 ? 2048 : 0));
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("superMario64", rom, 0).get(new JSONObject(place));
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
            assertPixels(get(rom, "{at: '100', size: [2, 2]}"), 2, RED, GREEN, BLUE, RED);
        }
    }

    @Test
    public void picturesCanBeCutAndTiled() throws Exception {
        byte[] rom = rom();
        assertPixels(get(rom, "{at: '100', size: [2, 2], crop: [1, 0, 1, 2]}"), 1, GREEN, RED);
        assertPixels(get(rom, "{at: '100', size: [4, 2], tile: [2, 2]}"), 4, RED, GREEN, GREEN, GREEN, BLUE, RED, BLUE, BLUE);
        assertPixels(get(rom, "{at: '140', size: [1, 1], type: 'ia16'}"), 1, 0xFF808080);
        assertEquals(0x88, get(rom, "{at: '142', size: [1, 1], type: 'ia8'}").getPixel(0, 0) >>> 24);
    }

    @Test
    public void skiesUseTheirList() throws Exception {
        Bitmap sky = get(rom(), "{sky: '30000'}");
        assertEquals(248, sky.getWidth());
        assertEquals(RED, sky.getPixel(0, 0));
        assertEquals(RED, sky.getPixel(30, 31));
        assertEquals(GREEN, sky.getPixel(31, 31));
        assertEquals(GREEN, sky.getPixel(61, 61));
        assertEquals(RED, sky.getPixel(62, 61));
    }

    @Test
    public void modelsShowTheChosenPartInThePose() throws Exception {
        byte[] rom = rom();
        Bitmap still = get(rom, "{" + MODEL + "}"); // The blue one is on top
        assertEquals(BLUE, still.getPixel(still.getWidth() / 2, still.getHeight() / 2));
        Bitmap right = get(rom, "{" + MODEL + ", pose: 0, time: 1}");
        int size = right.getWidth(), middle = size / 2;
        assertEquals(RED, right.getPixel(size / 4, middle));
        assertEquals(BLUE, right.getPixel(size * 3 / 4, middle));
        Bitmap other = get(rom, "{" + MODEL + ", pose: 1, time: 9, show: {'80001234': 1}}"); // It stays at its last moment
        assertEquals(GREEN, other.getPixel(middle, size * 3 / 4));
        assertEquals(BLUE, other.getPixel(middle, size / 4));
    }

    @Test
    public void missingFilesAreNoticed() {
        assertThrows(IllegalArgumentException.class, () -> get(rom(), "{model: '05000000', files: {'5': '1000'}}"));
    }
}
