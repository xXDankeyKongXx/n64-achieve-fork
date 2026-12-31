package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;
import android.graphics.Color;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads pictures and 3D models from the player's own copy of Beetle Adventure Racing!. A table lists the files of each
 * type in order. Art is one of:
 * "picture": a menu picture. "crop" is the part to use: left, top, width and height,
 * "texture": a picture that goes on models. "below" is a second one to put under it and "mirror" adds its other half, or
 * "model": seen from "turn" and "tilt" degrees. "paint" is the colour of a car and "light" makes a dark one brighter.
 */
final class BeetleRom implements GameArt {
    private static final int MODELS = 0x55564D44, TEXTURES = 0x55565458, PICTURES = 0x55564254; // "UVMD", "UVTX" and "UVBT"
    private static final int FORM = 0x464F524D, COMMON = 0x434F4D4D, ZIPPED = 0x475A4950, MIO0 = 0x4D494F30;
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int COLOURS = 2, GREY_AND_CLEAR = 3, GREY = 4; // Formats; 0 has its colours in the pixels
    private static final int SET_TILE = 0xF5;
    private static final int LIT = 0x40000, COAT = 0x8000000, NO_TEXTURE = 0xFFF, GLASS = 0x424C4C00;

    private static final class Texture {
        int width, height, format, other;
        boolean clampX, clampY, mirrorX, mirrorY;
        int[] pixels;
    }

    private static final class Face {
        int texture;
        boolean lit, glass, coat; // A coat is a see-through part over a window
        final float[][] corners = new float[3][]; // As in ModelPicture
    }

    private final ByteBuffer mRom;
    private final Map<Integer, Integer> mListsAt = new HashMap<>(); // The number of files, then where each one is
    private final int mFilesAt;

    /** @param filesAt Where the table is */
    BeetleRom(byte[] rom, int filesAt) {
        int swap = GameArt.swap(rom);
        byte[] ordered = rom;
        if (swap != 0) {
            ordered = new byte[rom.length & ~3];
            for (int i = 0; i < ordered.length; i++) ordered[i] = rom[i ^ swap];
        }
        mRom = ByteBuffer.wrap(ordered);
        if (mRom.getInt(filesAt) != FORM) throw new IllegalArgumentException("No table");
        mFilesAt = filesAt + 8 + mRom.getInt(filesAt + 4) + 8;
        for (int at = filesAt + 12; at < mFilesAt - 8; at += 8 + mRom.getInt(at + 4)) mListsAt.put(mRom.getInt(at), at + 4);
    }

    private ByteBuffer file(int type, int number) {
        Integer list = mListsAt.get(type);
        if (list == null || number < 0 || number >= mRom.getInt(list) / 4) throw new IllegalArgumentException("No file " + number);
        int offset = mRom.getInt(list + 4 + number * 4), at = mFilesAt + offset;
        if (offset < 0 || mRom.getInt(at) != FORM) throw new IllegalArgumentException("Empty file " + number);
        int end = at + 8 + mRom.getInt(at + 4);
        for (at += 12; at < end; at += 8 + mRom.getInt(at + 4)) {
            if (mRom.getInt(at) == ZIPPED && mRom.getInt(at + 8) == COMMON) return unzip(at + 16);
            if (mRom.getInt(at) == COMMON) {
                byte[] file = new byte[mRom.getInt(at + 4)];
                ByteBuffer from = mRom.duplicate();
                from.position(at + 8);
                from.get(file);
                return ByteBuffer.wrap(file);
            }
        }
        throw new IllegalArgumentException("Nothing in file " + number);
    }

    private ByteBuffer unzip(int at) {
        if (mRom.getInt(at) != MIO0) throw new IllegalArgumentException("Not zipped");
        int size = mRom.getInt(at + 4), done = 0;
        if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
        byte[] result = new byte[size];
        int flagsAt = at + 16, repeatsAt = at + mRom.getInt(at + 8), bytesAt = at + mRom.getInt(at + 12);
        for (int i = 0; done < size; i++) {
            if ((mRom.get(flagsAt + i / 8) >> 7 - i % 8 & 1) != 0) {
                result[done++] = mRom.get(bytesAt++);
            } else {
                int repeat = mRom.getShort(repeatsAt) & 0xFFFF, back = (repeat & 0xFFF) + 1;
                repeatsAt += 2;
                for (int left = (repeat >> 12) + 3; left > 0 && done < size; left--, done++) result[done] = result[done - back];
            }
        }
        return ByteBuffer.wrap(result);
    }

