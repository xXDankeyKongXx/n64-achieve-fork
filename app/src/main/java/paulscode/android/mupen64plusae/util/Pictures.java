package paulscode.android.mupen64plusae.util;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;

/** Copies pictures the player chose, made smaller, so they stay if the originals are deleted */
public final class Pictures {
    private static final int MAX_SIZE = 768;

    private Pictures() {}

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
