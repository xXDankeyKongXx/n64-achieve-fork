package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads pictures from the player's own copy of The New Tetris. Art is one of:
 * "picture": the number of a flat picture. "crop" is the part to use: left, top, width and height,
 * "texture": the number of what covers the outside of 3D things, or
 * "scene": the number of a 3D scene, such as a wonder. "parts" are the parts of it to draw (all if left out), "turn" and
 * "tilt" are the angle to look from in degrees, and "light" makes it brighter.
 */
final class NewTetrisRom implements GameArt {
    private static final int PICTURES = 0x1CB870; // From the list of 3D files to that of the pictures
    private static final int RECORD = 16, MOST = 0x100000, MODEL_SIZE = 256;
    private static final int MODEL = 2, SCENE = 5; // Kinds of files
    // What a scene does to draw itself
    private static final int USE_TEXTURE = 1, USE_PART = 2, USE_LAYER = 3, USE_MODEL = 4, DRAW = 5;
    private static final int NO_TEXTURE = -1;
    // What a model does
    private static final int POINTS = 0x01, CHANGE_POINT = 0x02, FACE = 0x05, TWO_FACES = 0x06, END = 0xDF;
    private static final float WHOLE_TEXTURE = 2048;

    private final ByteBuffer mRom;
    private final int mFilesAt;

    private static final class Texture {
        int[] pixels;
        int width, height;
    }

    /** Three corners: where they are, then their place in the texture from 0 to 1 */
    private static final class Face {
        float[][] corners;
        float[] colour;
        int texture;
    }

    /** @param filesAt Where the list of 3D files starts */
    NewTetrisRom(byte[] rom, int filesAt) {
        int swap = GameArt.swap(rom);
        byte[] ordered = rom;
        if (swap != 0) {
            ordered = new byte[rom.length & ~3];
            for (int i = 0; i < ordered.length; i++) ordered[i] = rom[i ^ swap];
        }
        mRom = ByteBuffer.wrap(ordered);
        mFilesAt = filesAt;
    }

    /** The LZO1X format */
    private byte[] unzip(int at, int size) {
        if (size < 0 || size > MOST) throw new IllegalArgumentException("Bad size");
        byte[] in = mRom.array(), out = new byte[size];
        int to = 0, copied = 0; // How many bytes were copied as they are just now: 4 for many
        int first = in[at] & 0xFF;
        if (first > 17) {
            at++;
            for (int i = 0; i < first - 17; i++) out[to++] = in[at++];
            copied = Math.min(4, first - 17);
        }
        while (true) {
            int code = in[at++] & 0xFF, count, back, next;
            if (code < 16) {
                if (copied == 0) {
                    count = code + 3;
                    if (code == 0) {
                        for (count = 18; in[at] == 0; at++) count += 255;
                        count += in[at++] & 0xFF;
                    }
                    for (; count > 0; count--) out[to++] = in[at++];
                    copied = 4;
                    continue;
                }
                count = copied == 4 ? 3 : 2;
                back = (copied == 4 ? 2049 : 1) + (code >> 2) + ((in[at++] & 0xFF) << 2);
                next = code & 3;
            } else if (code >= 64) {
                count = (code >> 5) + 1;
                back = (code >> 2 & 7) + ((in[at++] & 0xFF) << 3) + 1;
                next = code & 3;
            } else {
                int most = code >= 32 ? 31 : 7;
                count = (code & most) + 2;
                if (count == 2) {
                    for (count += most; in[at] == 0; at++) count += 255;
                    count += in[at++] & 0xFF;
                }
                int value = in[at] & 0xFF | (in[at + 1] & 0xFF) << 8;
                at += 2;
                back = (value >> 2) + (code >= 32 ? 1 : 16384 + ((code & 8) << 11));
                if (code < 32 && back == 16384) break;
                next = value & 3;
            }
            for (; count > 0; count--, to++) out[to] = out[to - back];
            for (int i = 0; i < next; i++) out[to++] = in[at++];
            copied = next;
        }
        if (to != size) throw new IllegalArgumentException("Bad file");
        return out;
    }

    /** @param kind What it should be, or 0 for anything */
    private ByteBuffer file(int number, int kind) {
        int count = mRom.getInt(mFilesAt), record = mFilesAt + 8 + number * RECORD;
        if (number < 0 || number >= count || kind != 0 && mRom.getShort(record) != kind) throw new IllegalArgumentException("No file " + number);
        int at = mFilesAt + 16 + count * RECORD + mRom.getInt(record + 12), size = mRom.getInt(record + 8);
        if (mRom.getShort(record + 2) != 0) return ByteBuffer.wrap(unzip(at, size));
        byte[] file = new byte[size];
        System.arraycopy(mRom.array(), at, file, 0, size);
        return ByteBuffer.wrap(file);
    }

