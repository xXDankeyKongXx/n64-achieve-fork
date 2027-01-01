package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reads the player's own copy of Iggy's Reckin' Balls. Its packed files are numbered in the order they're in. Art is one of:
 * "picture": a file with a picture, with the left, top, width and height to "crop".
 * "texture": a file with a texture, which can have more than one "frame", or a list of files that are above each other.
 * Both can be "round", which cuts off their corners, and have a "tint".
 * "ball": a racer from 0 to 16, with a "mood" from 0. It's turned to us, or by "turn" and "tilt" degrees,
 * and upside down if it's a "flip".
 * "model": a file with a 3D model, seen from "turn" and "tilt" degrees. "pose" is for the ones that change their shape,
 * "frame" for the textures that change and "hide" has the materials to leave out.
 */
final class IggyRom implements GameArt {
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int PACKED = 0x524E4301; // "RNC" and the method
    private static final int MATERIALS = 2, TEXTURES = 3; // Groups in the ROM
    private static final int RIGHT_HALVES = 579, LEFT_HALVES = 596, RACERS = 17; // The racers' faces
    private static final int MATERIAL_SIZE = 16, CORNER_SIZE = 16, READY = 32;
    private static final float TEXTURE_SIZE = 16384; // Of every texture, for a model

    private static final class Picture {
        int width, height;
        int[] pixels;
    }

    private static final class Corner {
        final float[] place = new float[3], direction = new float[3];
        float x, y;
    }

    private static final class Part {
        final Corner[] corners;
        final Picture picture;

        Part(Corner[] corners, Picture picture) {
            this.corners = corners;
            this.picture = picture;
        }
    }

    private final ByteBuffer mRom;
    private final List<Integer> mFiles = new ArrayList<>();
    private final int mMaterials, mMaterialCount, mFirstTexture;

