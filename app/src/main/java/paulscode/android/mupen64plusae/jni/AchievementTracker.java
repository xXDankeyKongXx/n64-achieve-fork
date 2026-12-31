package paulscode.android.mupen64plusae.jni;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import androidx.annotation.Nullable;

import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.achievement.AchievementIcons;
import paulscode.android.mupen64plusae.achievement.GameAchievements;
import paulscode.android.mupen64plusae.achievement.Milestone;
import paulscode.android.mupen64plusae.achievement.UnlockStore;

/** Watches for achievements while a game runs, and saves the ones the player gets */
final class AchievementTracker {
    interface Listener {
        /** Called on any thread */
        void onAchievementMessage(String title, String text, @Nullable Bitmap icon);
    }

    private final Context mContext;
    private final AeBridgeLibrary mLibrary;
    private final Listener mListener;
    private final GameAchievements mGame;
    private final UnlockStore mStore;
    // The emulator calls this, so it must stay in memory while the game runs
    private final AeBridgeLibrary.AchievementCallback mUnlocked = this::onUnlocked;

    private AchievementTracker(Context context, AeBridgeLibrary library, GameAchievements game, Listener listener) {
        mContext = context;
        mLibrary = library;
        mGame = game;
        mListener = listener;
        mStore = new UnlockStore(context);
    }

    /** @return null if this game has no achievements, or they don't count this time */
    @Nullable
    static AchievementTracker start(Context context, AeBridgeLibrary library, String md5, String romUri,
            String zipUri, boolean cheats, boolean netplay, Listener listener) {
        GameAchievements game = GameAchievements.find(context, md5);
        if (game == null) return null;
        String title = context.getString(R.string.achievements_title);
        if (cheats || netplay) {
            listener.onAchievementMessage(title, context.getString(
                    cheats ? R.string.achievements_offCheats : R.string.achievements_offNetplay), null);
            return null;
        }
        AchievementTracker tracker = new AchievementTracker(context, library, game, listener);
        tracker.begin();
        AchievementIcons.prepare(context, game, romUri, zipUri, null);
        listener.onAchievementMessage(title, context.getString(R.string.achievements_progress,
                tracker.mStore.count(game), game.achievements.size()), null);
        tracker.unlockTheOneForAll(); // In case the app closed before it could
        return tracker;
    }

    private void begin() {
        mLibrary.achievementsStart(mUnlocked);
        for (int i = 0; i < mGame.achievements.size(); i++) {
            GameAchievements.Achievement each = mGame.achievements.get(i);
            if (each.needsAllOthers() || mStore.isUnlocked(mGame, each)) continue;
            int error = mLibrary.achievementsAdd(i + 1, each.rule);
            if (error != 0) Log.e("AchievementTracker", "Can't read the rule of " + each.id + ": " + error);
        }
    }

    private void onUnlocked(int id) {
        GameAchievements.Achievement achievement = mGame.achievements.get(id - 1);
        Milestone before = Milestone.reached(mStore.points(mContext));
        mStore.unlock(mGame, achievement, System.currentTimeMillis());
        announce(achievement);
        unlockTheOneForAll();
        Milestone now = Milestone.reached(mStore.points(mContext));
        if (now != null && now != before) {
            mListener.onAchievementMessage(mContext.getString(R.string.milestone_reached),
                    mContext.getString(R.string.achievements_unlockedText, mContext.getString(now.title), now.points),
                    now.draw(192));
        }
    }

    /** Once unlocked it stays, even if achievements are added to the game later */
    private void unlockTheOneForAll() {
        if (!mStore.hasAllOthers(mGame)) return;
        for (GameAchievements.Achievement each : mGame.achievements) {
            if (!each.needsAllOthers() || mStore.isUnlocked(mGame, each)) continue;
            mStore.unlock(mGame, each, System.currentTimeMillis());
            announce(each);
        }
    }

    private void announce(GameAchievements.Achievement achievement) {
        mListener.onAchievementMessage(mContext.getString(R.string.achievements_unlocked),
                mContext.getString(R.string.achievements_unlockedText, achievement.title, achievement.points),
                AchievementIcons.load(mContext, mGame, achievement));
    }

    void stop() {
        mLibrary.achievementsStop();
    }
}