    private byte[] pictureFile(int number) {
        int list = mFilesAt + PICTURES;
        if (number < 0 || number >= mRom.getShort(list)) throw new IllegalArgumentException("No picture " + number);
        int at = list + mRom.getInt(list + 2 + number * 4), size = mRom.getInt(at + 4);
        if (mRom.getInt(at) == 0x48324F53) return unzip(at + 8, size); // "H2OS", or "H2ON" for one that isn't packed
        byte[] file = new byte[size];
        System.arraycopy(mRom.array(), at + 8, file, 0, size);
        return file;
    }

    private Bitmap picture(int number) {
        byte[] file = pictureFile(number);
        ByteBuffer about = ByteBuffer.wrap(file);
        int width = about.getShort(0), height = about.getShort(2), kind = about.getShort(4);
        int[] pixels;
        if (kind == 3) { // Its 256 colours are the next file
            int[] colours = GameArt.pixels(pictureFile(number + 1), 0, "rgba16", 256, 1);
            pixels = new int[width * height];
            for (int i = 0; i < pixels.length; i++) pixels[i] = colours[file[8 + i] & 0xFF];
        } else {
            pixels = GameArt.pixels(file, 8, kind == 0 ? "rgba16" : "ia8", width, height);
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private Texture texture(int number) {
        ByteBuffer file = file(number, 0);
        Texture texture = new Texture();
        texture.width = file.getInt(0);
        texture.height = file.getShort(4);
        int[] stored = GameArt.pixels(file.array(), file.getInt(12), "rgba16", texture.width, texture.height);
        texture.pixels = stored.clone();
        // Every second row has its pixels in another order, the way the console wants them
        for (int i = 0; i < stored.length; i++) if (i / texture.width % 2 == 1) texture.pixels[i] = stored[i ^ 2];
        return texture;
    }

    /** @return The faces of each piece of the model */
    private List<List<Face>> model(int number) {
        ByteBuffer file = file(number, MODEL);
        int commandsAt = file.getInt(12), pointsAt = file.getInt(16), coloursAt = file.getInt(28);
        float[][] points = new float[128][]; // Kept from one piece to the next
        List<List<Face>> pieces = new ArrayList<>();
        for (int piece = 0; piece < file.getInt(4); piece++) {
            List<Face> faces = new ArrayList<>();
            int colourAt = coloursAt + piece * 20 + 4;
            float[] colour = {1, 1, 1}; // Not every piece has one
            for (int i = 0; i < 3 && colourAt + 12 <= file.capacity(); i++) colour[i] = file.getFloat(colourAt + i * 4);
            for (int at = file.getInt(commandsAt + piece * 4); (file.get(at) & 0xFF) != END; at += 8) {
                int first = file.getInt(at), second = file.getInt(at + 4), command = first >>> 24;
                if (command == POINTS) {
                    int count = first >> 12 & 0xFF, to = ((first & 0xFF) >> 1) - count, from = pointsAt + (second & 0xFFFFFF);
                    for (int i = 0; i < count; i++, from += 16) {
                        points[to + i] = new float[] {file.getShort(from), file.getShort(from + 2), file.getShort(from + 4),
                                file.getShort(from + 8) / WHOLE_TEXTURE, file.getShort(from + 10) / WHOLE_TEXTURE};
                    }
                } else if (command == CHANGE_POINT) {
                    int point = (first & 0xFFFF) >> 1;
                    points[point] = points[point].clone();
                    points[point][3] = (second >> 16) / WHOLE_TEXTURE;
                    points[point][4] = (short) second / WHOLE_TEXTURE;
                } else if (command == FACE || command == TWO_FACES) {
                    for (int corners : command == FACE ? new int[] {first} : new int[] {first, second}) {
                        Face face = new Face();
                        face.colour = colour;
                        face.corners = new float[][] {points[(corners >> 16 & 0xFF) >> 1], points[(corners >> 8 & 0xFF) >> 1], points[(corners & 0xFF) >> 1]};
                        faces.add(face);
                    }
                }
            }
            pieces.add(faces);
        }
        return pieces;
    }

    /** @return How to get from a point of this part to one of the scene */
    private static float[][] place(ByteBuffer scene, int part, int[] parents) {
        int at = scene.getInt(24) + part * 64 + 16;
        double turn = Math.toRadians(scene.getFloat(at)), tilt = Math.toRadians(scene.getFloat(at + 4)), roll = Math.toRadians(scene.getFloat(at + 8));
        double a = Math.cos(turn), b = Math.sin(turn), c = Math.cos(tilt), d = Math.sin(tilt), e = Math.cos(roll), f = Math.sin(roll);
        double[][] turned = {{a * e + b * d * f, b * d * e - a * f, b * c}, {c * f, c * e, -d}, {a * d * f - b * e, b * f + a * d * e, a * c}};
        float[][] own = new float[3][4];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) own[row][column] = (float) turned[row][column] * scene.getFloat(at + 24 + column * 4);
            own[row][3] = scene.getFloat(at + 12 + row * 4);
        }
        if (parents[part] < 0) return own;
        float[][] parent = place(scene, parents[part], parents), both = new float[3][4];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 4; column++) {
                for (int i = 0; i < 3; i++) both[row][column] += parent[row][i] * own[i][column];
            }
            both[row][3] += parent[row][3];
        }
        return both;
    }

    private List<Face> scene(int number, List<Integer> wanted) {
        ByteBuffer scene = file(number, SCENE);
        int count = scene.getInt(0), modelsAt = scene.getInt(44), texturesAt = scene.getInt(48);
        int[] parents = new int[count];
        Arrays.fill(parents, -1);
        for (int part = 0; part < count; part++) {
            int about = scene.getInt(24) + part * 64;
            for (int i = 0; i < scene.get(about + 3); i++) parents[scene.getInt(scene.getInt(about + 4) + i * 4)] = part;
        }
        List<Face> faces = new ArrayList<>();
        Map<Integer, List<List<Face>>> models = new HashMap<>();
        int texture = NO_TEXTURE, part = 0, model = 0;
        for (int at = scene.getInt(56); at + 1 < scene.capacity(); at += 2) {
            int command = scene.get(at), value = scene.get(at + 1) & 0xFF;
            if (command == USE_TEXTURE) texture = value < scene.getInt(12) ? scene.getInt(texturesAt + value * 4) : NO_TEXTURE;
            else if (command == USE_PART) part = value;
            else if (command == USE_MODEL) model = scene.getInt(modelsAt + value * 4);
            else if (command != DRAW && command != USE_LAYER && command != 0) throw new IllegalArgumentException("Bad scene");
            if (command != DRAW || !wanted.isEmpty() && !wanted.contains(part)) continue;
            if (!models.containsKey(model)) models.put(model, model(model));
            float[][] place = place(scene, part, parents);
            for (Face face : models.get(model).get(value)) {
                Face placed = new Face();
                placed.colour = face.colour;
                placed.texture = texture;
                placed.corners = new float[3][];
                for (int i = 0; i < 3; i++) {
                    float[] from = face.corners[i], to = {0, 0, 0, from[3], from[4]};
                    for (int row = 0; row < 3; row++) to[row] = place[row][0] * from[0] + place[row][1] * from[1] + place[row][2] * from[2] + place[row][3];
                    placed.corners[i] = to;
                }
                faces.add(placed);
            }
        }
        return faces;
    }

    private Bitmap draw(List<Face> faces, double turn, double tilt, float light) {
        if (faces.isEmpty()) throw new IllegalArgumentException("Nothing to draw");
        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (Face face : faces) {
            for (float[] corner : face.corners) {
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
        float scale = MODEL_SIZE / Math.max(right - left, top - bottom);
        int width = Math.max(1, Math.round((right - left) * scale)), height = Math.max(1, Math.round((top - bottom) * scale));
        ModelPicture picture = new ModelPicture(MODEL_SIZE);
        Map<Integer, Texture> textures = new HashMap<>();
        for (Face face : faces) {
            if (face.texture != NO_TEXTURE && !textures.containsKey(face.texture)) textures.put(face.texture, texture(face.texture));
            Texture texture = textures.get(face.texture);
            int textureWidth = texture == null ? 0 : texture.width, textureHeight = texture == null ? 0 : texture.height;
            float[][] corners = new float[3][];
            for (int i = 0; i < 3; i++) {
                float[] from = face.corners[i];
                corners[i] = new float[] {(from[0] - left) * scale, (top - from[1]) * scale, from[2] * scale, from[3] * textureWidth,
                        from[4] * textureHeight, face.colour[0] * light, face.colour[1] * light, face.colour[2] * light};
            }
            picture.triangle(corners[0], corners[1], corners[2], true, texture == null ? null : texture.pixels, textureWidth, textureHeight,
                    false, false);
        }
        return Bitmap.createBitmap(picture.bitmap(), 0, 0, width, height);
    }

    @Override
    public Bitmap get(JSONObject art) throws JSONException {
        if (art.has("picture")) {
            Bitmap picture = picture(art.getInt("picture"));
            JSONArray crop = art.optJSONArray("crop");
            return crop == null ? picture : Bitmap.createBitmap(picture, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
        }
        if (art.has("texture")) {
            Texture texture = texture(art.getInt("texture"));
            return Bitmap.createBitmap(texture.pixels, texture.width, texture.height, Bitmap.Config.ARGB_8888);
        }
        List<Integer> parts = new ArrayList<>();
        JSONArray wanted = art.optJSONArray("parts");
        for (int i = 0; wanted != null && i < wanted.length(); i++) parts.add(wanted.getInt(i));
        return draw(scene(art.getInt("scene"), parts), Math.toRadians(art.optDouble("turn", 0)), Math.toRadians(art.optDouble("tilt", 0)),
                (float) art.optDouble("light", 1));
    }
}
