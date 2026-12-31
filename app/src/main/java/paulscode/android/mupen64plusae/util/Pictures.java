package paulscode.android.mupen64plusae.util;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Copies pictures the player chose, made smaller, so they stay if the originals are deleted */
public final class Pictures {
    private static final int MAX_SIZE = 768;
    private static final int MAX_GIF_BYTES = 15 * 1024 * 1024;

    private Pictures() {}

    /** Like {@link #save}, but keeps GIFs moving */
    public static String saveMoving(ContentResolver resolver, Uri uri, File folder) throws IOException {
        byte[] start = new byte[4];
        try (InputStream in = open(resolver, uri)) {
            if (in.read(start) < 4 || !new String(start, StandardCharsets.US_ASCII).equals("GIF8")) {
                return save(resolver, uri, folder);
            }
        }
        folder.mkdirs();
        File file = new File(folder, UUID.randomUUID() + ".gif");
        try (InputStream in = open(resolver, uri); FileOutputStream out = new FileOutputStream(file)) {
            byte[] buffer = new byte[65536];
            int size = 0;
            for (int read = in.read(buffer); read > 0; read = in.read(buffer)) {
                size += read;
                if (size > MAX_GIF_BYTES) throw new IOException("Too big");
                out.write(buffer, 0, read);
            }
        } catch (IOException e) {
            file.delete();
            throw e;
        }
        try {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)); // Only keep it if it can be shown
        } catch (IOException e) {
            file.delete();
            throw e;
        }
        return file.getName();
    }

    private static InputStream open(ContentResolver resolver, Uri uri) throws IOException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("Can't open it");
        return in;
    }

    /** @return The name of the new file in the folder */
    public static String save(ContentResolver resolver, Uri uri, File folder) throws IOException {
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri),
                (decoder, info, source) -> {
                    int width = info.getSize().getWidth();
                    int height = info.getSize().getHeight();
                    float scale = Math.min(1f, MAX_SIZE / (float) Math.max(width, height));
                    decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                            Math.max(1, Math.round(height * scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
        folder.mkdirs();
        File file = new File(folder, UUID.randomUUID() + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("Not saved");
        } catch (IOException e) {
            file.delete();
            throw e;
        }
        return file.getName();
    }
}
