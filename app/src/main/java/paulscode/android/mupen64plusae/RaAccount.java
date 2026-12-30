package paulscode.android.mupen64plusae;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.VisibleForTesting;
import androidx.preference.PreferenceManager;

import java.io.IOException;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.RaPlayers;

/** The RetroAchievements sign-in and Web API key as they are saved now */
final class RaAccount {
    @VisibleForTesting static RaPlayers.Http sHttp = new RaPlayers.Http() {
        @Override
        public String get(String url) throws IOException {
            return RaHttp.get(url);
        }

        @Override
        public String post(String form) throws IOException {
            return RaHttp.post(form);
        }
    };

    final String user;
    final RaPlayers players;
    private final String mAll;

    private RaAccount(String user, String token, String key) {
        this.user = user;
        players = new RaPlayers(sHttp, user, token, key);
        mAll = user + '\n' + token + '\n' + key;
    }

    static RaAccount load(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean on = prefs.getBoolean("retroAchievementsEnabled", false);
        return new RaAccount(on ? prefs.getString("retroAchievementsUsername", "").trim() : "",
                on ? prefs.getString("retroAchievementsToken", "") : "",
                on ? prefs.getString("retroAchievementsWebApiKey", "").trim() : "");
    }

    boolean sameAs(RaAccount other) {
        return other != null && mAll.equals(other.mAll);
    }
}
