package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads pictures and 3D models from the player's own copy of Glover. The game calls them by the CRC-32 of their
 * file's name. Art is one of:
 * "texture": a picture, or
 * "model": a model at the moment "time" of its animations, seen from "turn" and "tilt" degrees. "skin" is a picture to
 * put all over it, as the game does with the ball.
 */
final class GloverRom implements GameArt {
    private static final int PACKED = 0x464C4132; // "FLA2"
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int SETS_OF_PICTURES = 1000; // Files starting with a smaller number have that many pictures

    // Drawing commands
    private static final int POINTS = 0x04, CHANGE_POINT = 0xB2, TWO_FACES = 0xB1, FACE = 0xBF, LESS = 0xB6, MORE = 0xB7, END = 0xB8,
            PICTURE = 0xFD, PICTURE_PLACE = 0xF5;
    private static final int CHANGE_COLOUR = 0x10, CHANGE_TEXTURE_PLACE = 0x14, LIGHTING = 0x20000;

    private static final class Texture {
        int width, height;
        int[] pixels;
    }

    private static final class Place {
        final ByteBuffer file;
        final int at;

        Place(ByteBuffer file, int at) {
            this.file = file;
            this.at = at;
        }
    }

    private static final class Face {
        int texture;
        boolean lit;
        final float[][] corners = new float[3][]; // As in ModelPicture
    }

    private final Map<Integer, Place> mTextures = new HashMap<>(), mModels = new HashMap<>();

    /** @param filesAt Where the first of the packed files is, which follow each other */
    GloverRom(byte[] rom, int filesAt) {
        int swap = GameArt.swap(rom);
        byte[] ordered = rom;
        if (swap != 0) {
            ordered = new byte[rom.length & ~3];
            for (int i = 0; i < ordered.length; i++) ordered[i] = rom[i ^ swap];
        }
        ByteBuffer data = ByteBuffer.wrap(ordered);
        data.position(filesAt);
        while (data.remaining() > 8 && data.getInt(data.position()) == PACKED) {
            ByteBuffer file = unpack(data);
            data.position(data.position() + 63 & ~63);
            int count = file.getInt(0); // Or the name of the first model
            if (count >= 0 && count < SETS_OF_PICTURES) {
                for (int i = 0, at = 4; i < count; at += file.getInt(at + 0x14), i++) add(mTextures, file.getInt(at), file, at);
            } else {
                for (int at = 0; file.getInt(at + 4) != 0; at += 8) add(mModels, file.getInt(at), file, file.getInt(at + 4));
            }
        }
    }

    private static void add(Map<Integer, Place> all, int name, ByteBuffer file, int at) {
        if (!all.containsKey(name)) all.put(name, new Place(file, at));
    }

    /** Leaves data's position after the file */
    private static ByteBuffer unpack(ByteBuffer data) {
        data.getInt();
        int size = Integer.reverseBytes(data.getInt()), done = 0;
        if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
        byte[] result = new byte[size];
        while (true) {
            int flags = data.get();
            for (int i = 7; i >= 0; i--) {
                int next = data.get() & 0xFF;
                if ((flags >> i & 1) == 0) {
                    result[done++] = (byte) next;
                } else if (next == 0) {
                    return ByteBuffer.wrap(result);
                } else { // Repeats something from before
                    int back = (next & 0xF0) << 4 | data.get() & 0xFF;
                    for (int left = (next & 15) + 2; left > 0; left--, done++) result[done] = done < back ? 0 : result[done - back];
                }
            }
        }
    }

    private static Place find(Map<Integer, Place> all, String name) {
        Place place = all.get((int) Long.parseLong(name, 16));
        if (place == null) throw new IllegalArgumentException("Nothing called " + name);
        return place;
    }

