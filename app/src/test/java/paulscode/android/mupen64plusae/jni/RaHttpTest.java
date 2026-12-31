package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RaHttpTest {
    @Test
    public void userAgentNamesThisAppAndDropsTheReleaseLabel() {
        assertEquals("N64Achieve/3.0.400 (Android 14)", RaHttp.userAgent("3.0.400 (beta)", "14"));
    }

    @Test
    public void userAgentKeepsAPlainVersion() {
        assertEquals("N64Achieve/1.2 (Android 9)", RaHttp.userAgent("1.2", "9"));
    }
}
