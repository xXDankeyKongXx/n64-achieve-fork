package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;

/** Gets artwork out of the player's own copy of a game */
interface GameArt {
    /**
     * @param place One entry of the game's "art"
     * @throws RuntimeException if it isn't there
     */
    Bitmap get(JSONObject place) throws JSONException;

    /** @param reader The game's "reader" */
    static GameArt open(String reader, byte[] rom, int filesAt) {
        switch (reader) {
            case "zelda": return new ZeldaRom(rom, filesAt);
            case "diddy-kong-racing": return new DiddyKongRacingRom(rom, filesAt);
            case "bomberman-64": return new Bomberman64Rom(rom, filesAt);
            case "super-smash-bros": return new SmashBrosRom(rom, filesAt);
            case "banjo-kazooie": return new BanjoKazooieRom(rom, filesAt);
            case "glover": return new GloverRom(rom, filesAt);
            case "beetle": return new BeetleRom(rom, filesAt);
            case "magicalTetris": return new MagicalTetrisRom(rom, filesAt);
            case "newTetris": return new NewTetrisRom(rom, filesAt);
            case "marioKart64": return new MarioKart64Rom(rom, filesAt);
            case "superMario64": return new SuperMario64Rom(rom, filesAt);
            case "rocket": return new RocketRom(rom, filesAt);
            case "iggy": return new IggyRom(rom, filesAt);
            case "snowboardKids": return new SnowboardKidsRom(rom, filesAt);
            case "tonicTrouble": return new TonicTroubleRom(rom, filesAt);
            case "chameleonTwist": return new ChameleonTwistRom(rom, filesAt);
            default: throw new IllegalArgumentException(reader);
        }
    }

    /** Which bytes trade places, as ROMs come in three byte orders (.z64, .v64 and .n64) */
    static int swap(byte[] rom) {
        return rom[0] == 0x37 ? 1 : rom[0] == 0x40 ? 3 : 0;
    }

    /** @param rom Of any byte order. The result has the order of the console. */
    static ByteBuffer inOrder(byte[] rom) {
        int swap = swap(rom);
        if (swap == 0) return ByteBuffer.wrap(rom);
        byte[] result = new byte[rom.length & ~3];
        for (int i = 0; i < result.length; i++) result[i] = rom[i ^ swap];
        return ByteBuffer.wrap(result);
    }

    /** Unpacks MIO0, which many games by Nintendo use: bytes and repeats of earlier ones */
    static ByteBuffer unzip(ByteBuffer rom, int at) {
        if (rom.getInt(at) != 0x4D494F30) throw new IllegalArgumentException("Not zipped");
        int size = rom.getInt(at + 4), done = 0;
        if (size <= 0 || size > 0x400000) throw new IllegalArgumentException("Bad size " + size);
        byte[] result = new byte[size];
        int flagsAt = at + 16, repeatsAt = at + rom.getInt(at + 8), bytesAt = at + rom.getInt(at + 12);
        for (int i = 0; done < size; i++) {
            if ((rom.get(flagsAt + i / 8) >> 7 - i % 8 & 1) != 0) {
                result[done++] = rom.get(bytesAt++);
            } else {
                int repeat = rom.getShort(repeatsAt) & 0xFFFF, back = (repeat & 0xFFF) + 1;
                repeatsAt += 2;
                for (int left = (repeat >> 12) + 3; left > 0 && done < size; left--, done++) result[done] = result[done - back];
            }
        }
        return ByteBuffer.wrap(result);
    }

    /** @return ARGB pixels */
    static int[] pixels(byte[] file, int at, String format, int width, int height) {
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
