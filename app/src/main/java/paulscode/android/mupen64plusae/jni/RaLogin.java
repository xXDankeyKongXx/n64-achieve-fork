package paulscode.android.mupen64plusae.jni;

import org.json.JSONException;
import org.json.JSONObject;

/** The saved RetroAchievements sign-in. Keeping it correct means players only sign in once. */
public final class RaLogin {
    public final String user;
    public final String token;

    private RaLogin(String user, String token) {
        this.user = user;
        this.token = token;
    }

    /**
     * Reads the reply to a sign-in. The server's own spelling of the name is kept, because a name
     * with a stray space or an email address may not work with the token later.
     * @throws JSONException If refused; the message is the server's reason and may be empty
     */
    public static RaLogin fromResponse(String json, String typedUser) throws JSONException {
        JSONObject response = new JSONObject(json);
        String token = response.optString("Token");
        if (!response.optBoolean("Success") || token.isEmpty()) {
            throw new JSONException(response.optString("Error"));
        }
        String user = response.optString("User").trim();
        return new RaLogin(user.isEmpty() ? typedUser.trim() : user, token);
    }

    /**
     * RetroAchievements may renew the token when a game starts.
     * @param sessionUser Who the game was started as
     * @return The token to save, or null to leave the saved sign-in alone
     */
    public static String tokenToSave(String savedUser, String savedToken, String sessionUser,
                                     String renewed) {
        if (renewed == null || renewed.isEmpty() || savedToken.isEmpty()) return null;
        if (!savedUser.equalsIgnoreCase(sessionUser) || renewed.equals(savedToken)) return null;
        return renewed;
    }
}
