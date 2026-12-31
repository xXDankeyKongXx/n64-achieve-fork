package paulscode.android.mupen64plusae.jni;

/**
 * Every command that hardcore mode restricts goes through here on its way to the emulator, whether
 * it comes from a menu, a controller shortcut or the start of a game.
 */
final class HardcoreGate {
    interface Emulator {
        void loadSlot();
        void loadFile(String path);
        void setSpeed(int percent);
        void advanceFrame();
        void setGameSharkButton(boolean pressed);
        void disableCheats();
        void setAchievementsHardcore(boolean on);

        /**
         * Must be a hard reset. A soft reset lets the old game run for up to a second first and
         * keeps its memory, so a casual session could earn hardcore unlocks. It can also be
         * cancelled by a save state that was already waiting to load.
         */
        void hardReset();
    }

    private final Emulator mEmulator;
    private final HardcorePolicy mPolicy = new HardcorePolicy(false);

    HardcoreGate(Emulator emulator) {
        mEmulator = emulator;
    }

    HardcorePolicy getPolicy() {
        return mPolicy;
    }

    /** Sets the mode for a game that has not started running yet */
    synchronized void startGame(boolean hardcore) {
        mPolicy.setActive(hardcore);
    }

    /** Changes mode during a game. Turning hardcore on restarts the game. */
    synchronized void switchTo(boolean hardcore) {
        if (hardcore == mPolicy.isActive()) return;

        if (hardcore) {
            // Block new help before removing existing help, so nothing slips in between
            mPolicy.setActive(true);
            mEmulator.disableCheats();
            mEmulator.setSpeed(100);
            mEmulator.setAchievementsHardcore(true);
            mEmulator.hardReset();
        } else {
            // Stop hardcore unlocks before allowing help again
            mEmulator.setAchievementsHardcore(false);
            mPolicy.setActive(false);
        }
    }

    /** @return False if hardcore mode blocked it */
    synchronized boolean loadSlot() {
        if (!mPolicy.canLoadState()) return false;
        mEmulator.loadSlot();
        return true;
    }

    /** @return False if hardcore mode blocked it */
    synchronized boolean loadFile(String path) {
        if (!mPolicy.canLoadState()) return false;
        mEmulator.loadFile(path);
        return true;
    }

    synchronized void setSpeed(int percent) {
        mEmulator.setSpeed(mPolicy.clampSpeed(percent));
    }

    synchronized void advanceFrame() {
        if (mPolicy.canAdvanceFrame()) mEmulator.advanceFrame();
    }

    synchronized void setGameSharkButton(boolean pressed) {
        // Releasing is always passed on so that the button can't get stuck
        if (!pressed || mPolicy.canUseGameShark()) mEmulator.setGameSharkButton(pressed);
    }

    synchronized void addCheat(Runnable cheat) {
        if (mPolicy.canUseCheats()) cheat.run();
    }
}