    IggyRom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mMaterials = filesAt + mRom.getInt(filesAt + 4 + MATERIALS * 4) + 8;
        int textures = filesAt + mRom.getInt(filesAt + 4 + TEXTURES * 4), first = -1;
        mMaterialCount = (textures - mMaterials) / MATERIAL_SIZE;
        for (int at = filesAt; at < mRom.capacity() - 18; at++) {
            if (mRom.get(at) != 'R' || mRom.getInt(at) != PACKED) continue;
            if (first < 0 && at >= textures) first = mFiles.size();
            mFiles.add(at);
        }
        mFirstTexture = first;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        float turn = (float) Math.toRadians(place.optDouble("turn", 0)), tilt = (float) Math.toRadians(place.optDouble("tilt", 0));
        int frame = place.optInt("frame");
        if (place.has("ball")) return ball(place.getInt("ball"), place.optInt("mood"), turn, tilt, place.optBoolean("flip"));
        if (place.has("model")) return model(file(place.getInt("model")), place.optInt("pose"), frame, turn, tilt, place.optJSONArray("hide"));
        Picture picture;
        if (place.has("texture")) {
            JSONArray files = place.optJSONArray("texture");
            picture = files == null ? upright(texture(file(place.getInt("texture")), frame)) : null;
            for (int i = 0; files != null && i < files.length(); i++) picture = above(picture, upright(texture(file(files.getInt(i)), frame)));
        } else {
            picture = picture(file(place.getInt("picture")));
        }
        String tint = place.optString("tint");
        for (int i = 0; i < picture.pixels.length; i++) {
            double x = (i % picture.width + 0.5) * 2 / picture.width - 1, y = (i / picture.width + 0.5) * 2 / picture.height - 1;
            if (place.optBoolean("round") && x * x + y * y > 1) picture.pixels[i] = 0;
            if (!tint.isEmpty()) picture.pixels[i] = tinted(picture.pixels[i], Color.parseColor(tint));
        }
        Bitmap result = Bitmap.createBitmap(picture.pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888);
        JSONArray crop = place.optJSONArray("crop");
        return crop == null ? result : Bitmap.createBitmap(result, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    private static int tinted(int pixel, int tint) {
        return Color.argb(Color.alpha(pixel), Color.red(pixel) * Color.red(tint) / 255, Color.green(pixel) * Color.green(tint) / 255,
                Color.blue(pixel) * Color.blue(tint) / 255);
    }

    private ByteBuffer file(int number) {
        return ByteBuffer.wrap(new Unpacker(mRom, mFiles.get(number)).result);
    }

    /** Files have bytes, repeats of earlier ones, and how long both are as bits */
    private static final class Unpacker {
        private static final int LONGEST = 16;

        final byte[] result;
        private final ByteBuffer mRom;
        private int mAt, mBits, mLeft;

        Unpacker(ByteBuffer rom, int at) {
            mRom = rom;
            int size = rom.getInt(at + 4), done = 0;
            if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
            result = new byte[size];
            mAt = at + 18;
            bits(2);
            for (int chunks = rom.get(at + 17) & 0xFF; chunks > 0; chunks--) {
                int[][] bytes = codes(), backs = codes(), repeats = codes();
                for (int i = bits(16); i > 0; i--) {
                    for (int count = value(bytes); count > 0; count--) result[done++] = rom.get(mAt++);
                    if (i == 1) break; // The last one doesn't have a repeat
                    int from = done - value(backs) - 1;
                    for (int count = value(repeats) + 2; count > 0; count--) result[done++] = result[from++];
                }
            }
            if (done != size) throw new IllegalArgumentException("Only " + done + " of " + size);
        }

        /** They're in pairs of bytes, and the lowest is first */
        private int bits(int count) {
            int value = 0;
            for (int i = 0; i < count; i++) {
                if (mLeft == 0) {
                    mBits = mRom.get(mAt) & 0xFF | (mRom.get(mAt + 1) & 0xFF) << 8;
                    mAt += 2;
                    mLeft = 16;
                }
                value |= (mBits & 1) << i;
                mBits >>= 1;
                mLeft--;
            }
            return value;
        }

        /** @return For every number of bits, pairs of a code and what it means */
        private int[][] codes() {
            int[] lengths = new int[bits(5)];
            for (int i = 0; i < lengths.length; i++) lengths[i] = bits(4);
            int[][] codes = new int[LONGEST + 1][0];
            int code = 0;
            for (int length = 1; length <= LONGEST; length++, code <<= 1) {
                List<Integer> found = new ArrayList<>();
                for (int i = 0; i < lengths.length; i++) {
                    if (lengths[i] != length) continue;
                    found.add(Integer.reverse(code++) >>> 32 - length);
                    found.add(i);
                }
                codes[length] = new int[found.size()];
                for (int i = 0; i < codes[length].length; i++) codes[length][i] = found.get(i);
            }
            return codes;
        }

        private int value(int[][] codes) {
            int code = 0;
            for (int length = 1; length <= LONGEST; length++) {
                code |= bits(1) << length - 1;
                for (int i = 0; i < codes[length].length; i += 2) {
                    int meaning = codes[length][i + 1];
                    if (codes[length][i] == code) return meaning < 2 ? meaning : bits(meaning - 1) | 1 << meaning - 1;
                }
            }
            throw new IllegalArgumentException("Not a code");
        }
    }

    private static int nibble(ByteBuffer file, int at, int number) {
        return file.get(at + number / 2) >> (number % 2 == 0 ? 4 : 0) & 15;
    }

    private static int colour(int c) {
        return ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11 & 31) * 255 / 31 << 16 | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
    }

    /** Pictures are made of tiles. How solid they are is behind their colours. */
    private static Picture picture(ByteBuffer file) {
        int columns = file.getShort(), rows = file.getShort(), at = 8, top = 0;
        Picture picture = new Picture();
        picture.width = file.getShort();
        picture.height = file.getShort();
        picture.pixels = new int[picture.width * picture.height];
        for (int row = 0; row < rows; row++) {
            int left = 0, height = 0;
            for (int column = 0; column < columns; column++) {
                int width = file.getInt(at);
                height = file.getInt(at + 4);
                at += 8;
                int solid = at + width * height * 2;
                for (int i = 0; i < width * height; i++, at += 2) {
                    int x = left + i % width, y = top + i / width;
                    if (x >= picture.width || y >= picture.height) continue;
                    picture.pixels[y * picture.width + x] = nibble(file, solid, i) * 17 << 24 | colour(file.getShort(at)) & 0xFFFFFF;
                }
                at = solid + width * height / 2;
                left += width;
            }
            top += height;
        }
        return picture;
    }

    /** Where part of a file or of another part is */
    private static int part(ByteBuffer file, int of, int number) {
        int count = file.getInt(of);
        if (number >= count || count > 10000) throw new IllegalArgumentException("No part " + number);
        return of + file.getInt(of + 4 + number * 4);
    }