    /**
     * Every second row has the halves of each 8 bytes the other way around
     * @param size 0 for 4 bits in a pixel, 1 for 8, 2 for 16 and 3 for 32
     * @param colours For pixels that are numbers of colours
     */
    private static int pixel(ByteBuffer file, int row, int x, boolean second, int format, int size, int[] colours) {
        if (second && size < 3) x ^= 8 >> size;
        int at = row + (x << size) / 2;
        if (at >= file.capacity()) return 0;
        int grey, clear;
        if (size == 3) {
            int value = file.getInt(at);
            return value << 24 | value >>> 8;
        } else if (size == 2 && format != GREY_AND_CLEAR) {
            return GameArt.pixels(file.array(), at, "rgba16", 1, 1)[0];
        } else if (size == 2) {
            grey = file.get(at) & 0xFF;
            clear = file.get(at + 1) & 0xFF;
        } else {
            int value = size == 1 ? file.get(at) & 0xFF : file.get(at) >> (x % 2 == 0 ? 4 : 0) & 15;
            if (format == COLOURS) return colours[value % colours.length];
            if (format == GREY_AND_CLEAR) {
                grey = size == 1 ? (value >> 4) * 17 : (value >> 1) * 255 / 7;
                clear = size == 1 ? (value & 15) * 17 : (value & 1) * 255;
            } else {
                grey = clear = size == 1 ? value : value * 17;
            }
        }
        return clear << 24 | grey * 0x010101;
    }

