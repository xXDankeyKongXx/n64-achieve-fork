package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;
import android.graphics.Canvas;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads pictures from the player's own copy of Super Smash Bros. Art is a numbered "file" and where in it the
 * "sprite" is, in hexadecimal. "below" is another file with the lower half of the picture, at the same place.
 * Pictures from models have "texture", "colours", "width" and "height" instead. "crop" is the part of the picture
 * to use: left, top, width and height.
 */
final class SmashBrosRom implements GameArt {
    private static final int FILES = 2132, ENTRY = 12;
    private static final int PACKED = 0x76706B30; // "vpk0"
    private static final int SHUFFLED = 0x200; // Every other row has its halves swapped, 8 bytes at a time
    private static final int RGBA = 0, COLOURS = 2, GREY_ALPHA = 3, GREY = 4;

    private final byte[] rom;
    private final int swap;
    private final int filesAt;
    private final Map<Integer, ByteBuffer> files = new HashMap<>();

    SmashBrosRom(byte[] rom, int filesAt) {
        this.rom = rom;
        this.filesAt = filesAt;
        swap = GameArt.swap(rom);
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        ByteBuffer file = file(place.getInt("file"));
        Bitmap picture;
        if (place.has("texture")) {
            picture = texture(file, hex(place, "texture"), hex(place, "colours"), place.getInt("width"), place.getInt("height"));
        } else {
            picture = sprite(file, hex(place, "sprite"));
            if (place.has("below")) picture = join(picture, sprite(file(place.getInt("below")), hex(place, "sprite")));
        }
        JSONArray crop = place.optJSONArray("crop");
        return crop == null ? picture : Bitmap.createBitmap(picture, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    private static int hex(JSONObject place, String name) throws JSONException {
        return Integer.parseInt(place.getString(name), 16);
    }

    private static Bitmap join(Bitmap top, Bitmap bottom) {
        Bitmap both = Bitmap.createBitmap(top.getWidth(), top.getHeight() + bottom.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(both);
        canvas.drawBitmap(top, 0, 0, null);
        canvas.drawBitmap(bottom, 0, top.getHeight(), null);
        return both;
    }

    /** 16 colours, stored upside down */
    private static Bitmap texture(ByteBuffer file, int at, int coloursAt, int width, int height) {
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int colour = file.get(at + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15;
            pixels[(height - 1 - i / width) * width + i % width] = colour(file, coloursAt + colour * 2);
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    /** A sprite is a list of tiles, from left to right and then from top to bottom */
    private static Bitmap sprite(ByteBuffer file, int at) {
        int width = file.getShort(at + 4), height = file.getShort(at + 6);
        boolean shuffled = (file.getShort(at + 20) & SHUFFLED) != 0;
        int coloursAt = pointer(file, at + 32), tiles = file.getShort(at + 40), rowHeight = file.getShort(at + 44);
        int format = file.get(at + 48), bits = 4 << file.get(at + 49), tilesAt = pointer(file, at + 52);
        if (width <= 0 || height <= 0 || width > 1024 || height > 1024 || rowHeight <= 0 || file.getFloat(at + 8) != 1) {
            throw new IllegalArgumentException("No sprite at " + Integer.toHexString(at));
        }
        int[] pixels = new int[width * height];
        int left = 0, top = 0;
        for (int tile = tilesAt; tile < tilesAt + tiles * 16; tile += 16) {
            int tileWidth = file.getShort(tile), stored = file.getShort(tile + 2);
            int skipX = file.getShort(tile + 4), skipY = file.getShort(tile + 6);
            int data = pointer(file, tile + 8), tileHeight = Math.min(file.getShort(tile + 12), rowHeight);
            if (left > 0 && left + tileWidth > width) {
                left = 0;
                top += rowHeight;
            }
            for (int y = 0; y < tileHeight && top + y < height; y++) {
                for (int x = 0; x < tileWidth && left + x < width; x++) {
                    int bit = (x + skipX) * bits;
                    int offset = (y + skipY) * (stored * bits / 8) + bit / 8;
                    if (shuffled && y % 2 != 0) offset ^= bits == 32 ? 8 : 4;
                    pixels[(top + y) * width + left + x] = pixel(file, data + offset, format, bits, bit % 8 == 0, coloursAt);
                }
            }
            left += tileWidth;
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private static int pixel(ByteBuffer file, int at, int format, int bits, boolean first, int coloursAt) {
        int value = file.get(at) & 0xFF;
        if (bits == 4) value = first ? value >> 4 : value & 15;
        if (format == COLOURS && bits <= 8) return colour(file, coloursAt + value * 2);
        if (format == RGBA && bits == 16) return colour(file, at);
        if (format == RGBA && bits == 32) return Integer.rotateRight(file.getInt(at), 8);
        if (format == GREY_ALPHA && bits == 8) return (value & 15) * 17 << 24 | (value >> 4) * 17 * 0x010101;
        if (format == GREY && bits <= 8) return (bits == 4 ? value * 17 : value) << 24 | 0xFFFFFF; // Brightness is also opacity
        throw new IllegalArgumentException("Picture format " + format + " with " + bits + " bits");
    }

    private static int colour(ByteBuffer file, int at) {
        return GameArt.pixels(file.array(), at, "rgba16", 1, 1)[0];
    }

    /** Places in the same file are kept as a number of 4 bytes, next to where the following one of them is */
    private static int pointer(ByteBuffer file, int at) {
        return (file.getInt(at) & 0xFFFF) * 4;
    }

    private int read(int at) {
        return rom[at ^ swap] & 0xFF;
    }

    private int readInt(int at) {
        return read(at) << 24 | read(at + 1) << 16 | read(at + 2) << 8 | read(at + 3);
    }

    private ByteBuffer file(int number) {
        return files.computeIfAbsent(number, this::load);
    }

    private ByteBuffer load(int number) {
        if (number < 0 || number >= FILES) throw new IllegalArgumentException("No file " + number);
        int entry = filesAt + number * ENTRY;
        int place = readInt(entry), at = filesAt + (FILES + 1) * ENTRY + (place & 0x7FFFFFFF);
        if (place < 0) return ByteBuffer.wrap(new Unpacker(at).unpack());
        byte[] file = new byte[(read(entry + 10) << 8 | read(entry + 11)) * 4];
        for (int i = 0; i < file.length; i++) file[i] = (byte) read(at + i);
        return ByteBuffer.wrap(file);
    }

    /** Bytes and copies of earlier ones. How many bits tell the distance and length of a copy is in two trees. */
    private final class Unpacker {
        private long bit;

        Unpacker(int at) {
            bit = at * 8L;
        }

        byte[] unpack() {
            int size = next(16) << 16 | next(16);
            if (size != PACKED) throw new IllegalArgumentException("Not a packed file");
            size = next(16) << 16 | next(16);
            if (size <= 0 || size > 0x200000) throw new IllegalArgumentException("Packed file of " + size + " bytes");
            boolean twoParts = next(8) != 0;
            Node distances = tree(), lengths = tree();
            byte[] out = new byte[size];
            for (int at = 0; at < size; ) {
                if (next(1) == 0) {
                    out[at++] = (byte) next(8);
                    continue;
                }
                int back = value(distances);
                if (twoParts) {
                    int rest = 0;
                    if (back <= 2) {
                        rest = back + 1;
                        back = value(distances);
                    }
                    back = back * 4 + rest - 8;
                }
                for (int length = value(lengths); length > 0 && at < size; length--, at++) out[at] = out[at - back];
            }
            return out;
        }

        private int next(int bits) {
            int value = 0;
            for (; bits > 0; bits--, bit++) value = value << 1 | read((int) (bit >> 3)) >> (7 - (int) (bit & 7)) & 1;
            return value;
        }

        private Node tree() {
            Node[] nodes = new Node[64];
            int count = 0;
            while (true) {
                if (next(1) == 0) {
                    nodes[count++] = new Node(null, null, next(8));
                } else if (count >= 2) {
                    count--;
                    nodes[count - 1] = new Node(nodes[count - 1], nodes[count], 0);
                } else {
                    return count > 0 ? nodes[0] : new Node(null, null, 0);
                }
            }
        }

        private int value(Node node) {
            while (node.zero != null) node = next(1) == 0 ? node.zero : node.one;
            return next(node.bits);
        }
    }

    private static final class Node {
        final Node zero, one;
        final int bits;

        Node(Node zero, Node one, int bits) {
            this.zero = zero;
            this.one = one;
            this.bits = bits;
        }
    }
}
