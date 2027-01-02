package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Reads the player's own copy of Tonic Trouble. Art is one of:
 * "picture": the number of a drawn picture with its "width" and "height", and "mask", the number of the one with its opacity.
 * "parts": a 3D model, seen from "turn" and "tilt" degrees. The game puts models together while it runs, so each part says where
 * its corners are in the ROM, how many it has, where its triangles are, what it's covered with, how it's turned (three rows, in
 * thousandths) and its place (in hundredths). What covers it is a colour, or the kind of texture ("b" has 16 colours, "c" has 256
 * and "r" has a mask), its number, where its colours are or the number of its mask, its width and its height.
 */
final class TonicTroubleRom implements GameArt {
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int CORNER = 16, MOST_CORNERS = 1024, MOST_TRIANGLES = 1024;
    private static final float SMALLER = 64; // Corners' places are this many times as big as the parts' places
    private static final int PACKED = 0x40, UNPACKED = 0; // First byte of a picture's place
    private static final int PICTURES = 0x499224; // What places of pictures count from
    private static final int NOT_PACKED_BEFORE = 4; // And for the ones that aren't packed, they're this much too high

    private static final class Texture {
        int width, height;
        int[] pixels; // Or null for only a colour
    }

    private final ByteBuffer mRom;
    private final int mPictures;