    /** @return The bottom row is first */
    private static Picture texture(ByteBuffer file, int frame) {
        int about = part(file, 0, 0), frames = part(file, 0, 3), colours = part(file, 0, 4);
        int size = file.getInt(frames), at = frames + 8 + size * Math.min(frame, file.getInt(frames + 4) - 1);
        colours += 8 + file.getInt(colours) * Math.min(frame, file.getInt(colours + 4) - 1);
        Picture picture = new Picture();
        picture.width = file.getShort(about);
        picture.height = file.getShort(about + 2);
        picture.pixels = new int[picture.width * picture.height];
        boolean small = size * 2 == picture.pixels.length;
        for (int i = 0; i < picture.pixels.length; i++) {
            int number = small ? nibble(file, at, i) : file.get(at + i) & 0xFF;
            picture.pixels[i] = colour(file.getShort(colours + number * 2));
        }
        return picture;
    }

    private static Picture upright(Picture picture) {
        Picture result = new Picture();
        result.width = picture.width;
        result.height = picture.height;
        result.pixels = new int[picture.pixels.length];
        for (int y = 0; y < picture.height; y++) {
            System.arraycopy(picture.pixels, y * picture.width, result.pixels, (picture.height - 1 - y) * picture.width, picture.width);
        }
        return result;
    }

    private static Picture above(Picture top, Picture bottom) {
        if (top == null) return bottom;
        if (top.width != bottom.width) throw new IllegalArgumentException("Not as wide");
        Picture result = new Picture();
        result.width = top.width;
        result.height = top.height + bottom.height;
        result.pixels = Arrays.copyOf(top.pixels, top.pixels.length + bottom.pixels.length);
        System.arraycopy(bottom.pixels, 0, result.pixels, top.pixels.length, bottom.pixels.length);
        return result;
    }

    /** The game wraps the two halves of a face around a ball */
    private Bitmap ball(int racer, int mood, float turn, float tilt, boolean flip) {
        if (racer < 0 || racer >= RACERS) throw new IllegalArgumentException("Racer " + racer);
        Picture[] halves = {texture(file(LEFT_HALVES + racer), mood), texture(file(RIGHT_HALVES + racer), mood)};
        int[] pixels = new int[MODEL_SIZE * MODEL_SIZE];
        double sinTurn = Math.sin(turn), cosTurn = Math.cos(turn), sinTilt = Math.sin(tilt), cosTilt = Math.cos(tilt);
        for (int i = 0; i < pixels.length; i++) {
            double x = (i % MODEL_SIZE + 0.5) * 2 / MODEL_SIZE - 1, y = (i / MODEL_SIZE + 0.5) * 2 / MODEL_SIZE - 1;
            double near = 1 - x * x - y * y;
            if (near < 0) continue;
            near = Math.sqrt(near);
            double light = Math.max(0.3, Math.min(1.1, 0.45 - 0.18 * x - 0.3 * y + 0.48 * near));
            double high = y * cosTilt + near * sinTilt, deep = near * cosTilt - y * sinTilt;
            double side = x * cosTurn + deep * sinTurn;
            deep = deep * cosTurn - x * sinTurn;
            double across = Math.max(0, Math.min(0.999, 0.5 + Math.atan2(side, deep) / Math.PI)) * 2;
            double up = Math.max(0, Math.min(0.999, 0.5 - Math.asin(Math.max(-1, Math.min(1, high))) / Math.PI));
            Picture half = halves[(int) across];
            int colour = half.pixels[(int) (up * half.height) * half.width + (int) (across % 1 * half.width)], result = 0xFF;
            for (int shift = 16; shift >= 0; shift -= 8) result = result << 8 | Math.min(255, (int) ((colour >> shift & 0xFF) * light));
            pixels[flip ? pixels.length - 1 - i : i] = result;
        }
        return Bitmap.createBitmap(pixels, MODEL_SIZE, MODEL_SIZE, Bitmap.Config.ARGB_8888);
    }

    /** @return A single pixel if it's only a colour */
    private Picture material(int number, int frame) {
        if (number < 0 || number >= mMaterialCount) return null;
        int at = mMaterials + number * MATERIAL_SIZE, texture = mRom.getShort(at + 2);
        if (texture != -1) return texture(file(mFirstTexture + texture), frame);
        Picture colour = new Picture();
        colour.width = colour.height = 1;
        colour.pixels = new int[] {mRom.getInt(at + 8) >>> 8 | 0xFF000000};
        return colour;
    }

