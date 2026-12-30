package paulscode.android.mupen64plusae.jni;

/** Moves a running game in or out of hardcore mode in a safe order. */
final class HardcoreSwitch {
    interface Emulator {
        void disableCheats();
        void setNormalSpeed();
        void setAchievementsHardcore(boolean on);
        void reset();
    }

    private HardcoreSwitch() {}

    static void set(boolean on, HardcorePolicy policy, Emulator emulator) {
        if (on == policy.isActive()) return;

        if (on) {
            // Block new help before removing existing help, so nothing slips in between
            policy.setActive(true);
            emulator.disableCheats();
            emulator.setNormalSpeed();
            emulator.setAchievementsHardcore(true);
            emulator.reset();
        } else {
            // Stop hardcore unlocks before allowing help again
            emulator.setAchievementsHardcore(false);
            policy.setActive(false);
        }
    }
}
