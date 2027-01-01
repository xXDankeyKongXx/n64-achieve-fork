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
public class SnowboardKidsRomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF, WHITE = 0xFFFFFFFF;
    private static final int MODELS = 0x1000, MODEL = 0x4C, IN_MEMORY = 0x7FFFF400;
    private static final int SHEET = 0x10000, TILES = 0x10200, THING = 0x10800, MOVES = 0x10C00, RIDER = 0x11000, BOARD = 0x11400;
    private static final int LISTS = 0x12000, PARTS = 0x12100;

    /** Bytes that aren't repeats, as the game packs them */
    private static void pack(ByteBuffer rom, int at, byte[] data) {
        rom.position(at);
        for (byte value : data) rom.put((byte) 0).put(value);
    }

    private static void commands(ByteBuffer rom, int at, int... words) {
        rom.position(at);
        for (int word : words) rom.putInt(word);
    }

    /** Two triangles that face us. Sides are 40 wide, around the middle. */
    private static byte[] square() {
        ByteBuffer corners = ByteBuffer.allocate(64);
        for (int[] p : new int[][] {{-20, -20}, {20, -20}, {20, 20}, {-20, 20}}) {
            corners.putShort((short) p[0]).putShort((short) p[1]).putInt(0).putInt(0).put((byte) 255).put((byte) 255).put((byte) 255).put((byte) 255);
        }
        return corners.array();
    }

    private static int[] plain(int colour) { // Without light, so that colours stay what they are
        return new int[] {0xD9FDFFFF, 0, 0x01004008, 0x02000000, 0xFA000000, colour << 8 | 0xFF, 0x06000204, 0x00000406, 0xDF000000, 0};
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x14000);
        rom.putInt(0, 0x80371240);

        // 2 x 1 with 16 colours, and 4 x 1 with 256, of which three are a repeat
        ByteBuffer sheet = ByteBuffer.allocate(0x200);
        sheet.putInt(0).putInt(2);
        sheet.putInt(0x1F0).putShort((short) 1).putShort((short) 2).putShort((short) 1).putShort((short) 0).putShort((short) 0).putShort((short) 0);
        sheet.putInt(0x1F4).putShort((short) 0).putShort((short) 4).putShort((short) 1).putShort((short) 0).putShort((short) 1).putShort((short) 0);
        sheet.putShort(40 + 4, (short) 0x07C1).putShort(40 + 32 + 2, (short) 0xF801).putShort(40 + 32 + 4, (short) 0x003F);
        sheet.put(0x1F0, (byte) 0x12);
        pack(rom, SHEET, java.util.Arrays.copyOf(sheet.array(), 0x1F4));
        rom.put((byte) 0).put((byte) 2).put((byte) 0x30).put((byte) 1);

        // 2 x 1 tiles of 2 x 2, where the second one is the first one the other way around
        ByteBuffer tiles = ByteBuffer.allocate(0x70);
        tiles.putShort((short) 2).putShort((short) 1).put((byte) 2).put((byte) 2).putShort((short) 0).putShort((short) 0);
        tiles.putShort((short) 0x20).putShort((short) 0x30).putShort((short) 0x50);
        tiles.putShort((short) 1).put((byte) 0).put((byte) 0).putShort((short) 1).put((byte) 0).put((byte) 1);
        tiles.putShort(0x20, (short) 0).putShort(0x22, (short) 1);
        tiles.putShort(0x32, (short) 0xF801).putShort(0x34, (short) 0x003F).put(0x50, (byte) 0x12).put(0x51, (byte) 0x12);
        pack(rom, TILES, tiles.array());

        // Model 1 has a red square and a green one without movements
        commands(rom, THING, plain(0xFF0000));
        commands(rom, THING + 0x28, plain(0x00FF00));
        pack(rom, THING + 0x100, square());
        commands(rom, PARTS, 0, 0x01000000, 0, 0, 0, 0, 0x01000028, 0);
        int about = MODELS + MODEL;
        commands(rom, about + 8, THING, THING + 0x50, THING + 0x100, THING + 0x200, 64, PARTS + IN_MEMORY);
        rom.put(about + 0x20, (byte) 2);

        // Movements: the board (bone 16) is on bone 0, which goes up by 10 and is turned half around. It's 40 away from it.
        ByteBuffer moves = ByteBuffer.allocate(0x80);
        moves.putInt(0x70).putInt(0x60).putInt(0x10);
        moves.putShort(0x10, (short) 2).putShort(0x12, (short) 0).putShort(0x14, (short) 0x30).putShort(0x14 + 32, (short) 0x44);
        moves.position(0x40);
        moves.putShort((short) 4).putShort((short) 2048).putShort((short) 0).putShort((short) 0).putShort((short) 0);
        moves.putShort((short) 0).putShort((short) 2048).putShort((short) 0).putShort((short) 4096).putShort((short) 0);
        moves.putShort(0x54, (short) 0).putShort(0x5C, (short) 1);
        moves.putShort(0x60 + 2, (short) 160).putShort(0x66, (short) 640);
        moves.put(0x70, (byte) 0).put(0x71, (byte) 0xFF).put(0x72, (byte) 16).put(0x73, (byte) 0);
        pack(rom, MOVES, moves.array());

        // Model 0 is a rider with two outfits, blue and green
        commands(rom, RIDER, plain(0x0000FF));
        commands(rom, RIDER + 0x28, plain(0x00FF00));
        pack(rom, RIDER + 0x100, square());
        commands(rom, PARTS + 0x40, 0, 0x01000000, 0, 0);
        commands(rom, LISTS, RIDER, RIDER + 0x28, RIDER + 0x28, RIDER + 0x50);
        commands(rom, LISTS + 0x20, RIDER + 0x100, RIDER + 0x200, 64, RIDER + 0x100, RIDER + 0x200, 64);
        commands(rom, LISTS + 0x40, PARTS + 0x40 + IN_MEMORY, PARTS + 0x40 + IN_MEMORY);
        rom.putInt(MODELS + 0xA924, LISTS + IN_MEMORY).putInt(MODELS + 0xAB94, LISTS + 0x20 + IN_MEMORY).putInt(MODELS + 0xAD14, LISTS + 0x40 + IN_MEMORY);
        rom.put(MODELS + 0x20, (byte) 1);
        commands(rom, MODELS + 0xAD74, MOVES, MOVES + 0x100, 0x80);

        // Board 0 has a texture of 4 x 1 that's all white with one paint and red with the other
        commands(rom, BOARD, 0xD9FDFFFF, 0, 0xD7000002, 0xFFFFFFFF, 0xFD100000, 0x03000000, 0xF0000000, 0x07000000, 0xFD100000, 0x03000020, 0xF3000000, 0x07000000,
                0xF5400200, 0, 0xF2000000, 0x0000C000, 0x01004008, 0x02000000, 0x06000204, 0x00000406, 0xDF000000, 0);
        pack(rom, BOARD + 0x100, square());
        commands(rom, PARTS + 0x60, 0, 0x01000000, 0, 0);
        commands(rom, MODELS + 0xAE94, BOARD, BOARD + 0x58);
        commands(rom, MODELS + 0xAF24, BOARD + 0x100, BOARD + 0x200, 64);
        for (int paint = 0; paint < 2; paint++) {
            ByteBuffer colours = ByteBuffer.allocate(0x28);
            colours.putShort(0, (short) (paint == 0 ? 0xFFFF : 0xF801));
            pack(rom, BOARD + 0x200 + paint * 0x80, colours.array());
            commands(rom, MODELS + 0xAFFC + paint * 12, BOARD + 0x200 + paint * 0x80, BOARD + 0x280 + paint * 0x80, 0x28);
        }
        rom.putInt(MODELS + 0xB0BC, PARTS + 0x60 + IN_MEMORY);

        // Item 1 is the same as model 1's first part
        commands(rom, MODELS - 0x4CC + 24, THING, THING + 0x50, THING + 0x100, THING + 0x200, 64, PARTS + IN_MEMORY);
        return rom.array();
    }

    private static Bitmap get(byte[] rom, String place) throws Exception {
        return GameArt.open("snowboardKids", rom, MODELS).get(new JSONObject(place));
    }

    private static void assertPixels(Bitmap picture, int width, int... pixels) {
        assertEquals(width, picture.getWidth());
        assertEquals(pixels.length / width, picture.getHeight());
        for (int i = 0; i < pixels.length; i++) assertEquals("pixel " + i, pixels[i], picture.getPixel(i % width, i / width));
    }

    private static void assertMiddle(int colour, String place) throws Exception {
        Bitmap picture = get(rom(), place);
        assertEquals(colour, picture.getPixel(picture.getWidth() / 2, picture.getHeight() / 2));
    }

    @Test
    public void picturesAreReadInEveryByteOrder() throws Exception {
        byte[] original = rom(), rom = new byte[original.length];
        for (int swap : new int[] {0, 1, 3}) {
            for (int i = 0; i < rom.length; i++) rom[i] = original[i ^ swap];
            assertPixels(get(rom, "{sheet: '10000', size: '1F8', picture: 0}"), 2, RED, BLUE);
        }
    }

    @Test
    public void repeatsAreUnpacked() throws Exception {
        assertPixels(get(rom(), "{sheet: '10000', size: '1F8', picture: 1}"), 4, GREEN, GREEN, GREEN, GREEN);
        assertPixels(get(rom(), "{sheet: '10000', size: '1F8', picture: 0, crop: [1, 0, 1, 1]}"), 1, BLUE);
    }

    @Test
    public void backgroundsAreMadeOfTiles() throws Exception {
        assertPixels(get(rom(), "{tiles: '10200', size: '70'}"), 4, RED, BLUE, BLUE, RED, RED, BLUE, BLUE, RED);
    }

    @Test
    public void modelsHaveTheirParts() throws Exception {
        assertMiddle(GREEN, "{model: 1}"); // Drawn last
        assertMiddle(RED, "{model: 1, hide: [1]}");
        Bitmap both = get(rom(), "{model: 1, shift: {'1': [40, 0, 0]}}");
        int size = both.getWidth();
        assertEquals(RED, both.getPixel(size / 4, size / 2));
        assertEquals(GREEN, both.getPixel(size * 3 / 4, size / 2));
        assertEquals(0, both.getPixel(size / 2, 2)); // As wide as two squares
    }

    @Test
    public void ridersHaveOutfits() throws Exception {
        assertMiddle(BLUE, "{model: 0}");
        assertMiddle(GREEN, "{model: 0, outfit: 1}");
    }

    @Test
    public void boardsHavePaint() throws Exception {
        assertMiddle(WHITE, "{board: 0}");
        assertMiddle(RED, "{board: 0, paint: 1}");
    }

    @Test
    public void itemsAreByThemselvesOrHeld() throws Exception {
        assertMiddle(RED, "{item: 1}");
        assertMiddle(RED, "{model: 0, item: 1}"); // Drawn last
    }

    @Test
    public void movementsPutOnePartOnAnother() throws Exception {
        for (int time : new int[] {0, 4}) { // The board is on the right, and on the left after half a turn
            Bitmap picture = get(rom(), "{model: 0, rider: 0, board: 0, time: " + time + "}");
            int size = picture.getWidth();
            assertEquals(time == 0 ? BLUE : WHITE, picture.getPixel(size / 4, size / 2));
            assertEquals(time == 0 ? WHITE : BLUE, picture.getPixel(size * 3 / 4, size / 2));
        }
    }

    @Test
    public void missingThingsAreNoticed() {
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: 1, hide: [0, 1]}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{model: 117}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{board: 18}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{item: 19}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{board: 0, paint: 16}"));
        assertThrows(RuntimeException.class, () -> get(rom(), "{sheet: '10000', size: '1F8', picture: 2}"));
    }
}
