package paulscode.android.mupen64plusae;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.VisibleForTesting;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import paulscode.android.mupen64plusae.jni.RaHttp;

/** Shows small pictures from RetroAchievements. Each is saved, so it is downloaded only once. */
final class RaImages {
    interface Fetcher {
        byte[] get(String url) throws IOException;
    }

    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SIZE = 256;
    private static final long MAX_AGE_MS = TimeUnit.DAYS.toMillis(30);

    @VisibleForTesting static Fetcher sFetcher = url -> RaHttp.getBytes(url, MAX_BYTES);

    private static final LruCache<String, Bitmap> sMemory = new LruCache<>(150);
    private static final ExecutorService sThreads = Executors.newFixedThreadPool(3);
    private static final Handler sMain = new Handler(Looper.getMainLooper());
    private static boolean sCleaned;

    private RaImages() {}

    /** Call on the UI thread. The placeholder stays if there is no picture or it can't be loaded. */
    static void show(ImageView view, String url, @DrawableRes int placeholder) {
        view.setTag(R.id.raPicture, url);
        Bitmap ready = url.isEmpty() ? null : sMemory.get(url);
        if (ready != null) {
            view.setImageBitmap(ready);
            return;
        }
        view.setImageResource(placeholder);
        if (!url.startsWith("https://")) return;
        File folder = new File(view.getContext().getCacheDir(), "ra-pictures");
        if (!sCleaned) {
            sCleaned = true;
            sThreads.execute(() -> deleteOld(folder));
        }
        sThreads.execute(() -> {
            Bitmap bitmap = load(folder, url);
            if (bitmap == null) return;
            sMemory.put(url, bitmap);
            sMain.post(() -> {
                // The row may be showing someone else by now
                if (url.equals(view.getTag(R.id.raPicture))) view.setImageBitmap(bitmap);
            });
        });
    }

    @VisibleForTesting
    static void forget() {
        sMemory.evictAll();
    }

    private static Bitmap load(File folder, String url) {
        Path file = new File(folder, name(url)).toPath();
        try {
            Bitmap saved = Files.exists(file) ? decode(Files.readAllBytes(file)) : null;
            if (saved != null) return saved;
            byte[] bytes = sFetcher.get(url);
            Bitmap bitmap = decode(bytes);
            if (bitmap == null) return null;
            Files.createDirectories(folder.toPath());
            Path partial = Files.createTempFile(folder.toPath(), "new", null);
            Files.write(partial, bytes);
            Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING);
            return bitmap;
        } catch (IOException | RuntimeException e) {
            Log.w("RaImages", "Picture not loaded: " + e);
            return null;
        }
    }

    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_SIZE) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private static void deleteOld(File folder) {
        File[] files = folder.listFiles();
        if (files == null) return;
        long oldest = System.currentTimeMillis() - MAX_AGE_MS;
        for (File file : files) {
            if (file.lastModified() < oldest) file.delete();
        }
    }

    private static String name(String url) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (byte b : hash) name.append(String.format(java.util.Locale.ROOT, "%02x", b));
            return name.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
