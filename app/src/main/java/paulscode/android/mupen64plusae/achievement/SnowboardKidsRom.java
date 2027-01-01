package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the player's own copy of Snowboard Kids 2. Art is one of:
 * "sheet": where a packed file with pictures starts, with its unpacked "size" and the number of the "picture".
 * "tiles": where a packed background starts, with its unpacked "size".
 * Both can have the left, top, width and height to "crop".
 * "model": the number of a 3D model, seen from "turn" and "tilt" degrees. Riders and bosses can have another "outfit" and use the
 * movements of the "rider" with that number, of which "move" is one, "time" frames after its start. "hide" has the numbers of the
 * parts to leave out, and "shift" has how far to the right, up and to the front to put a part.
 * "board": a snowboard, by itself or below a model's rider. The first nine have a "paint".
 * "item": a thing to hold, by itself or in the hand of a model.
 */
final class SnowboardKidsRom implements GameArt {
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int IN_MEMORY = 0x7FFFF400; // How much higher addresses are than places in the ROM
    // Where the game's other lists are, after the one of its models
    private static final int RIDER_SHAPES = 0xA924, RIDER_FILES = 0xAB94, RIDER_PARTS = 0xAD14, RIDER_MOVES = 0xAD74;
    private static final int BOARD_SHAPES = 0xAE94, BOARD_FILES = 0xAF24, BOARD_PAINTS = 0xAFFC, BOARD_PARTS = 0xB0BC;
    private static final int ITEMS = -0x4CC, ITEM = 24, ITEM_COUNT = 19; // And this one is before it
    private static final int MODELS = 117, MODEL = 0x4C, BOARDS = 18, PAINTED_BOARDS = 9, PAINTS = 16, PART = 16, CORNER = 16;
    private static final int BOARD_BONE = 16, ITEM_BONE = 17, NO_PARENT = 0xFF;
    private static final float SMALLER = 16; // The movements' places are this many times as far as the corners'

    private static final class Corner {
        final float[] place, direction;
        final float x, y;
        final int colour;

        Corner(float[] place, float[] direction, float x, float y, int colour) {
            this.place = place;
            this.direction = direction;
            this.x = x;
            this.y = y;
            this.colour = colour;
        }
    }

    private static final class Texture {
        int width, height;
        int[] pixels; // Or null for only a colour
        boolean clampX, clampY;
    }

    private static final class Triangle {
        final Corner[] corners;
        final Texture texture;
        final int colour;
        final boolean lit;

        Triangle(Corner[] corners, Texture texture, int colour, boolean lit) {
            this.corners = corners;
            this.texture = texture;
            this.colour = colour;
            this.lit = lit;
        }
    }

    /** How a part is turned, as three rows, and then its place */
    private static final class Bone {
        final float[] turned = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        final float[] place = new float[3];

        float[] turn(float[] from) {
            float[] result = new float[3];
            for (int i = 0; i < 9; i++) result[i % 3] += from[i / 3] * turned[i];
            return result;
        }

        float[] put(float[] from) {
            float[] result = turn(from);
            for (int i = 0; i < 3; i++) result[i] += place[i];
            return result;
        }
    }

    private final ByteBuffer mRom;
    private final int mModels;

