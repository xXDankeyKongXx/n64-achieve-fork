package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Reads pictures and 3D models from the player's own copy of Diddy Kong Racing. They are found by the SHA-1 of
 * their compressed data, so the same art is found in every version. Art is one of:
 * "pictures": SHA-1s of pictures that belong together, joined into one, or
 * "model": the SHA-1 of a model, seen from "turn" and "tilt" degrees. "zoom" enlarges the part around "x" and "y".
 * Models stand with their arms out, unless "pose" has the SHA-1 of one of their animations and "frame" a moment in it.
 */
final class DiddyKongRacingRom implements GameArt {
    // Parts of the game's data, each with the part that lists where its files are
    private static final int TEXTURES = 2, TEXTURES_LIST = 3, PICTURES = 4, PICTURES_LIST = 5, MODELS_LIST = 28, MODELS = 29,
            ANIMATIONS_LIST = 31, ANIMATIONS = 32;
    private static final int TEXTURE_HEADER = 32;
    private static final int INTERLACED = 0x400, CLAMP_X = 0x40, CLAMP_Y = 0x80;
    private static final String[] FORMATS = {"rgba32", "rgba16", "i8", "i4", null, "ia8"};
    private static final int NO_TEXTURE = 0xFF, HAS_COLOURS = 0xFF;
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges

    private final ByteBuffer mRom;
    private final int mPartsAt;
    private final List<byte[]> mTextures;
    private final Map<String, byte[]> mFiles = new HashMap<>();

    private static final class Texture {
        int width, height, left, top, flags;
        int[] pixels;
    }

    /** @param partsAt Where the list of the data's parts is */
    DiddyKongRacingRom(byte[] rom, int partsAt) {
        int swap = GameArt.swap(rom);
        byte[] ordered = rom;
        if (swap != 0) {
            ordered = new byte[rom.length & ~3];
            for (int i = 0; i < ordered.length; i++) ordered[i] = rom[i ^ swap];
        }
        mRom = ByteBuffer.wrap(ordered);
        mPartsAt = partsAt;
        mTextures = files(TEXTURES, TEXTURES_LIST);
        List<byte[]> all = new ArrayList<>(mTextures);
        all.addAll(files(PICTURES, PICTURES_LIST));
        all.addAll(files(MODELS, MODELS_LIST));
        all.addAll(files(ANIMATIONS, ANIMATIONS_LIST));
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            for (byte[] file : all) {
                StringBuilder hex = new StringBuilder();
                for (byte each : sha1.digest(file)) hex.append(String.format("%02x", each));
                mFiles.put(hex.toString(), file);
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private int partAt(int part) {
        int count = mRom.getInt(mPartsAt);
        int data = mPartsAt + (4 * (count + 2) + 15 & ~15); // Follows the list: a count, then count + 1 places
        return data + mRom.getInt(mPartsAt + 4 + part * 4);
    }

    private List<byte[]> files(int part, int listPart) {
        int at = partAt(part);
        int list = partAt(listPart);
        List<byte[]> files = new ArrayList<>();
        for (; mRom.getInt(list + 4) != -1; list += 4) {
            int start = at + mRom.getInt(list);
            files.add(Arrays.copyOfRange(mRom.array(), start, at + mRom.getInt(list + 4)));
        }
        return files;
    }

    private byte[] file(String sha1) {
        byte[] file = mFiles.get(sha1);
        if (file == null) throw new IllegalArgumentException("No file " + sha1);
        return file;
    }

    /** Compressed files start with their size, lowest byte first, and one more byte */
    private static byte[] unpack(byte[] file, int at) {
        int size = Integer.reverseBytes(ByteBuffer.wrap(file).getInt(at));
        if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
        byte[] result = new byte[size];
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(file, at + 5, file.length - at - 5);
            int done = 0;
            while (done < size) {
                int count = inflater.inflate(result, done, size - done);
                if (count == 0) throw new IllegalArgumentException("File ends early");
                done += count;
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException(e);
        } finally {
            inflater.end();
        }
        return result;
    }

    private static Texture texture(byte[] file) {
        byte[] data = file[0x1D] != 0 ? unpack(file, TEXTURE_HEADER) : file;
        Texture texture = new Texture();
        texture.width = data[0] & 0xFF;
        texture.height = data[1] & 0xFF;
        texture.left = data[3];
        texture.top = data[4];
        texture.flags = ByteBuffer.wrap(data).getShort(6);
        int format = data[2] & 15;
        if (format >= FORMATS.length || FORMATS[format] == null) throw new IllegalArgumentException("Format " + format);
        if ((texture.flags & INTERLACED) != 0) {
            // Every second row has the halves of each piece swapped
            int row = texture.width * (format == 0 ? 32 : format == 1 ? 16 : format == 3 ? 4 : 8) / 8;
            int half = format == 0 ? 8 : 4;
            for (int y = 1; y < texture.height; y += 2) {
                int start = TEXTURE_HEADER + y * row;
                for (int x = 0; x + 2 * half <= row; x += 2 * half) {
                    for (int i = start + x; i < start + x + half; i++) {
                        byte other = data[i];
                        data[i] = data[i + half];
                        data[i + half] = other;
                    }
                }
            }
        }
        texture.pixels = GameArt.pixels(data, TEXTURE_HEADER, FORMATS[format], texture.width, texture.height);
        return texture;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("model")) {
            byte[] model = unpack(file(place.getString("model")), 0);
            if (place.has("pose")) pose(model, unpack(file(place.getString("pose")), 0), place.getInt("frame"));
            return model(model, Math.toRadians(place.getDouble("turn")),
                    Math.toRadians(place.optDouble("tilt", 0)), place.optDouble("zoom", 1),
                    place.optDouble("x", 0.5), place.optDouble("y", 0.5));
        }
        return picture(place.getJSONArray("pictures"));
    }

    private Bitmap picture(JSONArray names) throws JSONException {
        List<Texture> pieces = new ArrayList<>();
        int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = 0, bottom = 0, below = 0;
        for (int i = 0; i < names.length(); i++) {
            Texture piece = texture(file(names.getString(i)));
            if (piece.left == 0 && piece.top == 0) { // Has no place of its own: goes below the one before
                piece.top = below;
                below += piece.height;
            }
            pieces.add(piece);
            left = Math.min(left, piece.left);
            top = Math.min(top, piece.top);
            right = Math.max(right, piece.left + piece.width);
            bottom = Math.max(bottom, piece.top + piece.height);
        }
        Bitmap result = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888);
        for (Texture piece : pieces) {
            result.setPixels(piece.pixels, 0, piece.width, piece.left - left, piece.top - top, piece.width, piece.height);
        }
        return result;
    }

