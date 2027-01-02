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
public class TonicTroubleRomTest {
    private static final int RED = 0xFFFF0000, GREEN = 0xFF00FF00, BLUE = 0xFF0000FF;
    private static final int LIST = 0x1000, CORNERS = 0x2000, TRIANGLES = 0x2100, PALETTE = 0x2200, PICTURES = 0x499224, NOT_PACKED_BEFORE = 4;
    private static final int COLOURS = PICTURES + 0x100, MASK = PICTURES + 0x200, NUMBERS = PICTURES + 0x300, BIG = PICTURES + 0x400;
    /** Not turned, and in the middle */
    private static final String THERE = " 1000 0 0 0 1000 0 0 0 1000 0 0 0";

    /** Two triangles that face us, as the game's third number is up and its second one is how far it is. Sides are 2 wide. */
    private static ByteBuffer rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x49A000);
        rom.putInt(0, 0x80371240);
        int[][] corners = {{-64, 64, 0, 0}, {64, 64, 64, 0}, {64, -64, 64, 64}, {-64, -64, 0, 64}};
        for (int i = 0; i < 4; i++) {
            int at = CORNERS + i * 16;
            rom.putShort(at, (short) corners[i][0]).putShort(at + 4, (short) corners[i][1]);
            rom.putShort(at + 8, (short) corners[i][2]).putShort(at + 10, (short) corners[i][3]).put(at + 13, (byte) -127);
        }
        rom.putInt(TRIANGLES, 0x01004008).putInt(TRIANGLES + 4, 0x06000000).putInt(TRIANGLES + 8, 0x06000204).putInt(TRIANGLES + 12, 0x00000406);
        rom.putInt(TRIANGLES + 16, 0xDF000000);
        rom.putShort(PALETTE + 2, (short) 0xF801).putShort(PALETTE + 4, (short) 0x07C1).putShort(PALETTE + 6, (short) 0x003F);

        // 0 has the colours red and blue, packed with a repeat. 1 is what hides every second one.
        rom.putInt(LIST, 0x40000100);
        rom.putInt(COLOURS, 0x59617930).putInt(COLOURS + 4, 8).putInt(COLOURS + 8, 20).putInt(COLOURS + 12, 22);
        rom.put(COLOURS + 16, (byte) 0xF0).putShort(COLOURS + 20, (short) 0x2003).putInt(COLOURS + 22, 0xF801003F);
        rom.putInt(LIST + 4, 0x00000200).putShort(MASK - NOT_PACKED_BEFORE, (short) 0xF0F0);
        // 2 has numbers of 16 colours and 3 of 256
        rom.putInt(LIST + 8, 0x00000300).put(NUMBERS - NOT_PACKED_BEFORE, (byte) 0x12).put(NUMBERS - NOT_PACKED_BEFORE + 1, (byte) 0x31);
        rom.putInt(LIST + 12, 0x00000400).putInt(BIG - NOT_PACKED_BEFORE, 0x03020101);
        return rom;
    }

    private static Bitmap get(String place) throws Exception {
        return new TonicTroubleRom(rom().array(), LIST).get(new JSONObject(place));
    }

    private static Bitmap model(String cover, String where, String more) throws Exception {
        return get("{\"tilt\": 0, " + more + "\"parts\": [\"2000 4 2100 " + cover + where + "\"]}");
    }

    private static void assertColour(int expected, int actual) { // Light makes it somewhat darker or lighter
        for (int shift = 0; shift < 32; shift += 8) assertEquals(Integer.toHexString(actual), expected >>> shift & 0xFF, actual >>> shift & 0xFF, 20);
    }

    @Test
    public void picturesHaveAMask() throws Exception {
        Bitmap picture = get("{\"picture\": \"0\", \"mask\": \"1\", \"width\": 2, \"height\": 1}");
        assertEquals(2, picture.getWidth());
        assertEquals(RED, picture.getPixel(0, 0));
        assertEquals(0, picture.getPixel(1, 0) >>> 24);
    }

    @Test
    public void repeatsAreUnpacked() throws Exception {
        Bitmap picture = get("{\"picture\": \"0\", \"mask\": \"1\", \"width\": 4, \"height\": 1}");
        assertEquals(RED, picture.getPixel(2, 0)); // The third is the first one again
    }

    @Test
    public void partsHaveAColour() throws Exception {
        Bitmap model = model("00FF00", THERE, "");
        assertColour(GREEN, model.getPixel(model.getWidth() / 2, model.getHeight() / 2));
        assertColour(GREEN, model.getPixel(10, 10));
    }

    @Test
    public void partsHaveATexture() throws Exception {
        for (String cover : new String[] {"b:2:2200:2:2", "c:3:2200:2:2"}) {
            Bitmap model = model(cover, THERE, "");
            int side = model.getWidth(), a = side / 4, b = side * 3 / 4;
            boolean small = cover.startsWith("b");
            assertColour(small ? RED : BLUE, model.getPixel(a, a));
            assertColour(GREEN, model.getPixel(b, a));
            assertColour(small ? BLUE : RED, model.getPixel(a, b));
            assertColour(RED, model.getPixel(b, b));
        }
    }

    @Test
    public void masksMakeHoles() throws Exception {
        Bitmap model = model("r:0:1:2:1", THERE, "");
        assertColour(RED, model.getPixel(model.getWidth() / 4, 100));
        assertEquals(0, model.getPixel(model.getWidth() * 3 / 4, 100));
    }

    @Test
    public void partsAreTurnedAndMoved() throws Exception {
        // Another part half as big to the right of the first one, both seen from the front
        Bitmap model = get("{\"tilt\": 0, \"parts\": [\"2000 4 2100 FF0000" + THERE + "\", \"2000 4 2100 0000FF 500 0 0 0 500 0 0 0 500 300 0 0\"]}");
        int side = model.getWidth(), middle = side / 2;
        assertColour(RED, model.getPixel(side / 4, middle));
        assertColour(BLUE, model.getPixel(side - 20, middle));
        assertEquals(0, model.getPixel(side - 20, middle - side / 5));
        // From the side, they're too thin to see
        Bitmap side90 = get("{\"tilt\": 0, \"turn\": 90, \"parts\": [\"2000 4 2100 FF0000" + THERE + "\"]}");
        assertEquals(0, side90.getPixel(side / 4, middle));
    }

    @Test
    public void wrongPlacesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> get("{\"parts\": [\"2000 4 2200 00FF00" + THERE + "\"]}")); // Not triangles
        assertThrows(IllegalArgumentException.class, () -> get("{\"picture\": \"0\", \"mask\": \"1\", \"width\": 20, \"height\": 20}")); // Too big
    }
}
