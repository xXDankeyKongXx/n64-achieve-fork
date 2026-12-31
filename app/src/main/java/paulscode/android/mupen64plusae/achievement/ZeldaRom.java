package paulscode.android.mupen64plusae.achievement;

/** Reads pictures from the player's own copy of a Nintendo 64 Zelda game */
final class ZeldaRom {
    private static final int YAZ0 = 0x59617A30;

    private final byte[] mRom;
    private final int mFilesAt;
    private final int mSwap; // Which bytes trade places, as ROMs come in three byte orders

    /** @param filesAt Where the list of files is: 16 bytes each, with its place in memory and in the ROM */
    ZeldaRom(byte[] rom, int filesAt) {
        mRom = rom;
        mFilesAt = filesAt;
        mSwap = rom[0] == 0x37 ? 1 : rom[0] == 0x40 ? 3 : 0;
    }

    private int rom8(int at) {
        return mRom[at ^ mSwap] & 0xFF;
    }

    private int rom32(int at) {
        return rom8(at) << 24 | rom8(at + 1) << 16 | rom8(at + 2) << 8 | rom8(at + 3);
    }

    /** @throws RuntimeException if this isn't the expected game */
    byte[] file(int number) {
        int entry = mFilesAt + number * 16;
        int size = rom32(entry + 4) - rom32(entry);
        int start = rom32(entry + 8);
        int end = rom32(entry + 12);
        if (size <= 0 || size > 0x400000 || start < 0) throw new IllegalArgumentException("No file " + number);
        byte[] file = new byte[size];
        if (end == 0) {
            for (int i = 0; i < size; i++) file[i] = (byte) rom8(start + i);
            return file;
        }
        if (rom32(start) != YAZ0) throw new IllegalArgumentException("File " + number + " is not Yaz0");
        size = Math.min(size, rom32(start + 4));
        int in = start + 16;
        int out = 0;
        while (out < size) {
            int flags = rom8(in++);
            for (int bit = 0x80; bit != 0 && out < size; bit >>= 1) {
                if ((flags & bit) != 0) {
                    file[out++] = (byte) rom8(in++);
                    continue;
                }
                int pair = rom8(in) << 8 | rom8(in + 1);
                in += 2;
                int from = out - (pair & 0xFFF) - 1;
                int length = pair >> 12;
                length = length == 0 ? rom8(in++) + 18 : length + 2;
                while (length-- > 0 && out < size) file[out++] = file[from++];
            }
        }
        return file;
    }

    /** @return ARGB pixels */
    static int[] picture(byte[] file, int at, String format, int width, int height) {
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int grey;
            switch (format) {
                case "rgba32":
                    int p = at + i * 4;
                    pixels[i] = (file[p + 3] & 0xFF) << 24 | (file[p] & 0xFF) << 16 | (file[p + 1] & 0xFF) << 8 | file[p + 2] & 0xFF;
                    break;
                case "rgba16":
                    int c = (file[at + i * 2] & 0xFF) << 8 | file[at + i * 2 + 1] & 0xFF;
                    pixels[i] = ((c & 1) != 0 ? 0xFF000000 : 0) | (c >> 11) * 255 / 31 << 16
                            | (c >> 6 & 31) * 255 / 31 << 8 | (c >> 1 & 31) * 255 / 31;
                    break;
                case "ia8": // 4 bits of brightness, 4 bits of opacity
                    grey = (file[at + i] >> 4 & 15) * 17;
                    pixels[i] = (file[at + i] & 15) * 17 << 24 | grey * 0x010101;
                    break;
                case "i8": // Brightness is also opacity
                    pixels[i] = (file[at + i] & 0xFF) << 24 | 0xFFFFFF;
                    break;
                case "i4":
                    grey = (file[at + i / 2] >> (i % 2 == 0 ? 4 : 0) & 15) * 17;
                    pixels[i] = grey << 24 | 0xFFFFFF;
                    break;
                default:
                    throw new IllegalArgumentException(format);
            }
        }
        return pixels;
    }
}
