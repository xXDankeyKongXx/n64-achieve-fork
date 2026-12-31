package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads pictures and 3D models from the player's own copy of Super Mario 64. Art is one of:
 * "at": a picture in the ROM, which is "in" there once unpacked if it's packed, with its "size", "type" (rgba16 if not
 * given) and the left, top, width and height to "crop". Large ones are cut into pieces the size of "tile".
 * "sky": the game's skies are 8 x 8 small pictures that overlap by a pixel, with a list of them at the end. It can have
 * a "crop" too.
 * "model": a model's layout, where the first digits of an address are the number of a file. "files" has where each file
 * is in the ROM. "pose" is an animation, or a number of Mario's own animations, at the moment "time". "show" has which
 * part to show for the game's functions that choose one. "wings" are Mario's. It's seen from "turn" and "tilt" degrees.
 */
final class SuperMario64Rom implements GameArt {
    private static final int MIO0 = 0x4D494F30;
    private static final int MARIO_POSES = 0x4EC000;
    private static final int LARGEST_FILE = 0x20000; // Of those that aren't packed
    private static final int SKY_WIDTH = 10; // In the list, where the first two are repeated on the right
    private static final int MODEL_SIZE = 372; // Twice as big as it's drawn, which smooths the edges
    private static final int NEAR = 300; // The game has simpler models for when they're far away
    private static final int CHOOSE_CAP = 0x80277740; // The parts moved right after what this function chooses are wings
    private static final int LIGHTING = 0x20000, SHINE = 0x40000;

    private static final class Picture {
        int file, width = 32, height = 32, format, size = 2, repeatX, repeatY;
        int[] pixels;
    }

    private static final class Face {
        final float[][] corners = new float[3][]; // As in ModelPicture
        Picture picture;
        boolean lit;
    }

    /** Where to go on in a layout after another one */
    private static final class Return {
        final ByteBuffer file;
        final int at;

        Return(ByteBuffer file, int at) {
            this.file = file;
            this.at = at;
        }
    }

    private final ByteBuffer mRom;
    private final int mFilesAt;
    private final Map<Integer, ByteBuffer> mUnpacked = new HashMap<>();

    SuperMario64Rom(byte[] rom, int filesAt) {
        mRom = GameArt.inOrder(rom);
        mFilesAt = filesAt;
    }

    private ByteBuffer file(int at, int size) {
        int start = mFilesAt + at;
        if (mRom.getInt(start) != MIO0) return ByteBuffer.wrap(Arrays.copyOfRange(mRom.array(), start, start + size));
        ByteBuffer file = mUnpacked.get(at);
        if (file == null) mUnpacked.put(at, file = GameArt.unzip(mRom, start));
        return file;
    }

    @Override
    public Bitmap get(JSONObject place) throws JSONException {
        if (place.has("model")) return new Model(place).draw(place.optDouble("turn", 25), place.optDouble("tilt", 8));
        int width, height;
        int[] pixels;
        if (place.has("sky")) {
            width = height = 248;
            pixels = new int[width * height];
            ByteBuffer sky = file(hex(place.getString("sky")), 0);
            int table = sky.capacity() - 8 * SKY_WIDTH * 4;
            for (int i = 0; i < 64; i++) {
                int[] tile = GameArt.pixels(sky.array(), sky.getInt(table + (i / 8 * SKY_WIDTH + i % 8) * 4) & 0xFFFFFF, "rgba16", 32, 32);
                for (int y = 0; y < 31; y++) System.arraycopy(tile, y * 32, pixels, (i / 8 * 31 + y) * width + i % 8 * 31, 31);
            }
        } else {
            width = place.getJSONArray("size").getInt(0);
            height = place.getJSONArray("size").getInt(1);
            String type = place.optString("type", "rgba16");
            int format = type.startsWith("ia") ? 3 : 0, size = type.endsWith("16") ? 2 : 1;
            pixels = pixels(file(hex(place.getString("at")), width * height * size), hex(place.optString("in", "0")), format, size, width, height);
            JSONArray tile = place.optJSONArray("tile");
            if (tile != null) {
                int[] tiles = pixels;
                int wide = tile.getInt(0), high = tile.getInt(1);
                pixels = new int[tiles.length];
                for (int i = 0; i < pixels.length; i++) {
                    int x = i % width, y = i / width;
                    pixels[i] = tiles[(y / high * (width / wide) + x / wide) * wide * high + y % high * wide + x % wide];
                }
            }
        }
        JSONArray crop = place.optJSONArray("crop");
        Bitmap picture = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        return crop == null ? picture : Bitmap.createBitmap(picture, crop.getInt(0), crop.getInt(1), crop.getInt(2), crop.getInt(3));
    }