    private static Corner corner(ByteBuffer file, int at) {
        Corner corner = new Corner();
        for (int i = 0; i < 3; i++) {
            corner.place[i] = file.getShort(at + i * 2);
            corner.direction[i] = file.get(at + 12 + i) / 127f;
        }
        corner.x = file.getShort(at + 8) / TEXTURE_SIZE;
        corner.y = file.getShort(at + 10) / TEXTURE_SIZE;
        return corner;
    }

    private static void turn(float[] place, double turn, double tilt) {
        double x = place[0] * Math.cos(turn) + place[2] * Math.sin(turn), near = place[2] * Math.cos(turn) - place[0] * Math.sin(turn);
        double y = place[1] * Math.cos(tilt) - near * Math.sin(tilt);
        place[2] = (float) (place[1] * Math.sin(tilt) + near * Math.cos(tilt));
        place[0] = (float) x;
        place[1] = (float) y;
    }

    private Bitmap model(ByteBuffer file, int pose, int frame, float turn, float tilt, JSONArray hide) throws JSONException {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < file.getInt(0); i++) {
            int object = part(file, 0, i);
            if (file.getInt(object) < 2) continue;
            int shapes = part(file, object, 1);
            for (int j = 0; j < file.getInt(shapes); j++) {
                int shape = part(file, shapes, j);
                if (file.getInt(shape) < 3) continue; // An empty one
                int material = file.getInt(part(file, shape, 0));
                boolean hidden = false;
                for (int k = 0; hide != null && k < hide.length(); k++) hidden |= hide.getInt(k) == material;
                if (!hidden) add(parts, file, part(file, shape, 1), part(file, shape, 2), pose, material(material, frame));
            }
        }
        if (parts.isEmpty()) throw new IllegalArgumentException("Empty model");

        float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (Part part : parts) {
            for (Corner corner : part.corners) {
                turn(corner.place, turn, tilt);
                turn(corner.direction, turn, tilt);
                left = Math.min(left, corner.place[0]);
                right = Math.max(right, corner.place[0]);
                bottom = Math.min(bottom, corner.place[1]);
                top = Math.max(top, corner.place[1]);
            }
        }
        float scale = (MODEL_SIZE - 4) / Math.max(1, Math.max(right - left, top - bottom));
        ModelPicture result = new ModelPicture(MODEL_SIZE);
        for (Part part : parts) {
            float[][] corners = new float[3][];
            for (int i = 0; i < 3; i++) {
                Corner corner = part.corners[i];
                float light = corner.direction[0] * 0.3f + corner.direction[1] * 0.5f + corner.direction[2] * 0.8f;
                light = Math.max(0.35f, Math.min(1.05f, 0.45f + 0.55f * light));
                corners[i] = new float[] {MODEL_SIZE / 2f + (corner.place[0] - (left + right) / 2) * scale,
                        MODEL_SIZE / 2f - (corner.place[1] - (bottom + top) / 2) * scale, corner.place[2] * scale,
                        corner.x * part.picture.width, corner.y * part.picture.height, light, light, light};
            }
            result.triangle(corners[0], corners[1], corners[2], false, part.picture.pixels, part.picture.width, part.picture.height, false, false);
        }
        return result.bitmap();
    }

    /** Triangles use one of 32 corners. A triangle with the highest bit is the last one before those are replaced by the next 32. */
    private static void add(List<Part> parts, ByteBuffer file, int triangles, int poses, int pose, Picture picture) {
        if (picture == null) return;
        int at = poses + 8 + file.getInt(poses) * Math.min(pose, file.getInt(poses + 4) - 1), corners = file.getInt(at + 4), first = 0;
        at += 8;
        for (int i = 0; i < file.getInt(triangles + 4); i++) {
            int numbers = file.getShort(triangles + 8 + i * 2);
            Corner[] three = new Corner[3];
            for (int j = 0; j < 3; j++) {
                int number = numbers >> j * 5 & READY - 1;
                // The last ones may be fewer than 32, so the rest still are what they were
                int from = first + number < corners ? first : first - READY;
                three[j] = corner(file, at + (from + number) * CORNER_SIZE);
            }
            parts.add(new Part(three, picture));
            if (numbers < 0) first += READY;
        }
    }
}
