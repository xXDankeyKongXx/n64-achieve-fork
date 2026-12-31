package paulscode.android.mupen64plusae.util;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Reads BPS patches, the usual format for romhacks */
public final class BpsPatch {
    /** The largest cartridge the emulator can run */
    public static final int MAX_ROM = 64 * 1024 * 1024;

    public enum Problem { NOT_BPS, DAMAGED, WRONG_GAME }

    public static final class PatchException extends Exception {
        public final Problem problem;

        PatchException(Problem problem) {
            super(problem.name());
            this.problem = problem;
        }
    }

    private final byte[] mPatch;
    private final int mEnd;
    private int mAt = 4;

    private BpsPatch(byte[] patch) {
        mPatch = patch;
        mEnd = patch.length - 12; // Then three checksums: original, result and patch
    }

    /**
     * @param rom In any of the three byte orders. Its bytes may be put in another order.
     * @return The patched ROM. Its checksum has been checked.
     */
    public static byte[] apply(byte[] rom, byte[] patch) throws PatchException {
        if (patch.length < 4 || !new String(patch, 0, 4, StandardCharsets.ISO_8859_1).equals("BPS1"))
            throw new PatchException(Problem.NOT_BPS);
        if (patch.length < 19 || crc(patch, patch.length - 4) != checksum(patch, 4))
            throw new PatchException(Problem.DAMAGED);
        return new BpsPatch(patch).apply(rom);
    }

    private byte[] apply(byte[] rom) throws PatchException {
        long sourceSize = number();
        long targetSize = number();
        long notes = number();
        if (targetSize < 1 || targetSize > MAX_ROM || notes > mEnd - mAt) throw new PatchException(Problem.DAMAGED);
        if (sourceSize != rom.length || !putInOrder(rom, checksum(mPatch, 12)))
            throw new PatchException(Problem.WRONG_GAME);
        mAt += (int) notes;

        byte[] target = new byte[(int) targetSize];
        int out = 0;
        long sourceAt = 0;
        long targetAt = 0;
        while (mAt < mEnd) {
            long action = number();
            long longLength = (action >> 2) + 1;
            check(longLength <= target.length - out);
            int length = (int) longLength;
            switch ((int) (action & 3)) {
                case 0: // The original's bytes at the same place
                    check(out + longLength <= rom.length);
                    System.arraycopy(rom, out, target, out, length);
                    break;
                case 1: // New bytes, in the patch
                    check(longLength <= mEnd - mAt);
                    System.arraycopy(mPatch, mAt, target, out, length);
                    mAt += length;
                    break;
                case 2: // The original's bytes from another place
                    sourceAt += offset();
                    check(sourceAt >= 0 && sourceAt + length <= rom.length);
                    System.arraycopy(rom, (int) sourceAt, target, out, length);
                    sourceAt += length;
                    break;
                default: // Bytes already written. They may overlap, to repeat a pattern.
                    targetAt += offset();
                    check(targetAt >= 0 && targetAt < out);
                    for (int i = 0; i < length; i++) target[out + i] = target[(int) targetAt++];
            }
            out += length;
        }
        check(out == target.length && crc(target, target.length) == checksum(mPatch, 8));
        return target;
    }

    /** Patches are nearly always made for .z64 files, but the player's may be a .v64 or .n64 */
    private static boolean putInOrder(byte[] rom, int crc) {
        if (crc(rom, rom.length) == crc) return true;
        if (rom.length % 4 != 0) return false;
        int swap = rom[0] == 0x37 ? 1 : rom[0] == 0x40 ? 3 : 0;
        if (swap != 0) {
            swap(rom, swap);
            if (crc(rom, rom.length) == crc) return true;
        }
        swap(rom, 1); // Some old patches are for .v64 files
        return crc(rom, rom.length) == crc;
    }

    private static void swap(byte[] rom, int swap) {
        for (int i = 0; i < rom.length; i++) {
            int other = i ^ swap;
            if (other < i) continue;
            byte kept = rom[i];
            rom[i] = rom[other];
            rom[other] = kept;
        }
    }

    private static void check(boolean fine) throws PatchException {
        if (!fine) throw new PatchException(Problem.DAMAGED);
    }

    private long offset() throws PatchException {
        long value = number();
        return (value & 1) != 0 ? -(value >> 1) : value >> 1;
    }

    private long number() throws PatchException {
        long value = 0;
        long shift = 1;
        for (int i = 0; i < 6; i++) {
            check(mAt < mEnd);
            int next = mPatch[mAt++];
            value += (next & 0x7F) * shift;
            if ((next & 0x80) != 0) return value;
            shift <<= 7;
            value += shift;
        }
        throw new PatchException(Problem.DAMAGED);
    }

    private static int crc(byte[] bytes, int length) {
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, length);
        return (int) crc.getValue();
    }

    private static int checksum(byte[] patch, int fromEnd) {
        int at = patch.length - fromEnd;
        return patch[at] & 0xFF | (patch[at + 1] & 0xFF) << 8 | (patch[at + 2] & 0xFF) << 16 | (patch[at + 3] & 0xFF) << 24;
    }
}
