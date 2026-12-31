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
public class MagicalTetrisRomTest {
    private static final int CODE_AT = 0xC00, FILES_AT = 0x300000;
    private static final short RED = (short) 0xF801, GREEN = 0x07C1, BLUE = 0x003F, CLEAR = 0;

    private static void colours(ByteBuffer rom, int at, short... colours) {
        for (int i = 0; i < colours.length; i++) rom.putShort(at + i * 2, colours[i]);
    }

    /** @param words Pairs: how many times, then 2 bytes */
    private static void zip(ByteBuffer rom, int at, int... words) {
        rom.position(at);
        for (int i = 0; i < words.length; i += 2) {
            rom.putShort((short) 0x7FFF); // One that isn't a repeat, then only repeats
            rom.putShort((short) words[i + 1]);
            int left = words[i] - 1;
            for (int part = 0; part < 15; part++) {
                int count = part == 14 ? left : Math.min(left - (14 - part), 31);
                left -= count;
                if (count < 32 && part % 2 == 0) rom.putShort((short) (count << 11 | 1));
                else rom.putShort((short) 1).putShort((short) count);
            }
        }
        rom.putShort((short) 0x8000).putInt(0);
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x380000).putInt(0, 0x80371240);
        // A painting with a red top and a green bottom half
        rom.putInt(CODE_AT + 0x79A30 + 12, FILES_AT);
        colours(rom, FILES_AT, CLEAR, RED, GREEN);
        zip(rom, FILES_AT + 512, 320 * 84 / 2, 0x0101, 320 * 84 / 2, 0x0202);
        // The second costume of the second character: a red square, then a blue one to the right of it
        int list = CODE_AT + 0x9E664 + 6 * 16, files = FILES_AT + 0x10000;
        rom.putInt(list, files).putInt(list + 4, 0x80090000).putInt(list + 8, 0x80090100);
        rom.putInt(CODE_AT + 0x90000 + 4, 0x100);
        rom.putInt(CODE_AT + 0x90108, 0x02020101);
        colours(rom, CODE_AT + 0x89618 + 0xE0 + 32, CLEAR, RED, GREEN, BLUE);
        zip(rom, files + 0x100, 32 * 60 / 2, 0x1111, 32 * 4 / 2, 0, 2048 / 2, 0x3333);
        // A green part of a machine
        rom.putInt(CODE_AT + 0x79BBC + 8, files + 0x10000).putInt(files + 0x10200 + 12, 0x1000);
        rom.putInt(files + 0x10200 + 16, 6).putInt(files + 0x10200 + 20, 2);
        for (int i = 0; i < 12; i++) rom.put(files + 0x11000 + i, (byte) (i % 6 == 5 ? 0 : 2));
        colours(rom, 0x36EFD0 + 2 * 512, CLEAR, RED, GREEN);
        // Two signs, 16 x 2 pixels, with 4 of those used
        for (int sign = 0; sign < 2; sign++) {
            int about = CODE_AT + 0x7BA50 + sign * 24;
            rom.put(about, (byte) (sign + 1)).put(about + 1, (byte) sign).putShort(about + 4, (short) 16).putInt(about + 12, 16);
            rom.putInt(CODE_AT + 0x798C0 + sign * 4 + 4, sign * 0x100);
            rom.putShort(0x120080 + sign * 0x100 + 2, (short) 0x1111);
            colours(rom, 0x12FC80 + sign * 32, CLEAR, sign == 0 ? RED : BLUE);
        }
        // The sixth block
        for (int i = 0; i < 64; i++) rom.put(CODE_AT + 0x7FA48 + 256 + 8 + i / 8 * 32 + i % 8, (byte) 2);
        colours(rom, CODE_AT + 0x80050, CLEAR, RED, GREEN);
        return rom.array();
    }

    private static GameArt art(byte[] rom) {
        return GameArt.open("magicalTetris", rom, CODE_AT);
    }

    @Test
    public void readsPaintingsInEveryByteOrder() throws Exception {
        for (int swap : new int[] {0, 1, 3}) {
            byte[] rom = rom(), swapped = new byte[rom.length];
            for (int i = 0; i < rom.length; i++) swapped[i] = rom[i ^ swap];
            Bitmap scene = art(swapped).get(new JSONObject("{scene: 1}"));
            assertEquals(320, scene.getWidth());
            assertEquals(168, scene.getHeight());
            assertEquals(Color.RED, scene.getPixel(319, 83));
            assertEquals(Color.GREEN, scene.getPixel(0, 84));
        }
        Bitmap part = art(rom()).get(new JSONObject("{scene: 1, crop: [10, 80, 20, 30]}"));
        assertEquals(20, part.getWidth());
        assertEquals(30, part.getHeight());
        assertEquals(Color.RED, part.getPixel(0, 3));
        assertEquals(Color.GREEN, part.getPixel(0, 4));
    }

    @Test
    public void readsPosesInTheirCostume() throws Exception {
        Bitmap pose = art(rom()).get(new JSONObject("{pose: [6, 1]}"));
        assertEquals(128, pose.getWidth());
        assertEquals(64, pose.getHeight());
        assertEquals(Color.RED, pose.getPixel(63, 59));
        assertEquals("Nothing there", 0, Color.alpha(pose.getPixel(63, 60)));
        assertEquals(Color.BLUE, pose.getPixel(64, 63));
    }

    @Test
    public void readsSmallPicturesWithoutTheirEdges() throws Exception {
        GameArt art = art(rom());
        Bitmap machine = art.get(new JSONObject("{machine: [2, 1]}"));
        assertEquals(5, machine.getWidth());
        assertEquals(Color.GREEN, machine.getPixel(4, 1));
        Bitmap sign = art.get(new JSONObject("{sign: 0, beside: 1}"));
        assertEquals(8, sign.getWidth());
        assertEquals(1, sign.getHeight());
        assertEquals(Color.RED, sign.getPixel(3, 0));
        assertEquals(Color.BLUE, sign.getPixel(4, 0));
        Bitmap block = art.get(new JSONObject("{block: 5}"));
        assertEquals(8, block.getWidth());
        assertEquals(Color.GREEN, block.getPixel(7, 7));
        assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{block: 0}")));
    }
}
