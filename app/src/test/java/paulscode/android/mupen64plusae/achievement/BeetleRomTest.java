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
import java.nio.charset.StandardCharsets;

/** Uses a made-up ROM, as the real ones can't be in this repository. RealRomsTest uses those, if there are any. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class BeetleRomTest {
    private static final int TABLE_AT = 0x1000;
    private static final short RED = (short) 0xF801, GREEN = 0x07C1, BLUE = 0x003F, CLEAR = 0;

    private static ByteBuffer tag(ByteBuffer to, String tag) {
        return to.put(tag.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] bytes(ByteBuffer data) {
        byte[] bytes = new byte[data.position()];
        data.flip();
        data.get(bytes);
        return bytes;
    }

    /** Four pixels wide and two high, in tiles of 2 x 2 pixels, then a repeat of 4 bytes nobody uses */
    private static byte[] picture() {
        ByteBuffer data = ByteBuffer.allocate(64);
        for (int value : new int[] {0, 16, 4, 4, 2, 4, 2}) data.putShort((short) value);
        for (short colour : new short[] {RED, GREEN, 0, 0, 0, 0, BLUE, CLEAR}) data.putShort(colour); // Second rows are the other way around
        for (short colour : new short[] {GREEN, GREEN, RED, RED}) data.putShort(colour);
        return bytes(data);
    }

    private static byte[] zipped(byte[] file) {
        int flags = (file.length + 1 + 31) / 32 * 4;
        ByteBuffer data = ByteBuffer.allocate(256);
        tag(data, "MIO0").putInt(file.length + 4).putInt(16 + flags).putInt(16 + flags + 4);
        for (int i = 0; i < flags * 8; i += 8) {
            int byteOfFlags = 0;
            for (int bit = 0; bit < 8; bit++) byteOfFlags |= i + bit < file.length ? 0x80 >> bit : 0;
            data.put((byte) byteOfFlags);
        }
        data.putShort((short) (1 << 12 | 3)).putShort((short) 0); // 4 bytes, from 4 bytes ago
        return bytes(data.put(file));
    }

    /** 4 x 2 pixels of grey, which are see-through where cars have paint, or of red */
    private static byte[] texture(boolean car) {
        ByteBuffer data = ByteBuffer.allocate(256);
        data.putShort((short) 16).putShort((short) 1).position(28);
        if (car) data.putInt(0xF0F0F0F0).putInt(0).putInt(0xFFFFFFFF).putInt(0); // The second row is at the top
        else for (int i = 0; i < 8; i++) data.putShort(i < 4 ? GREEN : RED);
        data.putInt(0xF5000000 | (car ? 3 << 21 | 1 << 19 : 2 << 19) | 1 << 9).putInt(1 << 24);
        data.putShort((short) 4).putShort((short) 2).position(data.position() + 7);
        data.putShort((short) 0xFFF).position(data.position() + 2);
        data.put((byte) 1).position(data.position() + 20);
        return bytes(data);
    }

    /** A square that stands up, with the texture, and a darker blue one half as big in front of it, which moves to the right */
    private static byte[] model() {
        ByteBuffer data = ByteBuffer.allocate(1024);
        data.put((byte) 1).put((byte) 2).put((byte) 0).put((byte) 0).putShort((short) 8).putShort((short) 2).putShort((short) 6);
        data.position(data.position() + 12);
        data.put((byte) 2).put((byte) 0).putFloat(1);
        int[] corners = {-1, -1, 1, -1, 1, 1, -1, 1};
        for (int part = 0; part < 2; part++) {
            data.put((byte) part).position(data.position() + 28);
            data.put((byte) 1);
            data.putInt(part == 0 ? 0 : 0xFFF).position(data.position() + 12);
            data.putShort((short) 4).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 3).putShort((short) 4);
            for (int i = 0; i < 4; i++) {
                int size = part == 0 ? 100 : 25;
                data.putShort((short) (corners[i * 2] * size)).putShort((short) (part * -10)).putShort((short) (corners[i * 2 + 1] * size));
                data.putShort((short) 0).putShort((short) 0).putShort((short) 0).putInt(part == 0 ? 0xFFFFFFFF : 0x000080FF);
            }
            data.putShort((short) 0).put((byte) (3 << 5)); // 4 points
            data.putShort((short) (0x8000 | 1 << 5 | 2)).putShort((short) (0x8000 | 2 << 5 | 3));
        }
        for (int part = 0; part < 2; part++) {
            for (int i = 0; i < 16; i++) data.putFloat(i == 12 ? part * 50 : i % 5 == 0 ? 1 : 0);
        }
        return bytes(data);
    }

    private static byte[] rom() {
        ByteBuffer rom = ByteBuffer.allocate(0x4000).putInt(0, 0x80371240);
        rom.position(TABLE_AT);
        int size = 4 + 3 * 8 + 4 * 6;
        tag(tag(rom, "FORM").putInt(size), "UVFT");
        ByteBuffer files = ByteBuffer.allocate(0x2000);
        String[] types = {"UVMD", "UVTX", "UVBT"};
        byte[][][] all = {{model()}, {texture(false), texture(true)}, {null, picture(), picture()}};
        for (int type = 0; type < 3; type++) {
            tag(rom, types[type]).putInt(all[type].length * 4);
            for (int i = 0; i < all[type].length; i++) {
                if (all[type][i] == null) {
                    rom.putInt(-1);
                    continue;
                }
                rom.putInt(files.position());
                byte[] file = i == 2 ? zipped(all[type][i]) : all[type][i];
                boolean zipped = i == 2;
                int length = file.length + 7 & ~7;
                tag(tag(files, "FORM").putInt(4 + 12 + 8 + length + (zipped ? 8 : 0)), types[type]);
                tag(files, "PAD ").putInt(4).putInt(0);
                int at = files.position() + 8 + length + (zipped ? 8 : 0);
                if (zipped) tag(tag(files, "GZIP").putInt(length + 8), "COMM").putInt(all[type][i].length + 4);
                else tag(files, "COMM").putInt(length);
                files.put(file).position(at);
            }
        }
        rom.position(rom.position() + 8);
        rom.put(bytes(files));
        return rom.array();
    }

    @Test
    public void readsPicturesInEveryByteOrder() throws Exception {
        for (int swap : new int[] {0, 1, 3}) {
            byte[] rom = rom(), swapped = new byte[rom.length];
            for (int i = 0; i < rom.length; i++) swapped[i] = rom[i ^ swap];
            GameArt art = GameArt.open("beetle", swapped, TABLE_AT);
            for (int number = 1; number < 3; number++) { // The second one is zipped
                Bitmap picture = art.get(new JSONObject("{picture: " + number + "}"));
                assertEquals(4, picture.getWidth());
                assertEquals(2, picture.getHeight());
                assertEquals(Color.RED, picture.getPixel(0, 0));
                assertEquals(Color.GREEN, picture.getPixel(1, 0));
            }
            assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{picture: 0}")));
            assertThrows(IllegalArgumentException.class, () -> art.get(new JSONObject("{picture: 3}")));
        }
        Bitmap part = GameArt.open("beetle", rom(), TABLE_AT).get(new JSONObject("{picture: 1, crop: [1, 0, 1, 2]}"));
        assertEquals(1, part.getWidth());
        assertEquals(Color.GREEN, part.getPixel(0, 0));
    }

    @Test
    public void turnsTexturesTheRightWayUp() throws Exception {
        GameArt art = GameArt.open("beetle", rom(), TABLE_AT);
        Bitmap picture = art.get(new JSONObject("{texture: 0}"));
        assertEquals(Color.RED, picture.getPixel(0, 0));
        assertEquals(Color.GREEN, picture.getPixel(0, 1));
        picture = art.get(new JSONObject("{texture: 0, below: 0, mirror: true}"));
        assertEquals(8, picture.getWidth());
        assertEquals(4, picture.getHeight());
        assertEquals(Color.RED, picture.getPixel(7, 2));
        assertEquals(Color.GREEN, picture.getPixel(7, 3));
    }

    @Test
    public void drawsModels() throws Exception {
        GameArt art = GameArt.open("beetle", rom(), TABLE_AT);
        Bitmap model = art.get(new JSONObject("{model: 0, turn: 0, tilt: 0}"));
        int middle = model.getHeight() / 2, right = model.getWidth() * 3 / 4;
        assertEquals(Color.GREEN, model.getPixel(4, middle));
        assertEquals(Color.rgb(0, 0, 128), model.getPixel(right, middle));
        model = art.get(new JSONObject("{model: 0, turn: 0, tilt: 0, light: 2}"));
        assertEquals(Color.BLUE, model.getPixel(right, middle));
        model = art.get(new JSONObject("{model: 0, turn: 180, tilt: 0}"));
        assertEquals("Behind the other one", Color.GREEN, model.getPixel(model.getWidth() / 4, middle));
    }
}
