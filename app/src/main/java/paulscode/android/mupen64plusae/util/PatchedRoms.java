package paulscode.android.mupen64plusae.util;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.StringRes;

import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.BoundedInputStream;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.persistent.ConfigFile;

/** Romhacks made in the app. It may only read the player's games folder, so they are kept in its own storage. */
public final class PatchedRoms {
    private static final int MAX_NAME = 60;
    private static final int ADVANCED_HOMEBREW = 'E' << 8 | 'D';

    public static final class FailedException extends Exception {
        @StringRes public final int message;

        FailedException(@StringRes int message) {
            this.message = message;
        }
    }

    private PatchedRoms() {}

    public static File folder(Context context) {
        return new File(context.getFilesDir(), "patched");
    }

    /** @return The file, or null if the game wasn't made in the app */
    public static File file(Context context, String romUri) {
        if (TextUtils.isEmpty(romUri)) return null;
        Uri uri = Uri.parse(romUri);
        if (!"file".equals(uri.getScheme()) || uri.getPath() == null) return null;
        File file = new File(uri.getPath());
        return folder(context).equals(file.getParentFile()) ? file : null;
    }

    /**
     * Patches a game and adds the result to the library. The original isn't changed.
     *
     * @param md5 The game to patch
     * @param patch A BPS file, or a zip with one inside
     * @return The new game's name
     */
    public static String create(Context context, String libraryPath, RomDatabase database, String md5, String romUri,
                                String zipUri, Uri patch) throws FailedException {
        byte[] rom = RomReader.read(context, romUri, zipUri);
        if (rom == null) throw new FailedException(R.string.patch_noGame);

        String[] name = {FileUtil.getFileName(context, patch)};
        byte[] result;
        try {
            result = applyFile(context, rom, patch, name);
        } catch (BpsPatch.PatchException e) {
            Log.w("PatchedRoms", e);
            throw new FailedException(e.problem == BpsPatch.Problem.NOT_BPS ? R.string.patch_notBps
                    : e.problem == BpsPatch.Problem.DAMAGED ? R.string.patch_damaged : R.string.patch_wrongGame);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            Log.w("PatchedRoms", e);
            throw new FailedException(R.string.patch_notRead);
        }
        rom = null; // It can be 64 MB

        RomHeader header = new RomHeader(Arrays.copyOf(result, 0x40));
        if (!header.isValid) throw new FailedException(R.string.patch_damaged);

        ConfigFile library = new ConfigFile(libraryPath);
        String newMd5;
        try {
            newMd5 = FileUtil.computeMd5(new ByteArrayInputStream(result));
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new FailedException(R.string.patch_notSaved);
        }
        String there = library.get(newMd5, "romPathUri");
        File thereFile = file(context, there);
        if (there != null && (thereFile == null || thereFile.exists()))
            throw new FailedException(R.string.patch_alreadyThere);

        String title = title(name[0]);
        File file = save(context, title, result);
        title = file.getName().substring(0, file.getName().length() - ".z64".length());

        String baseCrc = library.get(md5, "crc");
        String country = library.get(md5, "countryCode");
        RomDatabase.RomDetail base = database.lookupByMd5WithFallback(md5, "", baseCrc == null ? "" : baseCrc,
                CountryCode.getCountryCode(country == null ? 0 : Byte.parseByte(country)));
        library.put(newMd5, "goodName", title);
        library.put(newMd5, "romPathUri", Uri.fromFile(file).toString());
        library.put(newMd5, "zipPathUri", "");
        library.put(newMd5, "artPath", library.get(md5, "artPath"));
        library.put(newMd5, "crc", header.crc);
        library.put(newMd5, "headerName", header.name);
        library.put(newMd5, "countryCode", Byte.toString(header.countryCode.getValue()));
        // Homebrew with this mark says itself how it saves
        String saveType = library.get(md5, "saveType"); // Set if the game is itself a romhack
        if (saveType == null) saveType = base.saveType;
        if (header.cartridgeId != ADVANCED_HOMEBREW) library.put(newMd5, "saveType", saveType);
        if (!library.save()) {
            file.delete();
            throw new FailedException(R.string.patch_notSaved);
        }
        return title;
    }

