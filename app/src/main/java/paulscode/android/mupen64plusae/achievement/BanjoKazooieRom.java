package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Reads pictures from the player's own copy of Banjo-Kazooie. Art is a "sprite", which is the number of its file in
 * hexadecimal, or the "textures" of a "model" next to each other, from left to right and then from top to bottom,
 * "wide" in each row (4 if it isn't there). "frame" is the number of a sprite's picture, 0 if it isn't there.
 */
final class BanjoKazooieRom implements GameArt {
    private static final int PACKED = 0x1172;
    private static final int MODEL = 0xB;
    private static final int COLOURS_16 = 1, COLOURS_256 = 4; // Kinds of sprites

    private final byte[] rom;
    private final int swap;
    private final int filesAt, count;
    private final Map<Integer, ByteBuffer> files = new HashMap<>();

    BanjoKazooieRom(byte[] rom, int filesAt) {
        this.rom = rom;
        this.filesAt = filesAt;
        swap = GameArt.swap(rom);
        count = readInt(filesAt);
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("sprite")) return sprite(file(Integer.parseInt(place.getString("sprite"), 16)), place.optInt("frame"));
        return textures(file(Integer.parseInt(place.getString("model"), 16)), place.getJSONArray("textures"), place.optInt("wide", 4));
    }

    /** A sprite is made of parts, each with its own place */
    private static Bitmap sprite(ByteBuffer file, int number) {
        int frames = file.getShort(0), kind = file.getShort(2);
        if (number >= frames) throw new IllegalArgumentException("No frame " + number);
        int at = 16 + 4 * frames + file.getInt(16 + 4 * number);
        int width = file.getShort(at + 4), height = file.getShort(at + 6), parts = file.getShort(at + 8);
        if (width <= 0 || height <= 0 || width > 1024 || height > 1024) throw new IllegalArgumentException("Not a sprite");
        int[] pixels = new int[width * height];
        int coloursAt = align(at + 20);
        at = kind == COLOURS_16 ? coloursAt + 16 * 2 : kind == COLOURS_256 ? coloursAt + 256 * 2 : at + 20;
        for (; parts > 0; parts--) {
            int left = file.getShort(at), top = file.getShort(at + 2), partWidth = file.getShort(at + 4), partHeight = file.getShort(at + 6);
            at = align(at + 8);
            int size = partWidth * partHeight;
            int[] part;
            switch (kind) {
                case COLOURS_16: part = coloured(file, at, coloursAt, size, true); at += (size + 1) / 2; break;
                case COLOURS_256: part = coloured(file, at, coloursAt, size, false); at += size; break;
                case 0x20: part = GameArt.pixels(file.array(), at, "i4", partWidth, partHeight); at += (size + 1) / 2; break;
                case 0x40: part = GameArt.pixels(file.array(), at, "i8", partWidth, partHeight); at += size; break;
                case 0x400: part = GameArt.pixels(file.array(), at, "rgba16", partWidth, partHeight); at += size * 2; break;
                case 0x800: part = GameArt.pixels(file.array(), at, "rgba32", partWidth, partHeight); at += size * 4; break;
                default: throw new IllegalArgumentException("Sprite of kind " + kind);
            }
            for (int i = 0; i < size; i++) {
                int x = left + i % partWidth, y = top + i / partWidth;
                if (x >= 0 && x < width && y >= 0 && y < height) pixels[y * width + x] = part[i];
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    /** Textures of models are stored upside down */
    private static Bitmap textures(ByteBuffer file, JSONArray numbers, int wide) throws JSONException {
        if (file.getInt(0) != MODEL) throw new IllegalArgumentException("Not a model");
        int list = file.getShort(8), textures = file.getShort(list + 4);
        Bitmap all = null;
        for (int i = 0; i < numbers.length(); i++) {
            int number = numbers.getInt(i);
            if (number >= textures) throw new IllegalArgumentException("No texture " + number);
            int entry = list + 8 + 16 * number, at = list + 8 + 16 * textures + file.getInt(entry);
            int kind = file.getShort(entry + 4), width = file.get(entry + 8) & 0xFF, height = file.get(entry + 9) & 0xFF;
            int[] pixels;
            switch (kind) {
                case 1: pixels = coloured(file, at + 16 * 2, at, width * height, true); break;
                case 2: pixels = coloured(file, at + 256 * 2, at, width * height, false); break;
                case 4: pixels = GameArt.pixels(file.array(), at, "rgba16", width, height); break;
                case 8: pixels = GameArt.pixels(file.array(), at, "rgba32", width, height); break;
                default: throw new IllegalArgumentException("Texture of kind " + kind);
            }
            if (all == null) all = Bitmap.createBitmap(width * wide, height * (numbers.length() / wide), Bitmap.Config.ARGB_8888);
            for (int y = 0; y < height; y++) {
                all.setPixels(pixels, (height - 1 - y) * width, width, i % wide * width, i / wide * height + y, width, 1);
            }
        }
        return all;
    }

    private static int[] coloured(ByteBuffer file, int at, int coloursAt, int size, boolean half) {
        int[] colours = GameArt.pixels(file.array(), coloursAt, "rgba16", half ? 16 : 256, 1);
        int[] pixels = new int[size];
        for (int i = 0; i < size; i++) {
            pixels[i] = colours[half ? file.get(at + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15 : file.get(at + i) & 0xFF];
        }
        return pixels;
    }

    private static int align(int at) {
        return at + 7 & ~7;
    }

    private int readInt(int at) {
        int value = 0;
        for (int i = 0; i < 4; i++) value = value << 8 | rom[at + i ^ swap] & 0xFF;
        return value;
    }

    private ByteBuffer file(int number) {
        return files.computeIfAbsent(number, this::load);
    }

    /** The list has the start of each file, and the last one is only the end */
    private ByteBuffer load(int number) {
        if (number < 0 || number >= count - 1) throw new IllegalArgumentException("No file " + number);
        int entry = filesAt + 8 + 8 * number, first = filesAt + 8 + 8 * count;
        int at = first + readInt(entry);
        byte[] file = new byte[first + readInt(entry + 8) - at];
        for (int i = 0; i < file.length; i++) file[i] = rom[at + i ^ swap];
        if (readInt(entry + 4) >>> 16 == 0) return ByteBuffer.wrap(file);
        ByteBuffer packed = ByteBuffer.wrap(file);
        int size = packed.getInt(2);
        if (packed.getShort(0) != PACKED || size <= 0 || size > 0x400000) throw new IllegalArgumentException("Not a packed file");
        byte[] unpacked = new byte[size];
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(file, 6, file.length - 6);
            for (int done = 0; done < size; ) {
                int more = inflater.inflate(unpacked, done, size - done);
                if (more == 0) throw new IllegalArgumentException("Packed file is too short");
                done += more;
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException(e);
        } finally {
            inflater.end();
        }
        return ByteBuffer.wrap(unpacked);
    }
}
