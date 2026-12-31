package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HardcorePolicyTest {
    @Test
    public void hardcoreBlocksEverythingThatMakesAGameEasier() {
        HardcorePolicy policy = new HardcorePolicy(true);
        assertFalse(policy.canLoadState());
        assertFalse(policy.canUseCheats());
        assertFalse(policy.canAdvanceFrame());
        assertFalse(policy.canUseGameShark());
    }

    @Test
    public void hardcoreStillAllowsSaving() {
        assertTrue(new HardcorePolicy(true).canSaveState());
    }

    @Test
    public void hardcoreBlocksSlowMotionButAllowsFastForward() {
        HardcorePolicy policy = new HardcorePolicy(true);
        assertEquals(100, policy.clampSpeed(50));
        assertEquals(100, policy.clampSpeed(100));
        assertEquals(250, policy.clampSpeed(250));
    }

    @Test
    public void casualAllowsEverything() {
        HardcorePolicy policy = new HardcorePolicy(false);
        assertTrue(policy.canLoadState());
        assertTrue(policy.canUseCheats());
        assertTrue(policy.canAdvanceFrame());
        assertTrue(policy.canUseGameShark());
        assertTrue(policy.canSaveState());
        assertEquals(50, policy.clampSpeed(50));
    }

    @Test
    public void switchingOnTakesEffectImmediately() {
        HardcorePolicy policy = new HardcorePolicy(false);
        policy.setActive(true);
        assertTrue(policy.isActive());
        assertFalse(policy.canLoadState());
    }

    @Test
    public void hardcoreAlwaysReportsRichPresence() {
        assertFalse(HardcorePolicy.reportRichPresence(false, false));
        assertTrue(HardcorePolicy.reportRichPresence(false, true));
        assertTrue(HardcorePolicy.reportRichPresence(true, false));
        assertTrue(HardcorePolicy.reportRichPresence(true, true));
    }
}
