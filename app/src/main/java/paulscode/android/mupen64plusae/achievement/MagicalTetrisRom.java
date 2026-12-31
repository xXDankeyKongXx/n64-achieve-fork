package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;

/**
 * Reads pictures from the player's own copy of Magical Tetris Challenge. Edges with nothing in them are cut off. Art is
 * one of:
 * "scene": a painting. "crop" is the part to use: left, top, width and height,
 * "pose": the number of a character in one costume, then of a picture of them,
 * "machine": the number of a place, then of a part of the machines there,
 * "sign": a word or small picture from the screen. "beside" is a second one that goes to the right of it, or
 * "block": one square of a piece.
 */
final class MagicalTetrisRom implements GameArt {
    // Where the game keeps its lists in memory, and what those are for
    private static final int SCENES = 0x79A30, MACHINES = 0x79BBC, SIGNS = 0x7BA50, SIGN_PLACES = 0x798C0, POSES = 0x9E664;
    private static final int BLOCKS = 0x7FA48, BLOCK_COLOURS = 0x80050, COSTUMES = 0x89618, VILLAINS = 0xA4D90;
    // Where these are in the ROM
    private static final int SIGNS_AT = 0x120080, SIGN_COLOURS_AT = 0x12FC80, MACHINE_COLOURS_AT = 0x36EFD0;
    private static final int COSTUME_SIZE = 0xE0, PLAYERS = 20, WEASEL = 20, TILE = 64, MOST = 0x100000;

    private final ByteBuffer mRom;
    private final int mCodeAt;

    /** @param codeAt How much earlier the game's code is in the ROM than in memory */
    MagicalTetrisRom(byte[] rom, int codeAt) {
        int swap = GameArt.swap(rom);
        byte[] ordered = rom;
        if (swap != 0) {
            ordered = new byte[rom.length & ~3];
            for (int i = 0; i < ordered.length; i++) ordered[i] = rom[i ^ swap];
        }
        mRom = ByteBuffer.wrap(ordered);
        mCodeAt = codeAt;
    }

    private int place(int address) {
        return (address & 0x7FFFFF) + mCodeAt;
    }

    private int unsigned(int at) {
        return mRom.get(at) & 0xFF;
    }

    private int[] colours(int at, int count) {
        return GameArt.pixels(mRom.array(), at, "rgba16", count, 1);
    }

    /** Sixteen flags say which of the next ones are repeats */
    private byte[] unzip(int at) {
        ByteBuffer result = ByteBuffer.allocate(MOST);
        while (true) {
            int flags = mRom.getShort(at);
            at += 2;
            for (int bit = 15; bit >= 0; bit--) {
                int value = mRom.getShort(at) & 0xFFFF;
                at += 2;
                if ((flags >> bit & 1) == 0) {
                    result.putShort((short) value);
                    continue;
                }
                int count = value >> 11, back = (value & 0x7FF) * 2;
                if (count == 0) {
                    count = mRom.getShort(at) & 0xFFFF;
                    at += 2;
                    if (count == 0 && back == 0) {
                        byte[] file = new byte[result.position()];
                        result.flip();
                        result.get(file);
                        return file;
                    }
                }
                if (back == 0) throw new IllegalArgumentException("Bad repeat");
                for (; count > 0; count--) result.putShort(result.getShort(result.position() - back));
            }
        }
    }

    private static Bitmap picture(byte[] numbers, int at, int[] colours, int width, int height) {
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) pixels[i] = colours[numbers[at + i] & 0xFF];
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private Bitmap scene(int number) {
        int at = mRom.getInt(place(SCENES) + number * 12);
        byte[] file = unzip(at + 512);
        int width = file.length == 352 * 252 ? 352 : file.length >= 320 * 168 ? 320 : 64;
        return picture(file, 0, colours(at, 256), width, file.length / width);
    }

