package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import org.json.JSONException;
import org.json.JSONObject;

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
            default: throw new IllegalArgumentException(reader);
        }
    }

    /** Which bytes trade places, as ROMs come in three byte orders (.z64, .v64 and .n64) */
    static int swap(byte[] rom) {
        return rom[0] == 0x37 ? 1 : rom[0] == 0x40 ? 3 : 0;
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