    private static Texture texture(Place place) {
        ByteBuffer file = place.file;
        int at = place.at, pixelsAt = at + file.getInt(at + 0x1C), coloursAt = at + file.getInt(at + 0x20);
        Texture texture = new Texture();
        texture.width = file.getShort(at + 0xC);
        texture.height = file.getShort(at + 0xE);
        int format = file.getShort(at + 0x1A);
        if (format < 0 || format > 2 || format == 2 && file.getShort(at + 0x18) == 3) throw new IllegalArgumentException("Format " + format);
        if (format == 2) {
            texture.pixels = GameArt.pixels(file.array(), pixelsAt, "rgba16", texture.width, texture.height);
            return texture;
        }
        int[] colours = GameArt.pixels(file.array(), coloursAt, "rgba16", format == 0 ? 16 : 256, 1);
        texture.pixels = new int[texture.width * texture.height];
        for (int i = 0; i < texture.pixels.length; i++) {
            int number = format == 0 ? file.get(pixelsAt + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15 : file.get(pixelsAt + i) & 0xFF;
            texture.pixels[i] = colours[number];
        }
        return texture;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("texture")) {
            Texture texture = texture(find(mTextures, place.getString("texture")));
            return Bitmap.createBitmap(texture.pixels, texture.width, texture.height, Bitmap.Config.ARGB_8888);
        }
        Place model = find(mModels, place.getString("model"));
        List<Face> faces = new ArrayList<>();
        part(model.file, model.file.getInt(model.at + 0xC), place.optInt("time", 0),
                new float[][] {{1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 1, 0}}, faces);
        if (place.has("skin")) {
            for (Face face : faces) face.texture = (int) Long.parseLong(place.getString("skin"), 16);
        }
        return draw(faces, Math.toRadians(place.getDouble("turn")), Math.toRadians(place.optDouble("tilt", 15)));
    }

