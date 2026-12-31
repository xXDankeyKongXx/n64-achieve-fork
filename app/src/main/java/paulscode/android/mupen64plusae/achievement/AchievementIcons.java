package paulscode.android.mupen64plusae.achievement;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import paulscode.android.mupen64plusae.util.FileUtil;
import paulscode.android.mupen64plusae.util.RomReader;

/**
 * Makes the achievements' icons from pictures in the player's own copy of the game, once, and keeps them
 * on this device. The app itself contains no artwork from games. docs/achievements.md explains the format.
 */
public final class AchievementIcons {
    private static final int UNITS = 64; // Layers are placed on a square this big
    private static final int SCALE = 3;
    private static final int FRAME = 0xFFFF71CE;
    private static final int SHADOW = 0x99000000;

    private AchievementIcons() {}

    /** A new design gets a new folder */
    private static File folder(Context context, GameAchievements game) {
        StringBuilder design = new StringBuilder(String.valueOf(game.art));
        for (GameAchievements.Achievement each : game.achievements) design.append(each.icon);
        return new File(gameFolder(context, game), Integer.toHexString(design.toString().hashCode()));
    }

    private static File gameFolder(Context context, GameAchievements game) {
        return new File(context.getFilesDir(), "achievement_icons/" + game.id);
    }

