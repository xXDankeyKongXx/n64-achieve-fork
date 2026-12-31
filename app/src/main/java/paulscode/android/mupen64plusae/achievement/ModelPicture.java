package paulscode.android.mupen64plusae.achievement;

import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import java.util.Arrays;

/** Draws a 3D model, one triangle after another, on a transparent square */
final class ModelPicture {
    private final int mSize;
    private final int[] mPixels;
    private final float[] mDepths;

    ModelPicture(int size) {
        mSize = size;
        mPixels = new int[size * size];
        mDepths = new float[mPixels.length];
        Arrays.fill(mDepths, -Float.MAX_VALUE);
    }

    Bitmap bitmap() {
        return Bitmap.createBitmap(mPixels, mSize, mSize, Bitmap.Config.ARGB_8888);
    }

    /**
     * @param a A corner, like b and c: its place in the picture, how near it is, its place in the texture, then its
     *          red, green and blue from 0 to 1
     * @param lit Darkens the sides that don't face the light
     * @param texture ARGB pixels, or null for only the corners' colours
     */
    void triangle(float[] a, float[] b, float[] c, boolean lit, @Nullable int[] texture, int width, int height,
            boolean clampX, boolean clampY) {
        float area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
        if (Math.abs(area) < 1e-4f) return;
        float light = 1;
        if (lit) { // From the top left
            float x = (a[1] - b[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (a[1] - c[1]);
            float y = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]);
            float z = -area;
            float length = (float) Math.sqrt(x * x + y * y + z * z) * Math.signum(z);
            light = 0.6f + 0.4f * Math.max(0, (-0.4f * x + 0.6f * y + 0.69f * z) / length);
        }
        int fromX = Math.max(0, (int) Math.min(a[0], Math.min(b[0], c[0])));
        int toX = Math.min(mSize - 1, (int) Math.max(a[0], Math.max(b[0], c[0])));
        int fromY = Math.max(0, (int) Math.min(a[1], Math.min(b[1], c[1])));
        int toY = Math.min(mSize - 1, (int) Math.max(a[1], Math.max(b[1], c[1])));
        float[] at = new float[8];
        for (int y = fromY; y <= toY; y++) {
            for (int x = fromX; x <= toX; x++) {
                float shareB = ((x + 0.5f - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (y + 0.5f - a[1])) / area;
                float shareC = ((b[0] - a[0]) * (y + 0.5f - a[1]) - (x + 0.5f - a[0]) * (b[1] - a[1])) / area;
                float shareA = 1 - shareB - shareC;
                if (shareA < -1e-4f || shareB < -1e-4f || shareC < -1e-4f) continue;
                for (int i = 2; i < 8; i++) at[i] = shareA * a[i] + shareB * b[i] + shareC * c[i];
                int pixel = y * mSize + x;
                if (at[2] < mDepths[pixel] - 1) continue; // Eyes lie flat on faces and are drawn after them
                int colour = texture == null ? 0xFFFFFFFF : texture[inside((int) Math.floor(at[4]), height, clampY) * width
                        + inside((int) Math.floor(at[3]), width, clampX)];
                if (colour >>> 24 < 100) continue;
                mDepths[pixel] = at[2];
                mPixels[pixel] = 0xFF000000 | shade(colour >> 16 & 0xFF, at[5] * light) << 16
                        | shade(colour >> 8 & 0xFF, at[6] * light) << 8 | shade(colour & 0xFF, at[7] * light);
            }
        }
    }

    private static int inside(int at, int size, boolean clamp) {
        return clamp ? Math.max(0, Math.min(size - 1, at)) : Math.floorMod(at, size);
    }

    private static int shade(int colour, float light) {
        return Math.max(0, Math.min(255, (int) (colour * light)));
    }
}
