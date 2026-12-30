package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class HardcoreSwitchTest {
    private final HardcorePolicy policy = new HardcorePolicy(false);

    private class RecordingEmulator implements HardcoreSwitch.Emulator {
        final List<String> calls = new ArrayList<>();
        boolean rulesActiveAtReset;

        @Override public void disableCheats() { calls.add("disableCheats"); }
        @Override public void setNormalSpeed() { calls.add("setNormalSpeed"); }
        @Override public void setAchievementsHardcore(boolean on) { calls.add("achievements " + on); }
        @Override public void reset() { calls.add("reset"); rulesActiveAtReset = policy.isActive(); }
    }

    @Test
    public void turningOnClearsCheatsAndSpeedBeforeRestarting() {
        RecordingEmulator emulator = new RecordingEmulator();
        HardcoreSwitch.set(true, policy, emulator);
        assertEquals(Arrays.asList("disableCheats", "setNormalSpeed", "achievements true", "reset"),
                emulator.calls);
        assertTrue(emulator.rulesActiveAtReset);
        assertTrue(policy.isActive());
    }

    @Test
    public void turningOffDoesNotRestartTheGame() {
        policy.setActive(true);
        RecordingEmulator emulator = new RecordingEmulator();
        HardcoreSwitch.set(false, policy, emulator);
        assertEquals(Arrays.asList("achievements false"), emulator.calls);
        assertFalse(policy.isActive());
    }

    @Test
    public void choosingTheCurrentModeDoesNothing() {
        policy.setActive(true);
        RecordingEmulator emulator = new RecordingEmulator();
        HardcoreSwitch.set(true, policy, emulator);
        assertTrue(emulator.calls.isEmpty());
    }

    @Test
    public void hardcoreAlwaysReportsRichPresence() {
        assertFalse(HardcorePolicy.reportRichPresence(false, false));
        assertTrue(HardcorePolicy.reportRichPresence(false, true));
        assertTrue(HardcorePolicy.reportRichPresence(true, false));
        assertTrue(HardcorePolicy.reportRichPresence(true, true));
    }
}
