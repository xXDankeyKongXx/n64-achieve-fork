package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import paulscode.android.mupen64plusae.R;

/** The badges for reaching a number of points. A better one replaces the last. */
public enum Milestone {
    DUSK(1000, R.string.milestone_dusk, 0xFFFFC46B, 0xFFFF71CE, 6, false),
    NEON(2500, R.string.milestone_neon, 0xFFFF71CE, 0xFFB04DFF, 6, false),
    MIDNIGHT(5000, R.string.milestone_midnight, 0xFF7A5CFF, 0xFF2B2F9E, 8, false),
    CHROME(10000, R.string.milestone_chrome, 0xFFF4FBFF, 0xFF8FA6C9, 8, false),
    PRISM(25000, R.string.milestone_prism, 0xFF4DDCFF, 0xFFFF71CE, 12, true),
    AFTERSCORE(50000, R.string.milestone_afterscore, 0xFFFFE27A, 0xFFFF7A59, 12, true);

    private static final int NIGHT = 0xFF1A0F33;
    private static final int CYAN = 0xFF4DDCFF;

    public final int points;
    @StringRes
    public final int title;
    private final int mLight;
    private final int mDark;
    private final int mSides;
    private final boolean mRays;

    Milestone(int points, @StringRes int title, int light, int dark, int sides, boolean rays) {
        this.points = points;
        this.title = title;
        mLight = light;
        mDark = dark;
        mSides = sides;
        mRays = rays;
    }

    /** @return The best one for this many points, or null if there is none yet */
    @Nullable
    public static Milestone reached(int points) {
        Milestone best = null;
        for (Milestone each : values()) if (points >= each.points) best = each;
        return best;
    }

    /** @return The first one that needs more points, or null after the last */
    @Nullable
    public static Milestone next(int points) {
        for (Milestone each : values()) if (points < each.points) return each;
        return null;
    }

    private Path shape(float radius) {
        Path path = new Path();
        for (int i = 0; i < mSides; i++) {
            double angle = Math.PI * 2 * i / mSides - Math.PI / 2;
            float x = 50 + radius * (float) Math.cos(angle), y = 50 + radius * (float) Math.sin(angle);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    /** A sunset in a frame, with a dot for each badge so far */
    public Bitmap draw(int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(size / 100f, size / 100f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (mRays) {
            paint.setColor(mLight);
            paint.setStrokeWidth(2.2f);
            for (int i = 0; i < 24; i++) {
                double angle = Math.PI * 2 * i / 24;
                canvas.drawLine(50, 50, 50 + 49 * (float) Math.cos(angle), 50 + 49 * (float) Math.sin(angle), paint);
            }
        }
        paint.setShader(new LinearGradient(5, 5, 95, 95, new int[] {mLight, mDark, mLight}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(shape(45), paint);
        paint.setShader(null);
        paint.setColor(NIGHT);
        canvas.drawPath(shape(37), paint);

        canvas.save();
        canvas.clipPath(shape(36));
        paint.setColor(0xFF3A1C5C);
        canvas.drawRect(0, 64, 100, 100, paint);
        paint.setShader(new LinearGradient(0, 42, 0, 64, 0xFFFFC46B, 0xFFFF71CE, Shader.TileMode.CLAMP));
        canvas.drawArc(28, 42, 72, 86, 180, 180, true, paint);
        paint.setShader(null);
        paint.setColor(NIGHT);
        for (int i = 0; i < 4; i++) canvas.drawRect(20, 46 + i * 5.2f, 80, 47.2f + i * 5.65f, paint);
        paint.setColor(CYAN);
        paint.setStrokeWidth(0.9f);
        for (int i = -3; i <= 3; i++) canvas.drawLine(50 + i * 3, 64, 50 + i * 13, 86, paint);
        paint.setStrokeWidth(1.4f);
        canvas.drawLine(10, 64, 90, 64, paint);
        canvas.restore();

        paint.setColor(mLight);
        for (int i = 0; i <= ordinal(); i++) canvas.drawCircle(50 + (i - ordinal() / 2f) * 7, 77, 2.3f, paint);
        return bitmap;
    }
}
