package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the player's own copy of Chameleon Twist. Addresses start with the number of a file, as the game's own do. Art is one of:
 * "model": the address of a 3D model, seen from "turn" and "tilt" degrees. "pose" is the address of a movement, of which it shows the
 * moment "time". File 3 is another one for each land, so "land" says where that one starts. "hide" has the numbers of the parts to leave out.
 * "swap" has the numbers of drawn pictures to put in the place of textures, as the game does for the chameleons' eyes.
 * "sprite": the number of a drawn picture, of which "frame" is one. "wide" and "high" are how many frames to put together, and "tint"
 * is a colour for a white one.
 */
final class ChameleonTwistRom implements GameArt {
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int FILE = 20, FILES = 14, LAND = 3; // The list of files has a name, a start, an end, and the two addresses for each
    private static final int SPRITES = -0x8D58, SPRITE = 0x78, SPRITE_COUNT = 230; // That list is before the one of the files
    private static final int BEFORE_SPRITES = 2; // The pictures come right after this file
    private static final int POSE = 0x801251E0, MATRIX = 64, CORNER = 16; // Where the game puts the places of a model's parts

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

    private final ByteBuffer mRom;
    private final int mFiles;

    ChameleonTwistRom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mFiles = filesAt;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        return place.has("model") ? new Model(place).draw() : sprite(place);
    }

    /** @return Where a file starts in the ROM */
    private int file(int number) {
        for (int i = 0; i < FILES; i++) {
            int about = mFiles + i * FILE;
            if (mRom.getInt(about + 4) != 0 && mRom.getInt(about + 12) >>> 24 == number) return mRom.getInt(about + 4);
        }
        throw new IllegalArgumentException("No file " + number);
    }

    private static int colour(int c) {
        return ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11 & 31) * 255 / 31 << 16 | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
    }

    private static int grey(int brightness, int opacity) {
        return opacity << 24 | brightness * 0x10101;
    }

    /** @param kind What the graphics chip calls it: the format times 4, and how big one is */
    private int pixel(int kind, int at, int x, int colours) {
        int half = mRom.get(at + x / 2) >> (x % 2 == 0 ? 4 : 0) & 15;
        switch (kind) {
            case 2: return colour(mRom.getShort(at + x * 2));
            case 3: return Integer.rotateRight(mRom.getInt(at + x * 4), 8);
            case 8: return colour(mRom.getShort(colours + half * 2));
            case 9: return colour(mRom.getShort(colours + (mRom.get(at + x) & 0xFF) * 2));
            case 12: return grey((half >> 1) * 255 / 7, (half & 1) * 255);
            case 13: return grey((mRom.get(at + x) >> 4 & 15) * 17, (mRom.get(at + x) & 15) * 17);
            case 16: return grey(half * 17, 255);
            case 17: return grey(mRom.get(at + x) & 0xFF, 255);
            default: throw new IllegalArgumentException("Texture kind " + kind);
        }
    }

    private int pictures() {
        for (int i = 0; i < FILES; i++) {
            if (mRom.getInt(mFiles + i * FILE + 12) >>> 24 == BEFORE_SPRITES) return mRom.getInt(mFiles + i * FILE + 8);
        }
        throw new IllegalArgumentException("No pictures");
    }

    private int aboutSprite(int number) {
        if (number < 0 || number >= SPRITE_COUNT) throw new IllegalArgumentException("No picture " + number);
        return mFiles + SPRITES + number * SPRITE;
    }

    private Bitmap sprite(JSONObject place) throws JSONException {
        int frame = place.optInt("frame"), across = place.optInt("wide", 1), down = place.optInt("high", 1);
        int about = aboutSprite(place.getInt("sprite")), type = mRom.getInt(about + 12), columns = mRom.get(about + 0x15);
        int width = mRom.getShort(about + 0x1A), height = mRom.getShort(about + 0x1C), pictures = pictures();
        int kind = type == 1 ? 12 : type == 2 ? 13 : type == 4 ? 8 : type == 5 ? 9 : type == 6 ? 2 : -1;
        int start = pictures + (mRom.getInt(about + 4) & 0xFFFFFF), colours = pictures + (mRom.getInt(about + 8) & 0xFFFFFF);
        int tint = Integer.parseInt(place.optString("tint", "FFFFFF"), 16);
        int[] pixels = new int[width * across * height * down];
        for (int i = 0; i < pixels.length; i++) {
            // All the frames together are one picture
            int x = frame % columns * width + i % (width * across), y = frame / columns * height + i / (width * across);
            int pixel = pixel(kind, start, y * columns * width + x, colours);
            for (int j = 0; j < 24; j += 8) pixel = pixel & ~(0xFF << j) | (pixel >> j & 0xFF) * (tint >> j & 0xFF) / 255 << j;
            pixels[i] = pixel;
        }
        return Bitmap.createBitmap(pixels, width * across, height * down, Bitmap.Config.ARGB_8888);
    }

    /** Follows the commands for the console's graphics chip */
    private final class Model {
        private static final int LIGHT = 0x20000;

        private final JSONObject mPlace;
        private final int mLand, mPose;
        private final List<Triangle> mTriangles = new ArrayList<>();
        private final Deque<float[]> mMatrices = new ArrayDeque<>();
        private final Corner[] mCorners = new Corner[64];
        private final Map<String, Texture> mTextures = new HashMap<>();
        private int mPicture, mPixels, mColours, mTile, mFormat, mWidth, mHeight, mLight = 0xFFFFFF, mMode = LIGHT;
        private boolean mTextured;
        private float mScaleX = 1, mScaleY = 1;

        Model(JSONObject place) throws JSONException {
            mPlace = place;
            mLand = place.has("land") ? Integer.parseInt(place.getString("land"), 16) : 0;
            int pose = place.has("pose") ? at(Integer.parseInt(place.getString("pose"), 16)) : 0;
            // Right before a movement is how many moments and parts it has
            mPose = pose == 0 ? 0 : pose + place.optInt("time") % mRom.getInt(pose - 8) * mRom.getInt(pose - 4) * MATRIX;
            mMatrices.push(new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0});
            read(Integer.parseInt(place.getString("model"), 16));
            if (mTriangles.isEmpty()) throw new IllegalArgumentException("Empty model");
        }

        private int at(int address) {
            int number = address >>> 24;
            return (number == LAND && mLand != 0 ? mLand : file(number)) + (address & 0xFFFFFF);
        }

        private boolean hidden(int part) throws JSONException {
            JSONArray hide = mPlace.optJSONArray("hide");
            for (int i = 0; hide != null && i < hide.length(); i++) if (hide.getInt(i) == part) return true;
            return false;
        }

        private void read(int address) throws JSONException {
            for (int at = at(address); ; at += 8) {
                int first = mRom.getInt(at), second = mRom.getInt(at + 4);
                switch (first >>> 24) {
                    case 0xB8: return;
                    case 1:
                        if (second < 0 && hidden((second - POSE) / MATRIX)) return;
                        move(second, (first >> 16 & 4) != 0);
                        break;
                    case 0xBD: mMatrices.pop(); break;
                    case 6:
                        read(second);
                        if ((first >> 16 & 1) != 0) return;
                        break;
                    case 4: corners(at(second), first >> 10 & 63, (first >> 16 & 0xFF) / 2); break;
                    case 0xB1: triangle(first); // And the other one
                    case 0xBF: triangle(second); break;
                    case 0xBB:
                        mTextured = (first & 0xFF) != 0;
                        mScaleX = (second >>> 16) / 65536f;
                        mScaleY = (second & 0xFFFF) / 65536f;
                        break;
                    case 0xB6: mMode &= ~second; break;
                    case 0xB7: mMode |= second; break;
                    case 3: if ((first >> 16 & 0xFF) == 0x86) mLight = mRom.getInt(at(second)) >>> 8; break;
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

        /** Matrices have all the whole numbers first and then what's behind the point */
        private void move(int address, boolean keep) {
            float[] on = keep ? mMatrices.peek() : mMatrices.pop();
            if (address < 0 && mPose == 0) {
                mMatrices.push(on.clone());
                return;
            }
            int at = address < 0 ? mPose + address - POSE : at(address);
            float[] own = new float[12], result = new float[12];
            for (int i = 0; i < 12; i++) {
                int from = at + (i / 3 * 4 + i % 3) * 2;
                own[i] = mRom.getShort(from) + (mRom.getShort(from + 32) & 0xFFFF) / 65536f;
            }
            for (int i = 0; i < 12; i++) {
                for (int j = 0; j < 3; j++) result[i] += own[i / 3 * 3 + j] * on[j * 3 + i % 3];
                if (i >= 9) result[i] += on[i];
            }
            mMatrices.push(result);
        }

        private void corners(int at, int count, int start) {
            float[] matrix = mMatrices.peek();
            for (int i = 0; i < count; i++, at += CORNER) {
                float[] place = {matrix[9], matrix[10], matrix[11]}, direction = new float[3];
                for (int j = 0; j < 9; j++) {
                    place[j % 3] += mRom.getShort(at + j / 3 * 2) * matrix[j];
                    direction[j % 3] += mRom.get(at + 12 + j / 3) / 127f * matrix[j];
                }
                float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
                for (int j = 0; length > 0 && j < 3; j++) direction[j] /= length;
                mCorners[start + i] = new Corner(place, direction, mRom.getShort(at + 8) / 32f * mScaleX, mRom.getShort(at + 10) / 32f * mScaleY,
                        mRom.getInt(at + 12) >>> 8);
            }
        }

        private void triangle(int numbers) {
            Corner[] corners = {mCorners[(numbers >> 16 & 0xFF) / 2], mCorners[(numbers >> 8 & 0xFF) / 2], mCorners[(numbers & 0xFF) / 2]};
            mTriangles.add(new Triangle(corners, mTextured ? texture() : new Texture(), mLight, (mMode & LIGHT) != 0));
        }

        private Texture texture() {
            String key = mPixels + " " + mColours + " " + mTile + " " + mFormat + " " + mWidth + " " + mHeight;
            Texture texture = mTextures.get(key);
            if (texture != null) return texture;
            int kind = mFormat >> 19 & 31, line = (mFormat >> 9 & 0x1FF) * (kind == 3 ? 16 : 8), across = mTile >> 8 & 3, down = mTile >> 18 & 3;
            int width = mWidth, height = mHeight, start = at(mPixels), colours = kind == 8 || kind == 9 ? at(mColours) : 0;
            JSONObject swap = mPlace.optJSONObject("swap");
            String name = Integer.toHexString(mPixels).toUpperCase(Locale.ROOT);
            if (swap != null && swap.has(name)) {
                int about = aboutSprite(swap.optInt(name));
                start = pictures() + (mRom.getInt(about + 4) & 0xFFFFFF);
                colours = pictures() + (mRom.getInt(about + 8) & 0xFFFFFF);
            }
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
                texture.pixels[i] = pixel(kind, start + y * line, x, colours);
            }
            mTextures.put(key, texture);
            return texture;
        }

        Bitmap draw() {
            double turn = Math.toRadians(mPlace.optDouble("turn", 0)), tilt = Math.toRadians(mPlace.optDouble("tilt", 0));
            float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
            float[][][] places = new float[mTriangles.size()][3][];
            for (int i = 0; i < places.length; i++) {
                for (int j = 0; j < 3; j++) {
                    float[] place = places[i][j] = mTriangles.get(i).corners[j].place.clone();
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
                Triangle triangle = mTriangles.get(i);
                Texture texture = triangle.texture;
                float[][] corners = new float[3][];
                for (int j = 0; j < 3; j++) {
                    Corner corner = triangle.corners[j];
                    int colour = triangle.lit ? triangle.colour : corner.colour; // The corners' own colours are for parts without light
                    float light = 1 / 255f;
                    if (triangle.lit) {
                        float[] direction = corner.direction.clone();
                        turn(direction, turn, tilt);
                        light *= Math.max(0.5f, Math.min(1.1f, 0.55f + 0.5f * (direction[0] * -0.2f + direction[1] * 0.5f + direction[2] * 0.8f)));
                    }
                    corners[j] = new float[] {MODEL_SIZE / 2f + (places[i][j][0] - (left + right) / 2) * scale,
                            MODEL_SIZE / 2f - (places[i][j][1] - (bottom + top) / 2) * scale, places[i][j][2] * scale, corner.x, corner.y,
                            (colour >> 16 & 0xFF) * light, (colour >> 8 & 0xFF) * light, (colour & 0xFF) * light};
                }
                result.triangle(corners[0], corners[1], corners[2], false, texture.pixels, texture.width, texture.height, texture.clampX, texture.clampY);
            }
            return result.bitmap();
        }
    }

    private static void turn(float[] place, double turn, double tilt) {
        double x = place[0] * Math.cos(turn) + place[2] * Math.sin(turn), near = place[2] * Math.cos(turn) - place[0] * Math.sin(turn);
        double y = place[1] * Math.cos(tilt) - near * Math.sin(tilt);
        place[2] = (float) (place[1] * Math.sin(tilt) + near * Math.cos(tilt));
        place[0] = (float) x;
        place[1] = (float) y;
    }
}
