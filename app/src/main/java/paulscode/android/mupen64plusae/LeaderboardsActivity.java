package paulscode.android.mupen64plusae;

import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.RaPlayers;

/** The player among their friends, and the ten players with the most points */
public class LeaderboardsActivity extends PlayersActivity {
    @Override
    int title() {
        return R.string.leaderboards_title;
    }

    @Override
    int addKeyMessage() {
        return R.string.leaderboards_addKey;
    }

    @Override
    int emptyMessage() {
        return R.string.ra_failed;
    }

    @Override
    boolean showsGames() {
        return false;
    }

    @Override
    Page load(RaAccount account) {
        Page page = new Page();
        String me = account.user;
        try {
            RaPlayers.Player player = account.players.me();
            List<RaPlayers.Player> players = new ArrayList<>(account.players.friends());
            players.add(player);
            players.sort((a, b) -> Integer.compare(b.points, a.points));
            me = player.name;
            addPlayers(page, getString(R.string.leaderboards_friends), players, me);
        } catch (IOException | RuntimeException e) {
            page.failed = true;
        }
        if (!account.players.hasKey()) return page;
        try {
            Integer rank = account.players.rank();
            page.rows.add(0, new Row(rank == null ? getString(R.string.leaderboards_noRank)
                    : getString(R.string.leaderboards_rank, NumberFormat.getIntegerInstance().format(rank))));
            addPlayers(page, getString(R.string.leaderboards_top), account.players.top(), me);
        } catch (RaHttp.Refused e) {
            if (e.badKey()) page.badKey = true;
            else page.failed = true;
        } catch (IOException | RuntimeException e) {
            page.failed = true;
        }
        return page;
    }

    private static void addPlayers(Page page, String heading, List<RaPlayers.Player> players, String me) {
        page.rows.add(new Row(heading));
        int place = 0;
        for (int i = 0; i < players.size(); i++) {
            RaPlayers.Player player = players.get(i);
            // Players with the same points share a place
            if (i == 0 || player.points != players.get(i - 1).points) place = i + 1;
            page.rows.add(new Row(player, place, player.name.equalsIgnoreCase(me)));
        }
    }
}