    SnowboardKidsRom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mModels = filesAt;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("model") || place.has("board") || place.has("item")) return model(place);
        boolean sheet = place.has("sheet");
        ByteBuffer file = unpack(Integer.parseInt(place.getString(sheet ? "sheet" : "tiles"), 16), Integer.parseInt(place.getString("size"), 16));
        Bitmap result = sheet ? picture(file, place.optInt("picture")) : tiles(file);
        JSONArray crop = place.optJSONArray("crop");
        return crop == null ? result : Bitmap.createBitmap(result, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    /** Pairs of bytes are a 0 with a byte, or how many bytes to repeat and how far back those are */
    private ByteBuffer unpack(int at, int size) {
        if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
        byte[] result = new byte[size];
        for (int done = 0; done < size; at += 2) {
            int first = mRom.get(at) & 0xFF, second = mRom.get(at + 1) & 0xFF;
            if (first == 0) {
                result[done++] = (byte) second;
                continue;
            }
            int back = (first & 15) << 8 | second;
            if (back == 0) throw new IllegalArgumentException("Not packed");
            for (int left = first >> 4; left > 0 && done < size; left--, done++) result[done] = result[done - back];
        }
        return ByteBuffer.wrap(result);
    }

    private static int colour(int c) {
        return ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11 & 31) * 255 / 31 << 16 | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
    }

    /** @param big If there are 256 colours and not 16 */
    private static int number(ByteBuffer file, int at, int i, boolean big) {
        return big ? file.get(at + i) & 0xFF : file.get(at + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15;
    }

    private static Bitmap picture(ByteBuffer file, int number) {
        int count = file.getInt(4), about = 8 + number * 16;
        if (number < 0 || number >= count) throw new IllegalArgumentException("No picture " + number);
        int at = file.getInt(about), colours = 8 + count * 16 + file.getShort(about + 4) * 32;
        int width = file.getShort(about + 6), height = file.getShort(about + 8);
        boolean big = file.getShort(about + 12) != 0;
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) pixels[i] = colour(file.getShort(colours + number(file, at, i, big) * 2));
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap tiles(ByteBuffer file) {
        int columns = file.getShort(0), rows = file.getShort(2), width = file.get(4), height = file.get(5), size = width * height;
        boolean big = file.getShort(6) != 0;
        int numbers = file.getShort(10) & 0xFFFF, colours = file.getShort(12) & 0xFFFF, pictures = file.getShort(14) & 0xFFFF;
        int[] pixels = new int[columns * rows * size];
        for (int i = 0; i < columns * rows; i++) {
            int tile = 16 + (file.getShort(numbers + i * 2) & 0xFFFF) * 4, flip = file.get(tile + 3);
            int picture = file.getShort(tile) & 0xFFFF; // They count from 1
            if (picture == 0) continue;
            int at = pictures + (picture - 1) * (big ? size : size / 2), from = colours + (file.get(tile + 2) & 0xFF) * (big ? 0x200 : 0x20);
            for (int j = 0; j < size; j++) {
                int x = (flip & 1) != 0 ? width - 1 - j % width : j % width, y = (flip & 2) != 0 ? height - 1 - j / width : j / width;
                pixels[((i / columns) * height + y) * columns * width + i % columns * width + x] = colour(file.getShort(from + number(file, at, j, big) * 2));
            }
        }
        return Bitmap.createBitmap(pixels, columns * width, rows * height, Bitmap.Config.ARGB_8888);
    }

    /** @return Where a list's pointer leads to in the ROM */
    private int follow(int at) {
        return mRom.getInt(at) - IN_MEMORY;
    }

    private ByteBuffer plain(int about) {
        byte[] result = new byte[mRom.getInt(about + 4) - mRom.getInt(about)];
        for (int i = 0; i < result.length; i++) result[i] = mRom.get(mRom.getInt(about) + i);
        return ByteBuffer.wrap(result);
    }

    private ByteBuffer packed(int about) {
        return unpack(mRom.getInt(about), mRom.getInt(about + 8));
    }

    private Bitmap model(JSONObject place) throws JSONException {
        List<Triangle> triangles = new ArrayList<>();
        int number = place.optInt("model", -1), rider = place.optInt("rider", -1), board = place.optInt("board", -1), item = place.optInt("item", -1);
        if (number >= MODELS || board >= BOARDS || item >= ITEM_COUNT) throw new IllegalArgumentException("No " + place);
        int about = mModels + number * MODEL;
        ByteBuffer moves = rider >= 0 ? packed(mModels + RIDER_MOVES + rider * 12)
                : number >= 0 && mRom.getInt(about + 0x24) != 0 ? packed(about + 0x24) : null;
        Map<Integer, Bone> bones = moves == null ? new HashMap<>() : bones(moves, place.optInt("move"), place.optInt("time"));
        if (number >= 0) {
            ByteBuffer[] files = new ByteBuffer[4];
            int parts;
            if (mRom.getInt(about + 8) != 0) {
                files[1] = plain(about + 8);
                files[2] = packed(about + 0x10);
                parts = follow(about + 0x1C);
            } else { // One of the riders or bosses
                int who = mRom.get(about + 0x21) * 4, outfit = place.optInt("outfit");
                files[1] = plain(follow(mModels + RIDER_SHAPES + who) + outfit * 8);
                files[2] = packed(follow(mModels + RIDER_FILES + who) + outfit * 12);
                parts = follow(follow(mModels + RIDER_PARTS + who) + outfit * 4);
            }
            JSONArray hide = place.optJSONArray("hide");
            JSONObject shift = place.optJSONObject("shift");
            for (int i = 0; i < mRom.get(about + 0x20); i++) {
                boolean hidden = false;
                for (int j = 0; hide != null && j < hide.length(); j++) hidden |= hide.getInt(j) == i;
                Bone bone = bones.containsKey(i) ? bones.get(i) : new Bone();
                JSONArray far = shift == null ? null : shift.optJSONArray("" + i);
                for (int j = 0; far != null && j < 3; j++) bone.place[j] += (float) far.getDouble(j);
                if (!hidden) addPart(triangles, files, parts + i * PART, bone);
            }
        }
        if (board >= 0) {
            ByteBuffer[] files = {null, plain(mModels + BOARD_SHAPES + board * 8), packed(mModels + BOARD_FILES + board * 12), null};
            int paint = place.optInt("paint");
            if (paint < 0 || paint >= PAINTS) throw new IllegalArgumentException("No paint " + paint);
            if (board < PAINTED_BOARDS) files[3] = packed(mModels + BOARD_PAINTS + paint * 12);
            addPart(triangles, files, follow(mModels + BOARD_PARTS + board * 4), bones.containsKey(BOARD_BONE) ? bones.get(BOARD_BONE) : new Bone());
        }
        if (item >= 0) {
            int thing = mModels + ITEMS + item * ITEM;
            ByteBuffer[] files = {null, plain(thing), packed(thing + 8), null};
            addPart(triangles, files, follow(thing + 20), bones.containsKey(ITEM_BONE) ? bones.get(ITEM_BONE) : new Bone());
        }
        if (triangles.isEmpty()) throw new IllegalArgumentException("Empty model");
        return draw(triangles, Math.toRadians(place.optDouble("turn", 0)), Math.toRadians(place.optDouble("tilt", 0)));
    }

    /** Every bone is put on another one, which comes first */
    private static Map<Integer, Bone> bones(ByteBuffer moves, int move, int time) {
        Map<Integer, Bone> result = new HashMap<>();
        int about = moves.getInt(8 + move * 4), parents = moves.getInt(0) + (moves.getShort(about + 2) & 0xFFFF) * 2;
        for (int i = 0; i < moves.getShort(about); i++) {
            int number = moves.get(parents + i * 2) & 0xFF, parent = moves.get(parents + i * 2 + 1) & 0xFF;
            Bone bone = bone(moves, about + (moves.getShort(about + 4 + number * 2) & 0xFFFF), time);
            if (parent != NO_PARENT && result.containsKey(parent)) {
                Bone on = result.get(parent);
                System.arraycopy(on.put(bone.place), 0, bone.place, 0, 3);
                turn(bone, on.turned);
            }
            result.put(number, bone);
        }
        return result;
    }

    private static void turn(Bone bone, float[] by) {
        float[] turned = new float[9];
        for (int i = 0; i < 27; i++) turned[i / 9 * 3 + i % 3] += bone.turned[i / 9 * 3 + i / 3 % 3] * by[i / 3 % 3 * 3 + i % 3];
        System.arraycopy(turned, 0, bone.turned, 0, 9);
    }

    /** Steps have how long they take to the next one, a line to turn around as two angles, how far to turn, and the number of a place */
    private static Bone bone(ByteBuffer moves, int at, int time) {
        Bone bone = new Bone();
        turn(bone, turned(moves, at, 1));
        for (int i = 0; i < 3; i++) bone.place[i] = place(moves, at, i);
        for (int length = moves.getShort(at); time > 0 && length > 0; length = moves.getShort(at)) {
            at += 10;
            float share = Math.min(1, time / (float) length);
            turn(bone, turned(moves, at, share));
            for (int i = 0; i < 3; i++) bone.place[i] += (place(moves, at, i) - bone.place[i]) * share;
            time -= length;
        }
        return bone;
    }

    private static float place(ByteBuffer moves, int step, int i) {
        return moves.getShort(moves.getInt(4) + (moves.getShort(step + 8) & 0xFFFF) * 6 + i * 2) / SMALLER;
    }

    private static float[] turned(ByteBuffer moves, int step, float share) {
        double up = -moves.getShort(step + 2) * Math.PI / 4096, side = -moves.getShort(step + 4) * Math.PI / 4096;
        double far = moves.getShort(step + 6) * share * Math.PI / 4096, sin = Math.sin(far), cos = Math.cos(far), rest = 1 - cos;
        double x = Math.sin(up) * Math.sin(side), y = Math.cos(up), z = Math.sin(up) * Math.cos(side);
        return new float[] {(float) (x * x * rest + cos), (float) (x * y * rest + z * sin), (float) (x * z * rest - y * sin),
                (float) (x * y * rest - z * sin), (float) (y * y * rest + cos), (float) (y * z * rest + x * sin),
                (float) (x * z * rest + y * sin), (float) (y * z * rest - x * sin), (float) (z * z * rest + cos)};
    }

    private void addPart(List<Triangle> triangles, ByteBuffer[] files, int about, Bone bone) {
        for (int i = 1; i < 4; i++) { // The solid ones, then the clear ones
            int shape = mRom.getInt(about + i * 4);
            if (shape != 0) new Shape(triangles, files, bone).read(shape);
        }
    }

    /** Follows the commands for the console's graphics chip */
    private static final class Shape {
        private static final int LIGHT = 0x20000;

        private final List<Triangle> mTriangles;
        private final ByteBuffer[] mFiles;
        private final Bone mBone;
        private final Corner[] mCorners = new Corner[64];
        private final Map<String, Texture> mTextures = new HashMap<>();
        private int mPicture, mPixels, mColours, mTile, mFormat, mWidth, mHeight, mColour = 0xFFFFFFFF, mMode = LIGHT;
        private boolean mTextured;
        private float mScaleX = 1, mScaleY = 1;

        Shape(List<Triangle> triangles, ByteBuffer[] files, Bone bone) {
            mTriangles = triangles;
            mFiles = files;
            mBone = bone;
        }

        private ByteBuffer file(int address) {
            int number = address >>> 24;
            if (number >= mFiles.length || mFiles[number] == null) throw new IllegalArgumentException("No file " + number);
            return mFiles[number];
        }

        void read(int address) {
            ByteBuffer file = file(address);
            for (int at = address & 0xFFFFFF; ; at += 8) {
                int first = file.getInt(at), second = file.getInt(at + 4);
                switch (first >>> 24) {
                    case 0xDF: return;
                    case 0xDE:
                        read(second);
                        if ((first >> 16 & 1) != 0) return;
                        break;
                    case 1: corners(second, first >> 12 & 0xFF, (first & 0xFF) / 2); break;
                    case 6: triangle(second); // And the other one
                    case 5: triangle(first); break;
                    case 0xD7:
                        mTextured = (first & 0xFE) != 0;
                        mScaleX = (second >>> 16) / 65536f;
                        mScaleY = (second & 0xFFFF) / 65536f;
                        break;
                    case 0xD9: mMode = mMode & first & 0xFFFFFF | second; break;
                    case 0xFA:
                    case 0xFB: mColour = second >>> 8 | second << 24; break;
                    case 0xFD: mPicture = second; break;
                    case 0xF0: mColours = mPicture; break;
                    case 0xF3:
                    case 0xF4: mPixels = mPicture; break;
                    case 0xF5:
                        if ((second >> 24 & 7) != 0) break; // The one for loading
                        mTile = second;
                        mFormat = first;
                        break;
                    case 0xF2:
                        if ((second >> 24 & 7) != 0) break;
                        mWidth = ((second >> 12 & 0xFFF) - (first >> 12 & 0xFFF)) / 4 + 1;
                        mHeight = ((second & 0xFFF) - (first & 0xFFF)) / 4 + 1;
                        break;
                    default: break;
                }
            }
        }

        private void corners(int address, int count, int end) {
            ByteBuffer file = file(address);
            for (int i = 0; i < count; i++) {
                int at = (address & 0xFFFFFF) + i * CORNER;
                float[] place = {file.getShort(at), file.getShort(at + 2), file.getShort(at + 4)};
                float[] direction = {file.get(at + 12) / 127f, file.get(at + 13) / 127f, file.get(at + 14) / 127f};
                mCorners[end - count + i] = new Corner(mBone.put(place), mBone.turn(direction), file.getShort(at + 8) / 32f * mScaleX,
                        file.getShort(at + 10) / 32f * mScaleY, file.getInt(at + 12) >>> 8);
            }
        }

        private void triangle(int numbers) {
            Corner[] corners = {mCorners[(numbers >> 16 & 0xFF) / 2], mCorners[(numbers >> 8 & 0xFF) / 2], mCorners[(numbers & 0xFF) / 2]};
            mTriangles.add(new Triangle(corners, mTextured ? texture() : new Texture(), mTextured ? 0xFFFFFFFF : mColour, (mMode & LIGHT) != 0));
        }

        private Texture texture() {
            String key = mPixels + " " + mColours + " " + mTile + " " + mFormat + " " + mWidth + " " + mHeight;
            Texture texture = mTextures.get(key);
            if (texture != null) return texture;
            ByteBuffer file = file(mPixels);
            int kind = mFormat >> 19 & 31, line = (mFormat >> 9 & 0x1FF) * 8, across = mTile >> 8 & 3, down = mTile >> 18 & 3;
            int width = mWidth, height = mHeight, start = mPixels & 0xFFFFFF;
            // Mirrored ones are made twice as big
            texture = new Texture();
            texture.width = across == 1 ? width * 2 : width;
            texture.height = down == 1 ? height * 2 : height;
            texture.clampX = (across & 2) != 0;
            texture.clampY = (down & 2) != 0;
            texture.pixels = new int[texture.width * texture.height];
            for (int i = 0; i < texture.pixels.length; i++) {
                int x = i % texture.width, y = i / texture.width;
                if (x >= width) x = width * 2 - 1 - x;
                if (y >= height) y = height * 2 - 1 - y;
                int at = start + y * line;
                if (kind == 2) { // Without a list of colours
                    texture.pixels[i] = colour(file.getShort(at + x * 2));
                } else if (kind == 8 || kind == 9) {
                    texture.pixels[i] = colour(file(mColours).getShort((mColours & 0xFFFFFF) + number(file, at, x, kind == 9) * 2));
                } else {
                    throw new IllegalArgumentException("Texture kind " + kind);
                }
            }
            mTextures.put(key, texture);
            return texture;
        }
    }

    private static void turn(float[] place, double turn, double tilt) {
        double x = place[0] * Math.cos(turn) + place[2] * Math.sin(turn), near = place[2] * Math.cos(turn) - place[0] * Math.sin(turn);
        double y = place[1] * Math.cos(tilt) - near * Math.sin(tilt);
        place[2] = (float) (place[1] * Math.sin(tilt) + near * Math.cos(tilt));
        place[0] = (float) x;
        place[1] = (float) y;
    }

    private static float share(int a, int b) {
        return (a & 0xFF) * (b & 0xFF) / 65025f;
    }

    private static Bitmap draw(List<Triangle> triangles, double turn, double tilt) {
        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        float[][][] places = new float[triangles.size()][3][];
        for (int i = 0; i < places.length; i++) {
            for (int j = 0; j < 3; j++) {
                float[] place = places[i][j] = triangles.get(i).corners[j].place.clone();
                turn(place, turn, tilt);
                left = Math.min(left, place[0]);
                right = Math.max(right, place[0]);
                bottom = Math.min(bottom, place[1]);
                top = Math.max(top, place[1]);
            }
        }
        float scale = (MODEL_SIZE - 4) / Math.max(1, Math.max(right - left, top - bottom));
        ModelPicture result = new ModelPicture(MODEL_SIZE);
        for (int i = 0; i < places.length; i++) {
            Triangle triangle = triangles.get(i);
            Texture texture = triangle.texture;
            float[][] corners = new float[3][];
            for (int j = 0; j < 3; j++) {
                Corner corner = triangle.corners[j];
                int colour = triangle.colour, own = triangle.lit ? 0xFFFFFF : corner.colour; // The corners' own colours are for parts without light
                float light = 1;
                if (triangle.lit) {
                    float[] direction = corner.direction.clone();
                    turn(direction, turn, tilt);
                    light = Math.max(0.5f, Math.min(1.1f, 0.55f + 0.5f * (direction[0] * -0.2f + direction[1] * 0.5f + direction[2] * 0.8f)));
                }
                corners[j] = new float[] {MODEL_SIZE / 2f + (places[i][j][0] - (left + right) / 2) * scale,
                        MODEL_SIZE / 2f - (places[i][j][1] - (bottom + top) / 2) * scale, places[i][j][2] * scale, corner.x, corner.y,
                        share(colour >> 16, own >> 16) * light, share(colour >> 8, own >> 8) * light, share(colour, own) * light};
            }
            result.triangle(corners[0], corners[1], corners[2], false, texture.pixels, texture.width, texture.height, texture.clampX, texture.clampY);
        }
        return result.bitmap();
    }
}