    /** @return null if there is no icon, or not yet */
    @Nullable
    public static Bitmap load(Context context, GameAchievements game, GameAchievements.Achievement achievement) {
        File file = new File(folder(context, game), achievement.id + ".png");
        return file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    /** Makes the icons in the background if needed. ready runs on the main thread, only if they are new. */
    public static void prepare(Context context, GameAchievements game, String romUri, @Nullable String zipUri,
            @Nullable Runnable ready) {
        if (game.art == null || romUri == null || folder(context, game).isDirectory()) return;
        new Thread(() -> {
            if (make(context, game, romUri, zipUri) && ready != null) new Handler(Looper.getMainLooper()).post(ready);
        }, "AchievementIcons").start();
    }

    private static synchronized boolean make(Context context, GameAchievements game, String romUri, String zipUri) {
        File folder = folder(context, game);
        if (folder.isDirectory()) return true;
        byte[] rom = RomReader.read(context, romUri, zipUri);
        if (rom == null) return false;
        File unfinished = new File(gameFolder(context, game), "unfinished");
        FileUtil.deleteFolder(gameFolder(context, game)); // Older designs
        unfinished.mkdirs();
        try {
            Map<String, Bitmap> art = art(GameArt.open(game.reader, rom, game.filesAt), game.art);
            for (GameAchievements.Achievement each : game.achievements) {
                if (each.icon == null) continue;
                try (FileOutputStream out = new FileOutputStream(new File(unfinished, each.id + ".png"))) {
                    draw(each.icon, art).compress(Bitmap.CompressFormat.PNG, 100, out);
                }
            }
            return unfinished.renameTo(folder);
        } catch (IOException | JSONException | RuntimeException | OutOfMemoryError e) {
            // The list shows trophies instead
            Log.w("AchievementIcons", "Can't make the icons of " + game.id, e);
            return false;
        }
    }

    private static Map<String, Bitmap> art(GameArt rom, JSONObject places) throws JSONException {
        Map<String, Bitmap> art = new HashMap<>();
        for (Iterator<String> names = places.keys(); names.hasNext(); ) {
            String name = names.next();
            art.put(name, rom.get(places.getJSONObject(name)));
        }
        return art;
    }

    private static Bitmap draw(JSONObject icon, Map<String, Bitmap> art) throws JSONException {
        Bitmap result = Bitmap.createBitmap(UNITS * SCALE, UNITS * SCALE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.scale(SCALE, SCALE);

        JSONArray back = icon.getJSONArray("back");
        RectF tile = new RectF(1, 1, UNITS - 1, UNITS - 1);
        if (icon.has("frame")) tile.inset(3, 3); // What is on the frame may stick out
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, UNITS, Color.parseColor(back.getString(0)),
                Color.parseColor(back.getString(1)), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tile, 10, 10, paint);
        if (icon.has("picture")) { // Covers the background, except its corners
            Bitmap picture = art.get(icon.getString("picture"));
            if (picture == null) throw new JSONException("No art called " + icon.getString("picture"));
            BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix size = new Matrix();
            size.setScale((float) UNITS / picture.getWidth(), (float) UNITS / picture.getHeight());
            shader.setLocalMatrix(size);
            paint.setShader(shader);
            paint.setFilterBitmap(true);
            canvas.drawRoundRect(tile, 10, 10, paint);
        }

        canvas.save();
        Path inside = new Path();
        inside.addRoundRect(tile, 10, 10, Path.Direction.CW);
        canvas.clipPath(inside);
        drawLayers(canvas, icon.getJSONArray("layers"), art);
        canvas.restore();

        paint.setShader(null);
        if (icon.has("frame")) {
            drawFrame(canvas, icon.getJSONObject("frame"), art);
            return result;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setColor(FRAME);
        canvas.drawRoundRect(tile, 10, 10, paint);
        return result;
    }

    /** A wide frame in two colours or made of a repeated picture, with thin edges and its own layers on top */
    private static void drawFrame(Canvas canvas, JSONObject frame, Map<String, Bitmap> art) throws JSONException {
        RectF outside = new RectF(3, 3, UNITS - 3, UNITS - 3);
        RectF inside = new RectF(outside);
        inside.inset(8, 8);
        Path band = new Path();
        band.setFillType(Path.FillType.EVEN_ODD);
        band.addRoundRect(outside, 9, 9, Path.Direction.CW);
        band.addRoundRect(inside, 4, 4, Path.Direction.CW);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (frame.has("picture")) {
            Bitmap picture = art.get(frame.getString("picture"));
            if (picture == null) throw new JSONException("No art called " + frame.getString("picture"));
            BitmapShader shader = new BitmapShader(picture, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            Matrix size = new Matrix();
            float repeat = (float) frame.getDouble("repeat"); // How big one is
            size.setScale(repeat / picture.getWidth(), repeat / picture.getHeight());
            size.postTranslate(outside.left, outside.top);
            shader.setLocalMatrix(size);
            paint.setShader(shader);
        } else {
            JSONArray colours = frame.getJSONArray("colours");
            int light = Color.parseColor(colours.getString(0)), dark = Color.parseColor(colours.getString(1));
            paint.setShader(new LinearGradient(0, 0, UNITS, UNITS, new int[] {light, dark, light, dark, light}, null, Shader.TileMode.CLAMP));
        }
        canvas.drawPath(band, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(Color.parseColor(frame.getString("edges")));
        canvas.drawRoundRect(outside, 9, 9, paint);
        canvas.drawRoundRect(inside, 4, 4, paint);
        drawLayers(canvas, frame.getJSONArray("layers"), art);
    }

    private static void drawLayers(Canvas canvas, JSONArray layers, Map<String, Bitmap> art) throws JSONException {
        for (int i = 0; i < layers.length(); i++) {
            JSONArray layer = layers.getJSONArray(i);
            Bitmap picture = art.get(layer.getString(0));
            if (picture == null) throw new JSONException("No art called " + layer.getString(0));
            RectF place = new RectF(layer.getInt(1), layer.getInt(2), layer.getInt(1) + layer.getInt(3), layer.getInt(2) + layer.getInt(4));
            Paint layerPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            layerPaint.setColorFilter(new PorterDuffColorFilter(SHADOW, PorterDuff.Mode.SRC_IN));
            RectF shadow = new RectF(place);
            shadow.offset(1.5f, 1.5f);
            canvas.drawBitmap(picture, null, shadow, layerPaint);
            layerPaint.setColorFilter(layer.length() > 5
                    ? new PorterDuffColorFilter(Color.parseColor(layer.getString(5)), PorterDuff.Mode.MULTIPLY) : null);
            canvas.drawBitmap(picture, null, place, layerPaint);
        }
    }
}
