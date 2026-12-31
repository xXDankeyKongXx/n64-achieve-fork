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
import java.nio.ByteOrder;

/** Uses a made-up ROM, as the real ones can't be in this repository. RealRomsTest uses those, if there are any. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class GloverRomTest {
    private static final int FILES_AT = 0x1000;
    private static final short RED = (short) 0xF801, GREEN = 0x07C1, CLEAR = 0;

    /** Packs zeroes as repeats and everything else as it is */
    private static void pack(ByteBuffer rom, ByteBuffer data) {
        byte[] file = data.array();
        rom.putInt(0x464C4132).put(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(file.length).array());
        int flagsAt = 0, count = 8;
        for (int i = 0; i <= file.length; count++) {
            if (count == 8) {
                flagsAt = rom.position();
                rom.put((byte) 0);
                count = 0;
            }
            int zeroes = 0;
            while (zeroes < 17 && i + zeroes < file.length && file[i + zeroes] == 0) zeroes++;
            boolean repeat = i > 0 && file[i - 1] == 0 && zeroes >= 3;
            if (repeat || i == file.length) rom.put(flagsAt, (byte) (rom.get(flagsAt) | 0x80 >> count));
            if (i == file.length) {
                rom.put((byte) 0);
                break;
            } else if (repeat) {
                rom.put((byte) (zeroes - 2)).put((byte) 1);
                i += zeroes;
            } else {
                rom.put(file[i++]);
            }
        }
        rom.position(rom.position() + 63 & ~63);
    }

    private static ByteBuffer pictures() {
        ByteBuffer data = ByteBuffer.allocate(4 + 0x24 + 8 + 0x24 + 2 + 32 + 2);
        data.putInt(2);
        data.putInt(0xAABBCCDD).position(4); // 2 x 2, 16 bits
        data.putShort(4 + 0xC, (short) 2).putShort(4 + 0xE, (short) 2).putInt(4 + 0x14, 0x2C).putShort(4 + 0x1A, (short) 2).putInt(4 + 0x1C, 0x24);
        data.putShort(4 + 0x24, RED).putShort(4 + 0x26, GREEN).putShort(4 + 0x28, CLEAR).putShort(4 + 0x2A, RED);
        int second = 4 + 0x2C; // 2 x 2, 16 colours
        data.putInt(second, 0x11).putShort(second + 0xC, (short) 2).putShort(second + 0xE, (short) 2).putInt(second + 0x14, 0x46);
        data.putInt(second + 0x1C, 0x24).putInt(second + 0x20, 0x26).putShort(second + 0x24, (short) 0x1221);
        data.putShort(second + 0x26 + 2, GREEN).putShort(second + 0x26 + 4, RED);
        return data;
    }

    /** A blue square drawn with commands, with a smaller one with picture 11 in front of it, which moves to the right at 10 */
    private static ByteBuffer models() {
        ByteBuffer data = ByteBuffer.allocate(0x400);
        data.putInt(0, 0x92345678).putInt(4, 0x20);
        data.putInt(0x20 + 0xC, 0x40);
        int part = 0x40;
        data.putInt(part + 0x18, 0x100).putInt(part + 0x34, 0x80);
        int commands = 0x100;
        data.putInt(commands, 0x04001000).putInt(commands + 4, 0x07000140); // 4 points
        data.putInt(commands + 8, 0xB1000204).putInt(commands + 12, 0x00000406);
        data.putInt(commands + 16, 0xB8000000);
        int[] corners = {-1, -1, 1, -1, 1, 1, -1, 1};
        for (int i = 0; i < 4; i++) {
            data.putShort(0x140 + i * 16, (short) (corners[i * 2] * 100)).putShort(0x142 + i * 16, (short) (corners[i * 2 + 1] * 100));
            data.putInt(0x14C + i * 16, 0x0000FFFF);
        }
        part = 0x80;
        data.putInt(part + 0x14, 0x200).putInt(part + 0x20, 0x1C0).putShort(part + 0x10, (short) 2);
        data.putFloat(0x1C0 + 8, 10).putFloat(0x1D4, 50).putFloat(0x1D4 + 8, 10).putInt(0x1D4 + 16, 10);
        int mesh = 0x200;
        data.putShort(mesh, (short) 2).putShort(mesh + 2, (short) 4);
        data.putInt(mesh + 4, 0x240).putInt(mesh + 8, 0x280).putInt(mesh + 0x18, 0x2A0).putInt(mesh + 0x20, 0x2C0);
        for (int i = 0; i < 4; i++) {
            data.putFloat(0x240 + i * 12, corners[i * 2] * 20).putFloat(0x244 + i * 12, corners[i * 2 + 1] * 20);
            data.putInt(0x2A0 + i * 4, -1);
        }
        short[] faces = {0, 1, 2, 0, 2, 3};
        for (int i = 0; i < 6; i++) data.putShort(0x280 + i * 2, faces[i]);
        data.putInt(0x2C0, 0x11).putInt(0x2C4, 0x11);
        return data;
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x4000).putInt(0, 0x80371240);
        rom.position(FILES_AT);
        pack(rom, pictures());
        pack(rom, models());
        return rom.array();
    }

    @Test
    public void readsPicturesInEveryByteOrder() throws Exception {
        for (int swap : new int[] {0, 1, 3}) {
            byte[] rom = rom(), swapped = new byte[rom.length];
            for (int i = 0; i < rom.length; i++) swapped[i] = rom[i ^ swap];
            GameArt art = GameArt.open("glover", swapped, FILES_AT);
            Bitmap picture = art.get(new JSONObject("{texture: 'AABBCCDD'}"));
            assertEquals(2, picture.getWidth());
            assertEquals(Color.RED, picture.getPixel(0, 0));
            assertEquals(Color.GREEN, picture.getPixel(1, 0));
            assertEquals(0, Color.alpha(picture.getPixel(0, 1)));
            picture = art.get(new JSONObject("{texture: '00000011'}"));
            assertEquals(Color.GREEN, picture.getPixel(0, 0));
            assertEquals(Color.RED, picture.getPixel(1, 0));
            assertEquals(Color.RED, picture.getPixel(0, 1));
        }
    }

    @Test
    public void drawsModels() throws Exception {
        GameArt art = GameArt.open("glover", rom(), FILES_AT);
        Bitmap model = art.get(new JSONObject("{model: '92345678', turn: 0, tilt: 0}"));
        int middle = model.getWidth() / 2, right = model.getWidth() * 3 / 4;
        assertEquals(Color.GREEN, model.getPixel(middle, middle));
        assertEquals(Color.BLUE, model.getPixel(right, middle));
        assertEquals(Color.BLUE, model.getPixel(2, 2));
        model = art.get(new JSONObject("{model: '92345678', turn: 0, tilt: 0, time: 10}"));
        assertEquals(Color.BLUE, model.getPixel(middle, middle));
        assertEquals(Color.GREEN, model.getPixel(right, middle));
        model = art.get(new JSONObject("{model: '92345678', turn: 180, tilt: 0}"));
        assertEquals("Behind the other one", Color.BLUE, model.getPixel(middle, middle));
        model = art.get(new JSONObject("{model: '92345678', turn: 0, tilt: 0, skin: 'AABBCCDD'}"));
        assertEquals(Color.RED, model.getPixel(middle, middle));
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{model: '1', turn: 0}")));
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{texture: '1'}")));
    }
}
