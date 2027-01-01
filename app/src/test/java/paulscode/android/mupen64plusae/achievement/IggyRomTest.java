package paulscode.android.mupen64plusae.achievement;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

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

/** Reads pictures, textures, balls and models from a made-up ROM, laid out like the real one */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class IggyRomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF;
    private static final int R = 0xF801, G = 0x07C1, B = 0x003F; // As the game has them
    private static final int FILES = 0x1000, MATERIALS = 0x40, TEXTURES = 0x100;
    private static final int PICTURE = 0, MODEL = 1, TEXTURE = 2, RIGHT_HALF = 579, LEFT_HALF = 596;

    /** Packs bytes as the game does: bits are in pairs of bytes, which are where the first bit of each is needed */
    private static final class Packer {
        final ByteBuffer out = ByteBuffer.allocate(0x1000);
        private int mWord, mUsed = 16;

        void bits(int value, int count) {
            for (int i = 0; i < count; i++) {
                if (mUsed == 16) {
                    mWord = out.position();
                    out.putShort((short) 0);
                    mUsed = 0;
                }
                int at = mWord + mUsed / 8;
                out.put(at, (byte) (out.get(at) | (value >> i & 1) << mUsed % 8));
                mUsed++;
            }
        }

        private static int length(int value) { return 32 - Integer.numberOfLeadingZeros(value); }

        /** Codes for 0, which is a 0, and for numbers as long as this one, which is a 1 */
        void codes(int value) {
            bits(length(value) + 1, 5);
            for (int i = 0; i <= length(value); i++) bits(i == 0 || i == length(value) ? 1 : 0, 4);
        }

        void value(int value) {
            bits(value == 0 ? 0 : 1, 1);
            if (value > 1) bits(value, length(value) - 1);
        }
    }

    /** The end of it is a repeat of what's "back" bytes earlier */
    private static byte[] packed(byte[] data, int back, int repeat) {
        Packer packer = new Packer();
        packer.out.putInt(0x524E4301).putInt(data.length).put(new byte[9]).put((byte) 1);
        packer.bits(0, 2);
        int plain = data.length - repeat;
        packer.codes(plain);
        packer.codes(Math.max(1, back - 1));
        packer.codes(Math.max(1, repeat - 2));
        packer.bits(repeat > 0 ? 2 : 1, 16);
        packer.value(plain);
        packer.out.put(data, 0, plain);
        if (repeat > 0) {
            packer.value(back - 1);
            packer.value(repeat - 2);
            packer.value(0);
        }
        return bytes(packer.out);
    }

    private static byte[] bytes(ByteBuffer buffer) {
        byte[] result = new byte[buffer.position()];
        buffer.rewind();
        buffer.get(result);
        return result;
    }

    /** How many parts, where each is and where the last one ends */
    private static byte[] parts(byte[]... parts) {
        ByteBuffer result = ByteBuffer.allocate(0x1000);
        int at = 8 + parts.length * 4;
        result.putInt(parts.length);
        for (byte[] part : parts) {
            result.putInt(at);
            at += part.length;
        }
        result.putInt(at);
        for (byte[] part : parts) result.put(part);
        return bytes(result);
    }

    private static byte[] shorts(int... values) {
        ByteBuffer result = ByteBuffer.allocate(values.length * 2);
        for (int value : values) result.putShort((short) value);
        return result.array();
    }

    /** 2 x 2 with 4 bits for each pixel, and two frames with their own colours. The bottom row is first. */
    private static byte[] texture(int... colours) {
        byte[] frames = shorts(0, 2, 0, 2, 0x0123, 0x3210), lists = ByteBuffer.allocate(8 + 64).putInt(32).putInt(2).array();
        for (int i = 0; i < 8; i++) ByteBuffer.wrap(lists).putShort(8 + i / 4 * 32 + i % 4 * 2, (short) colours[i % colours.length]);
        return parts(shorts(2, 2), new byte[4], new byte[4], frames, lists);
    }

    /** A square from -100 to 100. Its second pose is lower than it's wide. */
    private static byte[] shape(int material, int left, int right) {
        ByteBuffer poses = ByteBuffer.allocate(0x200).putInt(8 + 4 * 16).putInt(2);
        for (int height : new int[] {100, 50}) {
            poses.putInt(0).putInt(4);
            for (int i = 0; i < 4; i++) {
                boolean onRight = i == 1 || i == 2, high = i > 1;
                poses.putShort((short) (onRight ? right : left)).putShort((short) (high ? height : -height)).putShort((short) 0).putShort((short) 0);
                poses.putShort((short) 0).putShort((short) 0).put((byte) 0).put((byte) 0).put((byte) 127).put((byte) 0);
            }
        }
        return parts(shorts(0, material), shorts(0, 0, 0, 2, 1 << 5 | 2 << 10, 2 << 5 | 3 << 10), bytes(poses));
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x8000);
        rom.putInt(0, 0x80371240);
        rom.putInt(FILES, 4).putInt(FILES + 4 + 8, MATERIALS).putInt(FILES + 4 + 12, TEXTURES);
        // One with the first texture, and a blue one without
        rom.putShort(FILES + MATERIALS + 8 + 2, (short) 1);
        rom.putShort(FILES + MATERIALS + 8 + 16 + 2, (short) -1).putInt(FILES + MATERIALS + 8 + 16 + 8, 0x0000FFFF);

        rom.position(FILES + 0x80); // Two files before the textures
        // 3 x 2 of two tiles, of which one is wider than what's seen. The last pixel is half solid.
        ByteBuffer picture = ByteBuffer.allocate(0x100).putShort((short) 2).putShort((short) 1).putShort((short) 3).putShort((short) 2);
        picture.putInt(2).putInt(2).put(shorts(R, G, G, R)).put((byte) 0xFF).put((byte) 0xFF);
        picture.putInt(2).putInt(2).put(shorts(B, 0, B, 0)).put((byte) 0xF0).put((byte) 0x80);
        rom.put(packed(bytes(picture), 0, 0));
        rom.position(FILES + TEXTURES - 1);
        // Two objects, and one that has nothing
        byte[] model = parts(parts(new byte[4], parts(shape(0, -100, 0))), parts(new byte[4], parts(shape(1, 0, 100))), parts(new byte[4], parts()));
        rom.put(packed(model, 0, 0));
        int files = 2;
        for (; files <= LEFT_HALF; files++) {
            byte[] data = null;
            if (files == TEXTURE) data = texture(R, G, B, R);
            if (files == TEXTURE + 1) data = texture(G);
            if (files == RIGHT_HALF) data = texture(R, R, R, R, B, B, B, B);
            if (files == LEFT_HALF) data = texture(G);
            if (data == null) rom.putInt(0x524E4301);
            else rom.put(packed(data, 2, files == TEXTURE + 1 ? 50 : 0)); // Zeroes at the end
        }
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("iggy", rom, FILES).get(new JSONObject(place));
    }

    private static void assertPixels(Bitmap picture, int width, int... pixels) {
        assertEquals(width, picture.getWidth());
        assertEquals(pixels.length / width, picture.getHeight());
        for (int i = 0; i < pixels.length; i++) assertEquals("pixel " + i, pixels[i], picture.getPixel(i % width, i / width));
    }

    /** The light changes how bright a colour is */
    private static void assertColour(int colour, Bitmap picture, double x, double y) {
        int pixel = picture.getPixel((int) (picture.getWidth() * x), (int) (picture.getHeight() * y));
        assertEquals(255, Color.alpha(pixel));
        int[] parts = {Color.red(pixel), Color.green(pixel), Color.blue(pixel)}, wanted = {Color.red(colour), Color.green(colour), Color.blue(colour)};
        for (int i = 0; i < 3; i++) assertTrue(Integer.toHexString(pixel), wanted[i] > 0 ? parts[i] > 60 : parts[i] == 0);
    }

    @Test
    public void picturesAreReadInEveryByteOrder() throws Exception {
        byte[] original = rom(), rom = new byte[original.length];
        for (int swap : new int[] {0, 1, 3}) {
            for (int i = 0; i < rom.length; i++) rom[i] = original[i ^ swap];
            assertPixels(get(rom, "{picture: 0}"), 3, RED, GREEN, BLUE, GREEN, RED, 0x880000FF);
        }
    }

    @Test
    public void texturesHaveFrames() throws Exception {
        assertPixels(get(rom(), "{texture: 2}"), 2, BLUE, RED, RED, GREEN);
        assertPixels(get(rom(), "{texture: 2, frame: 1}"), 2, GREEN, RED, RED, BLUE);
        assertPixels(get(rom(), "{texture: [2, 2], frame: 1, crop: [1, 0, 1, 4]}"), 1, RED, BLUE, RED, BLUE);
    }

    @Test
    public void repeatsAreUnpacked() throws Exception {
        assertPixels(get(rom(), "{texture: 3}"), 2, GREEN, GREEN, GREEN, GREEN);
    }

    @Test
    public void picturesCanBePaintedAndRound() throws Exception {
        assertPixels(get(rom(), "{texture: 2, tint: '#FF8000'}"), 2, 0xFF000000, RED, RED, 0xFF008000);
        assertPixels(get(rom(), "{texture: [3, 3, 3, 3], round: true, crop: [0, 0, 1, 8]}"), 1, 0, GREEN, GREEN, GREEN, GREEN, GREEN, GREEN, 0);
    }

    @Test
    public void ballsHaveTwoHalves() throws Exception {
        Bitmap ball = get(rom(), "{ball: 0}");
        assertEquals(0, ball.getPixel(2, 2));
        assertColour(GREEN, ball, 0.25, 0.5);
        assertColour(RED, ball, 0.75, 0.5);
        assertColour(BLUE, get(rom(), "{ball: 0, mood: 1}"), 0.75, 0.5);
        assertColour(RED, get(rom(), "{ball: 0, flip: true}"), 0.25, 0.5);
    }

    @Test
    public void modelsHaveEveryObject() throws Exception {
        Bitmap model = get(rom(), "{model: 1}");
        assertColour(GREEN, model, 0.25, 0.5);
        assertColour(BLUE, model, 0.75, 0.5);
        assertEquals(0, get(rom(), "{model: 1, pose: 1}").getPixel(model.getWidth() / 4, model.getHeight() / 8));
        assertColour(BLUE, get(rom(), "{model: 1, hide: [0]}"), 0.5, 0.25);
    }

    @Test
    public void missingThingsAreNoticed() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: 1, hide: [0, 1]}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{ball: 17}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{picture: 4}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{picture: 9999}"));
    }
}
