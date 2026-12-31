package paulscode.android.mupen64plusae;

import java.io.IOException;

import paulscode.android.mupen64plusae.util.RaPlayers;

/** The player's friends on RetroAchievements, with their points and last games */
public class FriendsActivity extends PlayersActivity {
    @Override
    int title() {
        return R.string.friends_title;
    }

    @Override
    int addKeyMessage() {
        return R.string.friends_addKey;
    }

    @Override
    int emptyMessage() {
        return R.string.friends_none;
    }

    @Override
    boolean showsGames() {
        return true;
    }

    @Override
    Page load(RaAccount account) {
        Page page = new Page();
        try {
            for (RaPlayers.Player friend : account.players.friends()) page.rows.add(new Row(friend, 0, false));
        } catch (IOException | RuntimeException e) {
            page.failed = true;
        }
        return page;
    }
}
