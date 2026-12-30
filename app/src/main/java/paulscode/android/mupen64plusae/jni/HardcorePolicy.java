package paulscode.android.mupen64plusae.jni;

/**
 * What a player may do while RetroAchievements hardcore mode is active. CoreService asks this
 * before commanding the emulator, so menus and controller shortcuts follow the same rules.
 */
public final class HardcorePolicy {
    private static final int NORMAL_SPEED = 100;

    // Read from the emulation, UI and input threads
    private volatile boolean mActive;

    public HardcorePolicy(boolean active) {
        mActive = active;
    }

    public boolean isActive() {
        return mActive;
    }

    public void setActive(boolean active) {
        mActive = active;
    }

    public boolean canLoadState() {
        return !mActive;
    }

    public boolean canSaveState() {
        return true;
    }

    public boolean canUseCheats() {
        return !mActive;
    }

    public boolean canAdvanceFrame() {
        return !mActive;
    }

    public boolean canUseGameShark() {
        return !mActive;
    }

    /** RetroAchievements requires rich presence in hardcore, whatever the player's setting. */
    public static boolean reportRichPresence(boolean preference, boolean hardcore) {
        return preference || hardcore;
    }

    /** Fast-forward is allowed in hardcore; slow motion is not. */
    public int clampSpeed(int percent) {
        return mActive ? Math.max(NORMAL_SPEED, percent) : percent;
    }
}