    /** Adds a part of a model, the parts attached to it and the parts next to it. place turns and moves what it's attached to. */
    private static void part(ByteBuffer file, int at, int time, float[][] place, List<Face> faces) {
        for (; at != 0; at = file.getInt(at + 0x38)) {
            float[] scale = moment(file, file.getInt(at + 0x1C), file.getShort(at + 0xE), time, new float[] {1, 1, 1, 1});
            float[] move = moment(file, file.getInt(at + 0x20), file.getShort(at + 0x10), time, new float[4]);
            float[] turn = moment(file, file.getInt(at + 0x24), file.getShort(at + 0x12), time, new float[] {0, 0, 0, 1});
            float x = turn[0], y = turn[1], z = turn[2], w = turn[3], size = x * x + y * y + z * z + w * w;
            float two = size == 0 ? 0 : 2 / size;
            float[][] own = {
                    {(1 - two * (y * y + z * z)) * scale[0], two * (x * y - z * w) * scale[1], two * (x * z + y * w) * scale[2], move[0]},
                    {two * (x * y + z * w) * scale[0], (1 - two * (x * x + z * z)) * scale[1], two * (y * z - x * w) * scale[2], move[1]},
                    {two * (x * z - y * w) * scale[0], two * (y * z + x * w) * scale[1], (1 - two * (x * x + y * y)) * scale[2], move[2]}};
            float[][] both = new float[3][4];
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 4; column++) {
                    for (int i = 0; i < 3; i++) both[row][column] += place[row][i] * own[i][column];
                }
                both[row][3] += place[row][3];
            }
            if (file.getInt(at + 0x18) != 0) commands(file, file.getInt(at + 0x18), both, faces);
            else if (file.getInt(at + 0x14) != 0) mesh(file, file.getInt(at + 0x14), both, faces);
            part(file, file.getInt(at + 0x34), time, both, faces);
        }
    }

    /** An animation is a list of 4 numbers and the time they start at */
    private static float[] moment(ByteBuffer file, int at, int count, int time, float[] otherwise) {
        if (at == 0) return otherwise;
        while (--count > 0 && file.getInt(at + 20 + 16) <= time) at += 20;
        return new float[] {file.getFloat(at), file.getFloat(at + 4), file.getFloat(at + 8), file.getFloat(at + 12)};
    }

    private static float[] corner(float[][] place, float x, float y, float z, float textureX, float textureY, int red, int green, int blue) {
        float[] corner = {0, 0, 0, textureX / 32, textureY / 32, red / 255f, green / 255f, blue / 255f};
        for (int i = 0; i < 3; i++) corner[i] = place[i][0] * x + place[i][1] * y + place[i][2] * z + place[i][3];
        return corner;
    }

    private static void commands(ByteBuffer file, int at, float[][] place, List<Face> faces) {
        float[][] points = new float[64][];
        boolean lit = false;
        int texture = 0;
        for (; (file.get(at) & 0xFF) != END; at += 8) {
            int first = file.getInt(at), second = file.getInt(at + 4), command = first >>> 24;
            if (command == MORE && (second & LIGHTING) != 0) {
                lit = true;
            } else if (command == LESS && (second & LIGHTING) != 0) {
                lit = false;
            } else if (command == POINTS) {
                int from = second & 0xFFFFFF;
                for (int i = 0; i < (first >> 10 & 63); i++, from += 16) { // Lit points have directions for the light, not colours
                    points[(first >> 17 & 127) + i] = corner(place, file.getShort(from), file.getShort(from + 2), file.getShort(from + 4),
                            file.getShort(from + 8), file.getShort(from + 10), lit ? 255 : file.get(from + 12) & 0xFF,
                            lit ? 255 : file.get(from + 13) & 0xFF, lit ? 255 : file.get(from + 14) & 0xFF);
                }
            } else if (command == CHANGE_POINT) {
                int number = (first & 0xFFFF) >> 1;
                float[] point = points[number].clone();
                points[number] = point;
                if ((first >> 16 & 0xFF) == CHANGE_TEXTURE_PLACE) {
                    point[3] = (short) (second >> 16) / 32f;
                    point[4] = (short) second / 32f;
                } else if ((first >> 16 & 0xFF) == CHANGE_COLOUR) {
                    for (int i = 0; i < 3; i++) point[5 + i] = (second >> 24 - 8 * i & 0xFF) / 255f;
                }
            } else if (command == FACE || command == TWO_FACES) {
                for (int number = command == FACE ? 1 : 0; number < 2; number++) {
                    int corners = number == 0 ? first : second;
                    Face face = new Face();
                    face.texture = texture;
                    face.lit = lit;
                    for (int i = 0; i < 3; i++) face.corners[i] = points[(corners >> 16 - 8 * i & 0xFF) >> 1];
                    if (face.corners[0] != null && face.corners[1] != null && face.corners[2] != null) faces.add(face);
                }
            } else if (command == PICTURE && (file.get(at + 8) & 0xFF) == PICTURE_PLACE) { // Otherwise it's the picture's colours
                texture = second;
            }
        }
    }

    private static void mesh(ByteBuffer file, int at, float[][] place, List<Face> faces) {
        int pointsAt = file.getInt(at + 4), cornersAt = file.getInt(at + 8), texturePlacesAt = file.getInt(at + 0x10);
        int coloursAt = file.getInt(at + 0x18), texturesAt = file.getInt(at + 0x20);
        if (pointsAt == 0 || cornersAt == 0) return;
        for (int number = 0; number < file.getShort(at); number++) {
            Face face = new Face();
            face.texture = texturesAt == 0 ? 0 : file.getInt(texturesAt + number * 4);
            face.lit = coloursAt == 0;
            for (int i = 0; i < 3; i++) {
                int point = file.getShort(cornersAt + number * 6 + i * 2), from = pointsAt + point * 12, places = texturePlacesAt + number * 12 + i * 4;
                int colour = coloursAt == 0 ? -1 : file.getInt(coloursAt + point * 4);
                face.corners[i] = corner(place, file.getFloat(from), file.getFloat(from + 4), file.getFloat(from + 8),
                        texturePlacesAt == 0 ? 0 : file.getShort(places), texturePlacesAt == 0 ? 0 : file.getShort(places + 2),
                        colour >>> 24, colour >> 16 & 0xFF, colour >> 8 & 0xFF);
            }
            faces.add(face);
        }
    }

    private Bitmap draw(List<Face> faces, double turn, double tilt) {
        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (Face face : faces) {
            for (int i = 0; i < 3; i++) {
                float[] corner = face.corners[i].clone(); // As faces share them
                face.corners[i] = corner;
                double x = corner[0], y = corner[1], z = corner[2], near = z * Math.cos(turn) - x * Math.sin(turn);
                corner[0] = (float) (x * Math.cos(turn) + z * Math.sin(turn));
                corner[1] = (float) (y * Math.cos(tilt) - near * Math.sin(tilt));
                corner[2] = (float) (y * Math.sin(tilt) + near * Math.cos(tilt));
                left = Math.min(left, corner[0]);
                right = Math.max(right, corner[0]);
                bottom = Math.min(bottom, corner[1]);
                top = Math.max(top, corner[1]);
            }
        }
        if (faces.isEmpty()) throw new IllegalArgumentException("Empty model");
        float scale = MODEL_SIZE / Math.max(right - left, top - bottom);
        ModelPicture picture = new ModelPicture(MODEL_SIZE);
        Map<Integer, Texture> textures = new HashMap<>();
        for (Face face : faces) {
            for (float[] corner : face.corners) {
                corner[0] = (corner[0] - (left + right) / 2) * scale + MODEL_SIZE / 2f;
                corner[1] = MODEL_SIZE / 2f - (corner[1] - (bottom + top) / 2) * scale;
                corner[2] *= scale;
            }
            Texture texture = textures.get(face.texture);
            if (texture == null && mTextures.containsKey(face.texture)) {
                texture = texture(mTextures.get(face.texture));
                textures.put(face.texture, texture);
            }
            picture.triangle(face.corners[0], face.corners[1], face.corners[2], face.lit, texture == null ? null : texture.pixels,
                    texture == null ? 0 : texture.width, texture == null ? 0 : texture.height, false, false);
        }
        return picture.bitmap();
    }
}
