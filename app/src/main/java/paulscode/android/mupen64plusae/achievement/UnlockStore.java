package paulscode.android.mupen64plusae.achievement;

import android.content.Context;
import android.content.SharedPreferences;

/** Which achievements the player has, and when they got them. Kept on this device for now. */
public final class UnlockStore {
    private final SharedPreferences mUnlocks;

    public UnlockStore(Context context) {
        mUnlocks = context.getSharedPreferences("achievement_unlocks", Context.MODE_PRIVATE);
    }

    private static String key(GameAchievements game, GameAchievements.Achievement achievement) {
        return game.id + "/" + achievement.id;
    }

    /** @return When it was unlocked, or 0 */
    public long unlockedAt(GameAchievements game, GameAchievements.Achievement achievement) {
        return mUnlocks.getLong(key(game, achievement), 0);
    }

    public boolean isUnlocked(GameAchievements game, GameAchievements.Achievement achievement) {
        return unlockedAt(game, achievement) != 0;
    }

    public void unlock(GameAchievements game, GameAchievements.Achievement achievement, long time) {
        // Saved before going on, so that a crash can't lose it
        if (!isUnlocked(game, achievement)) mUnlocks.edit().putLong(key(game, achievement), time).commit();
    }

    public int count(GameAchievements game) {
        int count = 0;
        for (GameAchievements.Achievement each : game.achievements) if (isUnlocked(game, each)) count++;
        return count;
    }
}
