package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads pictures from the player's own copy of Mario Kart 64. Art is where the picture is "at" in the ROM, packed or
 * not, where it is "in" there once unpacked, and its "size". Its pixels are colours, or numbers of "colours" that are
 * somewhere too; a racer has 192 of them and then those of the "wheels". "crop" is the left, top, width and height to
 * use of it, "cut" clears the black around what it shows and "mirror" turns it around.
 */
final class MarioKart64Rom implements GameArt {
    private static final int MIO0 = 0x4D494F30, RACER_COLOURS = 192;

    private final ByteBuffer rom;
    private final int filesAt;
    private final Map<Integer, ByteBuffer> files = new HashMap<>();

    MarioKart64Rom(byte[] rom, int filesAt) {
        this.rom = GameArt.inOrder(rom);
        this.filesAt = filesAt;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        int width = place.getJSONArray("size").getInt(0), height = place.getJSONArray("size").getInt(1);
        int[] pixels;
        if (place.has("colours")) {
            JSONObject coloursAt = place.getJSONObject("colours");
            int[] colours;
            if (place.has("wheels")) {
                colours = Arrays.copyOf(GameArt.pixels(read(coloursAt, RACER_COLOURS * 2), 0, "rgba16", RACER_COLOURS, 1), 256);
                byte[] wheels = read(new JSONObject().put("at", place.getString("wheels")), 128);
                System.arraycopy(GameArt.pixels(wheels, 0, "rgba16", 64, 1), 0, colours, RACER_COLOURS, 64);
            } else {
                colours = GameArt.pixels(read(coloursAt, 512), 0, "rgba16", 256, 1);
            }
            byte[] numbers = read(place, width * height);
            pixels = new int[width * height];
            for (int i = 0; i < pixels.length; i++) pixels[i] = colours[numbers[i] & 0xFF];
        } else {
            pixels = GameArt.pixels(read(place, width * height * 2), 0, "rgba16", width, height);
        }

        JSONArray crop = place.optJSONArray("crop");
        int left = 0, top = 0, wide = width, high = height;
        if (crop != null) {
            left = crop.getInt(0);
            top = crop.getInt(1);
            wide = crop.getInt(2);
            high = crop.getInt(3);
        }
        boolean mirror = place.optBoolean("mirror");
        int[] result = new int[wide * high];
        for (int i = 0; i < result.length; i++) {
            int x = i % wide;
            result[i] = pixels[(top + i / wide) * width + left + (mirror ? wide - 1 - x : x)];
        }
        if (place.optBoolean("cut")) cut(result, wide, high);
        return Bitmap.createBitmap(result, wide, high, Bitmap.Config.ARGB_8888);
    }

    /** Clears the dark pixels that can be reached from the edges */
    private static void cut(int[] pixels, int width, int height) {
        for (boolean more = true; more; ) {
            more = false;
            for (int i = 0; i < pixels.length; i++) {
                int x = i % width, y = i / width;
                if (pixels[i] == 0 || !dark(pixels[i])) continue;
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1 || pixels[i - 1] == 0 || pixels[i + 1] == 0
                        || pixels[i - width] == 0 || pixels[i + width] == 0) {
                    pixels[i] = 0;
                    more = true;
                }
            }
        }
    }

    private static boolean dark(int colour) {
        return (colour >> 16 & 0xFF) < 40 && (colour >> 8 & 0xFF) < 40 && (colour & 0xFF) < 40;
    }

    private byte[] read(JSONObject place, int size) throws JSONException {
        int at = filesAt + Integer.parseInt(place.getString("at"), 16);
        ByteBuffer file = rom;
        int start = at;
        if (rom.getInt(at) == MIO0) {
            file = files.get(at);
            if (file == null) files.put(at, file = GameArt.unzip(rom, at));
            start = place.has("in") ? Integer.parseInt(place.getString("in"), 16) : 0;
        }
        return Arrays.copyOfRange(file.array(), start, start + size);
    }
}
