package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads pictures and 3D models from the player's own copy of Rocket: Robot on Wheels. Art is one of:
 * "picture": a picture's number in the game's list, with the left, top, width and height to "crop" and a "colour" that
 * grey ones are painted with.
 * "model": where an object is in the ROM. It has all of its parts, except for the ones with an id that's in "hide".
 * "move" has how much to move a part with an id: forward, left and up. It's seen from "turn" and "tilt" degrees.
 */
final class RocketRom implements GameArt {
    private static final int HEADER = 12; // From the start of the game's files
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int MIRRORED = 1, STRETCHED = 2; // At the edges of a picture
    private static final int BOTH_SIDES = 1, HOLES = 4, CLEAR_CORNERS = 8, CLEAR = 0x100, MIX = 0x300, FROM_COLOUR = 0x200, TO_COLOUR = 0x300; // Of a material

    private static final int SOLID = 200; // How much of 255 something covers to be drawn

    // Objects that are only places, paths, sounds and the like, and those that don't have parts. The others do.
    private static final Set<Integer> UNSEEN = new HashSet<>(Arrays.asList(19, 20, 21, 22, 23, 24, 25, 26, 30, 31, 32, 33, 37,
            42, 58, 61, 64, 67, 69, 76, 83, 88, 109, 111, 113, 116, 127, 132, 135, 140));
    private static final Set<Integer> WITHOUT_PARTS = new HashSet<>(Arrays.asList(11, 40, 41, 59, 129));

    private static final class Picture {
        int width, height;
        int[] pixels;
    }

    private static final class Material {
        int flags, edgeX, edgeY, colour = 0xFFFFFFFF;
        double scaleX, scaleY;
        boolean clear; // Like glass, shadows and glows
        Picture picture; // Null if it's only a colour
    }

    private static final class Corner {
        final double[] place = new double[3];
        double x, y; // In the picture, before the material's scale
        int colour;
    }

    private static final class Face {
        final Corner[] corners = new Corner[3];
        Material material;
        boolean lit, clear;
    }

    private final ByteBuffer mRom;
    private final int mFilesAt, mMaterials, mPictures;
    private final Map<Integer, Material> mKnown = new HashMap<>();

