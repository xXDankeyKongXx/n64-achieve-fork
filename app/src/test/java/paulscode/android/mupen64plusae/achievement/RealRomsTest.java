package paulscode.android.mupen64plusae.achievement;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLog;

import java.io.File;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.security.MessageDigest;

/** Makes the icons of your own games: put them in a folder and its path in the environment variable TEST_ROMS */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class)
public class RealRomsTest {
    @Test
    public void iconsAreMade() throws Exception {
        String folder = System.getenv("TEST_ROMS");
        assumeTrue(folder != null);
        Context context = RuntimeEnvironment.getApplication();
        File[] roms = new File(folder).listFiles();
        assertNotNull(folder, roms);
        ShadowLog.stream = System.out; // Says why icons can't be made
        for (File rom : roms) {
            byte[] md5 = MessageDigest.getInstance("MD5").digest(Files.readAllBytes(rom.toPath()));
            GameAchievements game = GameAchievements.find(context, String.format("%032X", new BigInteger(1, md5)));
            assertNotNull(rom.getName(), game);
            boolean[] ready = new boolean[1];
            AchievementIcons.prepare(context, game, Uri.fromFile(rom).toString(), null, () -> ready[0] = true);
            for (int i = 0; i < 400 && !ready[0]; i++) {
                Thread.sleep(50);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue(rom.getName(), ready[0]);
            Bitmap sheet = Bitmap.createBitmap(7 * 200, (game.achievements.size() + 6) / 7 * 200, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(sheet);
            canvas.drawColor(0xFF1A1033);
            for (int i = 0; i < game.achievements.size(); i++) {
                Bitmap icon = AchievementIcons.load(context, game, game.achievements.get(i));
                assertNotNull(game.achievements.get(i).id, icon);
                canvas.drawBitmap(icon, i % 7 * 200 + 4, i / 7 * 200 + 4, null);
            }
            File out = new File("build/real-icons"); // Not with the screenshots, as this is the game's artwork
            out.mkdirs();
            try (FileOutputStream file = new FileOutputStream(new File(out, game.id + ".png"))) {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, file);
            }
        }
    }
}
