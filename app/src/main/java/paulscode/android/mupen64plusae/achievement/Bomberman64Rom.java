package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads pictures from the player's own copy of Bomberman 64. Art is a "file" of the game's art, the "part" of that
 * file, and optionally the "crop" to use of it: left, top, width and height. "flip" is for pictures stored upside down.
 */
final class Bomberman64Rom implements GameArt {
    private static final int LIST = 8, FILES = 0x2008; // Counted from filesAt
    private static final int MARK = 0x36340038; // Starts a file made of parts
    private static final int COLOURS_16 = 0x12, COLOURS_256 = 0x15, PALETTE = 0x1A;

    private final byte[] rom;
    private final int swap;
    private final int filesAt;
    private final Map<Integer, ByteBuffer> files = new HashMap<>();

    Bomberman64Rom(byte[] rom, int filesAt) {
        this.rom = rom;
        this.filesAt = filesAt;
        swap = GameArt.swap(rom);
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        ByteBuffer file = files.computeIfAbsent(place.getInt("file"), number -> ByteBuffer.wrap(unpack(number)));
        int part = place.getInt("part");
        // Each part has its type, width, height and position
        int type = file.getInt(12 + part * 12);
        int width = file.getShort(16 + part * 12);
        int height = file.getShort(18 + part * 12);
        int at = file.getInt(20 + part * 12);
        if (file.getInt(0) != MARK || type != COLOURS_16 && type != COLOURS_256 || file.getInt(24 + part * 12) != PALETTE) {
            throw new IllegalArgumentException("No picture at " + place);
        }
        int coloursAt = file.getInt(32 + part * 12); // Its colours are the next part
        boolean flip = place.optBoolean("flip");
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            // Rows of an odd width are filled up to a whole byte
            int x = i % width, y = flip ? height - 1 - i / width : i / width;
            int colour = type == COLOURS_256 ? file.get(at + y * width + x) & 0xFF
                    : file.get(at + y * ((width + 1) / 2) + x / 2) >> (x % 2 == 0 ? 4 : 0) & 15;
            pixels[i] = GameArt.pixels(file.array(), coloursAt + colour * 2, "rgba16", 1, 1)[0];
        }
        Bitmap picture = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        JSONArray crop = place.optJSONArray("crop");
        return crop == null ? picture : Bitmap.createBitmap(picture, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    private int read(int at) {
        return rom[at ^ swap] & 0xFF;
    }

    private int readInt(int at) {
        return read(at) << 24 | read(at + 1) << 16 | read(at + 2) << 8 | read(at + 3);
    }

    /** Bytes and copies of earlier ones. Copies say where in the last 1024 bytes, counted from 66 before the start. */
    private byte[] unpack(int number) {
        int in = filesAt + FILES + readInt(filesAt + LIST + number * 8);
        int size = readInt(in);
        if (size <= 0 || size > 0x200000) throw new IllegalArgumentException("Not a packed file: " + number);
        in += 4;
        byte[] out = new byte[size];
        int at = 0;
        for (int flags = 1; at < size; flags >>= 1) {
            if (flags == 1) flags = 0x100 | read(in++);
            if ((flags & 1) != 0) {
                out[at++] = (byte) read(in++);
                continue;
            }
            int first = read(in++), second = read(in++);
            int place = (second & 0xC0) << 2 | first;
            int back = at - 66 - place & 1023;
            if (back == 0) back = 1024;
            for (int length = (second & 63) + 3; length > 0 && at < size; length--, at++) {
                out[at] = at < back ? 0 : out[at - back];
            }
        }
        return out;
    }
}
