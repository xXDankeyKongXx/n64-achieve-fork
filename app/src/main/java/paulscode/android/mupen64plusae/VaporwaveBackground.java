package paulscode.android.mupen64plusae;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.Random;

/** A sunset over a grid that rolls towards the player, under drifting stars */
public class VaporwaveBackground extends View {
    private static final int FRAME_MS = 33; // Smooth enough for this, and easy on the battery
    private static final float HORIZON = 0.72f; // Part of the height
    private static final int ROW_MS = 1600; // For the grid to move by one row
    private static final int ROWS = 24;
    private static final int STARS = 70;
    private static final int STARS_CROSS_MS = 240_000;

    private final Paint mSky = new Paint();
    private final Paint mGround = new Paint();
    private final Paint mSun = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLines = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mColumns = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] mStars = new float[STARS * 3]; // Across, down, size
    private final float mDensity = getResources().getDisplayMetrics().density;
    private final int mCyan = ContextCompat.getColor(getContext(), R.color.app_cyan);
    private boolean mMoving = true;

    public VaporwaveBackground(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        Random random = new Random(64); // The same sky every time
        for (int i = 0; i < mStars.length; i++) mStars[i] = random.nextFloat();
        mLines.setStrokeWidth(1.2f * mDensity);
        mColumns.setStrokeWidth(1.2f * mDensity);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setMoving(boolean moving) {
        mMoving = moving;
        invalidate();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate(); // It stops by itself when hidden, as nothing is drawn then
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        int background = ContextCompat.getColor(getContext(), R.color.app_background);
        int glow = ContextCompat.getColor(getContext(), R.color.app_glow);
        int pink = ContextCompat.getColor(getContext(), R.color.app_pink);
        float horizon = height * HORIZON;
        float radius = sunRadius();
        mSky.setShader(new LinearGradient(0, 0, 0, horizon, new int[] {background, background, glow,
                ColorUtils.blendARGB(glow, pink, 0.45f)}, new float[] {0, 0.45f, 0.85f, 1}, Shader.TileMode.CLAMP));
        mGround.setShader(new LinearGradient(0, horizon, 0, height, glow, background, Shader.TileMode.CLAMP));
        mSun.setShader(new LinearGradient(0, horizon - radius, 0, horizon, 0xFFFFC46B, pink, Shader.TileMode.CLAMP));
        mSun.setAlpha(190);
        mColumns.setShader(new LinearGradient(0, horizon, 0, height, ColorUtils.setAlphaComponent(mCyan, 0),
                ColorUtils.setAlphaComponent(mCyan, 150), Shader.TileMode.CLAMP));
    }

    private float sunRadius() {
        return Math.min(getWidth() * 0.34f, getHeight() * 0.3f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean moving = mMoving && ValueAnimator.areAnimatorsEnabled();
        long now = moving ? SystemClock.uptimeMillis() : 0;
        float width = getWidth(), height = getHeight(), horizon = height * HORIZON;

        canvas.drawRect(0, 0, width, horizon, mSky);
        float drift = (now % STARS_CROSS_MS) / (float) STARS_CROSS_MS;
        for (int i = 0; i < STARS; i++) {
            float size = mStars[i * 3 + 2];
            double twinkle = Math.sin(now / 900.0 * (0.5 + size) + i);
            mStar.setColor(Color.argb((int) (120 + 80 * twinkle), 255, 255, 255));
            canvas.drawCircle((mStars[i * 3] + drift) % 1 * width, mStars[i * 3 + 1] * horizon * 0.85f,
                    (0.5f + size) * mDensity, mStar);
        }

        // The gaps between the sun's bands widen towards the horizon
        float radius = sunRadius();
        float top = horizon - radius;
        for (int band = 0; band < 7; band++) {
            canvas.save();
            float from = band == 0 ? 0 : 0.35f + 0.65f * (band - 1) / 6 + 0.012f * band;
            canvas.clipRect(0, top + radius * from, width, top + radius * (0.35f + 0.65f * band / 6));
            canvas.drawCircle(width / 2, horizon, radius, mSun);
            canvas.restore();
        }

        canvas.drawRect(0, horizon, width, height, mGround);
        float depth = height - horizon;
        float column = Math.max(width, height) * 0.16f; // At the bottom edge
        float farColumn = column * 0.04f;
        int columns = (int) (width / 2 / farColumn) + 1;
        for (int i = -columns; i <= columns; i++) {
            canvas.drawLine(width / 2 + i * farColumn, horizon, width / 2 + i * column, height, mColumns);
        }
        float phase = (now % ROW_MS) / (float) ROW_MS;
        for (int row = 1; row <= ROWS; row++) {
            float near = 1 / (1 + (row - phase) * 0.45f); // 1 at the bottom edge, 0 at the horizon
            mLines.setColor(ColorUtils.setAlphaComponent(mCyan, (int) ((30 + 130 * near) * Math.min(1, (ROWS - row + phase) / 8)))); // New rows fade in
            float y = horizon + depth * near;
            canvas.drawLine(0, y, width, y, mLines);
        }
        mLines.setColor(ColorUtils.setAlphaComponent(mCyan, 170));
        canvas.drawLine(0, horizon, width, horizon, mLines);

        if (moving) postInvalidateDelayed(FRAME_MS);
    }
}