    /**
     * Moves a model's points. An animation has a count of frames, then for each frame 12 bytes about the whole model and
     * how far each moving point is from its place in the model (first frame) or in the frame before.
     */
    private static void pose(byte[] file, byte[] animation, int frame) {
        ByteBuffer model = ByteBuffer.wrap(file);
        ByteBuffer moves = ByteBuffer.wrap(animation);
        if (frame >= moves.getInt(0)) throw new IllegalArgumentException("No frame " + frame);
        int moving = model.getShort(0x4A), numbersAt = model.getInt(0x4C);
        int[] moved = new int[moving * 3];
        int next = 16;
        for (int i = 0; i < moved.length; i++, next += 2) moved[i] = moves.getShort(next);
        for (int f = 1; f <= frame; f++) {
            next += 12;
            for (int i = 0; i < moved.length; i++) moved[i] += moves.get(next++);
        }
        for (int point = 0; point < model.getShort(0x24); point++) {
            int number = model.getShort(numbersAt + point * 2); // -1 if it doesn't move
            if (number < 0) continue;
            for (int i = 0; i < 3; i++) {
                int at = model.getInt(4) + point * 10 + i * 2;
                model.putShort(at, (short) (model.getShort(at) + moved[number * 3 + i]));
            }
        }
    }