    RocketRom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mFilesAt = filesAt;
        mMaterials = mRom.getShort(filesAt + HEADER + 4) & 0xFFFF;
        mPictures = filesAt + mRom.getInt(filesAt + HEADER + 12);
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("model")) {
            List<Face> faces = new ArrayList<>();
            add(faces, (int) Long.parseLong(place.getString("model"), 16), new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, 0}},
                    place.optJSONArray("hide"), place.optJSONObject("move"), true);
            return draw(faces, Math.toRadians(place.optDouble("turn", 30)), Math.toRadians(place.optDouble("tilt", 10)));
        }
        Picture picture = picture(place.getInt("picture"));
        int[] pixels = new int[picture.pixels.length];
        int colour = Color.parseColor(place.optString("colour", "#FFFFFF"));
        for (int i = 0; i < pixels.length; i++) { // They're kept upside down
            pixels[i] = times(picture.pixels[(picture.height - 1 - i / picture.width) * picture.width + i % picture.width], colour);
        }
        Bitmap result = Bitmap.createBitmap(pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888);
        JSONArray crop = place.optJSONArray("crop");
        return crop == null ? result : Bitmap.createBitmap(result, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    private static int times(int colour, int by) {
        int result = colour & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) result |= (colour >> shift & 0xFF) * (by >> shift & 0xFF) / 255 << shift;
        return result;
    }

    /** Unpacks bytes and repeats of earlier ones. Bits say which is which. */
    private byte[] unpack(int at, int size, int kind) {
        if (kind > 1 || size < 0 || size > 0x80000) throw new IllegalArgumentException("Not packed");
        int shift = kind == 0 ? 10 : 11, longest = kind == 0 ? 0x3F : 0x1F;
        // A repeat has how far back in its high bits and how long in its low bits
        int back = 16 - shift, bits = 0, left = 0, done = 0;
        byte[] result = new byte[size];
        while (done < size) {
            if (left-- == 0) {
                bits = mRom.get(at++);
                left = 7;
            }
            if ((bits >> left & 1) == 0) {
                result[done++] = mRom.get(at++);
            } else {
                int repeat = mRom.getShort(at) & 0xFFFF, from = done - (repeat >> back);
                at += 2;
                for (int i = (repeat & longest) + 2; i > 0 && done < size; i--) result[done++] = result[from++];
            }
        }
        return result;
    }

    private Picture picture(int number) {
        int at = mFilesAt + mRom.getInt(mPictures + number * 4);
        Picture picture = new Picture();
        picture.width = mRom.getShort(at) & 0xFFFF;
        picture.height = mRom.getShort(at + 2) & 0xFFFF;
        int size = mRom.get(at + 4), format = mRom.get(at + 5), row = mRom.getShort(at + 6) & 0xFFFF;
        int packed = mRom.getInt(at + 20), start = at + 24, colours = start + packed;
        byte[] data = mRom.get(at + 16) == 0 ? Arrays.copyOfRange(mRom.array(), start, start + mRom.getInt(at + 8))
                : unpack(start, mRom.getInt(at + 8), mRom.get(at + 17));
        picture.pixels = new int[picture.width * picture.height];
        for (int i = 0; i < picture.pixels.length; i++) {
            int x = i % picture.width, y = i / picture.width;
            // Every second row has its halves of 8 bytes the other way around, which is how the console wants it
            int from = y * row + ((size == 0 ? x / 2 : x << size - 1) ^ (y % 2 == 1 && picture.height > 1 ? 4 : 0));
            int value = data[from] & 0xFF;
            if (size == 0) value = value >> (x % 2 == 0 ? 4 : 0) & 15;
            if (size == 2) {
                picture.pixels[i] = colour(value << 8 | data[from + 1] & 0xFF);
            } else if (format == 2) {
                picture.pixels[i] = colour(mRom.getShort(colours + value * 2));
            } else { // Its brightness is also how solid it is
                picture.pixels[i] = (size == 0 ? value * 17 : value) * 0x1010101;
            }
        }
        return picture;
    }

    private static int colour(int c) {
        return ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11 & 31) * 255 / 31 << 16 | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
    }

    private Material material(int number) {
        Material known = mKnown.get(number);
        if (known != null) return known;
        if (number < 0 || number >= mMaterials) throw new IllegalArgumentException("Material " + number);
        Material material = new Material();
        int value = mRom.getInt(mFilesAt + HEADER + 16 + number * 4);
        if (value < 0) {
            material.colour = value | 0xFF000000;
        } else {
            int at = mFilesAt + value;
            material.flags = mRom.getShort(at + 4) & 0xFFFF;
            material.edgeX = mRom.get(at + 10);
            material.edgeY = mRom.get(at + 11);
            material.colour = mRom.getInt(at + 12) >>> 8 | mRom.getInt(at + 12) << 24;
            material.clear = (material.flags & CLEAR) != 0 && material.colour >>> 24 < SOLID;
            Picture picture = picture(mRom.getShort(at + 28) & 0xFFFF);
            boolean mirrorX = (material.edgeX & MIRRORED) != 0, mirrorY = (material.edgeY & MIRRORED) != 0;
            material.scaleX = picture.width * (mRom.getShort(at + 6) & 0xFFFF) / 256 / (mirrorX ? 2048.0 : 4096.0);
            material.scaleY = picture.height * (mRom.getShort(at + 8) & 0xFFFF) / 256 / (mirrorY ? 2048.0 : 4096.0);
            if ((material.flags & HOLES) == 0) {
                for (int i = 0; i < picture.pixels.length; i++) picture.pixels[i] |= 0xFF000000;
            }
            material.picture = mirrored(picture, mirrorX, mirrorY);
        }
        mKnown.put(number, material);
        return material;
    }

    /** A picture twice as wide or high if it's mirrored when it repeats */
    private static Picture mirrored(Picture picture, boolean mirrorX, boolean mirrorY) {
        if (!mirrorX && !mirrorY) return picture;
        Picture result = new Picture();
        result.width = picture.width * (mirrorX ? 2 : 1);
        result.height = picture.height * (mirrorY ? 2 : 1);
        result.pixels = new int[result.width * result.height];
        for (int i = 0; i < result.pixels.length; i++) {
            int x = i % result.width, y = i / result.width;
            if (x >= picture.width) x = result.width - 1 - x;
            if (y >= picture.height) y = result.height - 1 - y;
            result.pixels[i] = picture.pixels[y * picture.width + x];
        }
        return result;
    }

    private static int aligned(int at) {
        return at + 3 & ~3;
    }

    /**
     * Adds an object and its parts
     * @param place A row for what each of x, y and z is turned into, then one for the move
     * @return Where the next object is
     */
    private int add(List<Face> faces, int record, double[][] place, JSONArray hide, JSONObject move, boolean first) throws JSONException {
        int start = aligned(record), end = start + mRom.getInt(start + 4), at = start + 8;
        int kind = mRom.getInt(at), id = mRom.getInt(at + 4);
        if (UNSEEN.contains(kind)) {
            if (first) throw new IllegalArgumentException("Nothing to see");
            return end;
        }
        boolean hidden = false;
        for (int i = 0; hide != null && i < hide.length(); i++) hidden |= hide.getInt(i) == id;
        at += 8;
        int parts = 0;
        boolean hasParts = !WITHOUT_PARTS.contains(kind);
        if (hasParts) {
            parts = mRom.getInt(at);
            at += 4;
        }
        if (parts < 0 || parts > 200 || end > mRom.capacity()) throw new IllegalArgumentException("Not an object");
        if (!first) {
            double[] by = new double[3], turn = new double[3];
            JSONArray extra = move == null ? null : move.optJSONArray(Integer.toString(id));
            for (int i = 0; i < 3; i++) {
                by[i] = mRom.getFloat(at + i * 4) + (extra == null ? 0 : extra.getDouble(i));
                turn[i] = mRom.getFloat(at + 12 + i * 4);
            }
            place = then(turned(by, turn), place);
        }
        at = aligned(at + 24);
        at = aligned(at + mRom.getInt(at + 4)) + 4; // After its properties and flags
        int size = mRom.getInt(at);
        if (size > 0 && !hidden) model(faces, ByteBuffer.wrap(unpack(at + 8, size, 0)), place);
        int next = end;
        for (int i = 0; i < parts; i++) next = add(hidden ? new ArrayList<>() : faces, next, place, hide, move, false);
        return next;
    }

    /** @param turn The direction of the axis, as long as how far it's turned around it */
    private static double[][] turned(double[] move, double[] turn) {
        double angle = Math.sqrt(turn[0] * turn[0] + turn[1] * turn[1] + turn[2] * turn[2]);
        if (angle < 1e-6) return new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, move};
        double x = turn[0] / angle, y = turn[1] / angle, z = turn[2] / angle, sin = Math.sin(angle), cos = Math.cos(angle), rest = 1 - cos;
        return new double[][] {
                {rest * x * x + cos, rest * x * y + sin * z, rest * x * z - sin * y},
                {rest * x * y - sin * z, rest * y * y + cos, rest * y * z + sin * x},
                {rest * x * z + sin * y, rest * y * z - sin * x, rest * z * z + cos}, move};
    }

    private static double[][] then(double[][] first, double[][] second) {
        double[][] both = new double[4][3];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 3; column++) {
                for (int i = 0; i < 3; i++) both[row][column] += first[row][i] * second[i][column];
                if (row == 3) both[row][column] += second[3][column];
            }
        }
        return both;
    }

    private void model(List<Face> faces, ByteBuffer model, double[][] place) {
        int points = model.getShort(), scale = model.getShort();
        int pointsAt = 8, pictureAt = pointsAt + points * 6 + 2, pictures = model.getShort(pictureAt - 2);
        int coloursAt = pictureAt + pictures * 4 + 2, colours = model.getShort(coloursAt - 2);
        model.position(coloursAt + colours * 3);
        Corner[] corners = new Corner[model.getShort()];
        for (int i = 0; i < corners.length; i++) {
            Corner corner = corners[i] = new Corner();
            int point = pointsAt + model.getShort() * 6;
            for (int axis = 0; axis < 3; axis++) {
                corner.place[axis] = place[3][axis];
                for (int j = 0; j < 3; j++) corner.place[axis] += model.getShort(point + j * 2) * place[j][axis] / scale;
            }
            if (pictures > 0) {
                int number = model.getShort();
                if (number != -1) {
                    corner.x = model.getShort(pictureAt + number * 4);
                    corner.y = model.getShort(pictureAt + number * 4 + 2);
                }
            }
            int number = model.getShort(), from = number == -1 ? model.position() : coloursAt + number * 3;
            corner.colour = (model.get(from) & 0xFF) << 16 | (model.get(from + 1) & 0xFF) << 8 | model.get(from + 2) & 0xFF;
            if (number == -1) model.position(from + 3);
            corner.colour |= (number == -1 ? 0xFF : model.get() & 0xFF) << 24;
        }
        model.getShort();

        Corner[] ready = new Corner[32];
        Material material = new Material();
        boolean lit = false;
        int next = 0;
        while (true) {
            int command = model.get(), at = model.position();
            switch (command) {
                case 13:
                    return;
                case 0: // Starts a part that can be drawn on its own
                    model.position(at + 20);
                    break;
                case 1: // A name
                    while (model.get() != 0);
                    break;
                case 2: case 3:
                    model.position(at + 4);
                    break;
                case 4: case 12:
                    model.position(at + 1);
                    break;
                case 5: case 6:
                    lit = command == 5;
                    break;
                case 7:
                    material = material(model.getShort());
                    break;
                case 8:
                    int count = model.get(), to = model.get();
                    System.arraycopy(corners, next, ready, to, count);
                    next += count;
                    break;
                case 9:
                    for (int i = model.get(); i > 0; i--) {
                        int numbers = model.getShort();
                        Face face = new Face();
                        for (int j = 0; j < 3; j++) face.corners[j] = ready[numbers >> j * 5 & 31];
                        face.material = material;
                        face.lit = lit;
                        face.clear = material.clear || (material.flags & CLEAR_CORNERS) != 0 && face.corners[0].colour >>> 24 < SOLID;
                        faces.add(face);
                    }
                    break;
                case 10:
                    model.position(at + 2);
                    break;
                case 11:
                    break;
                default:
                    throw new IllegalArgumentException("Model command " + command);
            }
        }
    }

    private static Bitmap draw(List<Face> all, double turn, double tilt) {
        List<Face> faces = new ArrayList<>();
        for (Face face : all) {
            if (!face.clear) faces.add(face);
        }
        if (faces.isEmpty()) faces = all; // It's made of glass
        if (faces.isEmpty()) throw new IllegalArgumentException("Empty model");
        double sinTurn = Math.sin(turn), cosTurn = Math.cos(turn), sinTilt = Math.sin(tilt), cosTilt = Math.cos(tilt);
        float[][][] seen = new float[faces.size()][3][8];
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (int i = 0; i < seen.length; i++) {
            Face face = faces.get(i);
            for (int j = 0; j < 3; j++) {
                float[] corner = seen[i][j];
                double[] place = face.corners[j].place; // x is forward, y left and z up
                double near = place[0] * cosTurn + place[1] * sinTurn;
                corner[0] = (float) (place[1] * cosTurn - place[0] * sinTurn);
                corner[1] = (float) (near * sinTilt - place[2] * cosTilt);
                corner[2] = (float) (near * cosTilt + place[2] * sinTilt);
                corner[3] = (float) (face.corners[j].x * face.material.scaleX);
                corner[4] = (float) (face.corners[j].y * face.material.scaleY);
                left = Math.min(left, corner[0]);
                right = Math.max(right, corner[0]);
                top = Math.min(top, corner[1]);
                bottom = Math.max(bottom, corner[1]);
            }
        }
        float scale = MODEL_SIZE / Math.max(right - left, bottom - top);
        ModelPicture result = new ModelPicture(MODEL_SIZE);
        for (int i = 0; i < seen.length; i++) {
            Face face = faces.get(i);
            Material material = face.material;
            float[][] corners = seen[i];
            for (float[] corner : corners) {
                corner[0] = (corner[0] - (left + right) / 2) * scale + MODEL_SIZE / 2f;
                corner[1] = (corner[1] - (top + bottom) / 2) * scale + MODEL_SIZE / 2f;
                corner[2] *= scale;
            }
            float area = (corners[1][0] - corners[0][0]) * (corners[2][1] - corners[0][1])
                    - (corners[2][0] - corners[0][0]) * (corners[1][1] - corners[0][1]);
            if (area > 0 && (material.flags & BOTH_SIDES) == 0) continue;
            int[] pixels = material.picture == null ? null : material.picture.pixels;
            int mix = pixels == null ? 0 : material.flags & MIX;
            boolean mixed = mix == FROM_COLOUR || mix == TO_COLOUR;
            if (mixed) pixels = mixed(pixels, material.colour, average(face), mix == TO_COLOUR);
            for (int j = 0; j < 3; j++) {
                int colour = mixed || face.lit ? 0xFFFFFF : face.corners[j].colour;
                if (material.picture == null) colour = times(colour, material.colour);
                for (int k = 0; k < 3; k++) corners[j][5 + k] = (colour >> 16 - k * 8 & 0xFF) / 255f;
            }
            result.triangle(corners[0], corners[1], corners[2], face.lit, pixels,
                    pixels == null ? 0 : material.picture.width, pixels == null ? 0 : material.picture.height,
                    (material.edgeX & STRETCHED) != 0, (material.edgeY & STRETCHED) != 0);
        }
        return result.bitmap();
    }

    private static int average(Face face) {
        if (face.lit) return 0xFFFFFF;
        int result = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int sum = 0;
            for (Corner corner : face.corners) sum += corner.colour >> shift & 0xFF;
            result |= sum / 3 << shift;
        }
        return result;
    }

    /** Grey pictures say how much there is of each of two colours */
    private static int[] mixed(int[] grey, int colour, int light, boolean around) {
        int[] result = new int[grey.length];
        for (int i = 0; i < grey.length; i++) {
            result[i] = grey[i] & 0xFF000000;
            for (int shift = 0; shift < 24; shift += 8) {
                int from = (around ? light : colour) >> shift & 0xFF, to = (around ? colour : light) >> shift & 0xFF;
                result[i] |= from + (to - from) * (grey[i] >> shift & 0xFF) / 255 << shift;
            }
        }
        return result;
    }
}