    private static byte[] applyFile(Context context, byte[] rom, Uri patch, String[] name)
            throws IOException, BpsPatch.PatchException {
        try (InputStream opened = context.getContentResolver().openInputStream(patch)) {
            if (opened == null) throw new IOException("No file");
            InputStream in = new BufferedInputStream(opened);
            in.mark(4);
            boolean zip = in.read() == 'P' && in.read() == 'K';
            in.reset();
            if (!zip) return BpsPatch.apply(rom, read(in));

            // Some come with a patch for each version of the game
            BpsPatch.PatchException problem = new BpsPatch.PatchException(BpsPatch.Problem.NOT_BPS);
            ZipInputStream files = new ZipInputStream(in);
            for (ZipEntry entry = files.getNextEntry(); entry != null; entry = files.getNextEntry()) {
                String entryName = new File(entry.getName()).getName();
                if (entry.isDirectory() || entryName.startsWith("._")
                        || !entryName.toLowerCase(Locale.ROOT).endsWith(".bps")) continue;
                try {
                    byte[] result = BpsPatch.apply(rom, read(files));
                    name[0] = entryName;
                    return result;
                } catch (BpsPatch.PatchException e) {
                    problem = e;
                }
            }
            throw problem;
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        byte[] bytes = IOUtils.toByteArray(BoundedInputStream.builder().setInputStream(in)
                .setMaxCount(BpsPatch.MAX_ROM * 2L).setPropagateClose(false).get());
        if (bytes.length >= BpsPatch.MAX_ROM * 2L) throw new IOException("Too large");
        return bytes;
    }

    /** A name that is safe in a file name and in the emulator's lists */
    static String title(String fileName) {
        String name = fileName == null ? "" : fileName.replaceFirst("(?i)\\.(bps|zip)$", "").replace('_', ' ');
        name = name.replaceAll("[^\\p{L}\\p{N} ()\\[\\]!,.'&+-]", " ").replaceAll(" +", " ").replaceFirst("^[ .]+", "");
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
        name = name.trim();
        return name.isEmpty() ? "Romhack" : name;
    }

    private static File save(Context context, String title, byte[] rom) throws FailedException {
        File folder = folder(context);
        File part = new File(folder, "new.part");
        try {
            Files.createDirectories(folder.toPath());
            File file = new File(folder, title + ".z64");
            for (int i = 2; file.exists(); i++) file = new File(folder, title + " (" + i + ").z64");
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(rom);
            }
            Files.move(part.toPath(), file.toPath());
            return file;
        } catch (IOException e) {
            Log.w("PatchedRoms", e);
            part.delete();
            throw new FailedException(R.string.patch_notSaved);
        }
    }

    /**
     * Tells the emulator how a patched game saves. It finds that by the exact game, and for one it doesn't know
     * it guesses, which loses the saves of many games. Call before the emulator starts, as an update of the app
     * replaces the list.
     */
    public static void prepare(Context context, String libraryPath, String databasePath, String md5, String romUri) {
        if (file(context, romUri) == null) return;
        ConfigFile library = new ConfigFile(libraryPath);
        String saveType = library.get(md5, "saveType");
        String goodName = library.get(md5, "goodName");
        if (saveType == null || goodName == null) return;
        try {
            File database = new File(databasePath);
            String heading = "[" + md5.toUpperCase(Locale.ROOT) + "]";
            if (new String(Files.readAllBytes(database.toPath()), StandardCharsets.UTF_8).contains(heading)) return;
            // The last line is what the emulator does for games it doesn't know
            Files.write(database.toPath(), ("\n" + heading + "\nGoodName=" + goodName + "\nSaveType=" + saveType
                    + "\nForceAlignmentOfPiDma=0\n")
                    .getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        } catch (IOException e) {
            Log.w("PatchedRoms", e);
        }
    }
}