    /** Made of tiles, one row of them after another */
    private Bitmap picture(int number) {
        ByteBuffer file = file(PICTURES, number);
        int format = file.getShort(0), bits = file.getShort(2), width = file.getShort(4), height = file.getShort(8);
        int tileWidth = file.getShort(10), tileHeight = file.getShort(12), at = 14, size = 29 - Integer.numberOfLeadingZeros(bits);
        int[] pixels = new int[width * height];
        for (int top = 0; top < height; top += tileHeight) {
            int rows = Math.min(tileHeight, height - top);
            for (int left = 0; left < width; left += tileWidth) {
                for (int y = 0; y < rows; y++) {
                    for (int x = 0; x < tileWidth && left + x < width; x++) {
                        pixels[(top + y) * width + left + x] = pixel(file, at + y * tileWidth * bits / 8, x, y % 2 == 1, format, size, null);
                    }
                }
                at += rows * tileWidth * bits / 8;
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private Texture texture(int number) {
        ByteBuffer file = file(TEXTURES, number);
        int imageAt = 28, commandsAt = imageAt + file.getShort(0), end = commandsAt + file.getShort(2) * 8;
        Texture texture = new Texture();
        texture.width = file.getShort(end);
        texture.height = file.getShort(end + 2);
        texture.other = file.getShort(end + 11) & 0xFFFF;
        int[] colours = new int[16];
        if (file.get(end + 15) == 0 && file.get(end + 25) > 0) colours = GameArt.pixels(file.array(), end + 26, "rgba16", 16, 1);
        else for (int i = 0; i < 16; i++) colours[i] = 0xFF000000 | i * 0x111111;
        // What the drawing commands say about it. Number 1 is it, if there are more
        int first = 0, second = 0;
        for (int at = commandsAt; at < end; at += 8) {
            if (file.get(at) != (byte) SET_TILE) continue;
            first = file.getInt(at);
            second = file.getInt(at + 4);
            if ((second >> 24 & 7) == 1) break;
        }
        texture.format = first >> 21 & 7;
        int size = first >> 19 & 3, row = (first >> 9 & 0x1FF) * 8, from = imageAt + (first & 0x1FF) * 8;
        if (size == 3) row *= 2;
        if (row == 0) row = Math.max(1, (texture.width << size) / 2);
        texture.clampX = (second >> 8 & 2) != 0;
        texture.mirrorX = (second >> 8 & 1) != 0;
        texture.clampY = (second >> 18 & 2) != 0;
        texture.mirrorY = (second >> 18 & 1) != 0;
        texture.pixels = new int[texture.width * texture.height];
        for (int i = 0; i < texture.pixels.length; i++) {
            int y = i / texture.width;
            texture.pixels[i] = pixel(file, from + y * row, i % texture.width, y % 2 == 1, texture.format, size, colours);
        }
        return texture;
    }

    /** @return The picture the right way up, as they are stored from the bottom */
    private Bitmap flat(int number, int below, boolean mirror) {
        Texture texture = texture(number), second = below < 0 ? null : texture(below);
        int width = texture.width * (mirror ? 2 : 1), height = texture.height + (second == null ? 0 : second.height);
        Bitmap picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < height; y++) {
            Texture from = y < texture.height ? texture : second;
            int row = from == texture ? texture.height - 1 - y : height - 1 - y;
            for (int x = 0; x < width; x++) {
                int column = x < texture.width ? x : width - 1 - x;
                if (column < from.width) picture.setPixel(x, y, from.pixels[row * from.width + column]);
            }
        }
        return picture;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("picture")) {
            Bitmap picture = picture(place.getInt("picture"));
            if (!place.has("crop")) return picture;
            return Bitmap.createBitmap(picture, place.getJSONArray("crop").getInt(0), place.getJSONArray("crop").getInt(1),
                    place.getJSONArray("crop").getInt(2), place.getJSONArray("crop").getInt(3));
        }
        if (place.has("texture")) return flat(place.getInt("texture"), place.optInt("below", -1), place.optBoolean("mirror"));
        List<Face> faces = faces(file(MODELS, place.getInt("model")), (float) place.optDouble("light", 1));
        return draw(faces, Math.toRadians(place.getDouble("turn")), Math.toRadians(place.optDouble("tilt", 15)),
                place.has("paint") ? Color.parseColor(place.getString("paint")) : 0);
    }

    /** Reads the most detailed version of a model, which is the first one */
    private static List<Face> faces(ByteBuffer file, float light) {
        int first = file.get(2) < 0 ? 69 : 22, placesAt = first; // Where its parts go is after the last version
        for (int version = 0; version < file.get(0); version++) placesAt = version(file, placesAt, -1, light, new ArrayList<>());
        List<Face> faces = new ArrayList<>();
        version(file, first, placesAt, light, faces);
        return faces;
    }

    /** @return Where it ends */
    private static int version(ByteBuffer file, int next, int placesAt, float light, List<Face> faces) {
        int places = placesAt < 0 ? 0 : file.get(1), parts = file.get(next);
        next += 6;
        for (int part = 0; part < parts; part++) {
            int place = file.get(next), looks = file.get(next + 29);
            next += 30;
            for (; looks > 0; looks--) {
                int look = file.getInt(next), commands = file.getShort(next + 24) & 0xFFFF, pointsAt = next + 28;
                boolean glass = file.getInt(next + 8) == GLASS;
                next = pointsAt + (file.getShort(next + 16) & 0xFFFF) * 16;
                float[][] points = new float[32][];
                for (; commands > 0; commands--) {
                    int command = file.getShort(next) & 0xFFFF;
                    next += 2;
                    if ((command & 0x8000) != 0) {
                        Face face = new Face();
                        face.texture = look & NO_TEXTURE;
                        face.lit = (look & LIT) != 0;
                        face.glass = glass;
                        face.coat = !glass && (look & COAT) != 0;
                        for (int i = 0; i < 3; i++) face.corners[i] = points[command >> 10 - 5 * i & 31];
                        if (face.corners[0] != null && face.corners[1] != null && face.corners[2] != null) faces.add(face);
                    } else {
                        int more = file.get(next++) & 0xFF, count = ((command & 0x6000) >> 10 | more >> 5) + 1;
                        for (int i = 0; i < count && (more & 31) + i < 32; i++) {
                            points[(more & 31) + i] = corner(file, pointsAt + ((command & 0x1FFF) + i) * 16,
                                    place < places ? placesAt + place * 64 : -1, (look & LIT) != 0, light);
                        }
                    }
                }
            }
        }
        return next;
    }

    private static float[] corner(ByteBuffer file, int at, int placeAt, boolean lit, float light) {
        float x = file.getShort(at), y = file.getShort(at + 2), z = file.getShort(at + 4);
        float[] corner = {x, y, z, file.getShort(at + 8) / 32f, file.getShort(at + 10) / 32f, 1, 1, 1};
        for (int i = 0; i < 3; i++) {
            if (placeAt >= 0) {
                corner[i] = x * file.getFloat(placeAt + i * 4) + y * file.getFloat(placeAt + 16 + i * 4)
                        + z * file.getFloat(placeAt + 32 + i * 4) + file.getFloat(placeAt + 48 + i * 4);
            }
            if (!lit) corner[5 + i] = (file.get(at + 12 + i) & 0xFF) / 255f * light;
        }
        float up = corner[2]; // Not the second one, as in other games
        corner[2] = -corner[1];
        corner[1] = up;
        return corner;
    }

    /** Puts paint on a car where the game would, and tints its windows */
    private void paint(Texture texture, boolean glass, int paint) {
        Texture shades = null;
        if (!glass && texture.format == GREY) {
            try {
                shades = texture(texture.other);
            } catch (RuntimeException e) {
                shades = null; // Not all have one
            }
        }
        for (int i = 0; i < texture.pixels.length; i++) {
            int pixel = texture.pixels[i], grey = pixel & 0xFF;
            if (glass) {
                texture.pixels[i] = Color.rgb(36 + grey / 4, 40 + grey / 4, 50 + grey / 4);
            } else if (texture.format == GREY_AND_CLEAR) {
                texture.pixels[i] = mix(paint, 0xFF000000 | grey * 0x010101, Color.alpha(pixel) / 255f);
            } else if (texture.format == GREY) {
                int x = i % texture.width, y = i / texture.width;
                int shade = shades == null ? 255 : shades.pixels[y % shades.height * shades.width + x % shades.width] & 0xFF;
                int painted = Color.rgb(Color.red(paint) * shade / 255, Color.green(paint) * shade / 255, Color.blue(paint) * shade / 255);
                texture.pixels[i] = mix(painted, 0xFF000000 | shade * 0x010101, Math.max(0, (grey - 140) / 115f)); // Shiny
            }
        }
    }

    private static int mix(int a, int b, float share) {
        return Color.rgb((int) (Color.red(a) * (1 - share) + Color.red(b) * share), (int) (Color.green(a) * (1 - share) + Color.green(b) * share),
                (int) (Color.blue(a) * (1 - share) + Color.blue(b) * share));
    }

    /** Adds the other halves of textures that are mirrored each time they repeat */
    private static void unfold(Texture texture) {
        if (texture.clampX) texture.mirrorX = false;
        if (texture.clampY) texture.mirrorY = false;
        if (!texture.mirrorX && !texture.mirrorY) return;
        int width = texture.mirrorX ? texture.width * 2 : texture.width, height = texture.mirrorY ? texture.height * 2 : texture.height;
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int x = i % width, y = i / width;
            pixels[i] = texture.pixels[(y < texture.height ? y : height - 1 - y) * texture.width + (x < texture.width ? x : width - 1 - x)];
        }
        texture.width = width;
        texture.height = height;
        texture.pixels = pixels;
    }

    /** @param paint 0 for models that aren't cars */
    private Bitmap draw(List<Face> faces, double turn, double tilt, int paint) {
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
            if (paint != 0 && face.coat) continue;
            float[] a = face.corners[0], b = face.corners[1], c = face.corners[2];
            // Cars have an inside, which shouldn't show
            if (paint != 0 && (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]) > 0) continue;
            Texture texture = null;
            if (face.texture != NO_TEXTURE) {
                int key = face.glass ? ~face.texture : face.texture;
                texture = textures.get(key);
                if (texture == null) {
                    texture = texture(face.texture);
                    if (paint != 0) paint(texture, face.glass, paint);
                    unfold(texture);
                    textures.put(key, texture);
                }
            }
            picture.triangle(a, b, c, face.lit, texture == null ? null : texture.pixels, texture == null ? 0 : texture.width,
                    texture == null ? 0 : texture.height, texture != null && texture.clampX, texture != null && texture.clampY);
        }
        return picture.bitmap();
    }
}
