package paulscode.android.mupen64plusae.jni;

/** Shared details for requests to RetroAchievements. */
public final class RaHttp {
    private RaHttp() {}

    /**
     * RetroAchievements identifies emulators by user agent, so this must stay unique to this app.
     */
    public static String userAgent(String versionName, String androidRelease) {
        return "N64Achieve/" + versionName.split(" ")[0] + " (Android " + androidRelease + ")";
    }
}
