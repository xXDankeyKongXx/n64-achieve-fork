package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Reads pictures from the player's own copy of a Nintendo 64 Zelda game. Art is the number of the "file", where the
 * picture is "at" in it (hexadecimal), and its "format", "width" and "height".
 */
final class ZeldaRom implements GameArt {
    private static final int YAZ0 = 0x59617A30;

    private final byte[] mRom;
    private final int mFilesAt;
    private final int mSwap; // Which bytes trade places, as ROMs come in three byte orders
    private final Map<Integer, byte[]> mFiles = new HashMap<>();

    /** @param filesAt Where the list of files is: 16 bytes each, with its place in memory and in the ROM */
    ZeldaRom(byte[] rom, int filesAt) {
        mRom = rom;
        mFilesAt = filesAt;
        mSwap = GameArt.swap(rom);
    }

    private int rom8(int at) {
        return mRom[at ^ mSwap] & 0xFF;
    }

    private int rom32(int at) {
        return rom8(at) << 24 | rom8(at + 1) << 16 | rom8(at + 2) << 8 | rom8(at + 3);
    }

    /** @throws RuntimeException if this isn't the expected game */
    byte[] file(int number) {
        int entry = mFilesAt + number * 16;
        int size = rom32(entry + 4) - rom32(entry);
        int start = rom32(entry + 8);
        int end = rom32(entry + 12);
        if (size <= 0 || size > 0x400000 || start < 0) throw new IllegalArgumentException("No file " + number);
        byte[] file = new byte[size];
        if (end == 0) {
            for (int i = 0; i < size; i++) file[i] = (byte) rom8(start + i);
            return file;
        }
        if (rom32(start) != YAZ0) throw new IllegalArgumentException("File " + number + " is not Yaz0");
        size = Math.min(size, rom32(start + 4));
        int in = start + 16;
        int out = 0;
        while (out < size) {
            int flags = rom8(in++);
            for (int bit = 0x80; bit != 0 && out < size; bit >>= 1) {
                if ((flags & bit) != 0) {
                    file[out++] = (byte) rom8(in++);
                    continue;
                }
                int pair = rom8(in) << 8 | rom8(in + 1);
                in += 2;
                int from = out - (pair & 0xFFF) - 1;
                int length = pair >> 12;
                length = length == 0 ? rom8(in++) + 18 : length + 2;
                while (length-- > 0 && out < size) file[out++] = file[from++];
            }
        }
        return file;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        int file = place.getInt("file");
        if (!mFiles.containsKey(file)) mFiles.put(file, file(file));
        int width = place.getInt("width");
        int height = place.getInt("height");
        int[] pixels = GameArt.pixels(mFiles.get(file), Integer.parseInt(place.getString("at"), 16),
                place.getString("format"), width, height);
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }
}
