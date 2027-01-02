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
public class ChameleonTwistRomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF, WHITE = 0xFFFFFFFF;
    private static final int FILES = 0x9000, SPRITES = FILES - 0x8D58, PICTURES = 0xB000, BODY = 0xC000, MOVES = 0xD000, LAND = 0xE000;

    private static void file(ByteBuffer rom, int number, int start, int end, int address) {
        rom.putInt(FILES + number * 20 + 4, start).putInt(FILES + number * 20 + 8, end).putInt(FILES + number * 20 + 12, address);
    }

    private static void matrix(ByteBuffer rom, int at, int size, int right) {
        for (int i = 0; i < 3; i++) rom.putShort(at + i * 10, (short) size);
        rom.putShort(at + 24, (short) right).putShort(at + 30, (short) 1);
    }

    private static void commands(ByteBuffer rom, int at, int... commands) {
        for (int i = 0; i < commands.length; i++) rom.putInt(at + i * 4, commands[i]);
    }

    private static void corners(ByteBuffer rom, int at) {
        int[][] corners = {{-64, 64, 0, 0}, {64, 64, 64, 0}, {64, -64, 64, 64}, {-64, -64, 0, 64}};
        for (int i = 0; i < 4; i++) {
            rom.putShort(at + i * 16, (short) corners[i][0]).putShort(at + i * 16 + 2, (short) corners[i][1]);
            rom.putShort(at + i * 16 + 8, (short) corners[i][2]).putShort(at + i * 16 + 10, (short) corners[i][3]).put(at + i * 16 + 14, (byte) 127);
        }
    }

    private static ByteBuffer rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x10000);
        rom.putInt(0, 0x80371240);
        file(rom, 1, MOVES, MOVES + 0x1000, 0x01000000);
        file(rom, 2, PICTURES - 0x100, PICTURES, 0x02000000);
        file(rom, 3, BODY, BODY + 0x1000, 0x08000000);

        // Picture 1 has two frames of 2 by 2, next to each other, and picture 2 is white
        int about = SPRITES + 0x78;
        rom.putInt(about + 4, 0x0E000000).putInt(about + 8, 0x0E000100).putInt(about + 12, 5).put(about + 0x15, (byte) 2).put(about + 0x16, (byte) 1);
        rom.putShort(about + 0x1A, (short) 2).putShort(about + 0x1C, (short) 2);
        rom.putInt(PICTURES, 0x01020303).putInt(PICTURES + 4, 0x02010300);
        rom.putShort(PICTURES + 0x102, (short) 0xF801).putShort(PICTURES + 0x104, (short) 0x07C1).putShort(PICTURES + 0x106, (short) 0x003F);
        about += 0x78;
        rom.putInt(about + 4, 0x0E000200).putInt(about + 12, 2).put(about + 0x15, (byte) 1).put(about + 0x16, (byte) 1);
        rom.putShort(about + 0x1A, (short) 2).putShort(about + 0x1C, (short) 1);
        rom.putShort(PICTURES + 0x200, (short) 0xFFF0);

        // A model with two parts: a square with a texture, and the same one in the light's colour
        corners(rom, BODY + 0x100);
        commands(rom, BODY, 0x01040040, 0x08000F00, 0x06000000, 0x08000200, 0x06000000, 0x08000300, 0xBD000000, 0, 0xB8000000, 0);
        commands(rom, BODY + 0x200, 0x01040040, 0x801251E0, 0xB7000000, 0x20000, 0x03860010, 0x08000400, 0xBB000001, 0xFFFFFFFF, 0xFD100000, 0x08000500,
                0xF0000000, 0, 0xFD480001, 0x08000600, 0xF4000000, 0, 0xF5480200, 0x00000000, 0xF2000000, 0x00004004,
                0x04001040, 0x08000100, 0xB1000204, 0x00000406, 0xBD000000, 0, 0xB8000000, 0);
        commands(rom, BODY + 0x300, 0x01040040, 0x80125220, 0xBB000000, 0, 0x03860010, 0x08000408, 0x04001040, 0x08000100,
                0xBF000000, 0x00000204, 0xBF000000, 0x00000406, 0xBD000000, 0, 0xB8000000, 0);
        rom.putInt(BODY + 0x400, 0xFFFFFF00).putInt(BODY + 0x408, 0x0000FF00);
        rom.putShort(BODY + 0x502, (short) 0xF801).putShort(BODY + 0x504, (short) 0x07C1);
        rom.putShort(BODY + 0x600, (short) 0x0102).putShort(BODY + 0x608, (short) 0x0201);
        matrix(rom, BODY + 0xF00, 1, 0);
        // At first both are next to each other, and then the second is farther away
        rom.putInt(MOVES, 2).putInt(MOVES + 4, 2);
        matrix(rom, MOVES + 8, 1, 0);
        matrix(rom, MOVES + 72, 1, 128);
        matrix(rom, MOVES + 136, 1, 0);
        matrix(rom, MOVES + 200, 1, 384);

        // A land has a model of its own
        corners(rom, LAND + 0x100);
        rom.putInt(LAND + 0x200, 0x00FF0000);
        commands(rom, LAND, 0xB7000000, 0x20000, 0x03860010, 0x03000200, 0x04001040, 0x03000100, 0xB1000204, 0x00000406, 0xB8000000, 0);
        return rom;
    }

    private static Bitmap get(String place) throws Exception {
        return new ChameleonTwistRom(rom().array(), FILES).get(new JSONObject(place));
    }

    private static void assertColour(int expected, int actual) { // Light makes it somewhat darker or lighter
        for (int shift = 0; shift < 32; shift += 8) assertEquals(Integer.toHexString(actual), expected >>> shift & 0xFF, actual >>> shift & 0xFF, 20);
    }

    @Test
    public void framesAreNextToEachOther() throws Exception {
        Bitmap second = get("{\"sprite\": 1, \"frame\": 1}");
        assertEquals(2, second.getWidth());
        assertEquals(2, second.getHeight());
        assertEquals(BLUE, second.getPixel(0, 0));
        assertEquals(BLUE, second.getPixel(0, 1));
        assertEquals(0, second.getPixel(1, 1) >>> 24);
        Bitmap both = get("{\"sprite\": 1, \"wide\": 2}");
        assertEquals(4, both.getWidth());
        assertEquals(RED, both.getPixel(0, 0));
        assertEquals(GREEN, both.getPixel(0, 1));
        assertEquals(BLUE, both.getPixel(3, 0));
    }

    @Test
    public void whitePicturesCanHaveAColour() throws Exception {
        assertEquals(WHITE, get("{\"sprite\": 2}").getPixel(0, 0));
        assertEquals(0xFF804020, get("{\"sprite\": 2, \"tint\": \"804020\"}").getPixel(0, 0));
        assertEquals(0, get("{\"sprite\": 2}").getPixel(1, 0) >>> 24);
    }

    @Test
    public void partsAreWhereTheMovementPutsThem() throws Exception {
        Bitmap model = get("{\"model\": \"8000000\", \"pose\": \"1000008\"}");
        int side = model.getWidth(), middle = side / 2;
        assertColour(RED, model.getPixel(side / 8, middle - side / 8));
        assertColour(GREEN, model.getPixel(side * 3 / 8, middle - side / 8));
        assertColour(GREEN, model.getPixel(side / 8, middle + side / 8));
        assertColour(BLUE, model.getPixel(side * 3 / 4, middle));
        Bitmap later = get("{\"model\": \"8000000\", \"pose\": \"1000008\", \"time\": 1}");
        assertEquals(0, later.getPixel(side / 2, middle));
        assertColour(BLUE, later.getPixel(side * 7 / 8, middle));
    }

    @Test
    public void partsCanBeHidden() throws Exception {
        Bitmap model = get("{\"model\": \"8000000\", \"pose\": \"1000008\", \"hide\": [0]}");
        assertColour(BLUE, model.getPixel(20, 20));
    }

    @Test
    public void texturesCanBeSwapped() throws Exception {
        Bitmap model = get("{\"model\": \"8000000\", \"pose\": \"1000008\", \"hide\": [1], \"swap\": {\"8000600\": 1}}");
        int side = model.getWidth();
        assertColour(RED, model.getPixel(side / 4, side / 4));
        assertColour(GREEN, model.getPixel(side * 3 / 4, side / 4));
    }

    @Test
    public void landsHaveTheirOwnModels() throws Exception {
        Bitmap model = get("{\"land\": \"E000\", \"model\": \"3000000\"}");
        assertColour(GREEN, model.getPixel(model.getWidth() / 2, model.getHeight() / 2));
    }

    @Test
    public void wrongPlacesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> get("{\"model\": \"3000000\"}")); // No land
        assertThrows(IllegalArgumentException.class, () -> get("{\"sprite\": 230}"));
    }
}
