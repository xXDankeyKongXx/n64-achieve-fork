package paulscode.android.mupen64plusae.jni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.json.JSONException;
import org.junit.Test;

public class RaLoginTest {
    @Test
    public void savesTheNameTheServerUsesNotWhatWasTyped() throws JSONException {
        RaLogin login = RaLogin.fromResponse(
                "{\"Success\":true,\"User\":\"Ann\",\"Token\":\"abc\"}", "ann@example.com");
        assertEquals("Ann", login.user);
        assertEquals("abc", login.token);
    }

    @Test
    public void fallsBackToTheTypedNameWithoutSpaces() throws JSONException {
        assertEquals("ann", RaLogin.fromResponse("{\"Success\":true,\"Token\":\"abc\"}", " ann ").user);
    }

    @Test
    public void reportsTheServersReasonForRefusing() {
        JSONException e = assertThrows(JSONException.class, () -> RaLogin.fromResponse(
                "{\"Success\":false,\"Error\":\"Invalid user/password\"}", "ann"));
        assertEquals("Invalid user/password", e.getMessage());
    }

    @Test
    public void refusesASuccessWithoutAToken() {
        assertThrows(JSONException.class,
                () -> RaLogin.fromResponse("{\"Success\":true,\"Token\":\"\"}", "ann"));
    }

    @Test
    public void renewedTokenReplacesTheOldOne() {
        assertEquals("new", RaLogin.tokenToSave("Ann", "old", "ann", "new"));
    }

    @Test
    public void sameOrMissingTokenChangesNothing() {
        assertNull(RaLogin.tokenToSave("ann", "old", "ann", "old"));
        assertNull(RaLogin.tokenToSave("ann", "old", "ann", ""));
        assertNull(RaLogin.tokenToSave("ann", "old", "ann", null));
    }

    @Test
    public void aLateReplyNeverUndoesASignOutOrAccountChange() {
        assertNull(RaLogin.tokenToSave("", "", "ann", "new"));
        assertNull(RaLogin.tokenToSave("bob", "bobs", "ann", "new"));
    }
}