    private static int hex(String number) {
        return (int) Long.parseLong(number, 16);
    }

    /** @param format 0 is colours, and 3 and 4 are shades of grey with and without their own transparency */
    private static int[] pixels(ByteBuffer file, int at, int format, int size, int width, int height) {
        if (format == 0 && size == 2) return GameArt.pixels(file.array(), at, "rgba16", width, height);
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int grey, alpha;
            if (size == 2) {
                grey = file.get(at + i * 2) & 0xFF;
                alpha = file.get(at + i * 2 + 1) & 0xFF;
            } else if (size == 1) {
                int value = file.get(at + i) & 0xFF;
                grey = format == 3 ? (value >> 4) * 17 : value;
                alpha = format == 3 ? (value & 15) * 17 : value;
            } else {
                int value = file.get(at + i / 2) >> (i % 2 == 0 ? 4 : 0) & 15;
                grey = format == 3 ? (value >> 1) * 255 / 7 : value * 17;
                alpha = format == 3 ? (value & 1) * 255 : grey;
            }
            pixels[i] = alpha << 24 | grey * 0x10101;
        }
        return pixels;
    }

    /** A turn as the game keeps it, where 65536 is all the way around */
    private static double angle(int turn) {
        return turn * Math.PI / 32768;
    }

    /** Places are like the game's: a row for what each of x, y and z is turned into, then one for the move */
    private static double[][] multiply(double[][] first, double[][] then) {
        double[][] both = new double[4][3];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 3; column++) {
                for (int i = 0; i < 3; i++) both[row][column] += first[row][i] * then[i][column];
                if (row == 3) both[row][column] += then[3][column];
            }
        }
        return both;
    }

    /** Turned by z, then x, then y */
    private static double[][] turned(double[] move, double x, double y, double z) {
        double sinX = Math.sin(x), cosX = Math.cos(x), sinY = Math.sin(y), cosY = Math.cos(y), sinZ = Math.sin(z), cosZ = Math.cos(z);
        return new double[][] {
                {cosY * cosZ + sinX * sinY * sinZ, cosX * sinZ, -sinY * cosZ + sinX * cosY * sinZ},
                {-cosY * sinZ + sinX * sinY * cosZ, cosX * cosZ, sinY * sinZ + sinX * cosY * cosZ},
                {cosX * sinY, -sinX, cosX * cosY}, move};
    }

    /** Turned by x, then y, then z, as animations do */
    private static double[][] posed(double[] move, double x, double y, double z) {
        double sinX = Math.sin(x), cosX = Math.cos(x), sinY = Math.sin(y), cosY = Math.cos(y), sinZ = Math.sin(z), cosZ = Math.cos(z);
        return new double[][] {
                {cosY * cosZ, cosY * sinZ, -sinY},
                {sinX * sinY * cosZ - cosX * sinZ, sinX * sinY * sinZ + cosX * cosZ, sinX * cosY},
                {cosX * sinY * cosZ + sinX * sinZ, cosX * sinY * sinZ - sinX * cosZ, cosX * cosY}, move};
    }

    private static double[][] scaled(double scale) {
        return new double[][] {{scale, 0, 0}, {0, scale, 0}, {0, 0, scale}, {0, 0, 0}};
    }

    private final class Model {
        private final int mLayout;
        private final boolean mWings;
        private final Map<Integer, ByteBuffer> mFiles = new HashMap<>();
        private final Map<String, Integer> mShow = new HashMap<>();
        private final List<Face> mFaces = new ArrayList<>();

        // The pose
        private ByteBuffer mPose; // Null if there's none
        private int mValuesAt, mNumbersAt, mTime;
        private boolean mMoves, mPosed; // mPosed once the first part has moved

        // The layout
        private ByteBuffer mFile;
        private int mAt;
        private final Deque<Return> mReturns = new ArrayDeque<>();

        // The drawing commands, which leave things as they were for the next ones
        private final float[][] mPoints = new float[16][];
        private final double[][] mLights = new double[16][]; // The direction each point faces
        private int mColour = 0xFFFFFF, mPictureAt, mMix;
        private boolean mLit = true, mShine, mTextured;
        private double mScaleX = 1, mScaleY = 1;
        private Picture mPicture = new Picture();
        private final Map<String, int[]> mPixels = new HashMap<>();

        Model(JSONObject place) throws JSONException {
            mLayout = hex(place.getString("model"));
            mWings = place.optBoolean("wings");
            JSONObject files = place.getJSONObject("files");
            for (Iterator<String> names = files.keys(); names.hasNext(); ) {
                String name = names.next();
                mFiles.put(hex(name), file(hex(files.getString(name)), LARGEST_FILE));
            }
            JSONObject show = place.optJSONObject("show");
            if (show != null) {
                for (Iterator<String> names = show.keys(); names.hasNext(); ) {
                    String name = names.next();
                    mShow.put(name, show.getInt(name));
                }
            }
            mTime = place.optInt("time");
            Object pose = place.opt("pose");
            if (pose == null) return;
            int at = 0;
            if (pose instanceof Integer) {
                int entry = mFilesAt + MARIO_POSES + 8 + (Integer) pose * 8, start = mFilesAt + MARIO_POSES + mRom.getInt(entry);
                mPose = ByteBuffer.wrap(Arrays.copyOfRange(mRom.array(), start, start + mRom.getInt(entry + 4)));
            } else {
                at = hex((String) pose);
                mPose = fileOf(at);
                at &= 0xFFFFFF;
            }
            mValuesAt = mPose.getInt(at + 12) & 0xFFFFFF;
            mNumbersAt = mPose.getInt(at + 16) & 0xFFFFFF;
            mMoves = (mPose.getShort(at) & (8 | 16 | 64)) == 0;
        }

        private ByteBuffer fileOf(int address) {
            ByteBuffer file = mFiles.get(address >>> 24);
            if (file == null) throw new IllegalArgumentException("No file for " + Integer.toHexString(address));
            return file;
        }

        private int nextValue() {
            int count = mPose.getShort(mNumbersAt) & 0xFFFF, first = mPose.getShort(mNumbersAt + 2) & 0xFFFF;
            mNumbersAt += 4;
            return mPose.getShort(mValuesAt + 2 * (first + Math.min(mTime, count - 1)));
        }

        private void go(int address) {
            mFile = fileOf(address);
            mAt = address & 0xFFFFFF;
        }

        private double[] numbers(int at) {
            return new double[] {mFile.getShort(at), mFile.getShort(at + 2), mFile.getShort(at + 4)};
        }

        /**
         * Adds the parts that are next to each other
         * @param only Which of them to add, or -1 for all
         * @param shown False only looks for where they end, and doesn't use up the pose
         */
        private void parts(double[][] place, int only, boolean shown) {
            int number = -1;
            boolean afterCap = false, lastShown = false;
            int lastOnly = -1;
            double[][] last = place;
            while (true) {
                int at = mAt, command = mFile.get(at), extra = mFile.get(at + 1);
                if (command == 0 || command == 2) {
                    if (command == 0 || extra == 1) mReturns.push(new Return(mFile, at + 8));
                    go(mFile.getInt(at + 4));
                    continue;
                } else if (command == 3) {
                    Return back = mReturns.pop();
                    mFile = back.file;
                    mAt = back.at;
                    continue;
                } else if (command == 1) {
                    return;
                } else if (command == 4) {
                    mAt = at + 4;
                    parts(last, lastOnly, lastShown);
                    continue;
                } else if (command == 5) {
                    mAt = at + 4;
                    return;
                }

                boolean drawn = shown && (only < 0 || number + 1 == only) && (command != 0x10 || !afterCap || mWings);
                double[][] move = null;
                int list = 0, size = 8;
                boolean part = true, facesUs = false;
                lastOnly = -1;
                switch (command) {
                    case 0x06: case 0x07:
                        size = 4;
                        part = false;
                        break;
                    case 0x09: case 0x0B: case 0x0C: case 0x17: case 0x20:
                        size = 4;
                        break;
                    case 0x08:
                        size = 12;
                        break;
                    case 0x0A:
                        size = extra != 0 ? 12 : 8;
                        break;
                    case 0x0D:
                        drawn &= mFile.getShort(at + 4) <= NEAR && NEAR < mFile.getShort(at + 6);
                        break;
                    case 0x0E: { // Shows one of its parts
                        int function = mFile.getInt(at + 4), which = mFile.getShort(at + 2);
                        Integer show = mShow.get(Integer.toHexString(function).toUpperCase(Locale.ROOT) + (which == 0 ? "" : "-" + which));
                        lastOnly = show == null ? 0 : show;
                        afterCap |= function == CHOOSE_CAP;
                        break;
                    }
                    case 0x0F:
                        size = 20;
                        break;
                    case 0x10: {
                        int kind = extra >> 4 & 7;
                        double[] by = new double[3], turn = new double[3];
                        size = kind == 0 ? 16 : kind == 3 ? 4 : 8;
                        if (kind == 0) {
                            by = numbers(at + 4);
                            turn = numbers(at + 10);
                        } else if (kind == 1) {
                            by = numbers(at + 2);
                        } else if (kind == 2) {
                            turn = numbers(at + 2);
                        } else {
                            turn[1] = mFile.getShort(at + 2);
                        }
                        move = turned(by, Math.toRadians(turn[0]), Math.toRadians(turn[1]), Math.toRadians(turn[2]));
                        break;
                    }
                    case 0x11: case 0x14:
                        move = turned(numbers(at + 2), 0, 0, 0);
                        facesUs = command == 0x14;
                        break;
                    case 0x12: {
                        double[] turn = numbers(at + 2);
                        move = turned(new double[3], Math.toRadians(turn[0]), Math.toRadians(turn[1]), Math.toRadians(turn[2]));
                        break;
                    }
                    case 0x13: { // Follows the pose
                        double[] by = numbers(at + 2);
                        list = mFile.getInt(at + 8);
                        size = 12;
                        if (mPose != null && drawn) {
                            if (!mPosed) {
                                for (int i = 0; i < 3; i++) {
                                    int value = nextValue();
                                    if (mMoves) by[i] += value;
                                }
                                mPosed = true;
                            }
                            double x = angle(nextValue()), y = angle(nextValue()), z = angle(nextValue());
                            move = posed(by, x, y, z);
                        } else {
                            move = turned(by, 0, 0, 0);
                        }
                        break;
                    }
                    case 0x15:
                        list = mFile.getInt(at + 4);
                        break;
                    case 0x16: case 0x18: case 0x19:
                        break;
                    case 0x1A: case 0x1E:
                        part = false;
                        break;
                    case 0x1C:
                        size = 12;
                        break;
                    case 0x1D:
                        move = scaled(mFile.getInt(at + 4) / 65536.0);
                        break;
                    case 0x1F:
                        size = 16;
                        part = false;
                        break;
                    default:
                        throw new IllegalArgumentException("Layout command " + command);
                }
                if (extra < 0 && command >= 0x10 && command <= 0x1D && command != 0x13 && move != null) { // Also draws something
                    list = mFile.getInt(at + size);
                    size += 4;
                }
                mAt = at + size;
                if (!part) continue;
                number++;
                last = move == null ? place : multiply(move, place);
                if (facesUs) last = new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, last[3]};
                lastShown = drawn;
                if (drawn && list != 0) commands(list, last);
            }
        }

        private void commands(int address, double[][] place) {
            ByteBuffer file = fileOf(address);
            for (int at = address & 0xFFFFFF; ; at += 8) {
                int first = file.getInt(at), second = file.getInt(at + 4);
                switch (first >>> 24) {
                    case 0xB8:
                        return;
                    case 0x06:
                        commands(second, place);
                        if ((first >> 16 & 0xFF) != 0) return;
                        break;
                    case 0x04:
                        points(second, (first >> 16 & 15), (first >> 20 & 15) + 1, place);
                        break;
                    case 0xBF:
                        face((second >> 16 & 0xFF) / 10, (second >> 8 & 0xFF) / 10, (second & 0xFF) / 10);
                        break;
                    case 0x03:
                        if ((first >> 16 & 0xFF) == 0x86) mColour = fileOf(second).getInt(second & 0xFFFFFF) >>> 8;
                        break;
                    case 0xB7:
                        mLit |= (second & LIGHTING) != 0;
                        mShine |= (second & SHINE) != 0;
                        break;
                    case 0xB6:
                        mLit &= (second & LIGHTING) == 0;
                        mShine &= (second & SHINE) == 0;
                        break;
                    case 0xBB:
                        mScaleX = (second >>> 16) / 65536.0;
                        mScaleY = (second & 0xFFFF) / 65536.0;
                        break;
                    case 0xFD:
                        mPictureAt = second;
                        break;
                    case 0xF5:
                        if ((second >> 24 & 7) == 0) {
                            mPicture = changed();
                            mPicture.format = first >> 21 & 7;
                            mPicture.size = first >> 19 & 3;
                            mPicture.repeatX = second >> 8 & 3;
                            mPicture.repeatY = second >> 18 & 3;
                        }
                        break;
                    case 0xF3:
                        mPicture = changed();
                        mPicture.file = mPictureAt;
                        break;
                    case 0xF2:
                        if ((second >> 24 & 7) == 0) {
                            mPicture = changed();
                            mPicture.width = (second >> 14 & 1023) + 1;
                            mPicture.height = (second >> 2 & 1023) + 1;
                        }
                        break;
                    case 0xFC: // How the picture and the colours are mixed. 1 is the picture
                        int a = first >> 20 & 15, c = first >> 15 & 31, d = second >> 15 & 7;
                        mTextured = a == 1 || c == 1 || c == 8 || d == 1;
                        mMix = c == 8 ? 8 : d == 1 && c == 31 ? 1 : 0;
                        break;
                    default:
                        break;
                }
            }
        }

        private Picture changed() {
            Picture picture = new Picture();
            picture.file = mPicture.file;
            picture.width = mPicture.width;
            picture.height = mPicture.height;
            picture.format = mPicture.format;
            picture.size = mPicture.size;
            picture.repeatX = mPicture.repeatX;
            picture.repeatY = mPicture.repeatY;
            return picture;
        }

        private void points(int address, int to, int count, double[][] place) {
            ByteBuffer file = fileOf(address);
            for (int i = 0, at = address & 0xFFFFFF; i < count; i++, at += 16) {
                float[] point = new float[8];
                double[] direction = new double[3];
                for (int axis = 0; axis < 3; axis++) {
                    double value = place[3][axis];
                    for (int j = 0; j < 3; j++) {
                        value += file.getShort(at + j * 2) * place[j][axis];
                        direction[axis] += file.get(at + 12 + j) * place[j][axis];
                    }
                    point[axis] = (float) value;
                    point[5 + axis] = (file.get(at + 12 + axis) & 0xFF) / 255f;
                }
                point[3] = file.getShort(at + 8);
                point[4] = file.getShort(at + 10);
                double length = Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
                for (int axis = 0; axis < 3 && length > 0; axis++) direction[axis] /= length;
                mPoints[to + i] = point;
                mLights[to + i] = direction;
            }
        }

        private void face(int... numbers) {
            Face face = new Face();
            boolean onlyPicture = mMix == 1;
            face.lit = mLit && !onlyPicture;
            for (int i = 0; i < 3; i++) {
                float[] corner = mPoints[numbers[i]].clone();
                double[] direction = mLights[numbers[i]];
                corner[3] = (float) ((mShine ? (direction[0] + 1) * 512 : corner[3] / 32) * mScaleX);
                corner[4] = (float) ((mShine ? (1 - direction[1]) * 512 : corner[4] / 32) * mScaleY);
                for (int j = 0; j < 3; j++) {
                    if (onlyPicture) corner[5 + j] = 1;
                    else if (mLit) corner[5 + j] = (mColour >> 16 - 8 * j & 0xFF) / 255f;
                }
                face.corners[i] = corner;
            }
            if (mTextured && mPicture.file != 0) {
                face.picture = mPicture;
                if (mPicture.pixels == null) mPicture.pixels = pixelsOf(mPicture);
                if (mMix == 8) { // Lies on the colour, such as buttons and the M on the cap
                    face.picture = changed();
                    face.picture.pixels = mPicture.pixels.clone();
                    int colour = 0;
                    for (int j = 0; j < 3; j++) colour = colour << 8 | Math.round(face.corners[0][5 + j] * 255);
                    for (int i = 0; i < face.picture.pixels.length; i++) face.picture.pixels[i] = over(face.picture.pixels[i], colour);
                    for (float[] corner : face.corners) corner[5] = corner[6] = corner[7] = 1;
                }
            }
            mFaces.add(face);
        }

        private int over(int colour, int under) {
            int alpha = colour >>> 24, result = 0xFF;
            for (int shift = 16; shift >= 0; shift -= 8) {
                result = result << 8 | ((colour >> shift & 0xFF) * alpha + (under >> shift & 0xFF) * (255 - alpha)) / 255;
            }
            return result;
        }

        private int[] pixelsOf(Picture picture) {
            String name = picture.file + " " + picture.width + " " + picture.height + " " + picture.format + " " + picture.size;
            int[] pixels = mPixels.get(name);
            if (pixels == null) {
                pixels = pixels(fileOf(picture.file), picture.file & 0xFFFFFF, picture.format, picture.size, picture.width, picture.height);
                mPixels.put(name, pixels);
            }
            return pixels;
        }

        /** A picture twice as wide or high if it's mirrored when it repeats */
        private Picture mirrored(Picture picture) {
            boolean mirrorX = picture.repeatX == 1, mirrorY = picture.repeatY == 1;
            if (!mirrorX && !mirrorY) return picture;
            Picture result = new Picture();
            result.width = picture.width * (mirrorX ? 2 : 1);
            result.height = picture.height * (mirrorY ? 2 : 1);
            result.repeatX = picture.repeatX & 2;
            result.repeatY = picture.repeatY & 2;
            result.pixels = new int[result.width * result.height];
            for (int i = 0; i < result.pixels.length; i++) {
                int x = i % result.width, y = i / result.width;
                if (x >= picture.width) x = result.width - 1 - x;
                if (y >= picture.height) y = result.height - 1 - y;
                result.pixels[i] = picture.pixels[y * picture.width + x];
            }
            return result;
        }

        Bitmap draw(double turn, double tilt) {
            go(mLayout);
            parts(multiply(turned(new double[3], 0, Math.toRadians(turn), 0), turned(new double[3], Math.toRadians(tilt), 0, 0)), -1, true);
            if (mFaces.isEmpty()) throw new IllegalArgumentException("Empty model");
            float left = Float.MAX_VALUE, bottom = Float.MAX_VALUE, right = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
            for (Face face : mFaces) {
                for (float[] corner : face.corners) {
                    left = Math.min(left, corner[0]);
                    right = Math.max(right, corner[0]);
                    bottom = Math.min(bottom, corner[1]);
                    top = Math.max(top, corner[1]);
                }
            }
            float scale = MODEL_SIZE / Math.max(right - left, top - bottom);
            ModelPicture result = new ModelPicture(MODEL_SIZE);
            for (Face face : mFaces) {
                for (float[] corner : face.corners) {
                    corner[0] = (corner[0] - (left + right) / 2) * scale + MODEL_SIZE / 2f;
                    corner[1] = MODEL_SIZE / 2f - (corner[1] - (bottom + top) / 2) * scale;
                    corner[2] *= scale;
                }
                Picture picture = face.picture == null ? null : mirrored(face.picture);
                result.triangle(face.corners[0], face.corners[1], face.corners[2], face.lit, picture == null ? null : picture.pixels,
                        picture == null ? 0 : picture.width, picture == null ? 0 : picture.height,
                        picture != null && picture.repeatX != 0, picture != null && picture.repeatY != 0);
            }
            return result.bitmap();
        }
    }
}