    private Bitmap model(byte[] file, double turn, double tilt, double zoom, double centerX, double centerY) {
        ByteBuffer data = ByteBuffer.wrap(file);
        int texturesAt = data.getInt(0), pointsAt = data.getInt(4), facesAt = data.getInt(8), groupsAt = data.getInt(0x38);
        int groups = data.getShort(0x28);
        Texture[] textures = new Texture[data.getShort(0x22)];
        for (int i = 0; i < textures.length; i++) textures[i] = texture(mTextures.get(data.getInt(texturesAt + i * 8)));

        float[][] points = new float[data.getShort(0x24)][3];
        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (int i = 0; i < points.length; i++) {
            int at = pointsAt + i * 10;
            double x = data.getShort(at), y = data.getShort(at + 2), z = data.getShort(at + 4);
            double away = z * Math.cos(turn) - x * Math.sin(turn);
            points[i][0] = (float) (x * Math.cos(turn) + z * Math.sin(turn));
            points[i][1] = (float) (y * Math.cos(tilt) - away * Math.sin(tilt));
            points[i][2] = (float) (y * Math.sin(tilt) + away * Math.cos(tilt));
            left = Math.min(left, points[i][0]);
            right = Math.max(right, points[i][0]);
            bottom = Math.min(bottom, points[i][1]);
            top = Math.max(top, points[i][1]);
        }
        float scale = (float) (MODEL_SIZE * zoom / Math.max(right - left, top - bottom));
        float middleX = (float) (left + (right - left) * centerX), middleY = (float) (bottom + (top - bottom) * centerY);
        for (float[] point : points) {
            point[0] = (point[0] - middleX) * scale + MODEL_SIZE / 2f;
            point[1] = MODEL_SIZE / 2f - (point[1] - middleY) * scale;
            point[2] *= scale;
        }

        int[] pixels = new int[MODEL_SIZE * MODEL_SIZE];
        float[] depths = new float[pixels.length];
        Arrays.fill(depths, -Float.MAX_VALUE);
        for (int group = groupsAt; group < groupsAt + groups * 12; group += 12) {
            int number = data.get(group) & 0xFF;
            Texture texture = number == NO_TEXTURE ? null : textures[number];
            boolean colours = (data.get(group + 6) & 0xFF) == HAS_COLOURS; // Otherwise they are directions for lighting
            int first = data.getShort(group + 2);
            for (int face = data.getShort(group + 4); face < data.getShort(group + 16); face++) {
                int at = facesAt + face * 16;
                float[][] corners = new float[3][8]; // Place, then place in the texture, then colour
                for (int i = 0; i < 3; i++) {
                    int point = first + (data.get(at + 1 + i) & 0xFF);
                    System.arraycopy(points[point], 0, corners[i], 0, 3);
                    corners[i][3] = data.getShort(at + 4 + i * 4) / 32f;
                    corners[i][4] = data.getShort(at + 6 + i * 4) / 32f;
                    for (int c = 0; c < 3; c++) corners[i][5 + c] = colours ? (data.get(pointsAt + point * 10 + 6 + c) & 0xFF) / 255f : 1;
                }
                triangle(corners[0], corners[1], corners[2], texture, !colours, pixels, depths);
            }
        }
        return Bitmap.createBitmap(pixels, MODEL_SIZE, MODEL_SIZE, Bitmap.Config.ARGB_8888);
    }

    private static void triangle(float[] a, float[] b, float[] c, Texture texture, boolean lit, int[] pixels, float[] depths) {
        float area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
        if (Math.abs(area) < 1e-4f) return;
        float light = 1;
        if (lit) { // From the top left
            float x = (a[1] - b[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (a[1] - c[1]);
            float y = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]);
            float z = -area;
            float length = (float) Math.sqrt(x * x + y * y + z * z) * Math.signum(z);
            light = 0.6f + 0.4f * Math.max(0, (-0.4f * x + 0.6f * y + 0.69f * z) / length);
        }
        int fromX = Math.max(0, (int) Math.min(a[0], Math.min(b[0], c[0])));
        int toX = Math.min(MODEL_SIZE - 1, (int) Math.max(a[0], Math.max(b[0], c[0])));
        int fromY = Math.max(0, (int) Math.min(a[1], Math.min(b[1], c[1])));
        int toY = Math.min(MODEL_SIZE - 1, (int) Math.max(a[1], Math.max(b[1], c[1])));
        float[] at = new float[8];
        for (int y = fromY; y <= toY; y++) {
            for (int x = fromX; x <= toX; x++) {
                float shareB = ((x + 0.5f - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (y + 0.5f - a[1])) / area;
                float shareC = ((b[0] - a[0]) * (y + 0.5f - a[1]) - (x + 0.5f - a[0]) * (b[1] - a[1])) / area;
                float shareA = 1 - shareB - shareC;
                if (shareA < -1e-4f || shareB < -1e-4f || shareC < -1e-4f) continue;
                for (int i = 2; i < 8; i++) at[i] = shareA * a[i] + shareB * b[i] + shareC * c[i];
                int pixel = y * MODEL_SIZE + x;
                if (at[2] < depths[pixel] - 1) continue; // Eyes lie flat on faces and are drawn after them
                int colour = texture == null ? 0xFFFFFFFF
                        : texture.pixels[inside((int) Math.floor(at[4]), texture.height, texture.flags & CLAMP_Y) * texture.width
                                + inside((int) Math.floor(at[3]), texture.width, texture.flags & CLAMP_X)];
                if (colour >>> 24 < 100) continue;
                depths[pixel] = at[2];
                pixels[pixel] = 0xFF000000 | shade(colour >> 16 & 0xFF, at[5] * light) << 16
                        | shade(colour >> 8 & 0xFF, at[6] * light) << 8 | shade(colour & 0xFF, at[7] * light);
            }
        }
    }

    private static int inside(int at, int size, int clamp) {
        return clamp != 0 ? Math.max(0, Math.min(size - 1, at)) : Math.floorMod(at, size);
    }

    private static int shade(int colour, float light) {
        return Math.max(0, Math.min(255, (int) (colour * light)));
    }
}
