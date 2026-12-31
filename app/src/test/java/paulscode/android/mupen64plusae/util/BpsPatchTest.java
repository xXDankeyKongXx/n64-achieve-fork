package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;

public class BpsPatchTest {
    /** Writes patches by hand, one action at a time */
    public static final class Maker {
        private final ByteArrayOutputStream mOut = new ByteArrayOutputStream();
        private final byte[] mSource;
        private final byte[] mTarget;

        public Maker(byte[] source, byte[] target, String notes) {
            mSource = source;
            mTarget = target;
            text("BPS1");
            number(source.length);
            number(target.length);
            number(notes.length());
            text(notes);
        }

        private void text(String text) {
            byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
            mOut.write(bytes, 0, bytes.length);
        }

        private void number(long value) {
            while (true) {
                int next = (int) (value & 0x7F);
                value >>= 7;
                if (value == 0) {
                    mOut.write(0x80 | next);
                    return;
                }
                mOut.write(next);
                value--;
            }
        }

        private void checksum(byte[] bytes) {
            CRC32 crc = new CRC32();
            crc.update(bytes);
            for (int i = 0; i < 4; i++) mOut.write((int) (crc.getValue() >> i * 8));
        }

        public Maker same(int length) {
            number((length - 1L) << 2);
            return this;
        }

        public Maker add(byte... bytes) {
            number((bytes.length - 1L) << 2 | 1);
            mOut.write(bytes, 0, bytes.length);
            return this;
        }

        /** @param kind 2 to copy from the original, 3 from the result */
        public Maker copy(int kind, int length, int offset) {
            number((length - 1L) << 2 | kind);
            number((long) Math.abs(offset) << 1 | (offset < 0 ? 1 : 0));
            return this;
        }

        public byte[] make() {
            checksum(mSource);
            checksum(mTarget);
            checksum(mOut.toByteArray());
            return mOut.toByteArray();
        }
    }

    private static byte[] rom(int size) {
        byte[] rom = new byte[size];
        new Random(1).nextBytes(rom);
        System.arraycopy(new byte[] {(byte) 0x80, 0x37, 0x12, 0x40}, 0, rom, 0, 4);
        return rom;
    }

    private static byte[] swapped(byte[] rom, int swap) {
        byte[] result = new byte[rom.length];
        for (int i = 0; i < rom.length; i++) result[i] = rom[i ^ swap];
        return result;
    }

    private static void fails(BpsPatch.Problem problem, byte[] rom, byte[] patch) {
        try {
            BpsPatch.apply(rom, patch);
            fail("Should be " + problem);
        } catch (BpsPatch.PatchException e) {
            assertEquals(problem, e.problem);
        }
    }

    /** Every byte worked out from the format's description */
    @Test
    public void readsAPatchWrittenOutByteByByte() throws Exception {
        byte[] source = "ABCDEFGH".getBytes(StandardCharsets.US_ASCII);
        byte[] target = "ABxyGHCDCDCDCD".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream patch = new ByteArrayOutputStream();
        patch.write(new byte[] {'B', 'P', 'S', '1', (byte) 0x88, (byte) 0x8E, (byte) 0x80,
                (byte) 0x84, // Same, 2
                (byte) 0x85, 'x', 'y', // New, 2
                (byte) 0x86, (byte) 0x8C, // Original, 2, forward 6 to G
                (byte) 0x86, (byte) 0x8D, // Original, 2, back 6 from 8 to C
                (byte) 0x97, (byte) 0x8C}); // Result, 6, forward 6 to CD, running into itself
        for (byte[] part : new byte[][] {source, target, null}) {
            CRC32 crc = new CRC32();
            crc.update(part == null ? patch.toByteArray() : part);
            for (int i = 0; i < 4; i++) patch.write((int) (crc.getValue() >> i * 8));
        }
        assertArrayEquals(target, BpsPatch.apply(source, patch.toByteArray()));
    }

    @Test
    public void largerGamesAndLongNumbers() throws Exception {
        byte[] source = rom(1 << 20);
        byte[] target = Arrays.copyOf(source, 3 << 20);
        System.arraycopy(source, 500000, target, 1 << 20, 300000);
        System.arraycopy(source, 20, target, (1 << 20) + 300000, 100);
        int at = (1 << 20) + 300100;
        Arrays.fill(target, at, target.length, (byte) 0xFF);
        byte[] patch = new Maker(source, target, "<notes/>").same(1 << 20).copy(2, 300000, 500000)
                .copy(2, 100, 20 - 800000).add((byte) 0xFF).copy(3, target.length - at - 1, at).make();
        assertArrayEquals(target, BpsPatch.apply(source, patch));
    }

    @Test
    public void otherByteOrders() throws Exception {
        byte[] z64 = rom(4096);
        byte[] target = z64.clone();
        target[100] = 7;
        target[101] = 8;
        byte[] patch = new Maker(z64, target, "").same(100).add((byte) 7, (byte) 8).same(4096 - 102).make();
        assertArrayEquals(target, BpsPatch.apply(swapped(z64, 1), patch));
        assertArrayEquals(target, BpsPatch.apply(swapped(z64, 3), patch));

        byte[] v64 = swapped(z64, 1);
        byte[] oldPatch = new Maker(v64, v64, "").same(4096).make();
        assertArrayEquals(v64, BpsPatch.apply(z64.clone(), oldPatch));
        assertArrayEquals(v64, BpsPatch.apply(swapped(z64, 3), oldPatch));
    }

    @Test
    public void saysWhatIsWrong() {
        byte[] rom = rom(4096);
        byte[] patch = new Maker(rom, rom, "").same(4096).make();
        fails(BpsPatch.Problem.NOT_BPS, rom.clone(), "PATCH".getBytes(StandardCharsets.US_ASCII));
        fails(BpsPatch.Problem.NOT_BPS, rom.clone(), new byte[0]);
        byte[] other = rom.clone();
        other[2000]++;
        fails(BpsPatch.Problem.WRONG_GAME, other, patch);
        fails(BpsPatch.Problem.WRONG_GAME, rom(8192), patch);
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), Arrays.copyOf(patch, patch.length - 1));
        byte[] changed = patch.clone();
        changed[8] ^= 1;
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), changed);
    }

    /** Checksums are right, but the actions don't make sense */
    @Test
    public void impossibleActionsAreRefused() {
        byte[] rom = rom(64);
        byte[] longer = new byte[100];
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").same(65).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").same(63).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, longer, "").same(100).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").copy(2, 64, 1).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").copy(2, 64, -1).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").copy(3, 64, 0).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, longer, "").same(64).make());
        fails(BpsPatch.Problem.DAMAGED, rom.clone(), new Maker(rom, rom, "").same(64).same(1).make());
    }
}