    /** @param filesAt Where the list with the places of pictures is */
    TonicTroubleRom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mPictures = filesAt;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("parts")) return model(place);
        int width = place.getInt("width"), height = place.getInt("height");
        return Bitmap.createBitmap(masked(number(place.getString("picture")), number(place.getString("mask")), width, height), width, height,
                Bitmap.Config.ARGB_8888);
    }

    private static int number(String hex) {
        return Integer.parseInt(hex, 16);
    }

    private ByteBuffer picture(int number, int size) {
        int about = mRom.getInt(mPictures + number * 4), at = (about & 0xFFFFFF) + PICTURES;
        byte[] result = new byte[size];
        if (about >>> 24 == UNPACKED) {
            for (int i = 0; i < size; i++) result[i] = mRom.get(at - NOT_PACKED_BEFORE + i);
        } else if (about >>> 24 == PACKED) {
            unpack(at, result);
        } else {
            throw new IllegalArgumentException("No picture " + number);
        }
        return ByteBuffer.wrap(result);
    }

    /** Unpacks Yay0: bytes and repeats of earlier ones, where flags, repeats and bytes are apart */
    private void unpack(int at, byte[] result) {
        if (mRom.getInt(at) != 0x59617930) throw new IllegalArgumentException("Not packed");
        if (mRom.getInt(at + 4) < result.length) throw new IllegalArgumentException("Smaller than it should be");
        int flagsAt = at + 16, repeatsAt = at + mRom.getInt(at + 8), bytesAt = at + mRom.getInt(at + 12);
        for (int i = 0, done = 0; done < result.length; i++) {
            if ((mRom.get(flagsAt + i / 8) >> 7 - i % 8 & 1) != 0) {
                result[done++] = mRom.get(bytesAt++);
                continue;
            }
            int repeat = mRom.getShort(repeatsAt) & 0xFFFF, back = (repeat & 0xFFF) + 1, left = repeat >> 12;
            repeatsAt += 2;
            left = left == 0 ? (mRom.get(bytesAt++) & 0xFF) + 18 : left + 2;
            for (; left > 0 && done < result.length; left--, done++) result[done] = result[done - back];
        }
    }

    private static int colour(int c) {
        return ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11 & 31) * 255 / 31 << 16 | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
    }

    /** One of 16 */
    private static int small(ByteBuffer file, int i) {
        return file.get(i / 2) >> (i % 2 == 0 ? 4 : 0) & 15;
    }

    private int[] masked(int number, int mask, int width, int height) {
        int[] pixels = new int[width * height];
        ByteBuffer colours = picture(number, pixels.length * 2), opacity = picture(mask, pixels.length / 2);
        for (int i = 0; i < pixels.length; i++) pixels[i] = colour(colours.getShort(i * 2)) & 0xFFFFFF | small(opacity, i) * 17 << 24;
        return pixels;
    }

    private Texture texture(String cover) {
        Texture result = new Texture();
        String[] about = cover.split(":");
        if (about.length == 1) return result;
        int number = number(about[1]), other = number(about[2]);
        result.width = Integer.parseInt(about[3]);
        result.height = Integer.parseInt(about[4]);
        if (about[0].equals("r")) {
            result.pixels = masked(number, other, result.width, result.height);
            return result;
        }
        boolean big = about[0].equals("c");
        result.pixels = new int[result.width * result.height];
        ByteBuffer file = picture(number, big ? result.pixels.length : result.pixels.length / 2);
        for (int i = 0; i < result.pixels.length; i++) {
            result.pixels[i] = colour(mRom.getShort(other + (big ? file.get(i) & 0xFF : small(file, i)) * 2));
        }
        return result;
    }

    /** Turns to how we look at it: to the right, up and near. In the game, the third number is up. */
    private static float[] look(float[] place, double turn, double tilt) {
        double far = place[1] * Math.cos(turn) - place[0] * Math.sin(turn);
        return new float[] {(float) (place[0] * Math.cos(turn) + place[1] * Math.sin(turn)),
                (float) (place[2] * Math.cos(tilt) + far * Math.sin(tilt)), (float) (place[2] * Math.sin(tilt) - far * Math.cos(tilt))};
    }

    private static float[] turned(float[] from, String[] about) {
        float[] result = new float[3];
        for (int i = 0; i < 9; i++) result[i % 3] += from[i / 3] * Integer.parseInt(about[4 + i]) / 1000;
        return result;
    }

    private static final class Part {
        float[][] places, lit;
        float[] x, y;
        int[][] triangles;
        Texture texture;
        int colour;
    }

    private Part part(String[] about, double turn, double tilt) {
        Part part = new Part();
        int at = number(about[0]), count = Integer.parseInt(about[1]);
        if (count > MOST_CORNERS) throw new IllegalArgumentException("Too many corners: " + count);
        part.texture = texture(about[3]);
        part.colour = part.texture.pixels == null ? number(about[3]) : 0xFFFFFF;
        part.places = new float[count][];
        part.lit = new float[count][];
        part.x = new float[count];
        part.y = new float[count];
        boolean shiny = part.texture.pixels != null; // Without places in the texture, it's what the part reflects
        for (int i = 0; i < count; i++, at += CORNER) {
            float[] place = turned(new float[] {mRom.getShort(at) / SMALLER, mRom.getShort(at + 2) / SMALLER, mRom.getShort(at + 4) / SMALLER}, about);
            for (int j = 0; j < 3; j++) place[j] += Integer.parseInt(about[13 + j]) / 100f;
            part.places[i] = look(place, turn, tilt);
            float[] direction = look(turned(new float[] {mRom.get(at + 12), mRom.get(at + 13), mRom.get(at + 14)}, about), turn, tilt);
            float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
            for (int j = 0; j < 3; j++) direction[j] /= Math.max(length, 0.001f);
            part.lit[i] = direction;
            part.x[i] = mRom.getShort(at + 8) / 32f;
            part.y[i] = mRom.getShort(at + 10) / 32f;
            shiny &= part.x[i] == part.x[0] && part.y[i] == part.y[0];
        }
        for (int i = 0; shiny && i < count; i++) {
            part.x[i] = (part.lit[i][0] + 1) / 2 * (part.texture.width - 0.1f);
            part.y[i] = (1 - part.lit[i][1]) / 2 * (part.texture.height - 0.1f);
        }
        part.triangles = triangles(number(about[2]));
        return part;
    }

    /** Follows the commands for the console's graphics chip */
    private int[][] triangles(int at) {
        int[][] result = new int[MOST_TRIANGLES][];
        int count = 0, first = 0;
        for (; ; at += 8) {
            int one = mRom.getInt(at), two = mRom.getInt(at + 4);
            switch (one >>> 24) {
                case 0xDF: return Arrays.copyOf(result, count);
                case 1: first = (two & 0xFFFFFF) / CORNER - ((one & 0xFF) / 2 - (one >> 12 & 0xFF)); break; // Corners take places of earlier ones
                case 6: result[count++] = corners(two, first); // And the other one
                case 5: result[count++] = corners(one, first); break;
                default: throw new IllegalArgumentException("Not a triangle at " + at);
            }
        }
    }

    private static int[] corners(int numbers, int first) {
        return new int[] {(numbers >> 16 & 0xFF) / 2 + first, (numbers >> 8 & 0xFF) / 2 + first, (numbers & 0xFF) / 2 + first};
    }

    private Bitmap model(JSONObject place) throws JSONException {
        double turn = Math.toRadians(place.optDouble("turn", 0)), tilt = Math.toRadians(place.optDouble("tilt", 12));
        JSONArray about = place.getJSONArray("parts");
        Part[] parts = new Part[about.length()];
        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (int i = 0; i < parts.length; i++) {
            parts[i] = part(about.getString(i).split(" "), turn, tilt);
            for (float[] corner : parts[i].places) {
                left = Math.min(left, corner[0]);
                right = Math.max(right, corner[0]);
                bottom = Math.min(bottom, corner[1]);
                top = Math.max(top, corner[1]);
            }
        }
        float scale = (MODEL_SIZE - 4) / Math.max(0.01f, Math.max(right - left, top - bottom));
        ModelPicture result = new ModelPicture(MODEL_SIZE);
        for (Part part : parts) {
            float[][] corners = new float[part.places.length][];
            for (int i = 0; i < corners.length; i++) {
                float[] to = part.places[i], lit = part.lit[i];
                float light = Math.max(0.55f, Math.min(1.1f, 0.6f + 0.5f * (lit[0] * -0.3f + lit[1] * 0.5f + lit[2] * 0.8f)));
                corners[i] = new float[] {MODEL_SIZE / 2f + (to[0] - (left + right) / 2) * scale, MODEL_SIZE / 2f - (to[1] - (bottom + top) / 2) * scale,
                        to[2] * scale, part.x[i], part.y[i], (part.colour >> 16 & 0xFF) / 255f * light, (part.colour >> 8 & 0xFF) / 255f * light,
                        (part.colour & 0xFF) / 255f * light};
            }
            for (int[] t : part.triangles) {
                result.triangle(corners[t[0]], corners[t[1]], corners[t[2]], false, part.texture.pixels, part.texture.width, part.texture.height, false, false);
            }
        }
        return result.bitmap();
    }
}