    /** Made of squares, one row of them after another */
    private Bitmap pose(int character, int number) {
        int list = place(POSES) + character * 16, files = mRom.getInt(list);
        int offsets = place(mRom.getInt(list + 4)), about = place(mRom.getInt(list + 8)) + number * 8;
        int across = unsigned(about + 1), down = unsigned(about + 2), width = across * TILE;
        // Every place has its own costumes, and the villains have one each
        int costume = character < PLAYERS ? COSTUMES + character % 5 * COSTUME_SIZE : character == WEASEL ? COSTUMES + 4 * COSTUME_SIZE : VILLAINS;
        int[] colours = colours(place(costume) + unsigned(about + 3) * 32, 16), pixels = new int[width * down * TILE];
        byte[] file = unzip(files + mRom.getInt(offsets + number * 4));
        for (int i = 0; i < pixels.length; i++) {
            int tile = i / (TILE * TILE), x = i % TILE, y = i / TILE % TILE;
            pixels[(tile / across * TILE + y) * width + tile % across * TILE + x] = colours[file[i / 2] >> (i % 2 == 0 ? 4 : 0) & 15];
        }
        return Bitmap.createBitmap(pixels, width, down * TILE, Bitmap.Config.ARGB_8888);
    }

    private Bitmap machine(int place, int number) {
        int files = mRom.getInt(place(MACHINES) + place * 4), about = files + 0x200 + number * 12;
        int[] colours = colours(MACHINE_COLOURS_AT + place * 512, 256);
        return picture(mRom.array(), files + mRom.getInt(about), colours, mRom.getInt(about + 4), mRom.getInt(about + 8));
    }

    private Bitmap sign(int number) {
        int about = place(SIGNS) + number * 24, width = mRom.getShort(about + 4), height = mRom.getInt(about + 12) * 2 / width;
        int at = SIGNS_AT + mRom.getInt(place(SIGN_PLACES) + unsigned(about) * 4);
        int[] colours = colours(SIGN_COLOURS_AT + unsigned(about + 1) * 32, 16), pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) pixels[i] = colours[mRom.get(at + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15];
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private Bitmap block(int number) {
        int[] pixels = new int[64], colours = colours(place(BLOCK_COLOURS), 256);
        int at = place(BLOCKS) + number / 4 * 256 + number % 4 * 8;
        for (int i = 0; i < 64; i++) pixels[i] = colours[unsigned(at + i / 8 * 32 + i % 8)];
        return Bitmap.createBitmap(pixels, 8, 8, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap trimmed(Bitmap picture) {
        int left = picture.getWidth(), top = picture.getHeight(), right = 0, bottom = 0;
        for (int y = 0; y < picture.getHeight(); y++) {
            for (int x = 0; x < picture.getWidth(); x++) {
                if (picture.getPixel(x, y) >>> 24 == 0) continue;
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y + 1);
            }
        }
        if (right == 0) throw new IllegalArgumentException("Empty picture");
        return Bitmap.createBitmap(picture, left, top, right - left, bottom - top);
    }

    private static Bitmap beside(Bitmap first, Bitmap second) {
        int width = first.getWidth(), height = Math.max(first.getHeight(), second.getHeight());
        Bitmap both = Bitmap.createBitmap(width + second.getWidth(), height, Bitmap.Config.ARGB_8888);
        for (int x = 0; x < both.getWidth(); x++) {
            Bitmap from = x < width ? first : second;
            for (int y = 0; y < from.getHeight(); y++) both.setPixel(x, y, from.getPixel(x < width ? x : x - width, y));
        }
        return both;
    }

    @Override
    public Bitmap get(JSONObject art) throws JSONException {
        Bitmap picture;
        if (art.has("scene")) {
            picture = scene(art.getInt("scene"));
            JSONArray crop = art.optJSONArray("crop");
            if (crop != null) picture = Bitmap.createBitmap(picture, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
        } else if (art.has("pose")) {
            picture = pose(art.getJSONArray("pose").getInt(0), art.getJSONArray("pose").getInt(1));
        } else if (art.has("machine")) {
            picture = machine(art.getJSONArray("machine").getInt(0), art.getJSONArray("machine").getInt(1));
        } else if (art.has("sign")) {
            picture = trimmed(sign(art.getInt("sign")));
            if (art.has("beside")) picture = beside(picture, trimmed(sign(art.getInt("beside"))));
        } else {
            picture = block(art.getInt("block"));
        }
        return trimmed(picture);
    }
}
