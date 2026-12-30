package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HardcoreGateTest {
    /** Records every command that gets through, and whether hardcore rules applied at that moment */
    private class RecordingEmulator implements HardcoreGate.Emulator {
        final List<String> calls = new ArrayList<>();

        private void add(String call) {
            calls.add(call + (gate.getPolicy().isActive() ? " [hardcore]" : " [casual]"));
        }

        @Override public void loadSlot() { add("loadSlot"); }
        @Override public void loadFile(String path) { add("loadFile " + path); }
        @Override public void setSpeed(int percent) { add("speed " + percent); }
        @Override public void advanceFrame() { add("advanceFrame"); }
        @Override public void setGameSharkButton(boolean pressed) { add("gameShark " + pressed); }
        @Override public void disableCheats() { add("disableCheats"); }
        @Override public void setAchievementsHardcore(boolean on) { add("achievements " + on); }
        @Override public void hardReset() { add("hardReset"); }
    }

    private final RecordingEmulator emulator = new RecordingEmulator();
    private final HardcoreGate gate = new HardcoreGate(emulator);

    @Test
    public void nothingHelpfulReachesTheEmulatorInHardcore() {
        gate.startGame(true);
        assertFalse(gate.loadSlot());
        assertFalse(gate.loadFile("auto.sav"));
        gate.advanceFrame();
        gate.setGameSharkButton(true);
        gate.addCheat(() -> emulator.calls.add("cheat"));
        assertEquals(Collections.emptyList(), emulator.calls);
    }

    @Test
    public void slowMotionBecomesNormalSpeedInHardcore() {
        gate.startGame(true);
        gate.setSpeed(50);
        gate.setSpeed(200);
        assertEquals(Arrays.asList("speed 100 [hardcore]", "speed 200 [hardcore]"), emulator.calls);
    }

    @Test
    public void releasingGameSharkAlwaysGetsThroughSoItCannotStick() {
        gate.startGame(true);
        gate.setGameSharkButton(false);
        assertEquals(Arrays.asList("gameShark false [hardcore]"), emulator.calls);
    }

    @Test
    public void everythingReachesTheEmulatorInCasual() {
        gate.startGame(false);
        assertTrue(gate.loadSlot());
        assertTrue(gate.loadFile("a.sav"));
        gate.setSpeed(50);
        gate.advanceFrame();
        gate.setGameSharkButton(true);
        gate.addCheat(() -> emulator.calls.add("cheat"));
        assertEquals(Arrays.asList("loadSlot [casual]", "loadFile a.sav [casual]", "speed 50 [casual]",
                "advanceFrame [casual]", "gameShark true [casual]", "cheat"), emulator.calls);
    }

    @Test
    public void turningOnRemovesHelpThenHardResets() {
        gate.startGame(false);
        gate.switchTo(true);
        assertEquals(Arrays.asList("disableCheats [hardcore]", "speed 100 [hardcore]",
                "achievements true [hardcore]", "hardReset [hardcore]"), emulator.calls);
    }

    @Test
    public void turningOffStopsHardcoreUnlocksFirstAndDoesNotRestart() {
        gate.startGame(true);
        gate.switchTo(false);
        assertEquals(Arrays.asList("achievements false [hardcore]"), emulator.calls);
        assertTrue(gate.loadSlot());
    }

    @Test
    public void choosingTheCurrentModeDoesNothing() {
        gate.startGame(true);
        gate.switchTo(true);
        assertEquals(Collections.emptyList(), emulator.calls);
    }
}
